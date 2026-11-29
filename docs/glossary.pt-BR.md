# Glossário

[English](glossary.md) · **Português** · [Español](glossary.es.md)

> **Para:** quem lê o código ou os documentos · **Responde:** o que um termo ou um prefixo de id significa neste projeto

## Domínio

| Termo | Significado |
|-------|-------------|
| 8ballpool | O jogo de sinuca cujos eventos de servidor este pipeline processa. |
| Evento | Uma mensagem JSON do servidor do jogo. Seu `event-type` é `init`, `match` ou `in-app-purchase`; os schemas estão em [`../challenge/schemas/`](../challenge/schemas/). |
| `init` | Enviado quando um usuário abre o jogo. O único evento com `country` e `platform`. |
| `match` | Uma partida entre `user-a` e `user-b`, com as informações pós-partida de cada jogador (as de `user-b` são opcionais). |
| `in-app-purchase` | Uma compra feita por `user-id` do `product-id` por `purchase_value` (uma moeda). |
| Código do país, nome do país | `country` em um evento é um código ISO 3166-1 alpha-2 (`BR`); o normalizer adiciona `country_name` (`BRAZIL`) a partir de um arquivo de mapeamento ([ADR 0009](adr/0009-iso-alpha2-country-codes.pt-BR.md)). |
| Usuários distintos | Número de ids de usuário diferentes em um grupo (um minuto, ou um dia, país e plataforma). Contado exatamente, nunca estimado ([ADR 0017](adr/0017-exact-distinct-users-with-collect-set.pt-BR.md)). Quem conta está definido em [`assumptions.pt-BR.md`](assumptions.pt-BR.md). |
| Receita | Soma de `purchase_value`, mantida exatamente como enviada (`DECIMAL(38,18)`); arredondar cabe a quem a apresenta ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.pt-BR.md)). |
| Nível | Uma das três partes do desafio: Beginner (generator e batch diário), Semi-Pro (qualidade de dados com Kafka Streams), Pro (streaming por minuto). |
| Tag de nível | Tag git (`level-1-beginner`, `level-2-semi-pro`, `level-3-pro`) no primeiro commit em que um nível funciona de ponta a ponta ([`test-plan.pt-BR.md`](test-plan.pt-BR.md), seção 9). |

## Pipeline

