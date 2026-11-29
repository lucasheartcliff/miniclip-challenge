# common

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** desenvolvedores · **Responde:** o que o módulo compartilhado oferece aos outros módulos

Modelo de eventos, validação de schema e serialização JSON compartilhados por todos os módulos.

## O que oferece

| Classe | Finalidade |
|--------|------------|
| `event.GameEvent` (`InitEvent`, `MatchEvent`, `InAppPurchaseEvent`) | Records imutáveis para os três tipos de evento; o campo JSON `event-type` escolhe o record |
| `event.EventType` | Os três tipos, com o nome usado nas mensagens e o recurso do schema |
| `event.CleanEventContract` | Os campos de um evento limpo que os jobs Spark leem, por tipo de evento; o normalizer verifica suas regras contra ele na inicialização, e os schemas do Spark tiram dele os nomes dos campos |
| `json.EventJson` | Serializar e desserializar eventos; interpretar bytes brutos como uma árvore |
| `schema.EventSchemaValidator` | Validar um payload JSON contra os schemas do desafio e devolver as violações |

## Schemas

O validador lê os schemas de [`challenge/schemas/`](../challenge/schemas/); o Maven os empacota em `schemas/` no classpath, então não há cópia para manter sincronizada. Os schemas são JSON Schema draft-03, que as bibliotecas atuais não suportam, então o validador implementa as palavras-chave que eles usam (`type`, `enum`, `required`, `minimum`, `maximum`, `minLength`, `maxLength`, `properties`, `additionalProperties`).

`match.json` declara `minimum` duas vezes em `game-tier`. O carregador lê o segundo valor, o maior, como `maximum`, então o tier vai de 1 a 5 (veja [`docs/assumptions.md`](../docs/assumptions.pt-BR.md)).

## Uso

```java
EventSchemaValidator validator = EventSchemaValidator.fromClasspath();
ValidationResult result = validator.validate(EventJson.readTree(bytes));
if (result.isValid()) {
  GameEvent event = EventJson.fromJson(new String(bytes, StandardCharsets.UTF_8));
}
```

`user-id` é uma string no modelo; um inteiro no payload é aceito e lido como string.

## Rodar os testes

```sh
mvn verify -pl common
```

O relatório de cobertura fica em `common/target/site/jacoco/`.
