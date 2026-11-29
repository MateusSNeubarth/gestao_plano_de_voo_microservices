# Dados iniciais para demonstração

## Data de referência

A data de referência da carga é **15/01/2027**. Os slots ocupados nessa data são usados nos exemplos de validação e disponibilidade. O plano 107 parte em **16/01/2027**, permitindo demonstrar o cancelamento de um plano aprovado futuro.

## Rede aérea

Os valores são os da tabela de aeroportos e aerovias da Parte 1 do enunciado. A carga de GRU e das aerovias R2, R3, R6 e R7 na gestão é provisória: quando o cadastro da rede aérea for inicializado (E3-01), ele deve receber os mesmos dados.

| Código | Aeroporto | Vagas |
| --- | --- | ---: |
| POA | Aeroporto Internacional Salgado Filho — Porto Alegre | 41 |
| FLN | Aeroporto Internacional de Florianópolis/Hercílio Luz | 16 |
| CWB | Aeroporto Internacional Afonso Pena — Curitiba | 26 |
| GRU | Aeroporto Internacional de São Paulo/Guarulhos | 115 |

| Aerovia | Origem | Destino | Distância (km) |
| --- | --- | --- | ---: |
| R1 | POA | FLN | 363 |
| R2 | POA | GRU | 865 |
| R3 | GRU | POA | 865 |
| R4 | FLN | CWB | 245 |
| R5 | CWB | FLN | 245 |
| R6 | CWB | GRU | 360 |
| R7 | GRU | CWB | 360 |
| R8 | FLN | POA | 363 |

## Planos carregados

Todos os planos pertencem ao usuário `usuario`. Os IDs 101 a 107 são explícitos e fixos; a sequência de identidade da tabela é reiniciada no 110 para não colidir com eles.

| ID | Estado | Aeronave | Percurso | Partida | Altitudes | Vagas/slots de estacionamento |
| ---: | --- | --- | --- | --- | --- | --- |
| 101 | APROVADO | PR-GOL | POA —R1→ FLN | 15/01/2027 07:00 | R1: 28.000 | FLN vaga 1: 07:00, 08:00 |
| 102 | APROVADO | PR-GOL | FLN —R4→ CWB | 15/01/2027 09:00 | R4: 28.000 | CWB vaga 1: 09:00, 10:00 |
| 103 | APROVADO | PR-GOL | CWB —R5→ FLN | 15/01/2027 11:00 | R5: 28.000 | FLN vaga 2: 11:00, 12:00 |
| 104 | APROVADO | PR-GOL | FLN —R8→ POA | 15/01/2027 13:00 | R8: 28.000 | POA vaga 1: 13:00, 14:00 |
| 105 | APROVADO | PR-CRG | POA —R2→ GRU | 15/01/2027 01:00 | R2: 25.000 | GRU vaga 1: 02:00 |
| 106 | APROVADO | PR-CRG | GRU —R3→ POA | 15/01/2027 03:00 | R3: 25.000 | POA vaga 2: 04:00 |
| 107 | APROVADO | PR-GOL | POA —R1→ FLN | 16/01/2027 08:00 | R1: 29.000 | FLN vaga 1: 16/01 08:00, 09:00 |
| 108 | EDICAO — válido | PT-ABC | POA —R1→ FLN | 15/01/2027 17:00 | R1: 27.000 | FLN vaga pretendida 3; sem reservas enquanto está em edição |
| 109 | EDICAO — autonomia insuficiente | PT-ABC | POA —R2→ GRU —R7→ CWB —R5→ FLN | 15/01/2027 19:00 | R2/R7/R5: 27.000 | FLN vaga pretendida 3; sem reservas enquanto está em edição |

O plano 109 acumula 865 + 360 + 245 = **1.470 km** sem pouso. Para a PT-ABC, o limite é 85% de 1.500 km, ou **1.275 km**; por isso ele deve falhar na validação por autonomia. O plano 108 usa a mesma aeronave particular dentro da faixa de 25.000 a 27.000 pés e mantém autonomia e horários válidos.

Os planos 105 e 106 usam a aeronave de carga PR-CRG entre 01:00 e 04:05, dentro da janela de operação permitida (00:00–06:00). Os demais planos aprovados usam a aeronave comercial de passageiros PR-GOL a 28.000 pés ou, no plano 107, a 29.000 pés.

## Ocupação de aerovias na data de referência

Os slots de aerovia são horários inteiros tocados pelo intervalo de voo. Distâncias e velocidades são arredondadas para cima ao minuto seguinte, como em `Trecho.chegada`.

| Aerovia | Altitude ocupada | Slots ocupados em 15/01/2027 | Plano |
| --- | ---: | --- | ---: |
| R1 | 28.000 pés | 07:00 | 101 |
| R2 | 25.000 pés | 01:00, 02:00 | 105 |
| R3 | 25.000 pés | 03:00, 04:00 | 106 |
| R4 | 28.000 pés | 09:00 | 102 |
| R5 | 28.000 pés | 11:00 | 103 |
| R6 | — | — | livre |
| R7 | — | — | livre; só aparece no plano 109 em edição |
| R8 | 28.000 pés | 13:00 | 104 |

Assim, **6 das 8 aerovias** têm reservas em planos aprovados na data de referência. Há outras altitudes livres em todas as aerovias; as reservas usam apenas uma das onze altitudes previstas. As vagas também permanecem disponíveis: os planos aprovados ocupam no máximo uma vaga por aeroporto e slot, frente às capacidades de 16 a 115 vagas.

## Reprodutibilidade e eventos

Flyway executa cada migração versionada uma vez. A V31 insere os mesmos IDs fixos de plano e reinicia a identidade em 110, evitando colisão nas próximas criações.

**Limite da faixa de versões atual:** a V40 já existe e remove as tabelas locais `AEROPORTO` e `AEROVIA`. Em um banco novo, o Flyway aplica V30 e V31 antes da V40, como no teste desta carga. Em um banco persistente que já registrou V40, o Flyway padrão não executará migrações pendentes V30/V31 fora de ordem; ativar `outOfOrder` também não resolve, porque a V30 depende das tabelas removidas pela V40. Para aplicar a carga em uma base existente até V40, o grupo precisa decidir uma migração compatível posterior à V40 ou recriar a base de demonstração.

Como a gestão já consulta a malha por HTTP, os planos que usam R2/R3/R7 só poderão ser carregados e validados pela aplicação integrada quando o serviço `malha-aerea` também tiver GRU e as oito aerovias (carga prevista em E3-01). A V30 preserva aqui a carga provisória da E1-06 e documenta os mesmos valores a replicar no cadastro.

Esta carga cria o estado operacional e suas reservas; ela não chama o caso de uso de aprovação. Quando o outbox/publicador da E4-01 estiver implementado, ele deverá considerar os planos aprovados iniciais (IDs 101–107) no fluxo de eventos para o registro histórico, conforme a Parte 2, preservando os `eventoId` determinísticos.
