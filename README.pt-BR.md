# Miniclip Challenge

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** todos, primeiro · **Responde:** o que é o projeto, como rodá-lo e rodar seus testes, e onde está o resto da documentação

Pipeline de dados em tempo real para os eventos do jogo 8ballpool (`init`, `match`, `in-app-purchase`), entregue nos três níveis do desafio de Engenharia de Dados: um generator, uma etapa de qualidade de dados com Kafka Streams, um job batch diário com Spark e um job por minuto com Spark Streaming. Tudo em Java 21, Maven multi-módulo, e roda com Docker Compose.

## Material do desafio

- Enunciado: [`challenge/DE Task.pdf`](challenge/DE%20Task.pdf) (em inglês)
- Schemas dos eventos: [`challenge/schemas/`](challenge/schemas/)

## Escopo

| Nível | Componente |
|-------|------------|
| Beginner | Serviço gerador de eventos (producer Kafka) + job batch Spark (usuários distintos diários por país/plataforma) |
| Semi-Pro | Transformações de qualidade de dados com Kafka Streams (maiúsculas, mapeamento id -> nome), genéricas e extensíveis |
| Pro | Agregações por minuto com Spark Streaming (compras, receita, usuários distintos, receita e partidas por país) |

## Arquitetura

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (diário)        --> Parquet
                                                           |                         \--> Spark streaming (por minuto) --> Parquet
                                                           \--> game-events-unknown (inspeção / reprocessamento)
```

Os dois jobs Spark leem só `game-events-clean`, então os números do batch e do streaming são consistentes. Nada depois disso lê o tópico bruto. Um evento vai para exatamente um entre `clean` e `unknown`. Os dois jobs escrevem arquivos Parquet em um volume Docker, então a saída sobrevive ao job. Como o pipeline se comporta onde o enunciado está em aberto (país de uma compra, eventos atrasados, tempo, saídas) está em [`docs/assumptions.pt-BR.md`](docs/assumptions.pt-BR.md).

## Vídeos de demonstração

Cinco vídeos curtos e legendados (em inglês) de execuções reais; não é preciso configurar nada para assisti-los (gravados em 2026-11-29 no perfil leve; como são feitos está em [`demo/README.pt-BR.md`](demo/README.pt-BR.md)):

| # | Vídeo | O que mostra |
|---|-------|--------------|
| 1 | [`01-generator.mp4`](demo/videos/01-generator.mp4) | Eventos publicados em `game-events` |
| 2 | [`02-normalizer.mp4`](demo/videos/02-normalizer.mp4) | Transformações de qualidade de dados; eventos inválidos roteados para `game-events-unknown` |
| 3 | [`03-batch.mp4`](demo/videos/03-batch.mp4) | Usuários distintos diários por país e plataforma, iguais ao cálculo à mão |
| 4 | [`04-streaming.mp4`](demo/videos/04-streaming.mp4) | Agregações por minuto sobre uma entrada conhecida |
| 5 | [`05-system.mp4`](demo/videos/05-system.mp4) | O pipeline inteiro, com serviços mortos e reiniciados |

## Início rápido

**Primeiro passo: rode `./setup.sh`.** Ele verifica as ferramentas exigidas (`asdf`, `docker`), instala os runtimes fixados em `.tool-versions`, cria o `.env` a partir do `.env.example`, escreve `JAVA_VERSION` no `.env`, resolve as dependências e roda a varredura de vulnerabilidades das dependências. Defina `NVD_API_KEY` no `.env` (opcional) para deixar a primeira varredura bem mais rápida.

```sh
./setup.sh                          # ferramentas, runtimes, .env, dependências, varredura de vulnerabilidades
mvn -B package -DskipTests          # constrói os jars dos módulos; as imagens Docker são construídas a partir deles
docker compose up -d --build        # kafka, generator, normalizer, streaming-aggregator
docker compose logs -f generator normalizer streaming-aggregator   # logs JSON com contadores de progresso
docker compose --profile batch run --rm --build batch-aggregator  # job diário, sob demanda (BATCH_DAY=yyyy-MM-dd para outro dia)
docker compose down                 # mantém os volumes de dados; adicione -v para apagá-los
```

Para iniciar um serviço e o que ele precisa:

| Serviço | Comando | Precisa de |
|---------|---------|------------|
| Só o Kafka | `docker compose up -d kafka` (depois `scripts/smoke-kafka.sh`) | nada |
| Generator | `docker compose up -d --build kafka generator` | Kafka |
| Normalizer | `docker compose up -d --build kafka generator normalizer` | Kafka; o generator (ou qualquer producer) o alimenta |
| Job de streaming | `docker compose up -d --build kafka generator normalizer streaming-aggregator` | o normalizer |
| Job batch | `docker compose --profile batch run --rm --build batch-aggregator` | eventos limpos já no Kafka |

**Execução leve** (um laptop com pouca memória): menos partições e uma taxa menor (`SPARK_MASTER` e `SPARK_HEAP` também podem ser reduzidos; valores menores não foram testados).

```sh
KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 \
  docker compose up -d --build kafka generator normalizer streaming-aggregator
