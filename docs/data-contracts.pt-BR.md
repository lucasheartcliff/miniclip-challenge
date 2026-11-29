# Contratos de dados

[English](data-contracts.md) · **Português** · [Español](data-contracts.es.md)

> **Para:** desenvolvedores, quem consome as saídas · **Responde:** cada campo de cada evento e cada coluna de cada saída, com seu tipo e significado, em cada etapa do pipeline

O comportamento em pontos em aberto, como quais usuários contam como distintos ou de onde vem o país de uma compra, é responsabilidade de [`assumptions.pt-BR.md`](assumptions.pt-BR.md). Este documento é dono dos formatos.

## Eventos brutos (`game-events`)

JSON, um evento por mensagem Kafka, chave = o id do usuário (`user-a` em uma partida). Os schemas são os do desafio, em [`../challenge/schemas/`](../challenge/schemas/), e nunca são editados. `time` é epoch em milissegundos, UTC.

### `init`

| Campo | Tipo | Restrições |
|-------|------|------------|
| `event-type` | string | `"init"` |
| `time` | integer | ≥ 0 |
| `user-id` | string ou integer | 1–50 caracteres, ou um inteiro ≥ 0 |
| `country` | string | 1–100 caracteres; espera-se um código ISO 3166-1 alpha-2 em maiúsculas ([ADR 0009](adr/0009-iso-alpha2-country-codes.pt-BR.md)) |
| `platform` | string | 1–100 caracteres |

### `match`

| Campo | Tipo | Restrições |
|-------|------|------------|
| `event-type` | string | `"match"` |
| `time` | integer | ≥ 0 |
| `user-a`, `user-b` | string | 1–50 caracteres |
| `user-a-postmatch-info` | object | obrigatório; veja abaixo |
| `user-b-postmatch-info` | object | opcional; mesmos campos |
| `winner` | string | 1–50 caracteres |
| `game-tier` | integer | 1 a 5 (o schema declara `minimum` duas vezes, lido como `minimum: 1`, `maximum: 5`) |
| `duration` | integer | ≥ 0 |

Informações pós-partida: `coin-balance-after-match` (inteiro ≥ 0), `level-after-match` (inteiro ≥ 0), `device` (string, 1–200), `platform` (string, 1–10).

### `in-app-purchase`

| Campo | Tipo | Restrições |
|-------|------|------------|
| `event-type` | string | `"in-app-purchase"` |
| `time` | integer | ≥ 0 |
| `purchase_value` | number | ≥ 0; uma moeda |
| `user-id` | string ou integer | como em `init` |
| `product-id` | string | 1–100 caracteres |

Campos extras não são permitidos (`additionalProperties: false`): um evento com um campo desconhecido é `schema-invalid`.

## Eventos limpos (`game-events-clean`)

O evento bruto depois das regras de qualidade em [`../normalizer/src/main/resources/quality-rules.json`](../normalizer/src/main/resources/quality-rules.json). Mesma chave. Todos os outros campos são copiados sem alteração.

| Mudança | Tipos de evento | Regra | Exemplo |
|---------|-----------------|-------|---------|
| `platform` em maiúsculas (sobrescrito) | `init` | `uppercase`, `new-field: false` | `"android"` → `"ANDROID"` |
| `user-a-postmatch-info.platform`, `user-b-postmatch-info.platform` em maiúsculas | `match` | `uppercase`, `new-field: false` | `"ios"` → `"IOS"` |
| `country_name` **adicionado**, `country` mantido | `init` | `map-id` com `countries.csv`, `new-field: true` | `"BR"` → `country_name: "BRAZIL"` |
| `user-id` convertido em texto (sobrescrito) | `init`, `in-app-purchase` | `to-text`, `new-field: false` | `42` → `"42"` |

### Campos que os jobs Spark leem

O `CleanEventContract` em `common` os lista. O normalizer se recusa a iniciar quando suas regras removeriam um deles, o renomeariam ou o deixariam com o tipo errado ([`../normalizer/README.pt-BR.md`](../normalizer/README.pt-BR.md)).

