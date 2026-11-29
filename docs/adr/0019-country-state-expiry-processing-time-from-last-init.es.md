# ADR 0019: La expiración del estado de país usa un timeout en tiempo de procesamiento contado desde el último `init`

[English](0019-country-state-expiry-processing-time-from-last-init.md) · [Português](0019-country-state-expiry-processing-time-from-last-init.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #11, #13

## Contexto

El ADR 0008 le da un TTL al estado de usuario a país. El estado vive en Spark (`flatMapGroupsWithState`), y Spark ofrece dos tipos de timeout: tiempo de procesamiento y tiempo de evento.

## Decisión

El estado de un usuario expira `STREAMING_STATE_TTL_HOURS` (24 por defecto) después del último `init`, medido en tiempo de procesamiento. Las compras y las partidas no lo extienden. `CountryTracker` guarda el instante de expiración e ignora un estado cuya expiración ya pasó; `CountryEnricher` fija el timeout con `setTimeoutDuration` en el tiempo que falta hasta ese instante y elimina el estado cuando el timeout se dispara. Un `init` reemplaza el estado y reinicia la cuenta.

## Consecuencias

- El uso de memoria está acotado: los usuarios que dejan de enviar `init` se olvidan después del TTL.
- Como el reloj es el de procesamiento, reprocesar eventos antiguos (por ejemplo, en el primer arranque, que lee Kafka desde el offset más antiguo) da a cada `init` reprocesado un TTL nuevo desde el momento del procesamiento, no desde el tiempo del evento. Los resultados de las ventanas en tiempo de evento no se ven afectados.
- La suite E2E y las pruebas de integración pueden usar eventos de cualquier fecha, porque el TTL no depende del tiempo del evento.
- Con un timeout en tiempo de procesamiento Spark siempre programa un micro-batch más, así que `Trigger.AvailableNow` nunca termina; las pruebas usan un trigger periódico y detienen la consulta.

## Alternativas consideradas

- Timeout en tiempo de evento: determinista en los reprocesamientos, pero necesita el watermark del operador con estado, y un usuario tranquilo nunca expiraría mientras el stream estuviera inactivo. `setTimeoutTimestamp` solo vale para este tipo.
- Extender el TTL con cada evento del usuario (expiración deslizante): mantiene para siempre a los usuarios activos, y un usuario que nunca vuelve a enviar `init` conservaría un país desactualizado.
- Sin TTL: estado sin límite.
