# Matriz de rastreabilidade

[English](traceability.md) · **Português** · [Español](traceability.es.md)

> **Para:** avaliadores, desenvolvedores · **Responde:** para cada requisito e decisão, onde foi decidido, onde está implementado, o que o verifica e se está atendido

Uma linha por requisito do [`Requirements.md`](../Requirements.pt-BR.md) (`REQ-*`, e as decisões do dono `D-*`) e do [PRD](PRD.pt-BR.md) (`FR-*`, `NFR-*`). O método de verificação (T teste, I inspeção, D demonstração, A análise) está definido em `Requirements.md`. Os ids de teste estão definidos em [`test-plan.pt-BR.md`](test-plan.pt-BR.md); os resultados mais recentes estão em [`test-report.html`](test-report.html) e [`STATUS.pt-BR.md`](STATUS.pt-BR.md).

`scripts/CheckDocs.java` roda no CI e falha se um requisito não tem linha, se uma linha cita um id que não está definido ou se uma linha não tem evidência. Ele lê a versão em inglês desta matriz.

**Status**: **Atendido** significa que a evidência passa. **Atendido em parte** significa que parte do requisito não foi verificada ou não foi feita, e a nota diz qual parte.

## Desafio: visão geral e eventos

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| REQ-GEN-1 | ADR 0001 | todos os módulos | E2E-2 | Atendido |
| REQ-GEN-2 | ADR 0004, ADR 0010 | `normalizer`, `streaming-aggregator` | IT-N-1, IT-S-1 | Atendido |
| REQ-GEN-3 | ADR 0005, ADR 0013 | `normalizer`, os dois jobs Spark | E2E-5, IT-N-2 | Atendido |
| REQ-GEN-4 | ADR 0001, ADR 0003 | o stack do Compose | E2E-2 | Atendido |
| REQ-EVT-1 | `assumptions.md` | `generator` | UT-G-1 | Atendido |
| REQ-EVT-2 | `assumptions.md` | `generator` | UT-G-1, UT-G-3, IT-G-2, E2E-6 | Atendido |
| REQ-EVT-3 | `assumptions.md` | `generator` | UT-G-2 | Atendido |
| REQ-EVT-4 | `assumptions.md` | `generator` | UT-G-2 | Atendido |
| REQ-EVT-5 | `assumptions.md` | `generator` | UT-G-3 | Atendido |
| REQ-EVT-6 | ADR 0004 | `common` (validação de schema), `generator` | UT-C-1, UT-C-2, UT-C-3, UT-G-4, CT-1 | Atendido |

## Desafio: entrega e restrições

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| REQ-DEL-1 | ADR 0002 | `docker-compose.yml`, `setup.sh` | E2E-1; inspeção do início rápido no `README.md` | Atendido |
| REQ-DEL-2 | NFR-7 | todos os módulos | Inspeção: Javadoc em toda classe e método públicos (NFR-7) | Atendido |
| REQ-DEL-3 | — | este repositório | Inspeção: todo componente é construído a partir do código com `mvn package` | Atendido |
| REQ-DEL-4 | ADR 0002 | Java 21, Maven | Inspeção do `.tool-versions` | Atendido |
| REQ-DEL-5 | `assumptions.md` | `docs/assumptions.md`, `docs/adr/` | Inspeção: cada ponto em aberto tem um comportamento registrado | Atendido |
| REQ-DEL-6 | `assumptions.md` | perguntas `Q1` a `Q15` | Inspeção: as perguntas foram enviadas; quatro têm resposta (REQ-CLR-1 a REQ-CLR-4) | Atendido |

