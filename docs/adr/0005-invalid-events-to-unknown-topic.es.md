# ADR 0005: Los eventos inválidos, sin mapeo y malformados van a un tópico estilo dead-letter

[English](0005-invalid-events-to-unknown-topic.md) · [Português](0005-invalid-events-to-unknown-topic.pt-BR.md) · **Español**

- Estado: aceptado (modificado: dos códigos de motivo más, issue #13)
- Issue: #9, #13

## Contexto

El reclutador dejó a criterio del candidato si los eventos inválidos se descartan, se registran en el log, se envían a una dead-letter o se reprocesan (REQ-CLR-2).

## Decisión

Un evento que no se puede limpiar por completo se envía **sin cambios** a `game-events-unknown` con un header de Kafka `reason`: `schema-invalid`, `unmapped-id`, `invalid-value`, `target-exists`, `processing-error` o `malformed`. `target-exists` es una regla declarada como escritora de un campo nuevo cuyo destino ya existe ([ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.es.md)). `malformed` es un payload que no es JSON: el valor se lee como bytes en bruto y lo interpreta el paso de enrutamiento, para que la aplicación siga funcionando. `invalid-value` es una regla que no se puede aplicar al valor que encontró (por ejemplo, un campo que debe ser texto pero no lo es). `processing-error` es una excepción inesperada al enrutar un evento: se captura para que un registro malo no detenga la aplicación (el mismo registro se volvería a leer en cada reinicio), y el evento se conserva sin cambios. Un evento va exactamente a uno de `clean` y `unknown`. Nada de `unknown` forma parte de ningún informe.

## Consecuencias

Nada se pierde en silencio y los eventos se pueden inspeccionar o reprocesar después de corregir un mapeo. Los informes quedan limpios. Quien opera debe vigilar el tópico `unknown`; se registra un contador en el log.

## Alternativas consideradas

Descartar (pierde datos, oculta bugs). Solo registrar en el log (no se puede reprocesar). Corregir automáticamente con un valor sustituto como `UNKNOWN` (contamina los informes).
