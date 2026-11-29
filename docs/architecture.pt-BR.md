# Arquitetura

[English](architecture.md) · **Português** · [Español](architecture.es.md)

> **Para:** desenvolvedores, avaliadores · **Responde:** quais partes o sistema tem, como um evento passa por elas, o que cada parte garante e onde cada escolha de design é explicada

O *porquê* de cada escolha está nos ADRs citados abaixo; os campos e colunas em cada etapa estão em [`data-contracts.pt-BR.md`](data-contracts.pt-BR.md); como rodar e configurar está em [`operations.pt-BR.md`](operations.pt-BR.md) e nos READMEs dos módulos.

## Contexto

```mermaid
flowchart LR
  game["Servidor do jogo (simulado pelo generator)"] -->|eventos JSON| pipeline["Pipeline de eventos<br/>(este repositório)"]
  pipeline -->|arquivos Parquet| consumer["Relatórios e dashboards<br/>(fora deste sistema)"]
```

O sistema recebe os eventos de um jogo de sinuca, limpa-os e calcula dois tipos de agregado: um diário e um por minuto. O servidor do jogo é simulado pelo `generator`, já que o desafio não tem um real. Quem lê as saídas em Parquet (um dashboard, um notebook) está fora do sistema, assim como a apresentação dos números: arredondar a receita, por exemplo ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.pt-BR.md)).

## Containers

```mermaid
flowchart LR
  gen["generator<br/>Java, producer Kafka"] -->|"chave: id do usuário"| raw[("game-events")]
  raw --> norm["normalizer<br/>Kafka Streams"]
  norm --> clean[("game-events-clean")]
  norm --> unknown[("game-events-unknown<br/>header: reason")]
  clean --> stream["streaming-aggregator<br/>Spark Structured Streaming"]
  clean --> batch["batch-aggregator<br/>Spark batch, sob demanda"]
  stream --> mg[/"minute_global/"/]
  stream --> mc[/"minute_by_country/"/]
  batch --> daily[/"daily/day=YYYY-MM-DD/"/]
  stream -.-> ckpt[("volume spark-checkpoints")]
```

| Container | Tecnologia | Papel | Roda |
|-----------|------------|-------|------|
| `kafka` | Apache Kafka 3.9.0, nó único, KRaft | Guarda os três tópicos; retenção de 24 h; partições vindas de `KAFKA_PARTITIONS` (padrão 6) | sempre |
| `generator` | Java 21, producer Kafka (idempotente) | Simula o servidor do jogo: os usuários começam com `init`, depois jogam partidas e compram; alguns eventos são enviados atrasados de propósito | sempre |
| `normalizer` | Java 21, Kafka Streams (`exactly_once_v2`) | Valida cada evento bruto contra o seu schema, aplica as regras de qualidade e o roteia para `clean` ou `unknown` | sempre |
| `streaming-aggregator` | Java 21, Spark 4.0.1 Structured Streaming em modo local | Por minuto: compras, receita e usuários distintos; receita e partidas por país. Guarda o país de cada usuário a partir do seu `init` | sempre |
| `batch-aggregator` | Java 21, Spark 4.0.1 batch em modo local | Para um dia UTC: usuários distintos por país e plataforma | sob demanda (`--profile batch`) |

Todos estão em [`../docker-compose.yml`](../docker-compose.yml), com limites de CPU e memória. As saídas em Parquet vão para o volume `parquet-output` e os checkpoints do streaming para `spark-checkpoints`. O Spark roda dentro do container de cada job, não em um cluster.

## Módulos

| Módulo Maven | Usado por | Contém |
|--------------|-----------|--------|
| `common` | todos | Records dos eventos, validação de schema JSON, utilitários de JSON, `CleanEventContract`, utilitário de espera do Kafka, logs JSON |
| `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator` | seu container | Um serviço cada, com seu `Main`, seu record de configuração e seu README |
| `e2e` | CI | Testes de ponta a ponta no stack real do Compose ([ADR 0023](adr/0023-e2e-suite-compose-maven-profile.pt-BR.md)) |

## O caminho de um evento

Pegue um `in-app-purchase` enviado pelo generator:

