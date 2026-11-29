# ADR 0007: Volumen objetivo de 5000+ eventos por segundo

[English](0007-target-volume-5000-events-per-second.md) · [Português](0007-target-volume-5000-events-per-second.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #6, #7, #13

## Contexto

El reclutador dijo que el sistema está diseñado para 5000+ eventos por segundo (REQ-CLR-3). Un borrador anterior suponía unos 50 eventos por segundo.

## Decisión

El generator usa por defecto 5000 eventos por segundo, y la tasa es configurable. Reglas de dimensionamiento: los tópicos tienen varias particiones (6 por defecto) para que el normalizer pueda correr un stream thread por partición; el producer agrupa y comprime (`linger.ms`, `batch.size`, `lz4`); Spark corre en modo local con todos los núcleos del host; una verificación de carga (NF-5) comprueba que no hay lag de consumidor creciente, con una versión de 60 segundos en el job E2E y una versión de 10 minutos antes de la tag final.

## Consecuencias

El diseño debe demostrar rendimiento, no solo corrección. Varias particiones significan que el orden es solo por usuario. Los conteos exactos de distintos por minuto necesitan un estado acotado en Spark; la issue de streaming debe elegir un enfoque que funcione con datos en streaming y documentarlo. Un único portátil es el límite; los números se miden y se informan, no se prometen.

## Alternativas consideradas

Mantener 50 eventos/s (contradice al reclutador). Escalar horizontalmente con más brokers y workers de Spark (fuera del alcance de una entrega autocontenida).