## Beginner

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| REQ-B-K1 | ADR 0002, ADR 0003 | `docker-compose.yml` (Kafka 3.9.0) | E2E-1; os testes de integração sobem um Kafka real (ADR 0022) | Atendido |
| REQ-B-K2 | ADR 0003 | `generator` | IT-G-1 | Atendido |
| REQ-B-K3 | ADR 0003 | `generator` | IT-G-1 | Atendido |
| REQ-B-K4 | ADR 0003 | criação automática de tópicos do Kafka | IT-G-3 | Atendido |
| REQ-B-S1 | ADR 0020 | `batch-aggregator` (Spark 4.0.1 embutido) | IT-B-1 | Atendido |
| REQ-B-S2 | ADR 0011, ADR 0021 | `batch-aggregator` | UT-B-1, IT-B-1 | Atendido |
| REQ-B-S3 | ADR 0011, ADR 0017, ADR 0021 | `batch-aggregator` | UT-B-1, UT-B-2, UT-B-3, UT-B-4, UT-B-5, IT-B-1, IT-B-2, E2E-3, CT-4 | Atendido |

## Semi-Pro

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| REQ-SP-1 | ADR 0004, ADR 0025 | regras do `normalizer`, `quality-rules.json` | UT-N-1, UT-N-7, UT-N-9 | Atendido |
| REQ-SP-2 | ADR 0004 | transformação `uppercase` | UT-N-1, IT-N-1 | Atendido |
| REQ-SP-3 | ADR 0004, ADR 0009 | transformação `map-id`, `countries.csv` | UT-N-2, UT-N-3, UT-N-8, IT-N-1, E2E-9 | Atendido |
| REQ-SP-4 | ADR 0004, ADR 0025, ADR 0026, ADR 0027 | `TransformationRegistry`, `RulesLoader`, `EventTransformation` | UT-N-5, UT-N-6, UT-N-9, UT-N-10, UT-N-11, IT-N-7 | Atendido |
| REQ-SP-5 | ADR 0004, ADR 0027 | motor de regras do `normalizer` | UT-N-5, UT-N-6, UT-N-11 | Atendido |
| REQ-SP-6 | ADR 0003, ADR 0005, ADR 0006 | topologia Kafka Streams do `normalizer` | IT-N-1, IT-N-2, IT-N-3, IT-N-4, IT-N-5, CT-2 | Atendido |

## Pro

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| REQ-P-1 | ADR 0010 | `MinuteAggregations.global` | UT-S-1, IT-S-1, E2E-3, E2E-4 | Atendido |
| REQ-P-2 | ADR 0024 | `MinuteAggregations.global` | UT-S-2, IT-S-1, E2E-4 | Atendido |
| REQ-P-3 | ADR 0011, ADR 0017 | `MinuteAggregations.global` | UT-S-3, IT-S-1, E2E-3 | Atendido |
| REQ-P-4 | ADR 0008, ADR 0018, ADR 0019 | `CountryEnricher`, `MinuteAggregations.byCountry` | UT-S-4, UT-S-6, UT-S-7, UT-S-8, IT-S-2, E2E-9 | Atendido |
| REQ-P-5 | ADR 0008, ADR 0018 | `MinuteAggregations.byCountry` | UT-S-5, IT-S-2, E2E-9 | Atendido |

## Esclarecimentos do recrutador

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| REQ-CLR-1 | ADR 0001 | os três níveis | Inspeção: as tags de nível em `STATUS.md` | Atendido |
| REQ-CLR-2 | ADR 0005, ADR 0006 | `normalizer`, configurações exactly-once | E2E-5, IT-N-2, IT-N-6 | Atendido |
| REQ-CLR-3 | ADR 0007 | taxa, partições e limites padrão | NF-5 (60 s no CI); `benchmarks.md` | Atendido em parte: 60 s verificados; uma carga sustentada de 10 minutos não foi rodada |
| REQ-CLR-4 | ADR 0016 | `docs/ai-usage.md` | Inspeção | Atendido |

