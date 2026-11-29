# Operação

[English](operations.md) · **Português** · [Español](operations.es.md)

> **Para:** quem roda o pipeline · **Responde:** como iniciar, parar e zerar, cada configuração e onde ela é explicada, como olhar por dentro e o que fazer quando algo dá errado

Os comandos rodam a partir da raiz do repositório, depois de `./setup.sh` (ele escreve `JAVA_VERSION` no `.env`, de que o `docker-compose.yml` precisa) e de `mvn -B package -DskipTests` (as imagens são construídas a partir dos jars dos módulos). As partes e os dados estão descritos em [`architecture.pt-BR.md`](architecture.pt-BR.md) e [`data-contracts.pt-BR.md`](data-contracts.pt-BR.md).

## Ciclo de vida

| Tarefa | Comando |
|--------|---------|
| Iniciar tudo o que roda continuamente | `docker compose up -d --build` (kafka, generator, normalizer, streaming-aggregator) |
| Iniciar em uma máquina pequena | `KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 docker compose up -d --build kafka generator normalizer streaming-aggregator` |
| Acompanhar os logs | `docker compose logs -f generator normalizer streaming-aggregator` |
| Rodar o batch diário de hoje (UTC) | `docker compose --profile batch run --rm --build batch-aggregator` |
| Rodar para outro dia | `BATCH_DAY=2026-11-26 docker compose --profile batch run --rm batch-aggregator` |
| Reiniciar um serviço | `docker compose restart normalizer` |
| Parar, mantendo tópicos, saídas e checkpoints | `docker compose down` |
| Parar e apagar tudo (tópicos, Parquet, checkpoints) | `docker compose down -v` |
| Usar regras e mapeamentos de `./config/normalizer` | `docker compose -f docker-compose.yml -f compose.custom-rules.yml up -d --build` ([`../normalizer/README.pt-BR.md`](../normalizer/README.pt-BR.md)) |

O job de streaming retoma do seu checkpoint depois de um reinício; o normalizer retoma dos seus offsets confirmados; os dois mantêm resultados exactly-once ([ADR 0006](adr/0006-exactly-once-no-dedup.pt-BR.md)). O Kafka guarda os eventos por 24 horas.

## Configurações

### Recursos e topologia (Compose)

Lidas pelo `docker-compose.yml` a partir do shell ou do `.env`.

| Variável | Padrão | Significado |
|----------|--------|-------------|
| `JAVA_VERSION` | definida pelo `setup.sh` a partir do `.tool-versions` | Imagem base dos containers dos serviços; obrigatória |
| `KAFKA_PARTITIONS` | 6 | Partições de todos os tópicos; também as stream threads do normalizer |
| `KAFKA_EXTERNAL_PORT` | 29092 | Porta do Kafka no host, ligada a `127.0.0.1` |
| `KAFKA_CPUS`, `KAFKA_MEMORY`, `KAFKA_HEAP` | 1.5, `1g`, `512m` | Limites do container do Kafka e heap da JVM |
| `GENERATOR_CPUS`, `GENERATOR_MEMORY`, `GENERATOR_HEAP` | 0.5, `384m`, `256m` | Limites e heap do generator |
| `NORMALIZER_CPUS`, `NORMALIZER_MEMORY`, `NORMALIZER_HEAP` | 1, `768m`, `512m` | Limites e heap do normalizer |
| `STREAMING_CPUS`, `STREAMING_MEMORY` | 2, `1536m` | Limites do job de streaming |
| `BATCH_CPUS`, `BATCH_MEMORY` | 2, `1536m` | Limites do job batch |
| `SPARK_HEAP` | `768m` | Heap da JVM dos dois jobs Spark |

Nos valores padrão, os quatro serviços de longa duração ocupam cerca de 3,7 GB. Os padrões miram 5000 eventos/s ([ADR 0007](adr/0007-target-volume-5000-events-per-second.pt-BR.md)).

### Configurações dos serviços

Cada serviço lê as próprias variáveis na inicialização e para com uma mensagem que nomeia uma variável errada. Cada variável é explicada, com seu padrão, no README do seu serviço:

| Serviço | Variáveis | Explicadas em |
|---------|-----------|---------------|
| todos | `KAFKA_BOOTSTRAP_SERVERS` | todos os READMEs de módulo |
| generator | `GENERATOR_TOPIC`, `GENERATOR_EVENTS_PER_SECOND`, `GENERATOR_SEED`, `GENERATOR_MAX_USERS`, `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | [`../generator/README.pt-BR.md`](../generator/README.pt-BR.md) |
| normalizer | `NORMALIZER_RAW_TOPIC`, `NORMALIZER_CLEAN_TOPIC`, `NORMALIZER_UNKNOWN_TOPIC`, `NORMALIZER_STREAM_THREADS`, `NORMALIZER_RULES_FILE`, `NORMALIZER_MAPPINGS_DIR` | [`../normalizer/README.pt-BR.md`](../normalizer/README.pt-BR.md) |
| streaming-aggregator | `STREAMING_TOPIC`, `STREAMING_WATERMARK_SECONDS`, `STREAMING_STATE_TTL_HOURS`, `STREAMING_OUTPUT`, `STREAMING_CHECKPOINTS`, `STREAMING_TRIGGER_SECONDS`, `STREAMING_SHUFFLE_PARTITIONS`, `SPARK_MASTER` | [`../streaming-aggregator/README.pt-BR.md`](../streaming-aggregator/README.pt-BR.md) |
| batch-aggregator | `BATCH_TOPIC`, `BATCH_DAY`, `BATCH_OUTPUT`, `BATCH_ALLOW_PARTIAL_OVERWRITE`, `SPARK_MASTER` | [`../batch-aggregator/README.pt-BR.md`](../batch-aggregator/README.pt-BR.md) |

## Olhando por dentro

### Tópicos

```sh
# alguns eventos limpos
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic game-events-clean --from-beginning --max-messages 5

