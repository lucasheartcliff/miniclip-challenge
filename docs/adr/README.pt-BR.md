# Registros de decisões de arquitetura

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** desenvolvedores, avaliadores · **Responde:** quais decisões de design foram tomadas e onde cada uma é explicada

Cada arquivo registra uma decisão: contexto, decisão, consequências e alternativas consideradas. As decisões sobre pontos em aberto do desafio estão resumidas em [`../assumptions.pt-BR.md`](../assumptions.pt-BR.md).

| ADR | Decisão |
|-----|----------|
| [0001](0001-deliver-all-three-levels.pt-BR.md) | Entregar os três níveis |
| [0002](0002-java-maven-asdf.pt-BR.md) | Java 21, Maven multi-módulo e runtimes fixados com asdf |
| [0003](0003-kafka-topic-layout.pt-BR.md) | Organização dos tópicos Kafka e chave das mensagens |
| [0004](0004-declarative-quality-rules.pt-BR.md) | Regras declarativas de qualidade de dados com um registro de transformações |
| [0005](0005-invalid-events-to-unknown-topic.pt-BR.md) | Eventos inválidos, sem mapeamento e malformados vão para um tópico no estilo dead-letter |
| [0006](0006-exactly-once-no-dedup.pt-BR.md) | Entrega exactly-once em vez de deduplicação na aplicação |
| [0007](0007-target-volume-5000-events-per-second.pt-BR.md) | Volume-alvo de 5000+ eventos por segundo |
| [0008](0008-country-state-with-ttl.pt-BR.md) | Estado de usuário para país com TTL |
| [0009](0009-iso-alpha2-country-codes.pt-BR.md) | Códigos de país ISO 3166-1 alpha-2 mapeados para nomes |
| [0010](0010-event-time-utc-configurable-watermark.pt-BR.md) | Tempo do evento, dias em UTC e um watermark configurável |
| [0011](0011-distinct-user-definitions.pt-BR.md) | Definições de usuários distintos para as métricas diárias e por minuto |
| [0012](0012-parquet-outputs-on-docker-volume.pt-BR.md) | Saídas em Parquet em um volume Docker com sobrescrita de partição |
| [0013](0013-spark-reads-clean-topic-only.pt-BR.md) | Os dois jobs Spark leem só o tópico limpo |
| [0014](0014-test-pyramid-and-testcontainers.pt-BR.md) | Estratégia de testes: unitários, integração de componente, contrato e ponta a ponta |
| [0015](0015-owasp-dependency-scanning.pt-BR.md) | Varredura de dependências com o OWASP dependency-check, fora do CI |
| [0016](0016-ai-tools-usage-disclosure.pt-BR.md) | Declarar o uso de ferramentas de IA |
| [0017](0017-exact-distinct-users-with-collect-set.pt-BR.md) | Usuários distintos exatos por minuto com `collect_set` |
| [0018](0018-by-country-watermark-advances-with-purchases-and-matches.pt-BR.md) | O watermark por país só avança com compras e partidas de usuários conhecidos |
| [0019](0019-country-state-expiry-processing-time-from-last-init.pt-BR.md) | A expiração do estado de país usa um timeout em tempo de processamento contado a partir do último `init` |
| [0020](0020-spark-4-0-1.pt-BR.md) | Spark 4.0.1 para os jobs batch e streaming |
| [0021](0021-batch-dynamic-partition-overwrite.pt-BR.md) | O job batch sobrescreve só o dia calculado (sobrescrita dinâmica de partição) |
| [0022](0022-hand-built-kafka-container-for-tests.pt-BR.md) | Um container Kafka montado à mão para os testes de integração |
| [0023](0023-e2e-suite-compose-maven-profile.pt-BR.md) | Suíte de ponta a ponta no stack real do Compose, fora do build padrão |
| [0024](0024-revenue-kept-exactly-presentation-rounds.pt-BR.md) | A receita é mantida exatamente como enviada; arredondar é papel da camada de apresentação |
| [0025](0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md) | Toda regra declara se escreve um campo novo; um campo novo nunca sobrescreve |
| [0026](0026-rules-and-mappings-mounted-at-deploy-time.pt-BR.md) | Regras e mapeamentos podem ser montados no momento do deploy |
| [0027](0027-event-level-transformations.pt-BR.md) | Transformações que calculam um campo novo a partir do evento inteiro |
| [0028](0028-documentation-in-three-languages.pt-BR.md) | Documentação em inglês, português e espanhol |
