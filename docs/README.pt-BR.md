# Mapa da documentação

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** quem abre o projeto pela primeira vez · **Responde:** por onde começar, qual documento responde qual pergunta e as convenções que todo documento segue

O projeto é um pipeline de dados em tempo real para os eventos de um jogo de sinuca (8ballpool): um generator, uma etapa de qualidade de dados com Kafka Streams, um job batch diário com Spark e um job por minuto com Spark Streaming, tudo em Java 21 e rodando com Docker Compose. Ele responde a um desafio de Engenharia de Dados em três níveis. O [README da raiz](../README.pt-BR.md) tem a visão geral e o início rápido.

## Comece aqui

Escolha o caminho que combina com o motivo de você estar aqui. Cada caminho está em ordem de leitura.

### Avaliando o desafio (cerca de 10 minutos)

1. [`../README.pt-BR.md`](../README.pt-BR.md): o que foi construído e como rodar.
2. [`architecture.pt-BR.md`](architecture.pt-BR.md): as partes e como um evento passa por elas.
3. [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md): o que o enunciado do desafio pede, requisito por requisito (`REQ-*`).
4. [`STATUS.pt-BR.md`](STATUS.pt-BR.md): o que foi entregue, como cada parte foi verificada, o que falta.
5. [`traceability.pt-BR.md`](traceability.pt-BR.md): cada requisito com o que o verifica e se está atendido.
6. [`assumptions.pt-BR.md`](assumptions.pt-BR.md): como o pipeline se comporta onde o enunciado está em aberto.
7. [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) e [`test-report.html`](test-report.html): requisitos contra a implementação, e cada teste com seu resultado (abra-os em um navegador; estão em inglês).
8. [`../demo/README.pt-BR.md`](../demo/README.pt-BR.md): os vídeos de demonstração, um por componente e um do sistema inteiro (os arquivos `.mp4` estão em [`../demo/videos/`](../demo/videos/)).

### Desenvolvendo (primeiro dia)

1. [`../README.pt-BR.md`](../README.pt-BR.md): início rápido, organização do repositório, como rodar os testes.
2. [`architecture.pt-BR.md`](architecture.pt-BR.md): as partes, o caminho de um evento, as garantias.
3. [`data-contracts.pt-BR.md`](data-contracts.pt-BR.md): cada campo e coluna em cada etapa.
4. [`PRD.pt-BR.md`](PRD.pt-BR.md): objetivos, o que não é objetivo e os requisitos funcionais (`FR-*`).
5. [`adr/README.pt-BR.md`](adr/README.pt-BR.md): cada decisão de design com seus motivos; leia as do módulo que você vai mudar.
6. O README do módulo que você vai mudar: [`common`](../common/README.pt-BR.md), [`generator`](../generator/README.pt-BR.md), [`normalizer`](../normalizer/README.pt-BR.md), [`batch-aggregator`](../batch-aggregator/README.pt-BR.md), [`streaming-aggregator`](../streaming-aggregator/README.pt-BR.md), [`e2e`](../e2e/README.pt-BR.md).
7. [`test-plan.pt-BR.md`](test-plan.pt-BR.md): quais testes existem para quê, e onde cada tipo roda.

### Rodando e operando

1. [`../README.pt-BR.md`](../README.pt-BR.md): início rápido e saídas.
2. [`operations.pt-BR.md`](operations.pt-BR.md): ciclo de vida, cada configuração e onde ela é explicada, como olhar dentro dos tópicos e das saídas, solução de problemas, recálculo de resultados.
3. [`benchmarks.pt-BR.md`](benchmarks.pt-BR.md): desempenho medido, com a máquina em que foi medido.

## Qual documento é dono de qual fato

Cada fato tem uma casa. Os outros documentos apontam para ela em vez de repeti-lo, então uma mudança é feita em um lugar e nada fica desatualizado.

