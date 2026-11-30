# Contratos do sistema

Todos os caminhos externos passam pelo gateway (`http://localhost:8765`) com autenticação Basic. O gateway reescreve o prefixo para `/api/...` dentro de cada serviço e repassa a identidade nos cabeçalhos `X-Usuario` e `X-Papel`; o cabeçalho `Authorization` não entra na rede interna.

| Contrato | Tipo | Dono | Prefixo no gateway | Onde |
|---|---|---|---|---|
| C1 – Porta da rede aérea | interface Java (gestão) | gestão | — | [`RedeAereaPort`](../../gestao_plano_de_voo/src/main/java/com/projarc/trabalhofinal/application/port/out/malha/RedeAereaPort.java), [ADR 002](../arquitetura/decisoes/002-propriedade-dados-rede-aerea.md) |
| C2 – Porta de publicação da aprovação | interface Java (gestão) | gestão | — | [`PublicacaoDeAprovacaoPort`](../../gestao_plano_de_voo/src/main/java/com/projarc/trabalhofinal/application/port/out/plano/PublicacaoDeAprovacaoPort.java) |
| C3 – API do cadastro da rede aérea | HTTP/JSON | `malha-aerea` | `/malha/**` | [abaixo](#c3--api-do-cadastro-da-rede-aérea) |
| API da gestão de planos | HTTP/JSON | `gestao-voo` | `/gestao/**` | [abaixo](#api-da-gestão-de-planos) |
| C4 – Mensagem `plano.aprovado.v1` | AMQP/JSON | gestão (formato e envio), registro (consumo) | — | [abaixo](#c4--mensagem-planoaprovadov1) |
| C5 – API do registro de aprovações | HTTP/JSON | `registro-aprovacoes` | `/aprovacoes/**` | [abaixo](#c5--api-do-registro-de-aprovações) |

Cada serviço também publica o OpenAPI em `/<prefixo>/v3/api-docs` (rota liberada sem autenticação).

## Regras comuns

| Usuário | Senha | Papel |
|---|---|---|
| `admin` | `admin123` | `ADMIN` |
| `usuario` | `usuario123` | `USUARIO` |

- Os valores podem ser trocados por `ADMIN_USERNAME`/`ADMIN_PASSWORD` e `USUARIO_USERNAME`/`USUARIO_PASSWORD`.
- Sem credencial → `401`. `POST` em `/malha/aeroportos`, `/malha/aerovias`, `/gestao/pilotos` e `/gestao/aeronaves` exige `ADMIN` (senão `403`); `GET` nesses caminhos aceita qualquer usuário autenticado.
- Serviço sem instância ou que não responde → o gateway devolve `503` pelo fallback do circuit breaker. Respostas 4xx/5xx do próprio serviço passam sem alteração.
- O `Location` dos `201` volta com o prefixo do gateway (`/api/planos/5` → `/gestao/planos/5`).
- Contratos só mudam por PR revisado pelos donos dos serviços que os usam.

## C3 – API do cadastro da rede aérea

Só inclusão e consulta: não existe `PUT`, `PATCH` nem `DELETE`.

| Método e caminho | Corpo | Sucesso | Erros |
|---|---|---|---|
| `GET /api/aeroportos` | — | 200 lista | — |
| `GET /api/aeroportos/{codigo}` | — | 200 | 404 |
| `POST /api/aeroportos` | `{"codigo":"POA","nome":"…","qtdVagas":41}` | 201 + `Location`, sem corpo | 409 código já existe; 400 dados inválidos |
| `GET /api/aerovias` | — | 200 lista | — |
| `GET /api/aerovias/{id}` | — | 200 | 404 |
| `POST /api/aerovias` | `{"id":"R1","codOrigem":"POA","codDestino":"FLN","distanciaKm":363}` | 201 + `Location`, sem corpo | 409 id já existe; 400 dados inválidos ou aeroporto inexistente |

- As vagas de um aeroporto são numeradas de `1` a `qtdVagas`. É esse número que a gestão guarda em `RESERVA.NUMERO_VAGA` e `TRECHO.NUMERO_VAGA_PRETENDIDA`.
- Aerovias são unidirecionais: o sentido inverso é outra aerovia (R1 POA→FLN, R8 FLN→POA).
- A gestão consome só `GET /api/aeroportos/{codigo}` e `GET /api/aerovias/{id}`, direto pelo Eureka (`http://malha-aerea`), sem passar pelo gateway. `404` vira `Optional.empty()`; timeout, conexão recusada e 5xx viram `503` na API da gestão ([ADR 004](../arquitetura/decisoes/004-integracao-http-rede-aerea.md)).

Diferenças em relação à proposta inicial (issue #1):

| Proposto | Implementado |
|---|---|
| `vagas: [1,2,3]` e `GET /aeroportos/{codigo}/vagas` | `qtdVagas` (vagas numeradas de 1 a N) |
| `origem` / `destino` na aerovia | `codOrigem` / `codDestino` |
| Filtros `?origem=&destino=` | não implementados (nenhum consumidor precisa deles) |
| Erros em `application/problem+json`, 422 para aeroporto inexistente | status sem corpo; aeroporto inexistente responde 400 |

## API da gestão de planos

As rotas de plano exigem `X-Usuario` e `X-Papel`, preenchidos pelo gateway. O plano guarda o `criador`. Só o criador ou um `ADMIN` consulta, edita, valida, aprova, abandona ou cancela o plano; para os outros, o plano responde `404`, para não revelar que existe. A listagem mostra só os planos do usuário; o `ADMIN` vê todos.

### Cadastros

| Método e caminho | Corpo | Sucesso | Erros |
|---|---|---|---|
| `GET /api/pilotos`, `GET /api/pilotos/{id}` | — | 200 | 404 |
| `POST /api/pilotos` | `{"nome"}` | 201 + `Location` | — |
| `GET /api/aeronaves`, `GET /api/aeronaves/{prefixo}` | — | 200 | 404 |
| `POST /api/aeronaves` | `{"prefixo","categoria","velocidadeDeCruzeiro","autonomia", …campos da categoria}` | 201 + `Location` | 409 prefixo existe; 422 categoria ou dados inválidos |

Campos por categoria: `PARTICULAR` → `empresaResponsavelPelaManutencao`; `COMERCIAL_PASSAGEIRO` → `companhiaAerea`, `capacidadeMaxPassageiro`; `COMERCIAL_CARGA` → `companhiaAerea`, `capacidadeMaxCargaTn`.

### Planos e ciclo de vida

| Método e caminho | Sucesso | Erros |
|---|---|---|
| `POST /api/planos` `{"pilotoId","aeronavePrefixo","codOrigem","codDestino","dataHoraPartida"}` | 201 + `Location` | 422 piloto, aeronave ou aeroporto inexistente |
| `GET /api/planos/{id}` | 200 | 404 |
| `GET /api/planos?situacao=EDICAO\|APROVADO\|CANCELADO\|ABANDONADO` | 200 lista | 400 situação desconhecida |
| `PUT /api/planos/{id}/percurso` `{"trechos":[…]}` | 200 plano | 404; 409 fora de edição; 422 |
| `PUT /api/planos/{id}/percurso/trechos/{ordem}` | 200 plano | 404; 409; 422 |
| `POST /api/planos/{id}/validacao` | 200 `{válido, problemas[]}`; não muda a situação nem cria reservas | 404; 409 fora de edição |
| `POST /api/planos/{id}/aprovacao` | 200 `APROVADO`; cria todas as reservas e registra a publicação (C2) | 404; 409 fora de edição ou recurso já reservado; 422 com os problemas |
| `POST /api/planos/{id}/abandono` | 200 `ABANDONADO` | 404; 409 |
| `POST /api/planos/{id}/cancelamento` | 200 `CANCELADO`; libera as reservas | 404; 409 não aprovado ou partida já ocorrida |

Trecho: `{"aeroviaId":"R1","altitude":28000,"horarioEntradaNaAerovia":"2027-01-15T17:00:00","acaoNaChegada":"POUSO","numeroVagaPretendida":3,"tempoPermanenciaMinutos":45}`.

A aprovação é integral: se algo falha, nenhuma reserva fica gravada e o plano continua em `EDICAO`. Qualquer rota que precise ler o plano ou a rede aérea responde `503` (`application/problem+json`, "Rede aérea indisponível") se o cadastro estiver fora.

### Disponibilidade

| Método e caminho | Sucesso | Erros |
|---|---|---|
| `GET /api/aerovias/{id}/altitudes-disponiveis?inicio=&fim=` | 200 altitudes livres (25.000 a 35.000 pés) | 400 `inicio >= fim`; 404; 503 |
| `GET /api/aeroportos/{codigo}/vagas-disponiveis?inicio=&fim=` | 200 vagas livres | 400; 404; 503 |

Datas em ISO (`2027-01-15T07:00:00`). Só reservas de planos aprovados contam como ocupação.

## C4 – Mensagem `plano.aprovado.v1`

Publicada pela gestão por outbox ([ADR 005](../arquitetura/decisoes/005-outbox-publicacao-confirmada.md)) e consumida pelo registro de forma idempotente ([ADR 006](../arquitetura/decisoes/006-consumo-idempotente-registro.md)).

| Item | Nome | Características | Declarado por |
|---|---|---|---|
| Exchange | `planos.aprovacoes` | `topic`, durável | gestão e registro |
| Routing key | `plano.aprovado.v1` | — | — |
| Fila | `registro.planos-aprovados` | durável, `x-dead-letter-exchange = planos.aprovacoes.dlx` | registro |
| Exchange de falhas | `planos.aprovacoes.dlx` | `fanout`, durável | registro |
| Fila de falhas | `registro.planos-aprovados.dlq` | durável | registro |

- Mensagem persistente (`deliveryMode = 2`), `contentType = application/json`, `messageId = eventoId`.
- `eventoId = UUID.nameUUIDFromBytes(("plano-aprovado:" + planoId).getBytes(UTF_8))`: determinístico, porque um plano só é aprovado uma vez.
- Corpo sem senhas: `versaoContrato`, `eventoId`, `tipo`, `planoId`, `aprovadoEm` (UTC), `criador`, `piloto`, `aeronave` (com os campos da categoria), `origem`, `destino`, `partidaPrevista`, `trechos[]` e `reservas[]`. Exemplo completo: [`plano-aprovado-v1.json`](../../registroaprovacoes/src/test/resources/plano-aprovado-v1.json).
- Mudança incompatível vira `versaoContrato: "2"` com a routing key `plano.aprovado.v2`; campos novos opcionais não mudam a versão.


## C5 – API do registro de aprovações

Só leitura: os registros são criados pelo consumo da mensagem `plano.aprovado.v1` (C4). Qualquer usuário autenticado consulta. O serviço não chama a gestão nem o cadastro, e cancelar um plano na gestão não altera o registro.

| Método e caminho | Sucesso | Erros |
|---|---|---|
| `GET /api/registros?page=&size=&sort=` | 200 página de resumos | — |
| `GET /api/registros/planos/{planoId}` | 200 com a mensagem C4 exatamente como recebida | 404 |

### `GET /api/registros`

Paginado pelo Spring Data: `page` (a partir de 0, padrão 0), `size` (padrão 20), `sort` (padrão `id`, ordem de recebimento).

```http
GET /aprovacoes/registros?page=0&size=2
Authorization: Basic dXN1YXJpbzp1c3VhcmlvMTIz
```

```json
{
  "content": [
    {
      "planoId": 12,
      "eventoId": "3f0c2a5e-8d1b-3c4f-9a6e-1b2c3d4e5f60",
      "aprovadoEm": "2026-11-20T14:03:22Z",
      "origem": "POA",
      "destino": "CWB",
      "partidaPrevista": "2026-12-01T08:00:00"
    }
  ],
  "page": { "size": 2, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

### `GET /api/registros/planos/{planoId}`

Devolve o corpo da mensagem guardado no recebimento, sem reserializar (`Content-Type: application/json`), no formato do C4.

```http
GET /aprovacoes/registros/planos/12
Authorization: Basic dXN1YXJpbzp1c3VhcmlvMTIz
```

- `200`: o JSON C4 do plano.
- `404`: nenhuma aprovação registrada para o plano.