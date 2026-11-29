# Requisitos

[English](Requirements.md) · **Português** · [Español](Requirements.es.md)

> **Para:** avaliadores, desenvolvedores · **Responde:** o que o enunciado do desafio pede, requisito por requisito (`REQ-*`), e o que o recrutador esclareceu

Requisitos extraídos do enunciado do desafio (`challenge/DE Task.pdf`, 3 páginas, em inglês). Nada aqui é interpretação: onde o enunciado está em aberto, veja [`docs/assumptions.pt-BR.md`](docs/assumptions.pt-BR.md).

Cada requisito tem um id (`REQ-<area>-<n>`) para que código, testes e PRs possam citá-lo. A coluna "Fonte" dá a página do PDF.

A coluna "Verificação" diz como cada requisito é mostrado como atendido, com os quatro métodos usuais: **T** teste (um teste automatizado passa), **I** inspeção (ler o código ou os documentos), **D** demonstração (rodar o sistema e olhar o resultado, como nos vídeos de demonstração), **A** análise (uma medição ou um cálculo). A evidência de cada um (ids de teste, decisões, módulos, status) está em [`docs/traceability.pt-BR.md`](docs/traceability.pt-BR.md).

## 1. Visão geral (página 1)

| Id | Requisito | Fonte | Verificação |
|----|-----------|-------|-------------|
| REQ-GEN-1 | Construir um sistema que processe eventos em tempo real enviados pelo servidor do jogo 8ballpool. | p.1 | T |
| REQ-GEN-2 | Sobre os eventos, o sistema cria transformações de qualidade de dados e agregações em tempo real. | p.1 | T |
| REQ-GEN-3 | Os dados que chegam aos relatórios já precisam estar limpos e agregados. | p.1 | T |
| REQ-GEN-4 | O objetivo é um sistema que implemente o pipeline inteiro (eventos -> qualidade de dados -> agregações). | p.1 | T |

## 2. Eventos (página 1)

| Id | Evento | Requisito | Fonte | Verificação |
|----|--------|-----------|-------|-------------|
| REQ-EVT-1 | Init | Disparado quando o jogador abre o app 8ballpool. | p.1 | T |
| REQ-EVT-2 | Init | É o primeiro de todos os eventos: qualquer outro evento só pode ser enviado depois dele. | p.1 | T |
| REQ-EVT-3 | Match | Disparado quando dois jogadores jogam uma partida um contra o outro. | p.1 | T |
| REQ-EVT-4 | Match | Enviado só no fim da partida. | p.1 | T, I |
| REQ-EVT-5 | InAppPurchase | Disparado quando um jogador faz uma compra. | p.1 | T |
| REQ-EVT-6 | Todos | O schema dos eventos precisa seguir os schemas da pasta anexa (`challenge/schemas/`). | p.1 | T |

## 3. Entrega e restrições (página 1)

| Id | Requisito | Fonte | Verificação |
|----|-----------|-------|-------------|
| REQ-DEL-1 | A tarefa precisa ser autocontida. Opções sugeridas: rodar na máquina local; Docker Compose com imagens prontas; uma máquina virtual; ou outra opção autocontida à escolha de quem desenvolve. | p.1 | T, D |
| REQ-DEL-2 | Todo o código precisa ser comentado. | p.1 | I |
| REQ-DEL-3 | Todo o código precisa estar disponível (entregue com a solução). | p.1 | I |
| REQ-DEL-4 | A linguagem é livre. Java, Scala ou Python são sugeridos. | p.1 | I |
| REQ-DEL-5 | O que não está especificado fica a critério de quem desenvolve. | p.1 | I |
| REQ-DEL-6 | Em caso de dúvida, falar com os autores do desafio, que estão disponíveis para ajudar. | p.1 | I |

## 4. Nível Beginner (página 2)

### 4.1 Kafka

| Id | Requisito | Fonte | Verificação |
|----|-----------|-------|-------------|
| REQ-B-K1 | Instalar o Kafka (segundo as opções autocontidas do REQ-DEL-1). | p.2 | T, D |
| REQ-B-K2 | Criar eventos `match`, `init` e de compra no app em tempo real. | p.2 | T |
| REQ-B-K3 | Enviar os eventos para um tópico. | p.2 | T |
| REQ-B-K4 | O tópico pode ser criado automaticamente pelo Kafka; os padrões bastam. | p.2 | T |

### 4.2 Agregador batch com Spark

| Id | Requisito | Fonte | Verificação |
|----|-----------|-------|-------------|
| REQ-B-S1 | Instalar o Spark. Usando Java ou Scala, o runtime embutido basta. | p.2 | T, I |
| REQ-B-S2 | Criar scripts de agregação no Spark. | p.2 | T |
| REQ-B-S3 | Dados agregados por dia: o número de usuários distintos em cada dia, por país e plataforma. | p.2 | T, D |

## 5. Nível Semi-Pro (página 2)

Kafka Streams - qualidade de dados em tempo real.

