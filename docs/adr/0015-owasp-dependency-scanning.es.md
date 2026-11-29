# ADR 0015: Análisis de dependencias con OWASP dependency-check, fuera de la CI

[English](0015-owasp-dependency-scanning.md) · [Português](0015-owasp-dependency-scanning.pt-BR.md) · **Español**

- Estado: aceptado (modificado: el análisis se quitó de la CI, issue #20)
- Issue: #2, #20

## Contexto

Las reglas del proyecto exigen un escáner de vulnerabilidades de dependencias que falle con hallazgos altos y críticos, normalmente en cada ejecución de la CI. El escáner descarga la base del NVD (unos 430.000 registros). Sin una clave de API del NVD esto tarda más de una hora y no es fiable (HTTP 524, base cerrada a mitad de la descarga), así que el job de CI ponía en rojo cada pull request y bloqueaba el job de Build por motivos ajenos al código.

## Decisión

Usar OWASP dependency-check en el profile de Maven `security` (`mvn -Psecurity verify`), fallando con CVSS >= 7. Corre en `setup.sh` y **no** forma parte de la CI: el pipeline de CI es lint, test y build. Se usa la versión 12.2.2: la 10.0.4 no puede guardar CVE de 2026 y la 13.0.0 falla sin clave de API. La clave del NVD es opcional y se lee de `NVD_API_KEY`; la variable se elimina cuando está vacía, porque el escáner rechaza una clave vacía.

El dueño del proyecto pidió quitarlo de la CI. Esto se aparta del estándar de que el análisis corre en cada ejecución del pipeline.

## Consecuencias

- Los pull requests ya no se bloquean por la disponibilidad del NVD.
- Una dependencia vulnerable no se detecta automáticamente en un pull request; solo se detecta cuando alguien corre `setup.sh` o el profile. Este es el riesgo aceptado.
- Para restaurar la verificación, vuelva a agregar un job de CI que corra `mvn -B -ntp -Psecurity verify -DskipTests` con el secret de repositorio `NVD_API_KEY` configurado.

## Alternativas consideradas

- Mantener el job y agregar el secret `NVD_API_KEY` (fiable, pero necesita una clave del dueño).
- Un workflow programado separado de los pull requests (mantiene el análisis sin bloquear; no elegido).
- OSV-Scanner o una herramienta similar que no dependa del NVD (más rápida, se aparta del estándar del proyecto).
