# ADR 0023: Suite de punta a punta en el stack real de Compose, fuera del build por defecto

[English](0023-e2e-suite-compose-maven-profile.md) · [Português](0023-e2e-suite-compose-maven-profile.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #13

## Contexto

El ADR 0014 define la capa E2E. Las pruebas necesitan Docker, los jars de los módulos ya construidos y varios minutos por escenario, así que no pueden correr con cada `mvn verify`.

## Decisión

Un módulo de Maven separado, `e2e`, contiene las pruebas, con nombres `*E2E`. Surefire y Failsafe no toman ese nombre por defecto; el profile de Maven `e2e` configura Failsafe para correr `**/*E2E.java`. El módulo no depende de los demás módulos: habla con el stack solo a través de Kafka y del volumen de Parquet, como lo haría un usuario. Cada clase de prueba levanta el `docker-compose.yml` real con el `ComposeContainer` de Testcontainers en modo local-compose (la CLI de Docker en el host construye las imágenes a partir de los jars) y elimina los volúmenes al final. Las pruebas publican eventos conocidos en `game-events` y hacen aserciones sobre `game-events-clean`, `game-events-unknown` y los archivos Parquet copiados fuera del volumen con `docker compose cp`. Las verificaciones que dependen del tiempo usan el tiempo del evento: un evento posterior cierra los minutos bajo prueba.

La CI corre el profile en un job propio después de `build` (`needs: build`).

## Consecuencias

- El `mvn verify` simple sigue siendo rápido y no necesita Docker para el módulo E2E.
- La suite es lenta (cada clase paga el arranque de Compose) y necesita más o menos la memoria del stack (los límites de Compose están en el archivo).
- Algunas esperas usan polling con timeout; un escenario (E2E-8) también espera algunos intervalos de trigger, porque ninguna señal indica que un micro-batch terminó.
- Leer Parquet en la JVM de prueba necesita Spark como dependencia de prueba del módulo.

## Alternativas consideradas

- `ComposeContainer` con Docker-in-Docker (el modo por defecto): necesita el contexto de build y los jars montados en el contenedor auxiliar; el modo local es más simple y usa la misma CLI que usaría un usuario.
- Scripts de shell alrededor de `docker compose`: aserciones menos estructuradas y sin informe JUnit.
- Correr el E2E dentro de las pruebas de integración de los módulos: obligaría a cada módulo a conocer a los demás.
