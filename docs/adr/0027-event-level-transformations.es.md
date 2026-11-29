# ADR 0027: Transformaciones que calculan un campo nuevo a partir del evento completo

[English](0027-event-level-transformations.md) · [Português](0027-event-level-transformations.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #35
- Se basa en: [ADR 0004](0004-declarative-quality-rules.es.md), [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.es.md)

## Contexto

Una `Transformation` recibe el valor de un campo. Un campo nuevo, por lo tanto, solo se podía derivar de un campo. Dos tipos de campo eran imposibles: uno calculado a partir de varios campos (por ejemplo, "una compra de 20 o más de un producto gold" a partir de `purchase_value` y `product-id`) y uno calculado a partir de los campos que escribieron reglas anteriores. Además, las reglas solo se podían construir desde JSON. Son las brechas G3 y G4 de `docs/gap-analysis-normalizer.html`.

## Decisión

- **Una segunda interfaz, `EventTransformation`.** Recibe una copia del evento completo, tal como lo dejaron las reglas anteriores, y devuelve el valor del campo nuevo o un fallo. Se registra con `TransformationRegistry.registerEventLevel(name, factory)`. Las transformaciones de campo y de evento comparten un único conjunto de nombres.
- **Una regla la usa con `"input": "event"`.** Esa regla:
  - no nombra ningún `field`;
  - debe tener `new-field: true` y un `target`, porque no tiene campo de origen que sobrescribir;
  - se puede limitar con `events`;
  - sigue la misma protección que las demás reglas de campo nuevo (`target-exists`).
- **Las reglas usan `"input": "field"` por defecto**, el comportamiento hasta ahora.
- **La entrada debe coincidir con la transformación.** Una regla de campo no puede nombrar una transformación de evento, y una regla de evento no puede nombrar una transformación de campo.
- **Toda incompatibilidad se detecta al cargar las reglas:** un `input` desconocido, una regla de evento con `field`, una regla de evento sin `new-field: true`, una regla de campo sin `field` o una transformación del tipo equivocado.
- **La transformación recibe una copia del evento**, para que una implementación con errores no pueda cambiar otros campos aparte de su destino.
- **`Normalizer.of(List<RuleSpec>, registry)` construye reglas en código.** Hace las mismas comprobaciones que las reglas leídas de un archivo, que ahora pasan por él.
- **No se entrega ninguna transformación de evento.** Las reglas del desafío no necesitan ninguna.

## Consecuencias

- Se puede agregar cualquier campo que se pueda derivar de un evento. Hace falta una clase, una llamada a `registerEventLevel` y una regla.
- Una transformación de evento es código, así que se entrega con la imagen. Las reglas montadas en el despliegue (ADR 0026) pueden usar las transformaciones de evento que registra la imagen, pero no pueden definir otras nuevas (brecha G2, aceptada).
- Copiar el evento cuesta una pequeña asignación por regla de evento y por evento. No se copia nada cuando no existe esa regla, que es el caso de las reglas entregadas.
- El formato de las reglas gana una clave opcional, así que los archivos de reglas existentes siguen funcionando.

## Alternativas consideradas

- **Darle a `Transformation` un segundo parámetro, opcional, con el evento.** Rechazado: mezclaría los dos tipos de regla, y una regla de campo podría leer otros campos sin decirlo.
- **Un lenguaje de expresiones en el archivo de reglas** (por ejemplo `purchase_value >= 20 && ...`). Rechazado por el mismo motivo que en el ADR 0004: una superficie grande de mantenimiento y de seguridad para este alcance.
- **Transformaciones configurables desde JSON** (un mapa `params` genérico, integradas como `constant` o `concat`). No hace falta ahora; el dueño del proyecto eligió la interfaz solo en código.
