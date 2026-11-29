# ADR 0008: Estado de usuario a país con TTL

[English](0008-country-state-with-ttl.md) · [Português](0008-country-state-with-ttl.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #11

## Contexto

Solo `init` trae `country`, pero las compras y las partidas deben agregarse por país (REQ-P-4, REQ-P-5).

## Decisión

El job de streaming mantiene un estado `user-id -> country` construido a partir de los eventos `init`, y gana el `init` más reciente. El estado tiene checkpoint y expira después de un TTL (24 h por defecto, configurable). Una partida cuenta una vez para el país de cada jugador (una sola vez cuando ambos son del mismo país). Un usuario sin país conocido cuenta en las métricas globales y en ninguna métrica por país; no aparece ningún país sustituto. En el primer arranque el estado se reconstruye a partir de los eventos `init` que Kafka todavía retiene.

## Consecuencias

Las cifras por país existen sin cambiar los schemas. La suma entre países puede superar el número de partidas. Un usuario cuyo estado expiró queda fuera de las cifras por país hasta el siguiente `init`.

## Alternativas consideradas

Enriquecer en el generator o en el normalizer (cambia el schema y acopla componentes). Hacer join con una tabla estática (esa tabla no existe). Atribuir los usuarios desconocidos a `UNKNOWN` (contamina los informes).