```

Os serviços têm limites de CPU e memória no `docker-compose.yml` (cerca de 3,7 GB para os quatro de longa duração nos valores padrão). Os padrões miram 5000 eventos/s ([ADR 0007](docs/adr/0007-target-volume-5000-events-per-second.pt-BR.md)).

## Saídas e onde encontrá-las

| Saída | Onde | Como olhar |
|-------|------|------------|
| Eventos brutos | tópico `game-events` | consumidor de console do Kafka, abaixo |
| Eventos limpos | tópico `game-events-clean` | o mesmo |
| Eventos que não puderam ser limpos (header `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed`, `processing-error`) | tópico `game-events-unknown` | o mesmo |
| Usuários distintos diários por país e plataforma | Parquet `daily/day=YYYY-MM-DD/` no volume `parquet-output` | copie o volume, abaixo |
| Compras, receita e usuários distintos por minuto | Parquet `minute_global/` no mesmo volume | o mesmo |
| Receita e partidas por país e minuto | Parquet `minute_by_country/` no mesmo volume | o mesmo |

```sh
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic game-events-clean --from-beginning --max-messages 5
docker compose cp streaming-aggregator:/data/output ./output   # depois leia ./output com qualquer leitor de Parquet
```

Cada coluna de cada dataset, e cada campo dos tópicos, está em [`docs/data-contracts.pt-BR.md`](docs/data-contracts.pt-BR.md); o design está em [`docs/architecture.pt-BR.md`](docs/architecture.pt-BR.md). Os arquivos Parquet são escritos pelos jobs como arquivos simples; não há camada de consulta.

## Configuração

Cada módulo lê variáveis de ambiente; a tabela completa de cada módulo está no seu README. O arquivo Compose passa as de baixo, e o `.env` (copiado do `.env.example`) guarda as do próprio Compose.

| Módulo | Variáveis principais | Detalhes |
|--------|----------------------|----------|
| Compose / `.env` | `KAFKA_PARTITIONS` (6), `KAFKA_EXTERNAL_PORT` (29092), `JAVA_VERSION` (definida pelo `setup.sh`), `SPARK_MASTER` (`local[2]`), `SPARK_HEAP` (768m) | `docker-compose.yml`, `.env.example` |
| `generator` | `GENERATOR_EVENTS_PER_SECOND` (5000), `GENERATOR_SEED` (42), `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | [`generator/README.pt-BR.md`](generator/README.pt-BR.md) |
| `normalizer` | `NORMALIZER_STREAM_THREADS` (= `KAFKA_PARTITIONS`), nomes dos tópicos, `NORMALIZER_RULES_FILE` e `NORMALIZER_MAPPINGS_DIR` (regras e mapeamentos montados no deploy, `compose.custom-rules.yml`) | [`normalizer/README.pt-BR.md`](normalizer/README.pt-BR.md) |
| `batch-aggregator` | `BATCH_DAY` (hoje, UTC), `BATCH_TOPIC`, `BATCH_OUTPUT` | [`batch-aggregator/README.pt-BR.md`](batch-aggregator/README.pt-BR.md) |
| `streaming-aggregator` | `STREAMING_WATERMARK_SECONDS` (120), `STREAMING_STATE_TTL_HOURS` (24), `STREAMING_TRIGGER_SECONDS` (10) | [`streaming-aggregator/README.pt-BR.md`](streaming-aggregator/README.pt-BR.md) |

