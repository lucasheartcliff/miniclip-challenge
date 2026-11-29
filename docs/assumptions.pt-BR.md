# Premissas e comportamento

[English](assumptions.md) · **Português** · [Español](assumptions.es.md)

> **Para:** avaliadores, desenvolvedores · **Responde:** como o pipeline se comporta onde o enunciado do desafio está em aberto (`Q*`)

O enunciado do desafio deixa vários pontos em aberto. Este documento registra como o pipeline se comporta em cada um deles. Cada decisão abaixo é uma premissa de trabalho que também foi enviada ao recrutador como pergunta (`Q1`–`Q15`); se uma resposta mudar uma delas, atualize a entrada aqui no mesmo commit do código.

## O pipeline num relance

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (diário)        --> Parquet
                                                           |                         \--> Spark streaming (por minuto) --> Parquet
                                                           \--> game-events-unknown (inspeção / reprocessamento)
```

Os dois jobs Spark leem só `game-events-clean`. Nada depois disso lê o tópico bruto.

## País de uma compra ou de uma partida (Q1, Q2, Q3)

| Tema | Comportamento |
|------|---------------|
| Origem do país | Só o `init` traz `country`. O job de streaming mantém um estado `user-id -> country` construído a partir dos eventos `init` e o usa para compras e partidas. |
| Vida do estado | O estado tem checkpoint em disco e expira depois de um TTL (padrão 24 h, configurável), contado em tempo de processamento a partir do último `init` do usuário; compras e partidas não o estendem (ADR 0019). Um usuário cujo estado expirou fica sem país até o próximo `init`. |
| `init` repetido | O `init` mais recente de um usuário prevalece no estado. |
| Partida entre dois países | A partida conta uma vez para o país de cada jogador. Uma partida entre dois jogadores do mesmo país conta uma vez para esse país. A soma entre países pode, portanto, passar do número de partidas. |
| Usuário sem país conhecido | Compras e partidas continuam contando nas métricas globais e ficam de fora das métricas por país. Nenhum país substituto (como `UNKNOWN`) aparece em um relatório. |
| Ids de país | O generator emite códigos ISO 3166-1 alpha-2 como strings de 2 letras maiúsculas (por exemplo `"BR"`). O normalizer os mapeia para nomes em inglês em maiúsculas (`BRAZIL`) com um arquivo de mapeamento que vem no repositório. |

## Schema do evento limpo (qualidade de dados)

O normalizer transforma um evento bruto em um evento limpo e o escreve em `game-events-clean`:

| Campo bruto | Resultado limpo |
|-------------|-----------------|
| `platform: "android"` | `platform: "ANDROID"` (em maiúsculas) |
| `country: "BR"` | `country` mantido, `country_name: "BRAZIL"` adicionado |
| `user-id: 42` (inteiro) | `user-id: "42"` (sempre uma string, então `42` e `"42"` são o mesmo usuário) |

As regras são declarativas: uma regra nomeia um campo, uma transformação, se escreve um campo novo (`new-field`, obrigatório) e, se sim, o nome desse campo (`target`); ela pode ser limitada a alguns tipos de evento (`events`). Uma regra que escreve um campo novo mantém o original e nunca sobrescreve um campo existente ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)). Uma transformação nova é uma classe mais uma entrada no registro, e uma regra para um campo novo é só configuração.

## Eventos que não podem ser limpos (Q14)

| Caso | Comportamento |
|------|---------------|
| Evento que não valida contra o schema | Enviado sem alteração para `game-events-unknown` com o header Kafka `reason: schema-invalid`. |
| Id sem mapeamento (por exemplo, um id de país desconhecido) | Enviado sem alteração para `game-events-unknown` com `reason: unmapped-id`. Os códigos de país são comparados exatamente, então um `br` minúsculo também fica sem mapeamento; uma regra `uppercase` antes do `map-id`, em um arquivo de regras montado no deploy (ADR 0026), os aceita sem código. |
| Uma regra encontra um valor que não consegue tratar (por exemplo, um campo que deveria ser texto mas é um número) | Enviado sem alteração para `game-events-unknown` com `reason: invalid-value`. |
| Uma regra que escreve um campo novo encontra esse campo já presente no evento | Enviado sem alteração para `game-events-unknown` com `reason: target-exists`; nada é sobrescrito. |
| Bytes que não são JSON válido | O valor é lido como bytes brutos, então não para a aplicação Kafka Streams. Os bytes originais vão para `game-events-unknown` com `reason: malformed`. |
| Exceção inesperada ao rotear um evento | Capturada para que um registro ruim não pare a aplicação; o evento vai sem alteração para `game-events-unknown` com `reason: processing-error`. |

Um evento vai ou para `game-events-clean` ou para `game-events-unknown`, nunca para os dois. Os eventos em `game-events-unknown` nunca fazem parte de nenhum relatório.

## Tempo (Q6)

- `time` é epoch em milissegundos.
- Um "dia" é um dia UTC.
- As janelas usam o tempo do evento, nunca o relógio de processamento.

## Usuários distintos (Q7, Q8)

| Métrica | Quem conta |
|---------|------------|
| Por minuto | Contagem exata (`collect_set`, ADR 0017) de qualquer `user-id` visto em `init` ou `in-app-purchase`, mais `user-a` e `user-b` de toda `match`. `user-b` conta mesmo quando `user-b-postmatch-info` está ausente. |
| Batch diário | Usuários só de eventos `init`, porque só o `init` tem país e plataforma. A plataforma é `init.platform`, nunca a que está nas informações pós-partida. |
| Vários `init` em um dia | Um usuário é contado uma vez para cada combinação `(day, country_name, platform)` em que aparece, então as linhas podem se sobrepor e a soma delas pode passar do número de usuários distintos do dia. |

## Eventos atrasados e duplicados (Q5)

| Tema | Comportamento |
|------|---------------|
| Watermark | Atraso configurável para o job por minuto (padrão 2 minutos). Uma janela fecha quando o watermark passa por ela, então uma linha é final depois de emitida. Um valor maior aceita eventos mais atrasados, mas atrasa a saída de cada minuto na mesma medida. |
| Watermark por país | A consulta por país descarta os eventos de usuários sem país conhecido antes do watermark, então o watermark dela só avança com compras e partidas de usuários com país conhecido (ADR 0018). |
| Eventos além do watermark | Ficam fora da agregação e são contados em uma métrica que o job registra no log. |
| Duplicatas | Evitadas pelo processamento exactly-once: producer idempotente, `exactly_once_v2` no Kafka Streams e um sink de arquivos com checkpoint no Spark. Não há id de evento nos schemas, então não há deduplicação no Spark. |
| Chave da mensagem | A chave Kafka é o `user-id` (`user-a` em uma partida), então os eventos de um usuário ficam em uma partição e em ordem. |
| Generator | Atrasa cerca de 3 % dos eventos em 5 a 90 segundos (dentro do watermark padrão) e cerca de 0,5 % em mais de 2 minutos (além dele), para que a correção e o descarte fiquem visíveis. As taxas e as faixas de atraso são configuráveis; se o watermark mudar, ajuste as faixas de atraso para combinar. |

## Notas sobre os schemas (Q4, Q9, Q10)

- `match.json` declara `minimum` duas vezes em `game-tier`. Ele é lido como `minimum: 1` e `maximum: 5`.
- `purchase_value` é uma moeda só. A receita é somada como um decimal exato, `DECIMAL(38,18)`, nunca como número de ponto flutuante e nunca arredondada: os valores são mantidos como enviados e a camada de apresentação os arredonda e formata ([ADR 0024](adr/0024-revenue-kept-exactly-presentation-rounds.pt-BR.md)).
- Um usuário que nunca enviou `init` é aceito. Seus eventos contam nas métricas globais e não nas métricas por país.

## Saídas (Q4, Q11)

Os dois jobs escrevem arquivos Parquet em um volume Docker.

| Dataset | Granularidade | Colunas |
|---------|---------------|---------|
| Batch diário | dia, país, plataforma | `day`, `country_name`, `platform`, `distinct_users` |
| Por minuto, global | minuto | `minute`, `purchases`, `revenue`, `distinct_users` |
| Por minuto, por país | minuto, país | `minute`, `country_name`, `revenue`, `matches` |

| Tema | Comportamento |
|------|---------------|
| Reexecutar o batch | Sobrescreve a partição do dia que calcula (sobrescrita dinâmica de partição, ADR 0021), então uma reexecução nunca duplica linhas. |
| Minuto sem eventos | Nenhuma linha é escrita. Um minuto ausente significa nenhuma atividade. |
| Primeira inicialização do job de streaming | Lê a partir do offset mais antigo, o que reconstrói o estado de país a partir dos eventos `init` ainda retidos no Kafka. As inicializações seguintes retomam do checkpoint. |

## Escopo e volume da demo (Q12)

Os três níveis são entregues em Java 21 e sobem com um único `docker compose up`. O recrutador confirmou um volume-alvo de 5000+ eventos por segundo, então o generator usa por padrão 5000 eventos por segundo (configurável) e todos os componentes são dimensionados para isso (veja o [ADR 0007](adr/0007-target-volume-5000-events-per-second.pt-BR.md)).
