# ADR 006: Consumo idempotente, confirmação e reprocessamento no registro de aprovações

**Status:** aceita

## Contexto

O `registro-aprovacoes` guarda uma cópia histórica de cada plano aprovado, a partir da mensagem `plano.aprovado.v1` (contrato C4). A gestão publica com outbox e entrega *at-least-once* (ADR 005): a mesma mensagem pode chegar mais de uma vez, e o registro pode estar fora do ar ou sem banco quando ela chega. Nenhuma aprovação pode ser perdida nem gravada duas vezes.

## Decisão

**Topologia declarada pelo consumidor** (`TopologiaConfig`): fila durável `registro.planos-aprovados` com `x-dead-letter-exchange = planos.aprovacoes.dlx`, binding `plano.aprovado.v1` no exchange `planos.aprovacoes`, DLX `fanout` e DLQ `registro.planos-aprovados.dlq`. O exchange principal é do produtor, mas o registro também o declara (com os mesmos argumentos, operação idempotente) para poder subir antes da gestão sem que o binding falhe. Como a fila é durável e existe desde a primeira subida do registro, mensagens publicadas com o registro parado ficam na fila e são consumidas quando ele volta.

**Confirmação depois da gravação: `AcknowledgeMode.AUTO`, sem `@Transactional` no listener.** O container só confirma a mensagem quando `AprovacaoListener.receber` retorna. O único efeito do listener é um INSERT feito com `saveAndFlush`, que faz commit na própria transação do repositório antes do retorno, então a confirmação sempre vem depois da gravação. Se a gravação falha, a exceção sai do listener e a mensagem não é confirmada. O modo `MANUAL` com `basicAck` daria o mesmo resultado com mais código e com o risco de esquecer o ack (ou de confirmar cedo demais) em algum caminho.

**Idempotência pela constraint `UNIQUE`.** `EVENTO_ID` e `PLANO_ID` são `UNIQUE`. Uma entrega repetida faz o INSERT violar a constraint; o listener captura a `DataIntegrityViolationException`, confirma que já existe registro com aquele `eventoId` ou `planoId`, registra em log "Duplicata ignorada" e retorna, o que confirma a mensagem sem criar outro registro. A mesma regra cobre a corrida entre duas réplicas que recebem a mesma mensagem ao mesmo tempo: o banco decide quem grava. Se a violação não é de duplicata (registro inexistente), a exceção é relançada e a mensagem não é confirmada.

**Falha de gravação: retentativa limitada, depois DLQ.** Configurado em `spring.rabbitmq.listener.simple` (sem código):

| Propriedade | Valor | Efeito |
|---|---|---|
| `retry.enabled` | `true` | retentativa no próprio consumidor |
| `retry.max-retries` | `4` | 1ª tentativa + 4 retentativas |
| `retry.initial-interval` / `multiplier` / `max-interval` | `1s` / `2` / `10s` | esperas de 1s, 2s, 4s, 8s (~15s no total) |
| `default-requeue-rejected` | `false` | esgotadas as retentativas, `reject` sem requeue → DLX → DLQ |

Uma queda curta do banco (até ~15s) se resolve sozinha. Uma queda maior manda a mensagem para a DLQ, de onde ela é reprocessada pelo procedimento abaixo. Mensagens malformadas ou de outra versão não têm tratamento especial: não haverá mudança de versão do contrato neste trabalho, e uma mensagem ilegível falha, é retentada e termina na DLQ pelo mesmo caminho.

**Cópia exata.** A coluna `PAYLOAD` guarda o corpo da mensagem como texto (`VARCHAR` sem tamanho, equivalente a `TEXT` no Postgres), e `GET /api/registros/planos/{planoId}` devolve esse texto sem reserializar. `JSONB` foi descartado: reordena as chaves e remove espaços (a cópia deixaria de ser a recebida) e não existe no H2 do perfil `local`. As demais colunas (`ORIGEM`, `DESTINO`, `APROVADO_EM` etc.) servem só para consulta e listagem.

**Independência da gestão.** O registro não tem cliente HTTP: consultar um registro não chama a gestão nem o cadastro. O serviço só consome `plano.aprovado.v1` e não tem caminho de atualização, então cancelar o plano na gestão não altera o registro.

**Segurança.** Como os demais serviços, o registro não tem segurança própria: fica na rede interna do compose, sem porta publicada, e é acessado pelo gateway em `/aprovacoes/**`, onde a autenticação Basic é exigida (ADR 003 e E2-02).

## Reprocessamento da DLQ

As mensagens da DLQ mantêm o corpo original. Reenviá-las para a fila principal é seguro por causa da idempotência: uma mensagem que tenha sido gravada antes vira "duplicata ignorada".

1. Corrigir a causa (por exemplo, subir o banco) e confirmar que o registro está saudável (`docker compose ps`).
2. Habilitar o shovel no broker (uma vez por volume):
   ```bash
   docker compose exec rabbitmq rabbitmq-plugins enable rabbitmq_shovel rabbitmq_shovel_management
   ```
3. No painel (`http://localhost:15672`, `guest`/`guest`): **Queues and Streams** → `registro.planos-aprovados.dlq` → **Move messages** → destino `registro.planos-aprovados` → **Move messages**.
4. Conferir que a DLQ ficou vazia e que os registros aparecem em `GET /aprovacoes/registros`.

## Consequências

- Entrega *at-least-once* com efeito *exactly-once* no banco do registro.
- Uma mensagem fica retida até ~15s no consumidor durante as retentativas (stateless, na thread do listener).
- O reprocessamento da DLQ é manual, de propósito: quem o faz decide quando a causa foi corrigida.
