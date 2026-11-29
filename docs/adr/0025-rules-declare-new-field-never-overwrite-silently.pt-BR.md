# ADR 0025: Toda regra declara se escreve um campo novo; um campo novo nunca sobrescreve

[English](0025-rules-declare-new-field-never-overwrite-silently.md) · **Português** · [Español](0025-rules-declare-new-field-never-overwrite-silently.es.md)

- Status: aceito
- Issue: #31
- Altera: [ADR 0004](0004-declarative-quality-rules.pt-BR.md)

## Contexto

O REQ-SP-3 pede uma transformação que mapeie um id para um nome (`country` para `country_name`), e o REQ-SP-4 pede que outros campos e transformações possam ser adicionados. Até agora uma regra decidia implicitamente para onde ia o resultado: sem `target` ela sobrescrevia seu campo, com `target` escrevia um novo. Nada impedia que `target` fosse o próprio campo, e uma regra não podia ser limitada a um tipo de evento, então "adicionar um campo para um dado evento" só funcionava porque os três tipos de evento não compartilham nomes de campo. O dono do projeto definiu a regra: cada regra precisa dizer explicitamente se cria um campo adicional; se cria, a regra nomeia o campo novo e o valor original é mantido; se não cria, ela sobrescreve.

## Decisão

- Toda regra em `quality-rules.json` tem um `new-field` obrigatório (true ou false).
  - `new-field: false`: o resultado sobrescreve `field`; `target` é proibido.
  - `new-field: true`: `target` é obrigatório e precisa ser diferente de `field`; o campo original é mantido.
- Uma regra `new-field` nunca sobrescreve. Quando o destino dela já existe no evento (enviado pela origem ou escrito por uma regra anterior), o evento vai sem alteração para `game-events-unknown` com `reason: target-exists`.
- Uma regra pode listar `events` (valores de `event-type`: `init`, `match`, `in-app-purchase`). Sem a lista, ela se aplica a todos os tipos de evento.
- Tudo isso é verificado quando as regras são carregadas (`RuleValidator`): um `new-field` ausente, um `target` contraditório, uma lista `events` vazia ou um tipo de evento desconhecido param o normalizer na inicialização.
- As regras entregues mantêm a mesma saída de antes: `platform`, o `platform` pós-partida e `user-id` sobrescrevem; `country` escreve `country_name`. Os jobs Spark não mudam.

## Consequências

- O que uma regra faz com o evento pode ser lido só pela regra.
- Um evento limpo não pode mais ser normalizado uma segunda vez com as mesmas regras: o `country_name` dele já existe, então ele é `target-exists`. O normalizer só lê o tópico bruto, então isso não acontece no pipeline; regras que só sobrescrevem continuam idempotentes.
- Os schemas oficiais proíbem campos extras no nível de cima (`additionalProperties: false`), então um evento bruto que já traz um destino no nível de cima é rejeitado antes, como `schema-invalid`. `target-exists` protege destinos aninhados, destinos escritos por duas regras e qualquer schema futuro que permita campos extras.
- Todo arquivo de regras precisa ser migrado (uma chave a mais por regra).

## Alternativas consideradas

- Manter `target` opcional com "ausente significa sobrescrever" (implícito; `target == field` continua possível).
- Proibir sobrescrever de vez, para que toda transformação escreva um campo novo. Rejeitado pelo dono do projeto em favor de uma escolha explícita por regra; também teria mudado os campos lidos pelos dois jobs Spark.
- Com um destino já existente, manter o valor recebido e pular a regra. Rejeitado: um valor errado vindo da origem passaria em silêncio.
