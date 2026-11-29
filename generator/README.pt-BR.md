# generator

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** desenvolvedores, operadores · **Responde:** o que o generator simula, como rodá-lo e configurá-lo

Simula o servidor do jogo 8ballpool e publica os eventos no Kafka. Roda como serviço próprio no Docker Compose.

## Como funciona

`GameSimulator.next()` devolve um `ScheduledEvent`: o evento e quanto esperar antes de enviá-lo. O `time` do evento é quando ele aconteceu (vindo do `Clock` injetado), então um evento atrasado chega tarde e mostra o efeito do watermark do streaming.

| Regra | Como é garantida |
|-------|------------------|
| O primeiro evento de um usuário é `init` | Compras e partidas só sorteiam usuários de um grupo preenchido pelos eventos `init` |
| O `init` é enviado antes de qualquer outro evento do usuário | O `init` nunca é atrasado; só compras e partidas podem atrasar |
| Uma partida é entre dois usuários diferentes | O segundo jogador é sorteado até ser diferente do primeiro |
| Os eventos validam contra `challenge/schemas/` | Verificado por um teste sobre 20.000 eventos |
| Mesma semente, mesmos eventos | Um único `Random` com a semente de `GeneratorConfig.seed` |

## Configurações (`GeneratorConfig`)

| Configuração | Padrão | Significado |
|--------------|--------|-------------|
| `seed` | 42 | Semente do gerador aleatório |
| `initShare` / `purchaseShare` | 0.10 / 0.15 | Parcela de `init` e de compras; o resto (0.75) são partidas |
| `reinitShare` | 0.20 | Parcela dos eventos `init` de usuários que já abriram o app |
| `missingSecondPlayerInfoShare` | 0.10 | Parcela das partidas sem `user-b-postmatch-info` |
| `maxUsers` | 100.000 | Tamanho do grupo de usuários |
| `countries` | 20 códigos | Códigos ISO 3166-1 alpha-2 (validados) |
| `platforms` | `android`, `ios` | Em minúsculas de propósito: o normalizer os coloca em maiúsculas |
| `late.*` | 3 % atrasados (5 a 90 s), 0,5 % muito atrasados (121 a 300 s) | Os atrasados chegam dentro do watermark padrão de 2 minutos e são corrigidos; os muito atrasados chegam além dele e são descartados |

Se o watermark mudar, ajuste as faixas de atraso para combinar. Configurações inválidas falham na construção com uma mensagem clara.

## Rodar os testes

```sh
mvn verify -pl common,generator
```

## Serviço

```sh
./setup.sh                      # define JAVA_VERSION no .env
mvn -B package -DskipTests      # constrói generator/target/generator-*.jar
docker compose up -d --build kafka generator
docker compose logs -f generator
```

Os logs são JSON, uma linha por evento de interesse; a cada 10 s uma linha `progress` traz os contadores `sent` e `failed`.

| Variável de ambiente | Padrão | Significado |
|----------------------|--------|-------------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` (`kafka:9092` no Compose) | Endereço do Kafka |
| `GENERATOR_TOPIC` | `game-events` | Tópico de destino, criado no primeiro uso |
| `GENERATOR_EVENTS_PER_SECOND` | 5000 | Taxa-alvo (ADR 0007) |
| `GENERATOR_SEED` | 42 | Semente da simulação |
| `GENERATOR_MAX_USERS` | 100000 | Tamanho do grupo de usuários |
| `GENERATOR_LATE_SHARE`, `GENERATOR_VERY_LATE_SHARE` | 0.03, 0.005 | Parcela de eventos atrasados e muito atrasados |

Como envia: o producer é idempotente (`acks=all`), agrupa (`linger.ms=5`, 64 KB) e comprime (`lz4`); a chave é o id do usuário (`user-a` em uma partida), então os eventos de um usuário ficam em uma partição, em ordem. Um evento atrasado é agendado e enviado depois pelo mesmo producer; no desligamento, os eventos atrasados que ainda esperam são enviados na hora, não descartados. Na inicialização o serviço espera o Kafka com backoff exponencial (0,5 s dobrando até 10 s, 60 tentativas), então pode iniciar antes do broker. O laço de taxa envia em ticks de 10 ms, então 5000 eventos/s são 50 eventos por tick.

## Testes

```sh
mvn verify -pl common,generator      # testes unitários, depois testes de integração contra um Kafka real (precisa de Docker)
```
