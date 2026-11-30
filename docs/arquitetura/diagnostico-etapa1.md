# Diagnóstico da etapa 1: acoplamentos e preparação para a extração

Análise do monólito da Parte 1 (commit `6b246d4`) antes de extrair o cadastro da rede aérea e de introduzir a publicação das aprovações. Caminhos relativos a `gestao_plano_de_voo/src/main/java/com/projarc/trabalhofinal/`; migrações em `gestao_plano_de_voo/src/main/resources/db/migration/`.

## 1. Pontos que consultam aeroportos, vagas e aerovias

| Onde | Classe | O que faz |
|---|---|---|
| `application/usecase/plano/` | `PlanoDeVooUseCase` | Usa `AeroviaPort` e `AeroportoPort` para conferir a aerovia de cada trecho e o aeroporto de destino; valida a vaga pretendida contra `qtdVagas` (linhas 160–175) |
| `application/usecase/reserva/` | `DisponibilidadeUseCase` | Gera as vagas candidatas com `IntStream.rangeClosed(1, aeroporto.getQtdVagas())` (linha 40) |
| `application/usecase/malha/` | `AeroviaUseCase` | Consulta e cadastro de aerovias sobre `AeroviaPort` |
| `application/usecase/malha/` | `AeronavesUseCase` | Consulta e cadastro de aeroportos; o nome está errado: implementa `AeroportoInPort` |
| `adapter/in/rest/controller/malha/` | `AeroportoController`, `AeroviaController` | API de cadastro da malha dentro da gestão |
| `adapter/in/rest/controller/reserva/` | `DisponibilidadeController` | Busca aerovia e aeroporto por `AeroviaInPort`/`AeroportoInPort` antes de consultar a ocupação |
| `adapter/out/persistence/adapter/plano/` | `PlanoDeVooJpaAdapter` | Usa `AeroportoJpaRepository` e `AeroviaJpaRepository` para montar origem, destino e aerovias dos trechos (linhas 48–54 e `resolverAerovias`, linha 99); lança erro se não existem |
| `adapter/out/persistence/adapter/reserva/` | `ReservaJpaAdapter` | Usa `getReferenceById` dos repositórios da malha para gravar as reservas (linhas 68–71) |

## 2. Dependências de entidades, repositórios, tabelas e chaves estrangeiras

**Entidades JPA da gestão que apontam para a malha:**

| Entidade | Relação |
|---|---|
| `PlanoDeVooEntity` | `@ManyToOne AeroportoEntity origem` e `destino` (`codigo_origem`, `codigo_destino`) |
| `TrechoEntity` | `@ManyToOne AeroviaEntity aerovia` (`aerovia_id`) |
| `ReservaAeroviaEntity` | `@ManyToOne AeroviaEntity aerovia` |
| `ReservaEstacionamentoEntity` | `@ManyToOne AeroportoEntity aeroporto` (`codigo_aeroporto`) |

**Repositórios e mapeadores:** `AeroportoJpaRepository`, `AeroviaJpaRepository`, `MalhaPersistenceMapper`; as consultas JPQL de `ReservaJpaRepository` navegam pela relação (`r.aerovia.id`, `r.aeroporto.codigo`, linhas 16 e 20).

**Tabelas e chaves estrangeiras:**

| Migração | FK |
|---|---|
| `V3__criar_aerovias` | `AEROVIA.CODIGO_ORIGEM`, `CODIGO_DESTINO` → `AEROPORTO` |
| `V6__criar_planos_de_voo` | `PLANO_DE_VOO.CODIGO_ORIGEM`, `CODIGO_DESTINO` → `AEROPORTO`; `TRECHO.AEROVIA_ID` → `AEROVIA` |
| `V7__criar_reservas` | `RESERVA.AEROVIA_ID` → `AEROVIA`; `RESERVA.CODIGO_AEROPORTO` → `AEROPORTO` |

As FKs foram criadas sem nome, então o nome gerado difere entre Postgres e H2. As constraints `UNIQUE (AEROVIA_ID, ALTITUDE, SLOT)` e `UNIQUE (CODIGO_AEROPORTO, NUMERO_VAGA, SLOT)` de `V7` são o que impede reserva dupla, e pertencem à gestão.

**Vagas:** o aeroporto só tem `qtdVagas`; a vaga não tem identidade própria, é o número de 1 a N.

## 3. Pontos em que a aprovação é confirmada

Um único ponto: `CicloDeVidaUseCase.aprovar()` (`application/usecase/plano/`, linhas 39–55).

1. `getPlanoEmEdicao` lê o plano (e, pelo adaptador JPA, a malha).
2. `ValidadorDePlano.validar` → se há problemas, `PlanoInvalidoException`.
3. `ServicoDeReservas.reservar` (`ReservaUseCase`) grava todas as reservas; uma violação das `UNIQUE` vira `DataIntegrityViolationException`, convertida em `ConflitoDeReservaException`.
4. `plano.aprovar()` muda o estado no domínio.
5. `planoDeVooPort.updateStatus` grava o novo status.

A aprovação está confirmada quando essa transação faz commit. Não existia nenhum aviso para fora da aplicação.

## 4. Limites transacionais

