# ADR 001: Limites dos serviços e estratégia de extração

**Status:** aceita

## Contexto

O monólito da Parte 1 concentra pilotos, aeronaves, planos, reservas e o cadastro de aeroportos e aerovias. A Parte 2 pede três aplicações de negócio (gestão, cadastro da rede aérea e registro de aprovações), cada uma com seus dados, e que a evolução aconteça em quatro etapas com o menor impacto possível sobre as regras já implementadas. O diagnóstico está em [`diagnostico-etapa1.md`](../diagnostico-etapa1.md).

## Decisão

**Limites pelo dono do dado e pelo motivo de mudança.**

| Serviço | Responsável por | Não faz |
|---|---|---|
| Gestão (`gestao-voo`) | pilotos, aeronaves, planos, validação, aprovação, abandono, cancelamento, **reservas e disponibilidade**, propriedade dos planos, produção da mensagem de aprovação | não guarda cadastro mestre de aeroportos e aerovias |
| Cadastro (`malha-aerea`) | aeroportos, vagas cadastradas, aerovias | não sabe de planos nem de ocupação |
| Registro (`registro-aprovacoes`) | cópia histórica de cada aprovação efetivada | não decide aprovação nem controla reservas |

**A ocupação fica na gestão.** A vaga *existe* no cadastro, mas a *reserva* da vaga (plano, período, slot) é da gestão. A aprovação reserva altitudes e vagas e muda o status numa única transação local; se as reservas fossem para outro serviço, a aprovação integral exigiria transação distribuída ou saga, e a regra "nenhuma reserva parcial" ficaria mais frágil.

**Pilotos e aeronaves ficam na gestão.** O enunciado deixa esses cadastros fora da extração, e eles só são usados pela gestão.

**Integração conforme a necessidade.** A gestão precisa do dado *atual* da rede aérea para validar e aprovar, então consulta o cadastro por HTTP síncrono (ADR 004). O registro não participa da decisão e pode ficar atrasado, então recebe a aprovação por mensagem (ADR 005 e 006).

**Estratégia de extração: preparar por portas, depois trocar o adaptador** (no estilo *strangler*: o monólito continua funcionando a cada passo).

1. **Etapa 1:** dentro do monólito, toda leitura da rede aérea passa por `RedeAereaPort` e a aprovação chama `PublicacaoDeAprovacaoPort`; as entidades da gestão deixam de ter `@ManyToOne` para a malha. As implementações ainda são locais (JPA e log).
2. **Etapa 2:** gateway e Eureka na frente do monólito, sem mudar código de negócio.
3. **Etapa 3:** o `malha-aerea` nasce com os mesmos dados; na gestão, só o adaptador da `RedeAereaPort` troca de JPA para HTTP, e as tabelas locais saem.
4. **Etapa 4:** o adaptador da `PublicacaoDeAprovacaoPort` troca de log para outbox + relay; o registro é uma aplicação nova.

**Por que a arquitetura hexagonal permite isso.** O domínio e os casos de uso dependem só de interfaces (portas). Trocar JPA por HTTP, ou log por outbox, é implementar a mesma porta de outro jeito: as verificações do plano, os cálculos de slot e os limites `@Transactional` (que ficam nos casos de uso) não mudam. O único ajuste fora dos adaptadores foi semântico: a porta precisa distinguir "não existe" (`Optional.empty()`) de "indisponível" (`RedeAereaIndisponivelException`), que no acesso local nunca acontecia.

## Alternativas descartadas

- **Extrair tudo de uma vez, reescrevendo a gestão:** sem um ponto intermediário verificável, qualquer regressão das regras da Parte 1 ficaria misturada com problemas de rede.
- **Banco compartilhado (a gestão lendo as tabelas do cadastro):** proibido pelo enunciado e manteria o acoplamento por FK.
- **Copiar a rede aérea para a gestão por eventos:** a validação poderia aprovar com dado desatualizado e haveria um segundo cadastro mestre.
- **Reservas no cadastro:** exigiria transação distribuída para manter a aprovação integral.

## Consequências

- Cada etapa tem um ponto verificável no Git, e as regras da Parte 1 são as mesmas em todas.
- A gestão passa a depender da disponibilidade do cadastro para validar, aprovar e ler planos (503 quando ele está fora, ADR 004).
- O registro pode ficar temporariamente atrás da gestão (consistência eventual, ADR 005).
- Novos consumidores da rede aérea usam a API do cadastro, sem passar pela gestão.