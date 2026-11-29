# ADR 0021: El job batch sobrescribe solo el día calculado (sobrescritura dinámica de partición)

[English](0021-batch-dynamic-partition-overwrite.md) · [Português](0021-batch-dynamic-partition-overwrite.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #10, #13

## Contexto

El ADR 0012 dice que una nueva ejecución reemplaza el día que calcula. El job escribe con `SaveMode.Overwrite` y `partitionBy("day")`. Con el modo de sobrescritura de partición por defecto de Spark (`static`), `Overwrite` borra primero toda la carpeta de salida, lo que borraría todos los demás días.

## Decisión

La sesión fija `spark.sql.sources.partitionOverwriteMode=dynamic` (`BatchJob.session`). Solo se reemplazan las particiones presentes en el nuevo resultado, así que volver a correr un día nunca duplica filas y nunca toca otro día. Un día sin eventos `init` produce un resultado vacío y, por lo tanto, no reemplaza nada.

## Consecuencias

- Volver a correr es seguro e idempotente (IT-B-2, IT-B-3).
- Si el día no produce filas, una partición anterior de ese día queda como estaba; no se limpia.
- La configuración está en la sesión, así que cualquier otra escritura en la misma sesión también sería dinámica.

## Alternativas consideradas

- Escribir en una ruta por día e intercambiar las carpetas: más código y una ventana en la que falta el día.
- Borrar a mano la carpeta del día antes de escribir: no es atómico con la escritura y necesita código de sistema de archivos.
- Agregar y deduplicar al leer: deja duplicados en el disco para que cada lector los trate.