| Operação | Limite | Conteúdo da transação |
|---|---|---|
| Aprovação | `@Transactional` em `CicloDeVidaUseCase.aprovar()` | leitura + validação + todas as reservas + status. Qualquer falha desfaz tudo: não há reserva parcial |
| Cancelamento | `@Transactional` em `CicloDeVidaUseCase.cancelar()` (linhas 66–72) | `plano.cancelar(agora)` (recusa partida passada) → `ServicoDeReservas.liberar` → `updateStatus`. Liberação e mudança de estado juntas ou nada |
| Validação | `@Transactional(readOnly = true)` em `validar()` | só leitura; nunca reserva |

Os dois limites ficam no caso de uso, não no adaptador. Por isso a troca de adaptador não muda a atomicidade.

## 5. Contratos necessários

| Contrato | Para quê | Forma |
|---|---|---|
| **C1 – `RedeAereaPort`** (`application/port/out/malha/`) | Uma única porta de saída para tudo que a gestão lê da rede aérea, substituindo `AeroportoPort` e `AeroviaPort` | `buscarAeroporto(codigo)` e `buscarAerovia(id)` com `Optional`; vazio = não existe; falha de comunicação = `RedeAereaIndisponivelException` (nunca vazio) |
| **C2 – `PublicacaoDeAprovacaoPort`** (`application/port/out/plano/`) | Registrar a intenção de publicar a aprovação, dentro da transação de `aprovar()` | `registrar(AprovacaoEfetivada evento)`; se lançar exceção, a aprovação é desfeita |

`AprovacaoEfetivada` é um record da aplicação, montado por `MontadorDeAprovacao` (`application/usecase/plano/evento/`), com `eventoId` determinístico por plano. Contratos detalhados em [`docs/contratos/README.md`](../contratos/README.md).

## 6. O que mudou, por que, e o que fica concentrado no contrato

| O que mudou | Por que | O que fica concentrado no contrato |
|---|---|---|
| `AeroportoPort` e `AeroviaPort` → `RedeAereaPort`; usada por `PlanoDeVooUseCase`, `DisponibilidadeUseCase` e `PlanoDeVooJpaAdapter` | Um ponto só de troca entre JPA local e HTTP | Na etapa 3 só o adaptador muda (`RedeAereaJpaAdapter` → `RedeAereaHttpAdapter`), incluindo timeouts, descoberta e DTOs |
| `@ManyToOne` para a malha → colunas `String` de código | A gestão não pode depender de entidades de outro serviço | Planos e reservas guardam só identificadores; nenhuma coluna nem dado precisou ser migrado |
| JPQL `r.aerovia.id` → coluna direta | Consequência da troca acima | — |
| Checagem de existência de aeroporto/aerovia saiu do `PlanoDeVooJpaAdapter` e foi para `PlanoDeVooUseCase` | É regra de negócio, não detalhe de persistência | O caso de uso pergunta à porta; não sabe se a resposta veio do banco ou da rede |
| `RedeAereaIndisponivelException` em `domain/exception` | "Não existe" e "não consegui perguntar" precisam de respostas diferentes (422 × 503) | Qualquer adaptador futuro precisa respeitar essa distinção |
| `PublicacaoDeAprovacaoPort.registrar` chamada no fim de `aprovar()` | Ponto único para avisar outros serviços, na mesma transação | Na etapa 1 o adaptador só faz log; na etapa 4 vira outbox + relay, sem mudar o caso de uso |
| Controllers e casos de uso de cadastro da malha | Passam a pertencer ao `malha-aerea` | Removidos da gestão na etapa 3, junto com as tabelas (`V40__remover_cadastro_malha`) |
| Tratamento de erro repetido por controller → `TratamentoDeErros` | Os mesmos status em todos os endpoints de plano, inclusive o novo 503 | — |

## 7. Como a arquitetura da Parte 1 suporta a evolução

A gestão já era hexagonal: o domínio (`domain/`) não conhece Spring nem JPA, e os casos de uso (`application/usecase/`) só falam com portas. O acoplamento estava **nos adaptadores** (entidades com `@ManyToOne` e o `PlanoDeVooJpaAdapter` buscando a malha diretamente), não nas regras. Por isso a preparação foi:

1. juntar as portas da malha numa só e fazer todos passarem por ela;
2. cortar as relações JPA, deixando só códigos;
3. acrescentar uma porta de saída para a publicação.

Nenhuma verificação de plano (`VerificacaoDe*`), regra de operação ou cálculo de slot foi alterada. A decisão de limites e estratégia está na [ADR 001](decisoes/001-limites-servicos-estrategia-extracao.md); a de propriedade dos dados, na [ADR 002](decisoes/002-propriedade-dados-rede-aerea.md).

## 8. Evidências de que os fluxos continuam funcionando

- Testes da gestão: `./mvnw test` em `gestao_plano_de_voo/` (perfil de teste com H2 e `RedeAereaPort` mockada).
- `DadosIniciaisTest` confere a carga de demonstração; `PlanoDeVooJpaAdapterTest` confere a leitura dos planos sem as relações JPA; `AprovacaoComRedeIndisponivelTest` confere que a aprovação é desfeita sem reservas quando a rede aérea falha.
- Testes de regressão das regras da Parte 1: tarefa E1-01.