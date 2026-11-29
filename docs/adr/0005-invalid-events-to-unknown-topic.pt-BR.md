# ADR 0005: Eventos inválidos, sem mapeamento e malformados vão para um tópico no estilo dead-letter

[English](0005-invalid-events-to-unknown-topic.md) · **Português** · [Español](0005-invalid-events-to-unknown-topic.es.md)

- Status: aceito (alterado: mais dois códigos de motivo, issue #13)
- Issue: #9, #13

## Contexto

O recrutador deixou a critério do candidato se eventos inválidos são descartados, registrados em log, enviados a uma dead-letter ou reprocessados (REQ-CLR-2).

## Decisão

Um evento que não pode ser limpo por completo é enviado **sem alteração** para `game-events-unknown` com um header Kafka `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `processing-error` ou `malformed`. `target-exists` é uma regra declarada como escrevendo um campo novo cujo destino já existe ([ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)). `malformed` é um payload que não é JSON: o valor é lido como bytes brutos e interpretado pela etapa de roteamento, para que a aplicação continue rodando. `invalid-value` é uma regra que não pode ser aplicada ao valor que encontrou (por exemplo, um campo que deveria ser texto mas não é). `processing-error` é uma exceção inesperada ao rotear um evento: ela é capturada para que um registro ruim não pare a aplicação (o mesmo registro seria lido de novo a cada reinício), e o evento é mantido sem alteração. Um evento vai para exatamente um entre `clean` e `unknown`. Nada em `unknown` entra em nenhum relatório.

## Consequências

Nada se perde em silêncio e os eventos podem ser inspecionados ou reprocessados depois que um mapeamento for corrigido. Os relatórios ficam limpos. Quem opera precisa acompanhar o tópico `unknown`; um contador é registrado no log.

## Alternativas consideradas

Descartar (perde dados, esconde bugs). Apenas registrar em log (não dá para reprocessar). Corrigir automaticamente com um valor substituto como `UNKNOWN` (polui os relatórios).
