# batch-aggregator

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** desenvolvedores, operadores · **Responde:** o que o job diário calcula, como rodá-lo e configurá-lo

Job batch do Spark: o número de usuários distintos por dia, país e plataforma. Ele lê `game-events-clean`, calcula um dia UTC e escreve Parquet.

## O que calcula

| Coluna | Tipo | Significado |
|--------|------|-------------|
| `day` | date | O dia UTC (coluna de partição) |
| `country_name` | string | Vindo do evento limpo, por exemplo `BRAZIL` |
| `platform` | string | `init.platform`, em maiúsculas |
| `distinct_users` | long | Usuários com um `init` naquele dia, país e plataforma |

Só os eventos `init` contam, porque só eles trazem país e plataforma. Um usuário com vários `init` na mesma combinação conta uma vez; um usuário visto com duas plataformas conta nas duas linhas, então as linhas podem se sobrepor e a soma delas pode passar dos usuários distintos do dia (ADR 0011). Um dia é um dia UTC (ADR 0010).

## Rodar

```sh
docker compose up -d kafka generator normalizer      # produz alguns eventos limpos
docker compose --profile batch run --rm --build batch-aggregator
```

| Variável de ambiente | Padrão | Significado |
|----------------------|--------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` no Compose) | Endereço do Kafka |
| `BATCH_TOPIC` | `game-events-clean` | Tópico de origem (nunca o bruto, ADR 0013) |
| `BATCH_DAY` | o dia UTC atual | O dia a calcular, `yyyy-MM-dd` |
| `BATCH_OUTPUT` | `/data/output/daily` | Pasta do Parquet, um volume Docker no Compose |
| `BATCH_ALLOW_PARTIAL_OVERWRITE` | `false` | Deixa uma reexecução substituir o resultado de um dia **passado** mesmo quando o Kafka não guarda mais o começo desse dia |
| `SPARK_MASTER` | `local[*]` (`local[2]` no Compose) | Master do Spark |

O job lê o tópico do offset mais antigo ao mais recente e fica com os eventos do dia escolhido, então recalcular um dia mais antigo funciona enquanto o Kafka ainda retém os eventos dele (24 h no broker do Compose).

**Reexecutar um dia antigo depois da retenção do Kafka é recusado.** O job recalcula a partir do que o tópico ainda guarda (24 h no broker do Compose), então uma reexecução tardia substituiria um resultado completo por um parcial. Se o dia está no passado, sua partição já existe e o registro mais antigo do tópico é mais novo que o começo do dia, o job para com um erro; defina `BATCH_ALLOW_PARTIAL_OVERWRITE=true` para substituí-lo mesmo assim. A verificação lê a pasta de saída pelo sistema de arquivos local, então não se aplica a um caminho de saída remoto, e o dia atual nunca é recusado.

A saída é `<BATCH_OUTPUT>/day=YYYY-MM-DD/part-*.parquet`. **Reexecutar um dia substitui só a partição daquele dia** (sobrescrita dinâmica de partição), então nunca duplica linhas e nunca mexe em outros dias.

## Conferido contra um cálculo independente

Com o generator a 5000 eventos/s por cerca de um minuto, 216.899 eventos limpos deram 40 linhas (20 países x 2 plataformas) e 17.667 usuários distintos no total. Os mesmos números foram recalculados a partir do tópico com um script Python separado e bateram exatamente.

## Java 21

O Spark precisa que alguns pacotes do JDK sejam abertos. Os testes os recebem de `spark.jvm.args` no POM pai, e o jar executável os leva no seu manifesto (`Add-Opens`), então `java -jar` não precisa de flags extras. O jar é grande (cerca de 270 MB) porque inclui o Spark.

## Testes

```sh
mvn verify -pl batch-aggregator -am    # testes unitários (Spark local), depois testes de integração contra um Kafka real
```