Os serviços alcançam o Kafka em `kafka:9092`; as ferramentas no host usam `localhost:29092` (só loopback, sem autenticação). Os volumes são `kafka-data`, `parquet-output` e `spark-checkpoints`.

## Testes

| Camada | Comando | Precisa de |
|--------|---------|------------|
| Unitários | `mvn test` | nada |
| Unitários + integração (Kafka real em container, Spark em modo local) | `mvn verify` | Docker |
| Um módulo | `mvn verify -pl normalizer -am` (troque o módulo) | Docker |
| Scripts shell | `scripts/test-java-version.sh`, `shellcheck -x setup.sh scripts/*.sh demo/*.sh demo/lib/*.sh demo/scenarios/*.sh` | `shellcheck` |
| Relatório de testes | `java scripts/TestReport.java docs/test-report.html` depois de `mvn verify` (veja [`docs/test-plan.pt-BR.md`](docs/test-plan.pt-BR.md), seção 10) | nada |
| Documentação | `java scripts/CheckDocs.java`: links, ids de requisitos e testes, matriz de rastreabilidade | nada |
| Formatação | `mvn spotless:check` (`mvn spotless:apply` corrige) | nada |
| Ponta a ponta | `mvn -B package -DskipTests && mvn -B -pl e2e -am verify -Pe2e` | Docker com `docker compose` |
| Varredura de dependências | `mvn -Psecurity verify -DskipTests` | rede (NVD) |

O `mvn verify` simples não roda os testes E2E (lentos, precisam de Docker e dos jars construídos); o CI os roda em um job separado em todo pull request. Os resultados mais recentes estão em [`docs/STATUS.pt-BR.md`](docs/STATUS.pt-BR.md) e no relatório de testes acima; o que cada teste cobre está em [`e2e/README.pt-BR.md`](e2e/README.pt-BR.md) e [`docs/test-plan.pt-BR.md`](docs/test-plan.pt-BR.md).

## Organização do repositório

O código é organizado por componente, não por nível, então nada é duplicado.

| Caminho | Conteúdo | Nível |
|---------|----------|-------|
| `common` | Modelo de eventos, validação de schema, utilitários de JSON compartilhados por todos os módulos | Beginner |
| `generator` | Serviço gerador de eventos | Beginner |
| `normalizer` | Serviço de qualidade de dados com Kafka Streams e motor de regras | Semi-Pro |
| `batch-aggregator` | Job batch diário com Spark | Beginner |
| `streaming-aggregator` | Jobs por minuto com Spark Structured Streaming e estado de país | Pro |
| `e2e` | Testes de ponta a ponta no stack do Compose (`-Pe2e`) | todos |
| `challenge/` | Enunciado e schemas dos eventos (os schemas são empacotados no `common`) | |
| `docs/` | PRD, premissas, plano de testes, ADRs, benchmarks, uso de IA | |
| `scripts/` | `java-version.sh`, `smoke-kafka.sh`, `test-java-version.sh` | |
| `Dockerfile`, `docker-compose.yml`, `setup.sh`, `.tool-versions` | Imagem de execução (versão do Java vinda do `.tool-versions`), stack, bootstrap, runtimes fixados | |

