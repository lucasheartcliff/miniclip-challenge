# Requisitos

[English](Requirements.md) · [Português](Requirements.pt-BR.md) · **Español**

> **Para:** evaluadores, desarrolladores · **Responde:** qué pide el enunciado del desafío, requisito por requisito (`REQ-*`), y qué aclaró el reclutador

Requisitos extraídos del enunciado del desafío (`challenge/DE Task.pdf`, 3 páginas, en inglés). Nada de esto es una interpretación: donde el enunciado queda abierto, ver [`docs/assumptions.es.md`](docs/assumptions.es.md).

Cada requisito tiene un id (`REQ-<area>-<n>`) para que el código, las pruebas y los PR puedan citarlo. La columna "Fuente" da la página del PDF.

La columna "Verificación" dice cómo se muestra que se cumple cada requisito, con los cuatro métodos habituales: **T** prueba (una prueba automatizada pasa), **I** inspección (leer el código o los documentos), **D** demostración (ejecutar el sistema y mirar el resultado, como en los videos de demostración), **A** análisis (una medición o un cálculo). La evidencia de cada uno (ids de prueba, decisiones, módulos, estado) está en [`docs/traceability.es.md`](docs/traceability.es.md).

## 1. Visión general (página 1)

| Id | Requisito | Fuente | Verificación |
|----|-----------|--------|--------------|
| REQ-GEN-1 | Construir un sistema que procese los eventos en tiempo real que envía el servidor del juego 8ballpool. | p.1 | T |
| REQ-GEN-2 | Sobre los eventos, el sistema crea transformaciones de calidad de datos y agregaciones en tiempo real. | p.1 | T |
| REQ-GEN-3 | Los datos que llegan a los informes ya deben estar limpios y agregados. | p.1 | T |
| REQ-GEN-4 | El objetivo es un sistema que implemente todo el pipeline (eventos -> calidad de datos -> agregaciones). | p.1 | T |

## 2. Eventos (página 1)

| Id | Evento | Requisito | Fuente | Verificación |
|----|--------|-----------|--------|--------------|
| REQ-EVT-1 | Init | Se dispara cuando el jugador abre la app 8ballpool. | p.1 | T |
| REQ-EVT-2 | Init | Es el primero de todos los eventos: cualquier otro evento solo se puede enviar después de él. | p.1 | T |
| REQ-EVT-3 | Match | Se dispara cuando dos jugadores juegan una partida uno contra otro. | p.1 | T |
| REQ-EVT-4 | Match | Se envía solo al final de la partida. | p.1 | T, I |
| REQ-EVT-5 | InAppPurchase | Se dispara cuando un jugador hace una compra. | p.1 | T |
| REQ-EVT-6 | Todos | El schema de los eventos debe seguir los schemas de la carpeta adjunta (`challenge/schemas/`). | p.1 | T |

## 3. Entrega y restricciones (página 1)

| Id | Requisito | Fuente | Verificación |
|----|-----------|--------|--------------|
| REQ-DEL-1 | La tarea debe ser autocontenida. Opciones sugeridas: correr en la máquina local; Docker Compose con imágenes ya construidas; una máquina virtual; u otra opción autocontenida a elección de quien desarrolla. | p.1 | T, D |
| REQ-DEL-2 | Todo el código debe estar comentado. | p.1 | I |
| REQ-DEL-3 | Todo el código debe estar disponible (entregado con la solución). | p.1 | I |
| REQ-DEL-4 | El lenguaje es libre. Se sugieren Java, Scala o Python. | p.1 | I |
| REQ-DEL-5 | Lo que no está especificado queda a criterio de quien desarrolla. | p.1 | I |
| REQ-DEL-6 | En caso de duda, contactar a los autores del desafío, que están disponibles para ayudar. | p.1 | I |

## 4. Nivel Beginner (página 2)

### 4.1 Kafka

| Id | Requisito | Fuente | Verificación |
|----|-----------|--------|--------------|
| REQ-B-K1 | Instalar Kafka (según las opciones autocontenidas de REQ-DEL-1). | p.2 | T, D |
| REQ-B-K2 | Crear eventos `match`, `init` y de compra dentro de la app en tiempo real. | p.2 | T |
| REQ-B-K3 | Enviar los eventos a un tópico. | p.2 | T |
| REQ-B-K4 | Kafka puede crear el tópico automáticamente; los valores por defecto bastan. | p.2 | T |

### 4.2 Agregador batch con Spark

| Id | Requisito | Fuente | Verificación |
|----|-----------|--------|--------------|
| REQ-B-S1 | Instalar Spark. Usando Java o Scala, el runtime embebido basta. | p.2 | T, I |
| REQ-B-S2 | Crear scripts de agregación en Spark. | p.2 | T |
| REQ-B-S3 | Datos agregados por día: el número de usuarios distintos en cada día, por país y plataforma. | p.2 | T, D |

## 5. Nivel Semi-Pro (página 2)

Kafka Streams - calidad de datos en tiempo real.