| Fato | Dono |
|------|------|
| O que o desafio pede (`REQ-*`), respostas do recrutador | [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md) |
| Objetivos, escopo, requisitos funcionais (`FR-*`) e não funcionais (`NFR-*`) | [`PRD.pt-BR.md`](PRD.pt-BR.md) |
| Comportamento onde o enunciado está em aberto (`Q*`) | [`assumptions.pt-BR.md`](assumptions.pt-BR.md) |
| As partes do sistema, como se conectam, o que garantem | [`architecture.pt-BR.md`](architecture.pt-BR.md) |
| Campos de cada tópico, colunas de cada saída | [`data-contracts.pt-BR.md`](data-contracts.pt-BR.md) |
| Por que um design foi escolhido, e o que foi rejeitado (`ADR`) | [`adr/`](adr/README.pt-BR.md) |
| As decisões do dono do projeto (`D-*`) | [`../Requirements.pt-BR.md`](../Requirements.pt-BR.md), seção 10 |
| Para cada requisito: suas decisões, código, testes e status | [`traceability.pt-BR.md`](traceability.pt-BR.md) |
| As lacunas do normalizer (`G*`) | [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) |
| Quais testes existem e o que cada um cobre (`UT`, `IT`, `CT`, `E2E`, `NF`) | [`test-plan.pt-BR.md`](test-plan.pt-BR.md) |
| Resultados dos testes | [`test-report.html`](test-report.html) (gerado) e [`STATUS.pt-BR.md`](STATUS.pt-BR.md) |
| Números de desempenho e a máquina por trás deles | [`benchmarks.pt-BR.md`](benchmarks.pt-BR.md) |
| O que está pronto, como foi verificado, o que falta | [`STATUS.pt-BR.md`](STATUS.pt-BR.md) |
| Como rodar, inspecionar e resolver problemas do stack inteiro; configurações do Compose | [`operations.pt-BR.md`](operations.pt-BR.md) |
| Como configurar e rodar um componente | o README do módulo |
| Como as ferramentas de IA foram usadas | [`ai-usage.pt-BR.md`](ai-usage.pt-BR.md) |
| Termos e prefixos de id | [`glossary.pt-BR.md`](glossary.pt-BR.md) |

## Convenções

### Cabeçalho do documento

Todo documento, exceto os ADRs (que têm cabeçalho próprio), começa com uma linha abaixo do título:

```markdown
> **For:** <who reads it> · **Answers:** <the questions it answers>
```

Nas traduções, a mesma linha usa **Para:** e **Responde:**.

### Ids

Os ids são estáveis: depois de usado em um documento, uma issue ou um commit, um id nunca é reaproveitado para outra coisa. Os prefixos estão definidos em [`glossary.pt-BR.md`](glossary.pt-BR.md#ids).

### Língua e estilo

Escrito em inglês, com frases simples e curtas, sem palavras de marketing. Todo documento também existe em português do Brasil (`.pt-BR.md`) e em espanhol (`.es.md`), ligados por uma linha abaixo do título; o inglês é a fonte da verdade, e ids, código, comandos e mensagens literais nunca são traduzidos ([ADR 0028](adr/0028-documentation-in-three-languages.pt-BR.md)). Números sempre vêm com a unidade; números de desempenho sempre vêm com a máquina que os produziu ([`benchmarks.pt-BR.md`](benchmarks.pt-BR.md)).

### Mantendo os documentos em dia

- Uma mudança de comportamento atualiza os documentos dela, **nas três línguas**, **no mesmo commit**: o README do módulo, [`assumptions.pt-BR.md`](assumptions.pt-BR.md) se o comportamento em um ponto em aberto mudou, [`test-plan.pt-BR.md`](test-plan.pt-BR.md) se testes foram adicionados.
- Uma decisão com alternativas ganha um ADR ([`adr/README.pt-BR.md`](adr/README.pt-BR.md) tem o modelo e o índice).
- [`STATUS.pt-BR.md`](STATUS.pt-BR.md) é atualizado quando algo é entregue, verificado ou decidido, e [`traceability.pt-BR.md`](traceability.pt-BR.md) quando um requisito, um teste ou um status muda. `java scripts/CheckDocs.java` verifica links, ids e se todo documento tem as suas duas traduções; o CI o roda.
- Os relatórios HTML são gerados ou reescritos por inteiro: [`test-report.html`](test-report.html) com `scripts/TestReport.java` ([`test-plan.pt-BR.md`](test-plan.pt-BR.md), seção 10).
