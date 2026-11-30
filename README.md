# Sistema de Gestão de Planos de Voo — microsserviços

Evolução do monólito da Parte 1 para três aplicações de negócio (gestão de planos, cadastro da rede aérea e registro de aprovações), com API Gateway, Eureka e RabbitMQ.

```
Cliente HTTP ──► Gateway :8765 ──► gestao-voo ──HTTP──► malha-aerea
                     │                 │
                     │                 └──AMQP──► RabbitMQ ──► registro-aprovacoes
                     └──► malha-aerea, registro-aprovacoes
Eureka :8761: registro e descoberta de todos (não transporta requisições)
PostgreSQL: um banco por serviço (gestao_planos, malha_aerea, registro_aprovacoes)
```

## Pré-requisitos

- Docker e Docker Compose v2
- Para rodar ou testar fora do Docker: Java 25 (cada serviço tem o próprio `./mvnw`, não precisa instalar Maven)

## Subir o ambiente

```bash
docker compose up --build
```

O build de cada imagem compila e roda os testes do serviço (`mvnw clean verify`); a primeira vez demora alguns minutos.

**Ordem de inicialização** (controlada por `depends_on` + healthcheck): `postgres` e `nameserver` → `gateway`, `malhaaerea`, `gestao` → `rabbitmq` → `registroaprovacoes`. Depois que todos ficam `healthy`, espere cerca de 30 s para o gateway enxergar as instâncias no Eureka.

```bash
docker compose ps
```

## Portas publicadas

| Serviço | Porta | Uso |
|---|---|---|
| gateway | **8765** | único ponto de entrada das APIs |
| nameserver (Eureka) | **8761** | painel com as instâncias registradas |
| rabbitmq | **15672** | painel de administração (`guest` / `guest`) |
| gestao, malhaaerea, registroaprovacoes, postgres | — | só na rede interna do compose |

Rotas do gateway: `/gestao/**` → gestão, `/malha/**` → cadastro, `/aprovacoes/**` → registro. Detalhes em [ADR 003](docs/arquitetura/decisoes/003-ambiente-docker-compose.md).

## Usuários de teste

| Usuário | Senha | Papel |
|---|---|---|
| `admin` | `admin123` | `ADMIN`: cadastra aeroportos, aerovias, pilotos e aeronaves; vê todos os planos |
| `usuario` | `usuario123` | `USUARIO`: consulta cadastros; cria e gerencia os próprios planos |

```bash
curl -u usuario:usuario123 http://localhost:8765/gestao/planos?situacao=APROVADO
curl -u usuario:usuario123 http://localhost:8765/malha/aeroportos
curl -u usuario:usuario123 http://localhost:8765/aprovacoes/registros
```

## Dados iniciais

Carregados automaticamente na primeira subida (Flyway). Data de referência **15/01/2027**. Os planos 101 a 107 estão aprovados, o 108 está em edição e é válido, e o 109 está em edição e falha por autonomia. O 107 parte em 16/01/2027 e serve para demonstrar o cancelamento. Tabela completa em [docs/dados-iniciais.md](docs/dados-iniciais.md).

## Zerar o ambiente

```bash
docker compose down        # para tudo; os dados ficam no volume
docker compose down -v     # apaga o volume postgres-data e recomeça do zero
```

Os scripts de `postgres/init/` só rodam com o volume vazio: depois de alterá-los, use `down -v`.

## Rodar os testes

```bash
cd gestao_plano_de_voo && ./mvnw test
```

O mesmo vale para `malhaaerea`, `registroaprovacoes` e `gateway`. Os testes usam H2 em memória e não precisam de banco, Eureka nem RabbitMQ.

## Rodar um serviço fora do Docker

```bash
cd gestao_plano_de_voo && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

O perfil `local` usa H2 em arquivo (`./data/<servico>`). O Eureka precisa estar no ar (`nameserver`, porta 8761).

## Acesso direto (diagnóstico)

```bash
docker compose exec postgres psql -U gestao_planos -d gestao_planos
docker compose exec postgres psql -U malha_aerea -d malha_aerea
docker compose exec postgres psql -U registro_aprovacoes -d registro_aprovacoes
docker compose logs -f gestao
```

## Roteiro de demonstração

Todas as requisições passam pelo gateway (`http://localhost:8765`). Requisições prontas em [`demo/`](demo/).

