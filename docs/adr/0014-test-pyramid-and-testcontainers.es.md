# ADR 0014: Estrategia de pruebas: unitarias, integración de componente, contrato y punta a punta

[English](0014-test-pyramid-and-testcontainers.md) · [Português](0014-test-pyramid-and-testcontainers.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #13 (plan en `docs/test-plan.md`)

## Contexto

El objetivo es demostrar que cada componente funciona por sí solo y que los componentes funcionan juntos.

## Decisión

Cuatro capas: pruebas unitarias por clase; pruebas de integración por módulo contra un Kafka real en un contenedor (Testcontainers), Spark en modo local y `TopologyTestDriver` para las topologías; pruebas de contrato que validan los datos que pasan entre módulos contra los schemas JSON; y pruebas de punta a punta en el stack completo de Docker Compose. El tiempo se inyecta con un `Clock`. El E2E corre como un job de CI separado antes de una tag de nivel (ver el ADR 0023 para cómo se construye la suite).

## Consecuencias

CI más lenta que solo con pruebas unitarias, y Docker debe estar disponible en el runner. A cambio, ningún mock en la frontera de Kafka y aserciones observables sobre tópicos y archivos Parquet.

## Alternativas consideradas

Pruebas unitarias con Kafka simulado (pierde la serialización, el particionamiento y el comportamiento exactly-once). Solo pruebas manuales (no repetibles).