| Termo | Significado |
|-------|-------------|
| Generator | Serviço que simula o servidor do jogo e publica eventos em `game-events`. |
| Tópico bruto | `game-events`: os eventos como o generator os enviou. |
| Normalizer | Serviço Kafka Streams que limpa cada evento bruto ou o envia para o tópico unknown. |
| Tópico limpo | `game-events-clean`: os eventos depois das regras de qualidade. A única entrada dos dois jobs Spark ([ADR 0013](adr/0013-spark-reads-clean-topic-only.pt-BR.md)). |
| Tópico unknown | `game-events-unknown`: eventos que não puderam ser limpos, sem alteração, com um header `reason`. Nunca fazem parte de um relatório ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.pt-BR.md)). |
| Reason (motivo) | Header Kafka de um evento unknown: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed` ou `processing-error`. |
| Regra de qualidade | Uma entrada de `quality-rules.json`: qual campo, qual transformação, se escreve um campo novo ([`../normalizer/README.pt-BR.md`](../normalizer/README.pt-BR.md)). |
| Transformação | O que uma regra faz com um valor: `uppercase`, `map-id`, `to-text` ou uma registrada em código. |
| Transformação de evento | Uma transformação que calcula um campo novo a partir do evento inteiro (`"input": "event"`, [ADR 0027](adr/0027-event-level-transformations.pt-BR.md)). |
| Regra de campo novo | Uma regra com `new-field: true`: escreve o resultado em `target` e mantém o campo original; nunca sobrescreve ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)). |
| Mapeamento | Um CSV de duas colunas (`id,name`) em que uma regra `map-id` procura valores, como `countries.csv`. |
| Contrato do evento limpo | Os campos de um evento limpo que os jobs Spark leem, por tipo de evento (`CleanEventContract`). O normalizer se recusa a iniciar se as regras dele o quebram. |
| Job batch | `batch-aggregator`: uma vez por dia, usuários distintos por dia, país e plataforma. |
| Job de streaming | `streaming-aggregator`: continuamente, por minuto, compras, receita e usuários distintos, e receita e partidas por país. |
| Estado de país | A memória do job de streaming sobre o país de cada usuário, vinda do último `init`, mantida por um TTL ([ADR 0008](adr/0008-country-state-with-ttl.pt-BR.md), [ADR 0019](adr/0019-country-state-expiry-processing-time-from-last-init.pt-BR.md)). |

## Streaming e entrega

| Termo | Significado |
|-------|-------------|
| Tempo do evento | O campo `time` de um evento (epoch em milissegundos, UTC); as janelas o usam, nunca o relógio de processamento. |
| Watermark | Quão atrasado um evento pode chegar e ainda contar (padrão 2 minutos, configurável). Um minuto é final quando o watermark passa por ele ([ADR 0010](adr/0010-event-time-utc-configurable-watermark.pt-BR.md)). |
| Evento atrasado | Um evento mais antigo que o watermark; fica fora dos resultados por minuto e é contado nos logs. |
| Micro-batch, trigger | O Spark Structured Streaming lê eventos novos em pequenos lotes, um por intervalo de trigger. |
| Exactly-once | Cada evento afeta a saída uma vez, mesmo depois de uma queda: producer idempotente, `exactly_once_v2` no Kafka Streams, sink de arquivos com checkpoint no Spark ([ADR 0006](adr/0006-exactly-once-no-dedup.pt-BR.md)). |
| Chave da mensagem | A chave Kafka é o id do usuário (`user-a` em uma partida), para que os eventos de um usuário fiquem em ordem em uma partição ([ADR 0003](adr/0003-kafka-topic-layout.pt-BR.md)). |
| Sobrescrita dinâmica de partição | O job batch substitui só a partição do dia que calcula ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.pt-BR.md)). |
| Perfil leve | Limites pequenos de CPU e memória usados pela suíte E2E e pela demo, para que rodem em um laptop. |

## Ids

| Prefixo | Significa | Definido em |
|---------|-----------|-------------|
| `REQ-GEN-`, `REQ-EVT-`, `REQ-DEL-`, `REQ-CLR-` | Requisitos do desafio: gerais, eventos, entrega, esclarecimentos do recrutador | [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md) |
| `REQ-B-K`, `REQ-B-S` | Requisitos do Beginner: Kafka, Spark batch | [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md) |
| `REQ-SP-` | Requisitos do Semi-Pro | [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md) |
| `REQ-P-` | Requisitos do Pro | [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md) |
| `FR-` | Requisitos funcionais desta solução | [`PRD.pt-BR.md`](PRD.pt-BR.md) |
| `NFR-` | Requisitos não funcionais desta solução | [`PRD.pt-BR.md`](PRD.pt-BR.md) |
| `Q` | Perguntas enviadas ao recrutador sobre pontos em aberto | [`assumptions.pt-BR.md`](assumptions.pt-BR.md) |
| `D-` | Decisões do dono do projeto que não estão no enunciado | [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md), seção 10 |
| `G` | Lacunas encontradas pela análise de lacunas do normalizer | [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) |
| `ADR NNNN` | Registro de decisão de arquitetura | [`adr/`](adr/README.pt-BR.md) |
| `UT-<module>-` | Teste unitário (`C` common, `G` generator, `N` normalizer, `B` batch, `S` streaming) | [`test-plan.pt-BR.md`](test-plan.pt-BR.md) |
| `IT-<module>-` | Teste de integração contra um Kafka real em container | [`test-plan.pt-BR.md`](test-plan.pt-BR.md) |
| `CT-` | Teste de contrato entre dois componentes | [`test-plan.pt-BR.md`](test-plan.pt-BR.md) |
| `E2E-` | Teste de ponta a ponta no stack real do Compose | [`test-plan.pt-BR.md`](test-plan.pt-BR.md) |
| `NF-` | Verificação não funcional (varredura de segurança, carga, setup idempotente) | [`test-plan.pt-BR.md`](test-plan.pt-BR.md) |
| `#n` | Número de issue ou pull request no GitHub | GitHub |

## Métodos de verificação

| Letra | Método | Significa |
|-------|--------|-----------|
| T | Teste | Um teste automatizado passa |
| I | Inspeção | A leitura do código ou dos documentos mostra |
| D | Demonstração | Rodar o sistema mostra, como nos vídeos de demonstração |
| A | Análise | Uma medição ou um cálculo mostra |
