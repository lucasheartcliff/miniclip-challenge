# ADR 0026: Las reglas y los mapeos se pueden montar en el momento del despliegue

[English](0026-rules-and-mappings-mounted-at-deploy-time.md) · [Português](0026-rules-and-mappings-mounted-at-deploy-time.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #34
- Se basa en: [ADR 0004](0004-declarative-quality-rules.es.md), [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.es.md)

## Contexto

El REQ-SP-4 pide que se puedan agregar otros campos y transformaciones. Las reglas (`quality-rules.json`) y los mapeos (`countries.csv`) se leían solo del classpath. Una regla nueva o un nombre de país corregido necesitaban, por lo tanto, un cambio de código y una nueva construcción de la imagen. Brecha G1 de `docs/gap-analysis-normalizer.html`.

## Decisión

- `NORMALIZER_RULES_FILE` nombra un archivo JSON de reglas. Cuando está definido, el archivo reemplaza por completo las reglas entregadas; no se fusiona nada.
- `NORMALIZER_MAPPINGS_DIR` nombra un directorio. Cada `<name>.csv` que contiene agrega el mapeo `<name>` o reemplaza el mapeo entregado con ese nombre. Los mapeos entregados que el directorio no reemplaza siguen disponibles.
- Sin las variables, el servicio se comporta como antes.
- Todo se comprueba antes de que arranque el servicio:
  - una ruta que no es un archivo o directorio legible;
  - una regla inválida (ADR 0025);
  - un archivo de mapeo inválido (línea malformada, id duplicado), nombrado en el mensaje;
  - un mapeo que una regla nombra pero que nadie proporciona;
  - el contrato del evento limpio del que dependen los jobs de Spark (autoprueba al arrancar, #33).
- Sin recarga en caliente: los archivos se leen una vez al arrancar, así que un cambio necesita un reinicio. Un cambio solo se aplica a los eventos procesados después del reinicio; los eventos que ya están en `game-events-clean` no se reescriben.
- Compose: el `compose.custom-rules.yml` opcional monta `./config/normalizer` en solo lectura en `/config` y define las dos variables. El `docker compose up` por defecto no cambia.

## Consecuencias

- Un cambio de regla o de mapeo pasa a ser un cambio de despliegue: editar el archivo, reiniciar el normalizer.
- Un archivo de reglas que reemplaza al entregado todavía debe cumplir el contrato del evento limpio, o el servicio no arranca. Un error de despliegue detiene el servicio en lugar de corromper los informes.
- La imagen ya no define todo el comportamiento. El log de arranque registra de dónde vinieron las reglas y los mapeos (campos `rules` y `mappings` de la línea `starting`).
- Una transformación nueva todavía necesita código (brecha G2, aceptada).

## Alternativas consideradas

- **Fusionar un archivo de reglas externo con el entregado.** Rechazado: el orden de las reglas importa, y no habría forma de quitar una regla entregada.
- **Recarga en caliente cuando cambia el archivo.** Rechazado: las reglas cambiarían en medio de una transacción exactly-once, y esa pieza extra no hace falta para este alcance.
- **Reglas en un tópico de Kafka o en una base de datos.** Rechazado: una dependencia nueva y una segunda fuente de verdad para la configuración.