O `batch-aggregator` lê `game-events-clean`, que o `normalizer` produz, então a ordem de entrega é `common` -> `generator` -> `normalizer` -> `batch-aggregator` -> `streaming-aggregator`. Uma tag de nível marca o primeiro commit em que aquele nível funciona de ponta a ponta no stack do Compose. O job batch do Beginner lê o tópico limpo que o normalizer produz (ADR 0013), então não consegue rodar com dados reais antes de o normalizer existir. Por isso as tags seguem a ordem de entrega: `level-2-semi-pro` no merge do normalizer (generator e normalizer funcionam), `level-1-beginner` no merge do batch (generator, normalizer e batch funcionam) e `level-3-pro` no merge final (job de streaming e suíte E2E). `level-2-semi-pro` é, portanto, ancestral de `level-1-beginner`: os níveis descrevem escopo, não cronologia. Como criá-las está em [`docs/test-plan.pt-BR.md`](docs/test-plan.pt-BR.md#9-como-criar-as-tags-de-nível). A evolução da solução fica visível no histórico de PRs (um PR por componente).

## Documentação

Comece por [`docs/README.pt-BR.md`](docs/README.pt-BR.md): caminhos de leitura para avaliadores, desenvolvedores e operadores, qual documento é dono de qual fato e as convenções que todo documento segue. Os termos e os prefixos de id estão em [`docs/glossary.pt-BR.md`](docs/glossary.pt-BR.md).

## Limitações conhecidas

- **A varredura de vulnerabilidades das dependências não está no CI.** Ela roda no `setup.sh` e com `mvn -Psecurity verify`, porque o download do NVD fazia os pull requests falharem por motivos que não tinham a ver com o código ([ADR 0015](docs/adr/0015-owasp-dependency-scanning.pt-BR.md)). Uma dependência vulnerável só é pega quando alguém a roda.
- **O teste de carga de 5000 eventos/s (NF-5) roda só por 60 s** (no CI, em um runner hospedado pelo GitHub); uma carga sustentada de 10 minutos não foi rodada (veja [`docs/STATUS.pt-BR.md`](docs/STATUS.pt-BR.md)).
- **É preciso Docker** para os testes de integração (Testcontainers) e para os testes E2E.
- **O Spark roda em modo local** dentro de um container, não em um cluster. Os jars incluem o Spark e são grandes (cerca de 270 MB para o job batch).
- **O Kafka é um nó único** com fator de replicação 1: sem tolerância a falhas do broker. Os tópicos são criados automaticamente com `KAFKA_PARTITIONS` partições.
- **O estado de país usa tempo de processamento** para a expiração (24 h depois do último `init`, [ADR 0019](docs/adr/0019-country-state-expiry-processing-time-from-last-init.pt-BR.md)): reprocessar eventos antigos lhes dá um TTL novo.
- **Os usuários distintos são exatos** (`collect_set`), então a memória cresce com os usuários de um minuto aberto ([ADR 0017](docs/adr/0017-exact-distinct-users-with-collect-set.pt-BR.md)).
- **O watermark por país só avança com compras e partidas** de usuários com país conhecido ([ADR 0018](docs/adr/0018-by-country-watermark-advances-with-purchases-and-matches.pt-BR.md)); em um stream muito quieto os minutos dele fecham depois dos globais.
- **Eventos com `time` fora de 0 até o ano 9999 são ignorados pelo job de streaming.** O schema permite qualquer inteiro a partir de 0, e um valor enorme estourava a conversão de timestamp do Spark e fazia o job falhar de novo a cada reinício. Eles são descartados sem contagem.
- **Um dia passado não pode ser recalculado depois da retenção do Kafka** (24 h no broker do Compose): o job batch se recusa a substituir um resultado existente por uma entrada incompleta, a menos que `BATCH_ALLOW_PARTIAL_OVERWRITE=true`.
- **A receita é exata e não arredondada** (`decimal(38,18)`, [ADR 0024](docs/adr/0024-revenue-kept-exactly-presentation-rounds.pt-BR.md)): a camada de apresentação precisa arredondá-la e formatá-la. Um único valor com mais de 10 dígitos inteiros é lido como ausente (a compra é contada, a receita dela fica de fora).
- **Sem deduplicação por id de evento** (os schemas não têm um): as duplicatas são evitadas pelo processamento exactly-once, não removidas depois ([ADR 0006](docs/adr/0006-exactly-once-no-dedup.pt-BR.md)).
- **O desempenho medido é limitado**: veja [`docs/benchmarks.pt-BR.md`](docs/benchmarks.pt-BR.md) para o que foi medido, em qual máquina e o que não foi (carga sustentada, o job de streaming).