# eventos unknown com o header de motivo
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic game-events-unknown --from-beginning --max-messages 5 --property print.headers=true

# lag de consumidor do normalizer (o job de streaming não confirma offsets, então não tem lag para mostrar)
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
  --describe --group normalizer
```

Os offsets finais de `game-events-clean` e `game-events-unknown` contam a mais os registros: o normalizer escreve em transações, e cada marcador de commit ocupa um offset. Conte os registros lendo-os, não subtraindo offsets.

### Logs de progresso

Todo serviço escreve linhas JSON com uma mensagem `progress`:
- o generator, a cada 10 s: eventos `sent` e `failed`;
- o normalizer, a cada 10 s: os contadores `clean` e `unknown.<reason>`;
- o job de streaming, uma vez por micro-batch e por consulta (`minute_global`, `minute_by_country`): `inputRows`, `inputRowsPerSecond` e `droppedAsLate`.

### Saídas em Parquet

As saídas ficam no volume `<project>_parquet-output`, em que o nome do projeto é, por padrão, o nome do diretório (`miniclip-challenge`). Para as colunas, veja [`data-contracts.pt-BR.md`](data-contracts.pt-BR.md#saídas-parquet).

```sh
# copie-as para fora e use qualquer leitor de Parquet
docker compose cp streaming-aggregator:/data/output ./output

# ou consulte-as no lugar com o DuckDB
docker run --rm -v miniclip-challenge_parquet-output:/data:ro duckdb/duckdb:latest duckdb -c \
  "SELECT * FROM read_parquet('/data/minute_global/*.parquet') ORDER BY minute DESC LIMIT 5"
```

## Solução de problemas

| Sintoma | Causa | O que fazer |
|---------|-------|-------------|
| `docker compose` diz `run ./setup.sh first` | `JAVA_VERSION` não está no `.env` | Rode `./setup.sh` |
| O normalizer sai na inicialização: `The rules break the clean-event contract the Spark jobs rely on: …` | As regras renomeiam, removem ou mudam o tipo de um campo que os jobs Spark leem | Corrija o arquivo de regras; a mensagem nomeia cada campo ([`../normalizer/README.pt-BR.md`](../normalizer/README.pt-BR.md)) |
| O normalizer sai na inicialização: `Rule for '…' …` ou `NORMALIZER_RULES_FILE is not a readable file` | Uma regra inválida, ou um arquivo montado que está faltando | Corrija a regra ou a montagem; nada foi processado |
| O normalizer registra `source topic not found, retrying` | Ele iniciou antes de o generator criar `game-events` | Nada: ele espera até cerca de 20 minutos e então sai |
| Muitos `target-exists` nos contadores de unknown | Uma regra `new-field` escreve um campo que os eventos já têm | Mude o `target` da regra ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)) |
| Ainda sem linhas em `minute_global/` | Um minuto só é escrito depois que o watermark passa do seu fim, por padrão 2 minutos depois do evento mais novo | Espere cerca de 2 a 3 minutos, ou diminua `STREAMING_WATERMARK_SECONDS` para uma demo |
| O job de streaming falha depois de mudar `STREAMING_SHUFFLE_PARTITIONS` | O checkpoint guarda o valor antigo | `docker compose down`, `docker volume rm miniclip-challenge_spark-checkpoints`, inicie de novo; o job reconstrói a partir do offset mais antigo que o Kafka ainda guarda |
| O batch se recusa a sobrescrever um dia passado | O Kafka não guarda mais o começo daquele dia (retenção de 24 h), então o resultado ficaria incompleto | Mantenha o resultado existente, ou defina `BATCH_ALLOW_PARTIAL_OVERWRITE=true` sabendo disso |
| A máquina fica lenta | Os padrões miram 5000 eventos/s | Use o comando para máquina pequena acima, ou diminua os limites da tabela |
| Porta 29092 já em uso | Outro Kafka no host | Defina `KAFKA_EXTERNAL_PORT` |

## Recalculando resultados

- **Um dia do dataset diário**: rode o batch com `BATCH_DAY`. Só a partição daquele dia é substituída ([ADR 0021](adr/0021-batch-dynamic-partition-overwrite.pt-BR.md)). Funciona enquanto o Kafka ainda guarda o dia inteiro, o que é no máximo 24 horas.
- **Os datasets por minuto**: são finais depois de escritos e não são recalculados. Para reconstruí-los a partir do que o Kafka ainda guarda:
  1. pare o stack;
  2. apague o volume `spark-checkpoints` e as pastas `minute_global/` e `minute_by_country/`;
  3. inicie o stack de novo.
  Os minutos mais antigos que a retenção do Kafka se perdem.
