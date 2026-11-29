# streaming-aggregator

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** desenvolvedores, operadores · **Responde:** o que o job por minuto calcula, como rodá-lo e configurá-lo

Job Spark Structured Streaming sobre `game-events-clean`. Ele escreve dois datasets Parquet só de acréscimo com as agregações por minuto e usa o estado de usuário para país descrito abaixo.

## Datasets por minuto

Um minuto é um minuto UTC do **tempo do evento**. Duas consultas leem o tópico e cada uma escreve na própria pasta em `STREAMING_OUTPUT`, com o próprio checkpoint em `STREAMING_CHECKPOINTS`.

| Dataset | Colunas | Significado |
|---------|---------|-------------|
| `minute_global` | `minute` (timestamp), `purchases` (long), `revenue` (decimal 38,18, exato), `distinct_users` (long) | Todos os países. Os usuários distintos são os usuários de `init` e de compras, e os dois jogadores de toda partida (ADR 0011) |
| `minute_by_country` | `minute`, `country_name`, `revenue` (decimal 38,18, exato), `matches` (long) | Uma partida conta uma vez para o país de cada jogador, e uma vez quando os dois são do mesmo país. Usuários sem país conhecido ficam de fora; nenhum país substituto aparece |

Eventos cujo `time` está fora de 0 a 9999-12-31 são ignorados: o schema permite qualquer inteiro, e um valor enorme estourava a conversão de timestamp e derrubava o job a cada reinício. **A receita nunca é arredondada** (ADR 0024): `purchase_value` é mantido exatamente como enviado, com até 10 dígitos inteiros e 18 decimais por compra (a soma tem 20 dígitos inteiros), então a coluna é `decimal(38,18)` e quem lê vê uma escala fixa de 18 (`7.000000000000000000`). Arredondar e formatar cabem à camada de apresentação, que está fora deste sistema. Um minuto sem eventos não tem linha. As linhas são escritas uma vez, quando o watermark passa do fim do minuto, então uma linha é final. Eventos mais atrasados que o watermark são descartados e contados: o campo `droppedAsLate` da linha de log `progress`.

Usuários distintos exatos não podem usar `count(distinct)` em um stream, então cada minuto aberto guarda o conjunto de usuários vistos (`collect_set`); a 5000 eventos/s isso é limitado pelo grupo de usuários e cabe na memória.

O watermark da consulta por país só avança com compras e partidas de usuários com país conhecido (um `init` não produz linha ali, e as linhas sem país são filtradas antes do watermark; ADR 0018). Isso só importa em streams muito quietos.

## Rodar

```sh
docker compose up -d --build kafka generator normalizer streaming-aggregator
docker compose logs -f streaming-aggregator
```

| Variável de ambiente | Padrão | Significado |
|----------------------|--------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` no Compose) | Endereço do Kafka |
| `STREAMING_TOPIC` | `game-events-clean` | Tópico de origem |
| `STREAMING_WATERMARK_SECONDS` | 120 | Quão atrasado um evento pode estar e ainda ser contado (configurável, ADR 0010) |
| `STREAMING_STATE_TTL_HOURS` | 24 | Expiração do estado de país |
| `STREAMING_OUTPUT` / `STREAMING_CHECKPOINTS` | `/data/output` / `/data/checkpoints` | Pastas do Parquet e dos checkpoints (volumes Docker) |
| `STREAMING_TRIGGER_SECONDS` | 10 | Intervalo do micro-batch |
| `STREAMING_SHUFFLE_PARTITIONS` | 8 | Partições de todo shuffle e state store. O padrão do Spark, 200, mantinha duas CPUs ocupadas com o stream parado e escrevia muitos arquivos minúsculos. Não pode mudar depois que existe um checkpoint: apague antes o volume `spark-checkpoints` |
| `SPARK_MASTER` | `local[*]` (`local[2]` no Compose) | Master do Spark |

Os serviços do Compose têm limites de CPU e memória (veja `docker-compose.yml`) para que o stack caiba em um laptop. Para uma execução local leve: `KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 docker compose up -d --build kafka generator normalizer streaming-aggregator`.

## Estado de usuário para país (ADR 0008)

Só o `init` traz o país, mas compras e partidas precisam ser contadas por país. `CountryEnricher` mantém um estado `user-id -> country` no Spark (`flatMapGroupsWithState`, com checkpoint) e dá a toda compra e a todo jogador de partida o país do seu usuário.

| Regra | Comportamento |
|-------|---------------|
| `init` repetido | O `init` mais recente prevalece (os eventos são tratados na ordem do tempo do evento dentro de um batch) |
| Expiração | O estado expira 24 h (configurável) depois do **último `init`**; compras e partidas não o estendem |
| Usuário sem estado | A compra ou partida continua sendo emitida, sem país; conta nas métricas globais e em nenhuma métrica por país. Nenhum país substituto é inventado |
| Primeira inicialização | O job lê o Kafka a partir do offset mais antigo, então o estado é reconstruído a partir dos eventos `init` ainda retidos |
| Reinício | O estado vem do checkpoint; eventos já processados não são processados de novo |

Uma partida produz uma linha por jogador, todas com a mesma chave de partida, para que a agregação possa contá-la uma vez para o país de cada jogador e uma vez quando os dois são do mesmo país.

## Notas de design

- As regras ficam em `CountryTracker`, que não usa o Spark, então têm testes unitários diretos. `CountryEnricher` é a camada fina do Spark.
- A expiração é um timeout em tempo de processamento, definido a partir da expiração guardada com `setTimeoutDuration` (um teste unitário pegou que `setTimeoutTimestamp` só vale para timeouts em tempo de evento).
- Com um timeout em tempo de processamento o Spark sempre agenda mais um micro-batch, então `Trigger.AvailableNow` nunca termina; os testes rodam a consulta com um trigger periódico e a param.
- Eventos de um usuário no mesmo milissegundo são tratados com o `init` primeiro, então uma compra ou partida nunca recebe um país que dependa da ordem de chegada.
- Uma agregação por janela pode vir depois dessa função de estado em modo append; isso foi verificado com um protótipo descartável antes de o design ser fixado.

## Testes

```sh
mvn verify -pl streaming-aggregator -am    # testes unitários, depois testes de integração contra um Kafka real
```
