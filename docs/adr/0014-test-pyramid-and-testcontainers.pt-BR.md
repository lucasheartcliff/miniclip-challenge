# ADR 0014: Estratégia de testes: unitários, integração de componente, contrato e ponta a ponta

[English](0014-test-pyramid-and-testcontainers.md) · **Português** · [Español](0014-test-pyramid-and-testcontainers.es.md)

- Status: aceito
- Issue: #13 (plano em `docs/test-plan.md`)

## Contexto

O objetivo é provar que cada componente funciona sozinho e que os componentes funcionam juntos.

## Decisão

Quatro camadas: testes unitários por classe; testes de integração por módulo contra um Kafka real em container (Testcontainers), Spark em modo local e `TopologyTestDriver` para as topologias; testes de contrato que validam os dados passados entre módulos contra os schemas JSON; e testes de ponta a ponta no stack completo do Docker Compose. O tempo é injetado por um `Clock`. O E2E roda como um job de CI separado antes de uma tag de nível (veja o ADR 0023 para como a suíte é construída).

## Consequências

CI mais lento do que só com testes unitários, e o Docker precisa estar disponível no runner. Em troca, nenhum mock na fronteira do Kafka e asserções observáveis sobre tópicos e arquivos Parquet.

## Alternativas consideradas

Testes unitários com Kafka mockado (perde serialização, particionamento e o comportamento exactly-once). Só testes manuais (não repetíveis).