| Id | Requisito | Fonte | Verificação |
|----|-----------|-------|-------------|
| REQ-SP-1 | O componente tem um conjunto de regras para mudar cada coluna que precisa de transformações de qualidade de dados. | p.2 | T |
| REQ-SP-2 | Transformação exigida: colocar um campo em maiúsculas (por exemplo `platform`). | p.2 | T |
| REQ-SP-3 | Transformação exigida: mapear o id de um campo para um nome (por exemplo `country_id` para `country_name`). | p.2 | T, D |
| REQ-SP-4 | O componente precisa ser extensível: outros campos e outras transformações podem ser adicionados. | p.2 | T |
| REQ-SP-5 | O código do componente precisa ser genérico (consequência do REQ-SP-4). | p.2 | T, I |
| REQ-SP-6 | Sugerido: ler os dados de uma fila Kafka e enviá-los para outra fila Kafka depois das transformações. | p.2 | T |

## 6. Nível Pro (página 3)

Spark Streaming - agregador em tempo real. Dados agregados por minuto: para cada minuto do dia, calcular:

| Id | Requisito | Fonte | Verificação |
|----|-----------|-------|-------------|
| REQ-P-1 | Contagem de todas as compras. | p.3 | T |
| REQ-P-2 | Soma de toda a receita. | p.3 | T |
| REQ-P-3 | O número de usuários distintos. | p.3 | T |
| REQ-P-4 | Receita por país. O campo de país já precisa estar com a transformação aplicada antes da agregação. | p.3 | T, D |
| REQ-P-5 | O número de partidas por país. O campo de país já precisa estar transformado. | p.3 | T, D |

## 7. Rastreabilidade

Cada requisito daqui, cada requisito funcional e não funcional do [PRD](docs/PRD.pt-BR.md) e cada decisão da seção 10 está ligado às suas decisões, ao seu código, aos seus testes e ao seu status em [`docs/traceability.pt-BR.md`](docs/traceability.pt-BR.md).

## 8. Esclarecimentos do recrutador

Vieram depois do enunciado e fazem parte dos requisitos.

| Id | Esclarecimento | Verificação |
|----|----------------|-------------|
| REQ-CLR-1 | Completar os três níveis depende do conforto do candidato. Este projeto entrega os três. | I |
| REQ-CLR-2 | O tratamento de eventos que violam os schemas ou chegam mais de uma vez (descartar, registrar em log, dead-letter, reprocessar) é decisão do candidato. | T, I |
| REQ-CLR-3 | O sistema é projetado para 5000+ eventos por segundo. | T, A |
| REQ-CLR-4 | Ferramentas de IA são permitidas; o candidato precisa dizer como, onde e em que contexto foram usadas (veja `docs/ai-usage.md`). | I |

## 9. Pontos que o enunciado deixa em aberto

Não são requisitos, mas afetam como os requisitos são atendidos. Cada um é resolvido em [`docs/assumptions.pt-BR.md`](docs/assumptions.pt-BR.md).

- De onde vem o país de uma compra ou de uma partida (nos schemas, só o `init` o traz): relevante para o REQ-P-4 e o REQ-P-5.
- Qual formato o "país" tem antes e depois da transformação de id -> nome: relevante para o REQ-SP-3, o REQ-B-S3, o REQ-P-4 e o REQ-P-5.
- Tratamento de eventos atrasados e duplicados, fuso horário de um "dia", e o formato e o local de saída das agregações (o enunciado não diz onde os resultados são guardados).
- Se o job batch lê o tópico bruto ou o limpo.

## 10. Decisões do dono do projeto

Regras que o dono do projeto definiu durante o trabalho e que não estão no enunciado. São requisitos desta solução, com o mesmo peso dos de cima; cada uma é explicada na decisão para a qual aponta.

| Id | Decisão | Explicada em | Verificação |
|----|---------|--------------|-------------|
| D-1 | O `country` de um evento é um código ISO 3166-1 alpha-2; o normalizer o mapeia para um nome em inglês em maiúsculas em `country_name` | [ADR 0009](docs/adr/0009-iso-alpha2-country-codes.pt-BR.md) | T |
| D-2 | Cada regra de qualidade diz se cria um campo adicional; se não cria, sobrescreve o seu campo; se cria, nomeia o campo novo e mantém o original | [ADR 0025](docs/adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md) | T |
| D-3 | Um campo novo nunca sobrescreve um valor existente | [ADR 0025](docs/adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md) | T |
| D-4 | Campos podem ser adicionados só para um dado tipo de evento | [ADR 0025](docs/adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md) | T |
| D-5 | Campos podem ser adicionados de forma programática: regras construídas em código, campos calculados a partir do evento inteiro e regras mudadas no deploy | [ADR 0026](docs/adr/0026-rules-and-mappings-mounted-at-deploy-time.pt-BR.md), [ADR 0027](docs/adr/0027-event-level-transformations.pt-BR.md) | T |
| D-6 | O watermark do job por minuto é configurável | [ADR 0010](docs/adr/0010-event-time-utc-configurable-watermark.pt-BR.md) | T |
| D-7 | Os valores de receita são mantidos exatamente como enviados; arredondar é papel da camada de apresentação, fora do Spark | [ADR 0024](docs/adr/0024-revenue-kept-exactly-presentation-rounds.pt-BR.md) | T |
| D-8 | A documentação existe em inglês, português do Brasil e espanhol; os vídeos de demonstração continuam em inglês | [ADR 0028](docs/adr/0028-documentation-in-three-languages.pt-BR.md) | T, I |
