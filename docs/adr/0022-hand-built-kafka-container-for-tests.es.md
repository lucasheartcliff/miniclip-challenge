# ADR 0022: Un contenedor de Kafka armado a mano para las pruebas de integración

[English](0022-hand-built-kafka-container-for-tests.md) · [Português](0022-hand-built-kafka-container-for-tests.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #7, #13

## Contexto

Las pruebas de integración necesitan un broker real (ADR 0014). La clase `KafkaContainer` de Testcontainers no pudo iniciar la imagen `apache/kafka` que usa `docker-compose.yml` con Docker 29 en la máquina de desarrollo, como se vio al escribir las primeras pruebas de integración: el contenedor salía al arrancar con `advertised.listeners cannot use the nonroutable meta-address 0.0.0.0`. La causa no se investigó más.

## Decisión

`KafkaTestEnv` (en el jar de pruebas de `common`) inicia la misma imagen que Compose (`apache/kafka:3.9.0`) como un `GenericContainer` simple, configurado con las mismas variables de entorno que el servicio de Compose. Primero elige un puerto libre en el host, lo publica en el mismo puerto del contenedor (`FixedHostPortGenericContainer`) y anuncia ese puerto, porque el broker debe anunciar una dirección a la que la prueba pueda llegar. Espera la línea de log `Kafka Server started` y crea los tópicos con seis particiones, como Compose. Se inicia un broker por JVM, compartido por las pruebas de un módulo.

## Consecuencias

- Las pruebas corren contra la imagen que se entrega, con la misma configuración, así que no hay diferencia entre la configuración del broker de prueba y la de ejecución.
- La configuración de Kafka queda duplicada entre `docker-compose.yml` y `KafkaTestEnv`; un cambio en uno debe copiarse al otro.
- Se usa un puerto fijo del host, así que un puerto elegido al azar podría, en teoría, ocuparse antes de que el contenedor lo enlace.

## Alternativas consideradas

- `KafkaContainer` / `ConfluentKafkaContainer`: no arrancaron en este entorno.
- Un Kafka embebido en la JVM de prueba: no es la imagen que se entrega y oculta problemas de configuración de listeners y de exactly-once.
- Reutilizar el stack de Compose en las pruebas de integración: ata cada unidad de trabajo a un stack en marcha, así que solo la suite E2E lo hace (ADR 0023).
