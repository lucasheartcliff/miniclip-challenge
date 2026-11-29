# normalizer

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** desenvolvedores, operadores · **Responde:** como funciona a etapa de qualidade de dados, como configurá-la e como estender suas regras

Componente de qualidade de dados, uma aplicação Kafka Streams. Ele lê `game-events`, aplica as regras (abaixo) e escreve cada evento em exatamente um tópico:

| Tópico | Conteúdo |
|--------|----------|
| `game-events-clean` | O evento depois de todas as regras aplicadas |
| `game-events-unknown` | O evento **sem alteração**, com um header `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `malformed` (bytes que não são JSON) ou `processing-error` (um erro inesperado durante o processamento; o evento é mantido para que um registro ruim não pare a aplicação) |

Os valores são lidos como bytes brutos, então um payload que não é JSON é roteado como `malformed` e nunca para a aplicação. O processamento é exactly-once (`exactly_once_v2`), então um reinício não duplica eventos. A chave Kafka é mantida.

## Serviço

```sh
docker compose up -d --build kafka generator normalizer
docker compose logs -f normalizer     # linhas JSON; "progress" traz os contadores clean e unknown.<reason>
```

| Variável de ambiente | Padrão | Significado |
|----------------------|--------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` no Compose) | Endereço do Kafka |
| `NORMALIZER_RAW_TOPIC` / `_CLEAN_TOPIC` / `_UNKNOWN_TOPIC` | os três nomes acima | Tópicos |
| `NORMALIZER_STREAM_THREADS` | 6 | Stream threads; no máximo uma por partição é útil |
| `NORMALIZER_RULES_FILE` | não definida: o `quality-rules.json` entregue | Um arquivo de regras que substitui as regras entregues |
| `NORMALIZER_MAPPINGS_DIR` | não definida: os mapeamentos entregues | Um diretório cujos arquivos `<name>.csv` adicionam um mapeamento ou substituem o entregue de mesmo nome |

### Regras e mapeamentos no deploy

As regras e os mapeamentos podem ser mudados sem reconstruir a imagem ([ADR 0026](../docs/adr/0026-rules-and-mappings-mounted-at-deploy-time.pt-BR.md)):

```sh
mkdir -p config/normalizer/mappings
cp normalizer/src/main/resources/quality-rules.json config/normalizer/   # depois edite-o
cp normalizer/src/main/resources/mappings/countries.csv config/normalizer/mappings/   # opcional
docker compose -f docker-compose.yml -f compose.custom-rules.yml up -d --build normalizer
```

Os arquivos são lidos uma vez na inicialização, então reinicie o normalizer depois de uma mudança; a mudança vale para os eventos processados depois do reinício. Um arquivo ausente, uma regra ou mapeamento inválido, um mapeamento que ninguém fornece ou regras que quebram o contrato com os jobs Spark (veja abaixo) param o serviço com uma mensagem. A linha de log `starting` diz de onde vieram as regras e os mapeamentos (`image` ou o caminho).

Medido no Compose com o generator a 5000 eventos/s: 347.955 eventos entrando, 347.955 em `game-events-clean`, lag de consumidor 0.

## Regras

As regras ficam em [`quality-rules.json`](src/main/resources/quality-rules.json) e rodam na ordem do arquivo:

```json
{ "field": "platform", "events": ["init"], "transformation": "uppercase", "new-field": false },
{ "field": "country", "events": ["init"], "transformation": "map-id", "mapping": "countries",
  "new-field": true, "target": "country_name" }
```

| Chave | Significado |
|-------|-------------|
| `input` | Opcional. `field` (padrão): a transformação recebe o valor de `field`. `event`: ela recebe uma cópia do evento inteiro e a regra não pode ter `field` e precisa ter `new-field: true` ([ADR 0027](../docs/adr/0027-event-level-transformations.pt-BR.md)) |
| `field` | Caminho do campo a ler; pontos alcançam campos aninhados (`user-a-postmatch-info.platform`). Obrigatório, a menos que `input` seja `event` |
| `transformation` | Nome de uma transformação registrada |
| `new-field` | Obrigatório. `false`: o resultado sobrescreve `field`. `true`: o resultado vai para `target` e `field` é mantido |
| `target` | Nome (caminho) do campo novo; obrigatório quando `new-field` é true, proibido quando é false, precisa ser diferente de `field` |
| `events` | Lista opcional de valores de `event-type` aos quais a regra se aplica (`init`, `match`, `in-app-purchase`); todos os tipos quando ausente |
| `mapping` | Nome do mapeamento que uma regra `map-id` usa |

