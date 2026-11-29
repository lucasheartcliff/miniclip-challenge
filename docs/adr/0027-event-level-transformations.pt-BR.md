# ADR 0027: Transformações que calculam um campo novo a partir do evento inteiro

[English](0027-event-level-transformations.md) · **Português** · [Español](0027-event-level-transformations.es.md)

- Status: aceito
- Issue: #35
- Parte de: [ADR 0004](0004-declarative-quality-rules.pt-BR.md), [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)

## Contexto

Uma `Transformation` recebe o valor de um campo. Um campo novo, portanto, só podia ser derivado de um campo. Dois tipos de campo eram impossíveis: um calculado a partir de vários campos (por exemplo, "uma compra de 20 ou mais de um produto gold" a partir de `purchase_value` e `product-id`) e um calculado a partir dos campos que regras anteriores escreveram. As regras também só podiam ser construídas a partir de JSON. Essas são as lacunas G3 e G4 de `docs/gap-analysis-normalizer.html`.

## Decisão

- **Uma segunda interface, `EventTransformation`.** Ela recebe uma cópia do evento inteiro, como as regras anteriores o deixaram, e devolve o valor do campo novo ou uma falha. É registrada com `TransformationRegistry.registerEventLevel(name, factory)`. As transformações de campo e de evento compartilham um único conjunto de nomes.
- **Uma regra a usa com `"input": "event"`.** Essa regra:
  - não nomeia nenhum `field`;
  - precisa ter `new-field: true` e um `target`, porque não tem campo de origem para sobrescrever;
  - pode ser limitada com `events`;
  - segue a mesma proteção das outras regras de campo novo (`target-exists`).
- **As regras usam `"input": "field"` por padrão**, o comportamento até agora.
- **A entrada precisa combinar com a transformação.** Uma regra de campo não pode citar uma transformação de evento, e uma regra de evento não pode citar uma transformação de campo.
- **Toda incompatibilidade é encontrada quando as regras são carregadas:** um `input` desconhecido, uma regra de evento com `field`, uma regra de evento sem `new-field: true`, uma regra de campo sem `field` ou uma transformação do tipo errado.
- **A transformação recebe uma cópia do evento**, para que uma implementação com bug não consiga mudar outros campos além do seu destino.
- **`Normalizer.of(List<RuleSpec>, registry)` constrói regras em código.** Ele faz as mesmas verificações das regras lidas de um arquivo, que agora passam por ele.
- **Nenhuma transformação de evento é entregue.** As regras do desafio não precisam de uma.

## Consequências

- Qualquer campo que possa ser derivado de um evento pode ser adicionado. Isso leva uma classe, uma chamada a `registerEventLevel` e uma regra.
- Uma transformação de evento é código, então é entregue com a imagem. Regras montadas no deploy (ADR 0026) podem usar as transformações de evento que a imagem registra, mas não podem definir novas (lacuna G2, aceita).
- Copiar o evento custa uma pequena alocação por regra de evento, por evento. Nada é copiado quando não existe essa regra, que é o caso das regras entregues.
- O formato das regras ganha uma chave opcional, então os arquivos de regras existentes continuam funcionando.

## Alternativas consideradas

- **Dar à `Transformation` um segundo parâmetro, opcional, com o evento.** Rejeitado: misturaria os dois tipos de regra, e uma regra de campo poderia ler outros campos sem dizer.
- **Uma linguagem de expressões no arquivo de regras** (por exemplo `purchase_value >= 20 && ...`). Rejeitado pelo mesmo motivo do ADR 0004: uma superfície grande de manutenção e de segurança para este escopo.
- **Transformações configuráveis por JSON** (um mapa `params` genérico, embutidas como `constant` ou `concat`). Não é necessário agora; o dono do projeto escolheu a interface só em código.