## Requisitos funcionais da solução

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| FR-1 | ADR 0007 | `generator` | UT-G-1, UT-G-2, UT-G-3, IT-G-1, IT-G-2, CT-1 | Atendido |
| FR-2 | ADR 0009 | `generator` | UT-G-6, UT-G-7 | Atendido |
| FR-3 | ADR 0004, ADR 0025 | `normalizer` | UT-N-1, UT-N-2, UT-N-5, UT-N-6 | Atendido |
| FR-4 | ADR 0005 | `normalizer` | IT-N-2, IT-N-5, E2E-5 | Atendido |
| FR-5 | ADR 0021 | `batch-aggregator` | UT-B-1, IT-B-1, IT-B-2, IT-B-3 | Atendido |
| FR-6 | ADR 0010, ADR 0017, ADR 0024 | `streaming-aggregator` | UT-S-1, UT-S-2, UT-S-3, UT-S-4, UT-S-5, IT-S-1, IT-S-2 | Atendido |
| FR-7 | ADR 0010 | `STREAMING_WATERMARK_SECONDS` | UT-S-9, UT-S-10, IT-S-3, E2E-8 | Atendido |

## Requisitos não funcionais da solução

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| NFR-1 | ADR 0002 | `.tool-versions`, `setup.sh`, `docker-compose.yml` | E2E-1, NF-4 | Atendido em parte: `setup.sh` nunca rodou de ponta a ponta (`STATUS.md`) |
| NFR-2 | ADR 0007 | taxa, partições e limites padrão | NF-5; `benchmarks.md` | Atendido em parte: 60 s verificados no CI; nenhuma execução de 10 minutos |
| NFR-3 | ADR 0006 | producer idempotente, `exactly_once_v2`, checkpoints do Spark | IT-N-6, IT-S-4, E2E-7 | Atendido |
| NFR-4 | ADR 0014 | testes unitários e de integração | a suíte de testes no CI; relatórios de cobertura (artefato `coverage-reports`) | Atendido em parte: a cobertura dos módulos é de 88 a 90 % porque as classes `Main` só rodam no Compose |
| NFR-5 | ADR 0015 | `.gitignore`, `setup.sh`, `mvn -Psecurity verify` | NF-1 | Atendido em parte: a varredura de dependências não está no CI (ADR 0015) |
| NFR-6 | `PRD.md` | `JsonLog` do `common`, linhas de log `progress` | NF-2 | Atendido |
| NFR-7 | `PRD.md` | Javadoc, READMEs dos módulos, `docs/adr/` | Inspeção; esta matriz | Atendido |
| NFR-8 | ADR 0002, ADR 0015 | `.github/workflows/ci.yml` | NF-3; o CI roda lint, test, build e E2E em todo pull request | Atendido |

## Decisões do dono do projeto

| Id | Decidido em | Implementado em | Verificado por | Status |
|----|------------|----------------|-------------|--------|
| D-1 | ADR 0009 | `countries.csv`, regra `map-id` | UT-N-2, UT-N-8, E2E-9 | Atendido |
| D-2 | ADR 0025 | `RuleValidator`, `quality-rules.json` | UT-N-9 | Atendido |
| D-3 | ADR 0025 | `Normalizer` (`target-exists`) | UT-N-9, UT-N-11 | Atendido |
| D-4 | ADR 0025 | lista `events` em uma regra | UT-N-9, UT-N-11 | Atendido |
| D-5 | ADR 0026, ADR 0027 | `Normalizer.of`, `EventTransformation`, `RulesLoader` | UT-N-11, IT-N-7 | Atendido |
| D-6 | ADR 0010 | `STREAMING_WATERMARK_SECONDS` | UT-S-10, E2E-8 | Atendido |
| D-7 | ADR 0024 | entrada `DECIMAL(28,18)`, somas `DECIMAL(38,18)` | UT-S-2 | Atendido |
| D-8 | ADR 0028 | cópias `.pt-BR.md` e `.es.md` de todo documento | `scripts/CheckDocs.java` no CI (todo documento tem as duas traduções); inspeção | Atendido |
