# API do registro de aprovações (C5)

Caminhos internos do serviço `registro-aprovacoes`. Pelo gateway, o prefixo `/api` vira `/aprovacoes` (ex.: `GET /aprovacoes/registros`). A autenticação Basic é exigida pelo gateway; qualquer usuário autenticado consulta. Só leitura: os registros são criados pelo consumo da mensagem `plano.aprovado.v1` (C4).

| Método e caminho | Sucesso | Erros |
|---|---|---|
| `GET /api/registros?page=&size=&sort=` | 200 página de resumos | — |
| `GET /api/registros/planos/{planoId}` | 200 com a mensagem C4 exatamente como recebida | 404 |

## `GET /api/registros`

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

## `GET /api/registros/planos/{planoId}`

Devolve o corpo da mensagem guardado no recebimento, sem reserializar (`Content-Type: application/json`). O formato é o do contrato C4.

```http
GET /aprovacoes/registros/planos/12
Authorization: Basic dXN1YXJpbzp1c3VhcmlvMTIz
```

- `200`: o JSON C4 do plano.
- `404`: nenhuma aprovação registrada para o plano.
