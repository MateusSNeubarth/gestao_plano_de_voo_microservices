# ADR 005: Outbox transacional e publicação confirmada da aprovação

**Status:** aceita

## Contexto

Ao aprovar um plano, a gestão grava status e reservas no próprio banco e precisa avisar o `registro-aprovacoes` pela mensagem `plano.aprovado.v1` (contrato C4) no exchange `planos.aprovacoes`. Banco e broker são recursos separados. Publicar dentro de `aprovar()` deixa duas falhas possíveis: a mensagem sai e o commit falha (o registro guarda uma aprovação que não existe), ou o commit acontece e o broker está fora (a aprovação nunca chega ao registro). Nenhuma aprovação confirmada pode ser esquecida, mesmo com o broker ou a gestão fora do ar.

## Decisão

**Sem transação distribuída.** O RabbitMQ não participa de XA/2PC, e um coordenador de transações seria mais um componente que trava as duas pontas quando uma delas cai. A publicação passa a ser eventual: a gestão garante que a *intenção* de publicar é durável, e um relay a entrega depois.

**Outbox na mesma transação.** `PublicacaoDeAprovacaoOutboxAdapter` (porta C2) grava em `OUTBOX_APROVACAO` uma linha `PENDENTE` com o JSON C4 já serializado. O INSERT usa `JdbcTemplate` sobre a conexão da transação JPA de `CicloDeVidaUseCase.aprovar()`, então plano, reservas e outbox são confirmados ou desfeitos juntos. Se a escrita da outbox falha, a aprovação inteira falha e nada é gravado.

| Coluna | Uso |
|---|---|
| `EVENTO_ID` (PK) | `eventoId` determinístico do plano (`MontadorDeAprovacao.eventoIdPara`), também `messageId` |
| `PLANO_ID` (`UNIQUE`) | no máximo uma publicação por plano |
| `PAYLOAD` | corpo exato da mensagem; o relay envia estes bytes sem reserializar |
| `STATUS` | `PENDENTE` ou `PUBLICADO` |
| `TENTATIVAS`, `ULTIMO_ERRO` | quantas vezes o relay tentou e por que a última falhou |
| `CRIADO_EM`, `PUBLICADO_EM` | ordem de envio e instante da confirmação |

**Relay com publisher confirms.** `RelayDeAprovacoes` roda a cada `outbox.relay.intervalo` (5s), lê até 50 linhas `PENDENTE` em ordem de criação e, para cada uma, publica com `CorrelationData(eventoId)`, mensagem persistente, `messageId = eventoId` e `mandatory = true`. Ele espera a confirmação por até `outbox.relay.timeout-confirmacao` (5s):

| Resultado | Linha |
|---|---|
| `ack` sem `return` | `PUBLICADO`, `PUBLICADO_EM` |
| `nack` | continua `PENDENTE`, `TENTATIVAS + 1`, `ULTIMO_ERRO` |
| `return` (exchange sem fila para a routing key) | continua `PENDENTE`, erro "sem rota" |
| timeout da confirmação ou broker inacessível | continua `PENDENTE`, erro registrado |

A linha nunca é descartada: tenta de novo a cada ciclo até ser confirmada. A leitura do lote e cada atualização são transações curtas, e nenhuma conexão do banco fica presa enquanto o relay espera o broker.

**Dois estados, não três.** Um estado intermediário "enviado, aguardando confirmação" foi descartado. Como a confirmação é esperada no próprio ciclo, uma linha enviada e não confirmada (por exemplo, a gestão morreu no meio) é simplesmente reenviada como `PENDENTE`. O resultado é o mesmo, sem uma regra extra de recuperação. A diferença entre "tentei" e "o broker confirmou" fica em `TENTATIVAS`/`ULTIMO_ERRO` contra `PUBLICADO`.

**Exchange declarado pelo produtor.** `MensageriaConfig` declara `planos.aprovacoes` (topic, durável). O registro também o declara com os mesmos argumentos (ADR 006). A fila é do consumidor: enquanto ela não existe, a publicação volta como `return` e a linha espera.

**Planos aprovados fora de `aprovar()`.** A carga inicial (V31, planos 101 a 107) e bases anteriores à V50 têm planos `APROVADO` sem linha de outbox. `ReconciliacaoDeAprovacoes` roda no mesmo intervalo do relay, busca esses planos (`NOT EXISTS` na outbox), monta o evento com o mesmo `MontadorDeAprovacao` e grava a linha pela mesma porta. O `eventoId` é o mesmo que `aprovar()` geraria, e `PLANO_ID UNIQUE` impede duplicata entre réplicas. Rodar a cada ciclo, e não só na inicialização, cobre o cadastro da rede aérea fora do ar no momento da subida (a montagem precisa dele): o plano fica para o próximo ciclo. Nada é inserido direto no banco do registro. Limitação: o plano não guarda quando foi aprovado, então `aprovadoEm` desses eventos é o instante da reconciliação.

**Broker fora não derruba a gestão.** `management.health.rabbit.enabled=false` e a gestão não tem `depends_on` do `rabbitmq` no compose: a aprovação continua respondendo 200 e só a publicação espera.

**Observabilidade.** No compose, `LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash` faz cada log sair como uma linha JSON. O relay registra cada tentativa com `eventoId`, `planoId`, `tentativa` e `erro` como campos. A métrica `outbox.aprovacao` (gauge, tag `status`) conta linhas por status:

```bash
docker compose exec gestao curl -s 'localhost:8080/actuator/metrics/outbox.aprovacao?tag=status:PENDENTE'
```

## O que um `ack` significa

O `ack` do publisher confirm diz que **o broker aceitou a mensagem e a gravou nas filas duráveis para onde ela foi roteada**. Com `mandatory` e a verificação de `return`, também diz que havia pelo menos uma fila. **Não** diz que o registro consumiu a mensagem nem que a gravou no banco dele: isso depende do consumo descrito na ADR 006 (ack do consumidor só depois do commit, retentativa e DLQ). `PUBLICADO` na outbox significa "entregue ao broker", nunca "registro gravado".

## Consequências

- Consistência eventual: a aprovação aparece no registro alguns segundos depois, ou quando broker e registro voltarem.
- Entrega *at-least-once*: a mesma mensagem pode sair mais de uma vez (gestão morre entre o `ack` e o UPDATE, ou duas réplicas pegam a mesma linha). O registro ignora duplicatas pelo `eventoId`/`planoId` (ADR 006), o que dá efeito *exactly-once* no banco dele.
- Réplicas da gestão (`--scale gestao=2`) não se coordenam no relay; isso foi aceito pelo motivo acima. Se duplicatas deixarem de ser aceitáveis, a leitura do lote passa a usar `FOR UPDATE SKIP LOCKED`.
- A ordem de publicação segue `CRIADO_EM`, mas uma linha que falha não bloqueia as seguintes. O registro não depende de ordem.

## Demonstração

1. **Broker fora:** `docker compose stop rabbitmq` → aprovar um plano pelo gateway (200; a métrica mostra `PENDENTE`; o log mostra "Publicação não confirmada") → `docker compose start rabbitmq` → em até um ciclo a linha vira `PUBLICADO` e o plano aparece em `GET /aprovacoes/registros`, sem ação manual.
2. **Gestão morta entre a aprovação e a publicação:** `docker compose stop rabbitmq`, aprovar, `docker compose kill gestao`, `docker compose start rabbitmq gestao` → ao subir, o relay encontra a linha `PENDENTE` e publica.