Uma regra cujo campo está ausente, ou cuja lista `events` não cita o tipo do evento, é pulada (as informações pós-partida do segundo jogador são opcionais). Uma regra `new-field` nunca sobrescreve: se o destino dela já existe, o evento é `Unknown(target-exists)`. A primeira regra que não pode ser aplicada para o evento, que então é informado como `Unknown(reason)` com `unmapped-id`, `invalid-value` ou `target-exists`; quem chamou mantém o evento original. Um evento limpo é um objeto novo. Regras inválidas (`new-field` ausente, um `target` que o contradiz, uma lista `events` vazia ou um tipo de evento desconhecido) falham quando as regras são carregadas ([ADR 0025](../docs/adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)).

| Transformação | Faz |
|---------------|-----|
| `uppercase` | Coloca o texto em maiúsculas (locale fixo, então `i` nunca vira uma maiúscula com ponto) |
| `map-id` | Troca um id pelo seu nome vindo de um mapeamento; um id sem entrada é `unmapped-id` |
| `to-text` | Transforma uma string ou um inteiro em string (`42` e `"42"` viram o mesmo usuário) |

## Verificação na inicialização contra os jobs Spark

Os jobs Spark leem alguns campos de um evento limpo pelo nome (`CleanEventContract` em `common`: por exemplo `country_name` e `platform` de um `init`, `user-a` e `user-b` de uma `match`). Antes de iniciar, o normalizer limpa uma amostra válida de cada tipo de evento ([`contract-samples.json`](src/main/resources/contract-samples.json)) com as regras carregadas e verifica o resultado contra esse contrato. Uma regra que renomeia ou remove um desses campos, deixa um deles com o tipo errado (por exemplo um `user-id` inteiro) ou rejeita uma amostra válida para o serviço com uma mensagem que nomeia cada problema:

```
The rules break the clean-event contract the Spark jobs rely on: init: missing country_name
```

## Como estender

- **Uma regra para um campo novo**: adicione uma entrada em `quality-rules.json`. Sem código.
- **Uma transformação nova**: implemente `Transformation` e registre-a pelo nome, em uma linha:

```java
registry.register("trim", spec -> value -> new TransformationResult.Success(TextNode.valueOf(value.asText().trim())));
```

- **Um campo novo calculado a partir do evento inteiro** (vários campos, ou campos escritos por regras anteriores): implemente `EventTransformation`, registre-a com `registerEventLevel` e adicione uma regra com `"input": "event"`. Essa regra precisa escrever um campo novo e recebe uma cópia do evento, então não consegue mudar outros campos:

```java
registry.registerEventLevel("big-gold-purchase", spec -> event ->
    new TransformationResult.Success(BooleanNode.valueOf(
        event.path("purchase_value").asDouble() >= 20
            && event.path("product-id").asText().endsWith("-gold"))));
```

```json
{ "input": "event", "events": ["in-app-purchase"], "transformation": "big-gold-purchase",
  "new-field": true, "target": "big_gold_purchase" }
```

- **Regras escritas em código**: `Normalizer.of(List<RuleSpec>, registry)` faz as mesmas verificações de um arquivo de regras.

Uma regra que cita uma transformação ou um mapeamento desconhecido, ou uma transformação do tipo errado para o seu `input`, falha quando as regras são carregadas, não durante a execução. Uma transformação nova de qualquer tipo é código, então é registrada em `TransformationRegistry.standard` e vai junto com a imagem; regras montadas no deploy podem usá-la.

## Mapeamento de países

[`mappings/countries.csv`](src/main/resources/mappings/countries.csv) mapeia os 249 códigos ISO 3166-1 alpha-2 para nomes em inglês em maiúsculas (`BR` -> `BRAZIL`). Ele foi gerado uma vez a partir da lista do JDK e é só dado: corrija um nome editando o CSV. Um teste verifica que todo código ISO está presente, sem duplicatas.

## Rodar os testes

```sh
mvn verify -pl common,normalizer
```
