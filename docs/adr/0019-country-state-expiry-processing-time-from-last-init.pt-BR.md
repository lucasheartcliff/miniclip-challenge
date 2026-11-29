# ADR 0019: A expiração do estado de país usa um timeout em tempo de processamento contado a partir do último `init`

[English](0019-country-state-expiry-processing-time-from-last-init.md) · **Português** · [Español](0019-country-state-expiry-processing-time-from-last-init.es.md)

- Status: aceito
- Issue: #11, #13

## Contexto

O ADR 0008 dá um TTL ao estado de usuário para país. O estado vive no Spark (`flatMapGroupsWithState`), e o Spark oferece dois tipos de timeout: tempo de processamento e tempo de evento.

## Decisão

O estado de um usuário expira `STREAMING_STATE_TTL_HOURS` (padrão 24) depois do último `init`, medido em tempo de processamento. Compras e partidas não o estendem. `CountryTracker` guarda o instante de expiração e ignora um estado cuja expiração já passou; `CountryEnricher` define o timeout com `setTimeoutDuration` para o tempo que falta até esse instante e remove o estado quando o timeout dispara. Um `init` substitui o estado e reinicia a contagem.

## Consequências

- O uso de memória é limitado: usuários que param de enviar `init` são esquecidos depois do TTL.
- Como o relógio é o de processamento, reprocessar eventos antigos (por exemplo, na primeira inicialização, que lê o Kafka a partir do offset mais antigo) dá a cada `init` reprocessado um TTL novo a partir do momento do processamento, não do tempo do evento. Os resultados das janelas em tempo de evento não são afetados.
- A suíte E2E e os testes de integração podem usar eventos de qualquer data, porque o TTL não depende do tempo do evento.
- Com um timeout em tempo de processamento o Spark sempre agenda mais um micro-batch, então `Trigger.AvailableNow` nunca termina; os testes usam um trigger periódico e param a consulta.

## Alternativas consideradas

- Timeout em tempo de evento: determinístico em reprocessamentos, mas precisa do watermark do operador com estado, e um usuário quieto nunca expiraria enquanto o stream estivesse parado. `setTimeoutTimestamp` só vale para esse tipo.
- Estender o TTL a cada evento do usuário (expiração deslizante): mantém usuários ativos para sempre, e um usuário que nunca mais envia `init` manteria um país desatualizado.
- Sem TTL: estado ilimitado.