| Tipo de evento | Campo | Tipo JSON | Lido por |
|----------------|-------|-----------|----------|
| todos | `event-type` | texto | os dois jobs |
| todos | `time` | número | os dois jobs |
| `init` | `user-id` | texto | os dois jobs |
| `init` | `country_name` | texto | os dois jobs (estado de país, linhas diárias) |
| `init` | `platform` | texto | job batch |
| `match` | `user-a`, `user-b` | texto | job de streaming |
| `in-app-purchase` | `user-id` | texto | job de streaming |
| `in-app-purchase` | `purchase_value` | número | job de streaming, lido como `DECIMAL(28,18)` por valor |

## Eventos unknown (`game-events-unknown`)

Os **bytes originais** da mensagem bruta, sem alteração, com a mesma chave e um header Kafka `reason`:

| `reason` | Significado |
|----------|-------------|
| `malformed` | Os bytes não são JSON |
| `schema-invalid` | JSON válido que não bate com o schema do seu `event-type` (ou tem um `event-type` desconhecido) |
| `unmapped-id` | Uma regra `map-id` não encontrou entrada, por exemplo um código de país desconhecido |
| `invalid-value` | Uma regra encontrou um valor que não consegue transformar, por exemplo um número onde é exigido texto |
| `target-exists` | O destino de uma regra `new-field` já existe no evento; nada é sobrescrito |
| `processing-error` | Uma exceção inesperada ao rotear o evento; capturada para que um registro não pare o serviço |

Nada neste tópico faz parte de nenhum relatório ([ADR 0005](adr/0005-invalid-events-to-unknown-topic.pt-BR.md)).

## Saídas (Parquet)

Todas no volume Docker `parquet-output`, montado em `/data/output` nos containers dos jobs. Arquivos Parquet simples, sem camada de consulta. Quem conta em cada métrica está definido em [`assumptions.pt-BR.md`](assumptions.pt-BR.md#usuários-distintos-q7-q8).

### `daily/` (job batch)

Particionado por `day` (`daily/day=YYYY-MM-DD/`). Uma linha por dia, país e plataforma que tiveram eventos `init`. Uma execução substitui só a partição do seu dia.

| Coluna | Tipo | Significado |
|--------|------|-------------|
| `day` | date (coluna de partição) | O dia UTC |
| `country_name` | string | Nome do país vindo do `init` limpo (`BRAZIL`) |
| `platform` | string | Plataforma em maiúsculas vinda do `init` limpo (`ANDROID`) |
| `distinct_users` | long | `user-id`s distintos com um `init` naquele dia, país e plataforma |

### `minute_global/` (job de streaming)

Uma linha por minuto que teve eventos. Uma linha é escrita uma vez, depois que o watermark passa do fim do seu minuto, e é final.

| Coluna | Tipo | Significado |
|--------|------|-------------|
| `minute` | timestamp | Início do minuto (tempo do evento, UTC) |
| `purchases` | long | Número de eventos `in-app-purchase` |
| `revenue` | decimal(38,18) | Soma exata de `purchase_value`; nunca arredondada ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.pt-BR.md)) |
| `distinct_users` | long | Usuários distintos em `init`, `in-app-purchase` e nos dois jogadores de `match` |

### `minute_by_country/` (job de streaming)

Uma linha por minuto e país com atividade de usuários cujo país é conhecido. O país de um usuário vem do seu último `init`.

| Coluna | Tipo | Significado |
|--------|------|-------------|
| `minute` | timestamp | Início do minuto (tempo do evento, UTC) |
| `country_name` | string | País do usuário que comprou ou jogou |
| `revenue` | decimal(38,18) | Soma exata das compras dos usuários daquele país |
| `matches` | long | Partidas com pelo menos um jogador daquele país; uma partida entre dois países conta uma vez para cada |

Eventos mais atrasados que o watermark ficam fora dos dois datasets por minuto e são contados nos logs do job (`droppedAsLate`).
