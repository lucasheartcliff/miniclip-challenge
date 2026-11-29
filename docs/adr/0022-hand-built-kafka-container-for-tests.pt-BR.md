# ADR 0022: Um container Kafka montado à mão para os testes de integração

[English](0022-hand-built-kafka-container-for-tests.md) · **Português** · [Español](0022-hand-built-kafka-container-for-tests.es.md)

- Status: aceito
- Issue: #7, #13

## Contexto

Os testes de integração precisam de um broker real (ADR 0014). A classe `KafkaContainer` do Testcontainers não conseguiu iniciar a imagem `apache/kafka` usada pelo `docker-compose.yml` com o Docker 29 na máquina de desenvolvimento, como se descobriu ao escrever os primeiros testes de integração: o container saía na inicialização com `advertised.listeners cannot use the nonroutable meta-address 0.0.0.0`. A causa não foi investigada a fundo.

## Decisão

`KafkaTestEnv` (no jar de testes do `common`) inicia a mesma imagem do Compose (`apache/kafka:3.9.0`) como um `GenericContainer` simples, configurado com as mesmas variáveis de ambiente do serviço do Compose. Ele escolhe primeiro uma porta livre no host, a publica na mesma porta do container (`FixedHostPortGenericContainer`) e anuncia essa porta, porque o broker precisa anunciar um endereço que o teste consiga alcançar. Ele espera a linha de log `Kafka Server started` e cria os tópicos com seis partições, como o Compose. Um broker é iniciado por JVM e compartilhado pelos testes de um módulo.

## Consequências

- Os testes rodam contra a imagem que é entregue, com as mesmas configurações, então não há diferença entre a configuração do broker de teste e a de execução.
- As configurações do Kafka ficam duplicadas entre `docker-compose.yml` e `KafkaTestEnv`; uma mudança em um precisa ser copiada para o outro.
- É usada uma porta fixa no host, então uma porta escolhida ao acaso poderia, em teoria, ser ocupada antes de o container se ligar a ela.

## Alternativas consideradas

- `KafkaContainer` / `ConfluentKafkaContainer`: não iniciaram neste ambiente.
- Um Kafka embutido na JVM de teste: não é a imagem entregue e esconde problemas de configuração de listeners e de exactly-once.
- Reusar o stack do Compose nos testes de integração: amarra cada unidade de trabalho a um stack rodando, então só a suíte E2E faz isso (ADR 0023).
