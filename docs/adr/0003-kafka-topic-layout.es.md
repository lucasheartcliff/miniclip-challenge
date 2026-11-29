# ADR 0003: Organización de los tópicos de Kafka y clave de los mensajes

[English](0003-kafka-topic-layout.md) · [Português](0003-kafka-topic-layout.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #4, #7, #9

## Contexto

El enunciado pide que los eventos se envíen a un tópico y que la salida de la calidad de datos vaya a otra cola (REQ-B-K3, REQ-SP-6).

## Decisión

Tres tópicos: `game-events` (en bruto, desde el generator), `game-events-clean` (después de que todas las reglas tuvieron éxito) y `game-events-unknown` (eventos que no se pudieron limpiar por completo). La clave del mensaje es el `user-id` (`user-a` en una partida), para que los eventos de un usuario queden en una partición, en orden. Los tópicos tienen varias particiones (ADR 0007).

## Consecuencias

El orden por usuario está garantizado, y la regla de `init` primero lo necesita. El orden entre usuarios no. El número de particiones limita el paralelismo de los consumidores.

## Alternativas consideradas

Un tópico por tipo de evento (pierde el orden por usuario entre tipos). Sin clave (las particiones aleatorias rompen el orden de `init` primero).
