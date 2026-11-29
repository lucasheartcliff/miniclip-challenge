# ADR 0011: Definiciones de usuarios distintos para las métricas diarias y por minuto

[English](0011-distinct-user-definitions.md) · [Português](0011-distinct-user-definitions.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #10, #12

## Contexto

"Número de usuarios distintos" lo usan los dos jobs, pero las fuentes difieren: solo `init` tiene país y plataforma.

## Decisión

Batch diario: usuarios solo de eventos `init`, contados una vez por `(day, country_name, platform)`, usando `init.platform`. Por minuto: cualquier `user-id` en `init` o `in-app-purchase`, más `user-a` y `user-b` de toda `match` (`user-b` cuenta incluso sin información posterior a la partida).

## Consecuencias

Las filas diarias pueden solaparse (un usuario con `init` en dos plataformas cuenta en ambas), así que su suma puede superar los usuarios distintos del día. Los dos jobs responden preguntas distintas y pueden diferir legítimamente.

## Alternativas consideradas

Usar todos los tipos de evento en el job diario (la plataforma y el país faltarían en la mayoría de los eventos). Usar solo `init` por minuto (pierde usuarios activos que no abrieron la app en ese minuto).
