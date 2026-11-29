# ADR 0023: Suíte de ponta a ponta no stack real do Compose, fora do build padrão

[English](0023-e2e-suite-compose-maven-profile.md) · **Português** · [Español](0023-e2e-suite-compose-maven-profile.es.md)

- Status: aceito
- Issue: #13

## Contexto

O ADR 0014 define a camada E2E. Os testes precisam do Docker, dos jars dos módulos já construídos e de vários minutos por cenário, então não podem rodar em todo `mvn verify`.

## Decisão

Um módulo Maven separado, `e2e`, guarda os testes, com nomes `*E2E`. O Surefire e o Failsafe não pegam esse nome por padrão; o profile Maven `e2e` configura o Failsafe para rodar `**/*E2E.java`. O módulo não depende dos outros módulos: ele fala com o stack só pelo Kafka e pelo volume de Parquet, como um usuário faria. Cada classe de teste sobe o `docker-compose.yml` real com o `ComposeContainer` do Testcontainers em modo local-compose (o CLI do Docker no host constrói as imagens a partir dos jars) e remove os volumes no final. Os testes publicam eventos conhecidos em `game-events` e fazem asserções sobre `game-events-clean`, `game-events-unknown` e os arquivos Parquet copiados para fora do volume com `docker compose cp`. Verificações que dependem do tempo usam o tempo do evento: um evento mais tardio fecha os minutos testados.

O CI roda o profile em um job próprio depois do `build` (`needs: build`).

## Consequências

- O `mvn verify` simples continua rápido e não precisa de Docker para o módulo E2E.
- A suíte é lenta (cada classe paga a inicialização do Compose) e precisa de mais ou menos a memória do stack (os limites do Compose estão no arquivo).
- Algumas esperas usam polling com timeout; um cenário (E2E-8) também espera alguns intervalos de trigger, porque nenhum sinal avisa que um micro-batch terminou.
- Ler Parquet na JVM de teste precisa do Spark como dependência de teste do módulo.

## Alternativas consideradas

- `ComposeContainer` com Docker-in-Docker (o modo padrão): precisa do contexto de build e dos jars montados no container auxiliar; o modo local é mais simples e usa o mesmo CLI que um usuário usaria.
- Scripts shell em volta do `docker compose`: asserções menos estruturadas e sem relatório JUnit.
- Rodar o E2E dentro dos testes de integração dos módulos: exigiria que cada módulo conhecesse os outros.
