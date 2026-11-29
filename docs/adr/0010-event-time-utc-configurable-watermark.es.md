# ADR 0010: Tiempo del evento, días en UTC y un watermark configurable

[English](0010-event-time-utc-configurable-watermark.md) · [Português](0010-event-time-utc-configurable-watermark.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #10, #12

## Contexto

Las ventanas y los días deben estar bien definidos, y los eventos pueden llegar tarde.

## Decisión

`time` es epoch en milisegundos. Un día es un día UTC. Las ventanas usan el tiempo del evento, nunca el reloj de procesamiento. El job por minuto usa un watermark cuyo retraso es configurable (2 minutos por defecto); una ventana se cierra cuando el watermark la pasa, así que una fila emitida es definitiva. Los eventos más allá del watermark quedan fuera de la agregación y se cuentan en una métrica registrada en el log. El generator retrasa una pequeña parte de los eventos, dentro y más allá del watermark, para que ambos comportamientos sean visibles.

## Consecuencias

Los resultados son reproducibles e independientes de cuándo corre el job. Un watermark mayor acepta eventos más tardíos y retrasa en la misma medida la salida de cada minuto.

## Alternativas consideradas

Tiempo de procesamiento (no reproducible). Permitir actualizaciones tardías de filas ya emitidas (los consumidores verían filas cambiar).