| Id | Requisito | Fuente | Verificación |
|----|-----------|--------|--------------|
| REQ-SP-1 | El componente tiene un conjunto de reglas para cambiar cada columna que necesita transformaciones de calidad de datos. | p.2 | T |
| REQ-SP-2 | Transformación exigida: pasar un campo a mayúsculas (por ejemplo `platform`). | p.2 | T |
| REQ-SP-3 | Transformación exigida: mapear el id de un campo a un nombre (por ejemplo `country_id` a `country_name`). | p.2 | T, D |
| REQ-SP-4 | El componente debe ser extensible: se pueden agregar otros campos y otras transformaciones. | p.2 | T |
| REQ-SP-5 | El código del componente debe ser genérico (consecuencia de REQ-SP-4). | p.2 | T, I |
| REQ-SP-6 | Sugerido: leer los datos de una cola de Kafka y enviarlos a otra cola de Kafka después de las transformaciones. | p.2 | T |

## 6. Nivel Pro (página 3)

Spark Streaming - agregador en tiempo real. Datos agregados por minuto: para cada minuto del día, calcular:

| Id | Requisito | Fuente | Verificación |
|----|-----------|--------|--------------|
| REQ-P-1 | Conteo de todas las compras. | p.3 | T |
| REQ-P-2 | Suma de todos los ingresos. | p.3 | T |
| REQ-P-3 | El número de usuarios distintos. | p.3 | T |
| REQ-P-4 | Ingresos por país. El campo de país ya debe tener aplicada la transformación antes de la agregación. | p.3 | T, D |
| REQ-P-5 | El número de partidas por país. El campo de país ya debe estar transformado. | p.3 | T, D |

## 7. Trazabilidad

Cada requisito de aquí, cada requisito funcional y no funcional del [PRD](docs/PRD.es.md) y cada decisión de la sección 10 está vinculado a sus decisiones, su código, sus pruebas y su estado en [`docs/traceability.es.md`](docs/traceability.es.md).

## 8. Aclaraciones del reclutador

Llegaron después del enunciado y forman parte de los requisitos.

| Id | Aclaración | Verificación |
|----|------------|--------------|
| REQ-CLR-1 | Completar los tres niveles depende de la comodidad del candidato. Este proyecto entrega los tres. | I |
| REQ-CLR-2 | El tratamiento de los eventos que violan los schemas o llegan más de una vez (descartar, registrar en el log, dead-letter, reprocesar) es decisión del candidato. | T, I |
| REQ-CLR-3 | El sistema está diseñado para 5000+ eventos por segundo. | T, A |
| REQ-CLR-4 | Las herramientas de IA están permitidas; el candidato debe decir cómo, dónde y en qué contexto se usaron (ver `docs/ai-usage.md`). | I |

## 9. Puntos que el enunciado deja abiertos

No son requisitos, pero afectan a cómo se cumplen los requisitos. Cada uno se resuelve en [`docs/assumptions.es.md`](docs/assumptions.es.md).

- De dónde sale el país de una compra o de una partida (en los schemas, solo `init` lo trae): relevante para REQ-P-4 y REQ-P-5.
- Qué formato tiene el "país" antes y después de la transformación de id -> nombre: relevante para REQ-SP-3, REQ-B-S3, REQ-P-4 y REQ-P-5.
- Tratamiento de los eventos tardíos y duplicados, zona horaria de un "día", y el formato y el lugar de salida de las agregaciones (el enunciado no dice dónde se guardan los resultados).
- Si el job batch lee el tópico en bruto o el limpio.

## 10. Decisiones del dueño del proyecto

Reglas que el dueño del proyecto fijó durante el trabajo y que no están en el enunciado. Son requisitos de esta solución, con el mismo peso que los de arriba; cada una se explica en la decisión a la que enlaza.

| Id | Decisión | Se explica en | Verificación |
|----|----------|---------------|--------------|
| D-1 | El `country` de un evento es un código ISO 3166-1 alpha-2; el normalizer lo mapea a un nombre en inglés en mayúsculas en `country_name` | [ADR 0009](docs/adr/0009-iso-alpha2-country-codes.es.md) | T |
| D-2 | Cada regla de calidad dice si crea un campo adicional; si no lo crea, sobrescribe su campo; si lo crea, nombra el campo nuevo y conserva el original | [ADR 0025](docs/adr/0025-rules-declare-new-field-never-overwrite-silently.es.md) | T |
| D-3 | Un campo nuevo nunca sobrescribe un valor existente | [ADR 0025](docs/adr/0025-rules-declare-new-field-never-overwrite-silently.es.md) | T |
| D-4 | Se pueden agregar campos solo para un tipo de evento dado | [ADR 0025](docs/adr/0025-rules-declare-new-field-never-overwrite-silently.es.md) | T |
| D-5 | Se pueden agregar campos de forma programática: reglas construidas en código, campos calculados a partir del evento completo y reglas cambiadas en el despliegue | [ADR 0026](docs/adr/0026-rules-and-mappings-mounted-at-deploy-time.es.md), [ADR 0027](docs/adr/0027-event-level-transformations.es.md) | T |
| D-6 | El watermark del job por minuto es configurable | [ADR 0010](docs/adr/0010-event-time-utc-configurable-watermark.es.md) | T |
| D-7 | Los valores de ingresos se guardan exactamente como se enviaron; redondear corresponde a la capa de presentación, fuera de Spark | [ADR 0024](docs/adr/0024-revenue-kept-exactly-presentation-rounds.es.md) | T |
| D-8 | La documentación existe en inglés, portugués de Brasil y español; los videos de demostración siguen en inglés | [ADR 0028](docs/adr/0028-documentation-in-three-languages.es.md) | T, I |