1. **Generator.** Publica-o em `game-events` com o id do usuário como chave, então todos os eventos de um usuário caem em uma partição, em ordem ([ADR 0003](adr/0003-kafka-topic-layout.pt-BR.md)). Por padrão cerca de 3 % das compras e partidas são seguradas por 5 a 90 s (dentro do watermark de 2 minutos) e 0,5 % por 121 a 300 s (além dele), para exercitar dados atrasados; o `init` nunca é atrasado.
2. **Normalizer.** Lê o evento e faz três coisas, em uma única transação Kafka:
   - valida-o contra o schema do desafio;
   - aplica as regras de qualidade (plataformas em maiúsculas, código do país para nome, id do usuário para texto; [ADR 0004](adr/0004-declarative-quality-rules.pt-BR.md), [ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md));
   - escreve o resultado em `game-events-clean`, ou os bytes sem alteração em `game-events-unknown` com um header `reason` ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.pt-BR.md)).
3. **Job de streaming.** Lê `game-events-clean` em micro-batches:
   - procura o país do usuário no seu estado, preenchido a partir dos eventos `init` ([ADR 0008](adr/0008-country-state-with-ttl.pt-BR.md), [ADR 0019](adr/0019-country-state-expiry-processing-time-from-last-init.pt-BR.md));
   - soma a compra ao minuto do seu tempo de evento;
   - escreve a linha do minuto quando o watermark passa do fim do minuto ([ADR 0010](adr/0010-event-time-utc-configurable-watermark.pt-BR.md)).
4. **Job batch.** Quando roda para um dia, lê o tópico limpo, fica com os eventos `init` daquele dia e substitui a partição daquele dia em `daily/` ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.pt-BR.md)). Uma compra não conta ali: os usuários diários vêm só do `init` ([ADR 0011](adr/0011-distinct-user-definitions.pt-BR.md)).

## Garantias

| Propriedade | Como é obtida | Decisão |
|-------------|---------------|---------|
| Nenhum evento perdido ou contado duas vezes | Producer idempotente; `exactly_once_v2` no Kafka Streams; sink de arquivos com checkpoint no Spark. Sem deduplicação por id: os schemas não têm id de evento | [ADR 0006](adr/0006-exactly-once-no-dedup.pt-BR.md) |
| Todo evento bruto vai parar em algum lugar | Exatamente um entre `clean` e `unknown`; exceções inesperadas também vão para `unknown` (`processing-error`) | [ADR 0005](adr/0005-invalid-events-to-unknown-topic.pt-BR.md) |
| Os jobs Spark concordam entre si | Os dois leem só o tópico limpo | [ADR 0013](adr/0013-spark-reads-clean-topic-only.pt-BR.md) |
| Uma mudança de regra não pode quebrar os jobs Spark em silêncio | O normalizer verifica suas regras contra `CleanEventContract` na inicialização | [`data-contracts.pt-BR.md`](data-contracts.pt-BR.md#eventos-limpos-game-events-clean) |
| Os resultados usam o tempo do evento | Dias UTC, janelas de um minuto sobre `time`, watermark configurável | [ADR 0010](adr/0010-event-time-utc-configurable-watermark.pt-BR.md) |
| Contagens e dinheiro exatos | `collect_set` para usuários distintos; `DECIMAL(38,18)` para a receita | [ADR 0017](adr/0017-exact-distinct-users-with-collect-set.pt-BR.md), [ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.pt-BR.md) |
| Reexecutar o batch de um dia é seguro | Só a partição daquele dia é substituída; uma reexecução com entrada incompleta é recusada | [ADR 0021](adr/0021-batch-dynamic-partition-overwrite.pt-BR.md) |
| Volume-alvo | 5000 eventos/s por padrão, 6 partições | [ADR 0007](adr/0007-target-volume-5000-events-per-second.pt-BR.md), [`benchmarks.pt-BR.md`](benchmarks.pt-BR.md) |

## Pontos de extensão

- **Um campo novo ou uma regra de qualidade nova**: só configuração, até no momento do deploy ([ADR 0026](adr/0026-rules-and-mappings-mounted-at-deploy-time.pt-BR.md)).
- **Uma transformação nova**: uma classe e um registro; para um campo calculado a partir do evento inteiro, uma transformação de evento ([ADR 0027](adr/0027-event-level-transformations.pt-BR.md)).
- **Uma saída nova**: uma nova consulta no job de streaming ou um novo job batch lendo `game-events-clean`. Se ela lê um campo que o contrato ainda não lista, adicione o campo ao `CleanEventContract`.

## Limites deste design

Eles vêm do escopo de um desafio em uma única máquina e estão listados, com suas consequências, em "Limitações conhecidas" no [README da raiz](../README.pt-BR.md#limitações-conhecidas): um único broker Kafka, Spark em modo local, contagens exatas de distintos guardadas em memória por minuto aberto, expiração do estado de país em tempo de processamento e nenhum recálculo depois da retenção de 24 h do Kafka.