| # | O que mostrar | Como | O que observar |
|---|---|---|---|
| 1 | Backend preparado para extração | [diagnóstico da etapa 1](docs/arquitetura/diagnostico-etapa1.md) e [ADR 001](docs/arquitetura/decisoes/001-limites-servicos-estrategia-extracao.md) | portas `RedeAereaPort` e `PublicacaoDeAprovacaoPort` |
| 2 | Eureka e gateway | abrir `http://localhost:8761`; `GET /gestao/planos?situacao=APROVADO` | `GESTAO-VOO`, `MALHA-AEREA`, `REGISTRO-APROVACOES`, `GATEWAY` registrados; resposta 200 |
| 3 | Cadastro da rede aérea | `POST /malha/aeroportos` e `POST /malha/aerovias` com `admin`; `GET` dos mesmos | 201 + `Location`; 409 ao repetir o código; 403 com `usuario` |
| 4 | Plano com dados do cadastro | `POST /gestao/planos/108/validacao` → válido. `docker compose stop malhaaerea` → repetir | 200 com o cadastro no ar; **503** `problem+json` "Rede aérea indisponível" com ele parado. `docker compose start malhaaerea` |
| 5 | Aprovação e registro | `POST /gestao/planos/108/aprovacao`; depois `GET /aprovacoes/registros/planos/108` | 200 `APROVADO`; reservas na gestão; registro aparece em alguns segundos |
| 6 | Sem registro indevido | `POST /gestao/planos/109/validacao` e `/aprovacao` | 200 com problema de autonomia; 422 na aprovação; `GET /aprovacoes/registros/planos/109` → 404 |
| 7 | Consumidor parado | `docker compose stop registroaprovacoes`; aprovar um plano; ver a fila no painel; `docker compose start registroaprovacoes` | aprovação 200 com o consumidor fora; mensagem em `registro.planos-aprovados`; registro aparece quando ele volta |
| 8 | Broker ou produtor fora | `docker compose stop rabbitmq`; aprovar; `docker compose start rabbitmq` (ou `docker compose restart gestao` logo depois de aprovar) | aprovação 200; linha `PENDENTE` em `OUTBOX_APROVACAO`; o relay publica em até 5 s após a volta e marca `PUBLICADO` |
| 9 | Reenvio sem duplicar | no banco da gestão, `UPDATE OUTBOX_APROVACAO SET STATUS = 'PENDENTE' WHERE PLANO_ID = 108;` | log "Duplicata ignorada" no registro; `GET /aprovacoes/registros` continua com um registro só para o plano |
| 10 | Cancelamento futuro | `POST /gestao/planos/107/cancelamento` | 200 `CANCELADO`; vagas e altitudes voltam a aparecer em `/gestao/aeroportos/FLN/vagas-disponiveis` e `/gestao/aerovias/R1/altitudes-disponiveis`; `GET /aprovacoes/registros/planos/107` continua 200 |
| 11 | Persistência | `docker compose restart` (ou `down` + `up`, sem `-v`) | planos, reservas, cadastros e registros continuam lá |

Falhas do gateway: com um serviço parado, `/gestao/**`, `/malha/**` ou `/aprovacoes/**` respondem **503** `problem+json` pelo circuit breaker; sem credencial, **401**. Veja [`demo/etapa2.http`](demo/etapa2.http).

## Etapas no Git

| Tag | Entrega |
|---|---|
| `etapa-1` | monólito preparado: `RedeAereaPort`, `PublicacaoDeAprovacaoPort` (log), propriedade dos planos, dados de demonstração |
| `etapa-2` | gateway, Eureka, ambiente Docker Compose com um banco por serviço |
| `etapa-3` | microsserviço `malha-aerea` e integração HTTP da gestão |
| `etapa-4` | outbox + relay na gestão, RabbitMQ e microsserviço `registro-aprovacoes` |

## Documentação

- [Contratos HTTP e da mensagem](docs/contratos/README.md)
- [Diagramas C4](docs/arquitetura/c4/) e [modelo de domínio](docs/dominio/)
- [Decisões de arquitetura (ADRs)](docs/arquitetura/decisoes/)
- [Casos de uso](docs/dominio/use_cases.md)