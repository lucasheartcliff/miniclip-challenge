# Documento de requisitos do produto: pipeline de dados em tempo real do 8ballpool

[English](PRD.md) · **Português** · [Español](PRD.es.md)

> **Para:** desenvolvedores, avaliadores · **Responde:** os objetivos, o que não é objetivo e o escopo desta solução, seus requisitos funcionais (`FR-*`), riscos e marcos

Status: rascunho para discussão. A fonte da verdade sobre o texto do desafio é [`Requirements.md`](../Requirements.pt-BR.md); as decisões de comportamento para os pontos em aberto estão em [`assumptions.pt-BR.md`](assumptions.pt-BR.md).

## 1. Problema

O servidor do jogo 8ballpool emite eventos `init`, `match` e `in-app-purchase`. Os analistas precisam de relatórios já limpos e agregados, com atualização por minuto para compras, receita, usuários e partidas, e uma visão diária dos usuários distintos por país e plataforma.

## 2. Objetivos

1. Ingerir os eventos do jogo em tempo real no Kafka, respeitando as regras de ordem do jogo (REQ-EVT-*, REQ-B-K*).
2. Limpar os eventos em trânsito com um componente Kafka Streams genérico e guiado por regras (REQ-SP-*).
3. Produzir uma agregação batch diária de usuários distintos por país e plataforma (REQ-B-S*).
4. Produzir agregações em streaming por minuto (REQ-P-*).
5. Rodar o sistema inteiro com um único `docker compose up` (REQ-DEL-1).

## 3. O que não é objetivo

- Uma interface, dashboards ou uma camada de consulta sobre os resultados. As saídas são arquivos Parquet.
- Dados reais de pagamento ou de usuários; todos os eventos são simulados.
- Deploy em produção, autoscaling ou Kafka com vários brokers.
- Conversão de moeda: `purchase_value` é uma moeda só.

## 4. Usuários

| Usuário | Necessidade |
|---------|-------------|
| Avaliador do desafio | Clonar, rodar um comando, ver o pipeline funcionando, ler o código e as decisões por trás dele. |
| Analista de dados (simulado) | Agregados confiáveis sem lidar com eventos sujos. |

## 5. Visão geral do sistema

```
generator --> game-events --> normalizer (Kafka Streams) --+--> game-events-clean --+--> Spark batch (diário)        --> Parquet
                                                           |                         \--> Spark streaming (por minuto) --> Parquet
                                                           \--> game-events-unknown
```

| Módulo | Responsabilidade | Nível |
|--------|------------------|-------|
| `common` | Modelo de eventos, validação de schema, serialização JSON, configuração compartilhada | Beginner |
| `generator` | Simula o servidor do jogo e publica eventos | Beginner |
| `normalizer` | Qualidade de dados guiada por regras; roteia para `clean` ou `unknown` | Semi-Pro |
| `batch-aggregator` | Usuários distintos diários por país e plataforma | Beginner |
| `streaming-aggregator` | Agregações por minuto com estado de país e watermark | Pro |

Ordem de entrega: `common` -> `generator` -> `normalizer` -> `batch-aggregator` -> `streaming-aggregator`.

## 6. Requisitos funcionais

| Id | Requisito | Cobre |
|----|-----------|-------|
| FR-1 | O generator emite eventos válidos pelo schema continuamente (5000 eventos/s por padrão, configurável), sempre com um `init` antes de qualquer outro evento do mesmo usuário, e `match` só entre usuários que já enviaram `init`. | REQ-EVT-*, REQ-B-K* |
| FR-2 | O generator usa códigos de país ISO 3166-1 alpha-2 e simula eventos atrasados em taxas configuráveis. | premissas |
| FR-3 | O normalizer aplica regras declarativas (maiúsculas, mapeamento de id -> nome) e é estendido adicionando uma classe mais uma entrada no registro, ou só configuração para um campo novo. | REQ-SP-* |
| FR-4 | Um evento vai para `game-events-clean` ou `game-events-unknown`, nunca para os dois. Os eventos unknown mantêm o payload original e um header `reason`. | REQ-SP-6 |
| FR-5 | O job batch escreve `day, country_name, platform, distinct_users`, sobrescrevendo a partição que calcula. | REQ-B-S3 |
| FR-6 | O job de streaming escreve, por minuto: compras, receita, usuários distintos (global), e receita e partidas por país. | REQ-P-1..5 |
| FR-7 | O watermark do streaming é configurável (padrão 2 minutos). | premissas |

## 7. Requisitos não funcionais

| Id | Área | Requisito |
|----|------|-----------|
| NFR-1 | Entrega | Java 21, Maven multi-módulo, Docker Compose, `setup.sh`, versões fixadas em `.tool-versions` |
| NFR-2 | Vazão | Sustentar 5000+ eventos/s de ponta a ponta sem lag de consumidor crescente (resposta do recrutador, ADR 0007) |
| NFR-3 | Correção | Processamento exactly-once (producer idempotente, `exactly_once_v2`, sink do Spark com checkpoint); receita como um `DECIMAL(38,18)` exato, nunca arredondado (ADR 0024) |
| NFR-4 | Qualidade | Meta de 100 % de cobertura para código novo; testes de integração contra Kafka e Spark em containers |
| NFR-5 | Segurança | Nenhum segredo no repositório; scanner de dependências (OWASP dependency-check, falhando com CVSS >= 7) rodado pelo `setup.sh`, não pelo CI (ADR 0015); nenhum dado sensível nos logs |
| NFR-6 | Observabilidade | Logs JSON estruturados; contadores de eventos processados, roteados para unknown e descartados por atraso |
| NFR-7 | Documentação | Javadoc na API pública, README por módulo, ADRs para as decisões de arquitetura |
| NFR-8 | CI | GitHub Actions: lint, test, build, nessa ordem, falhando rápido |

## 8. Critérios de sucesso

- `./setup.sh` seguido de `docker compose up` sobe o pipeline em um checkout limpo.
- Depois de um minuto rodando, `game-events-clean` tem eventos, e os datasets Parquet por minuto e diário têm linhas.
- Eventos inválidos e sem mapeamento injetados aparecem em `game-events-unknown` e em nenhum relatório.
- Todas as etapas do CI passam no `main`.

## 9. Riscos

| Risco | Mitigação |
|-------|-----------|
| O país só está no `init`, então compras e partidas não o têm | Estado `user-id -> country` com checkpoint e TTL; comportamento documentado quando ele falta |
| Eventos atrasados distorcem os agregados por minuto | Watermark configurável; eventos atrasados descartados e contados |
| 5000+ eventos/s em uma única máquina (Kafka + Spark no Docker) | Várias partições por tópico, producer com agrupamento e compressão, Spark em modo local dimensionado para o host, verificação de carga no plano de testes (NF-5) |
| Escopo maior que um desafio | Um PR pequeno por componente; cada nível com tag |

## 10. Marcos

| Tag | Entregue quando |
|-----|-----------------|
| `level-2-semi-pro` | `common`, `generator` e `normalizer` com merge: o Semi-Pro funciona de ponta a ponta |
| `level-1-beginner` | `batch-aggregator` com merge: ele precisa da saída do normalizer para rodar com dados reais |
| `level-3-pro` | `streaming-aggregator` com merge, junto com a suíte E2E |

As tags seguem a ordem de entrega, então `level-2-semi-pro` é ancestral de `level-1-beginner`: os níveis descrevem escopo, não cronologia (ADR 0001).

## 11. Perguntas em aberto

- Respostas do recrutador recebidas até agora: completar os três níveis depende do conforto do candidato; o tratamento de eventos inválidos e duplicados é decisão do candidato; o volume é 5000+ eventos/s; ferramentas de IA são permitidas se o uso for descrito ([`ai-usage.pt-BR.md`](ai-usage.pt-BR.md)). As respostas às outras perguntas (`Q1`-`Q15`) ainda estão pendentes; se uma delas mudar uma premissa, atualize `assumptions.md` e o ADR.

As decisões estão registradas em [`adr/`](adr/README.pt-BR.md).
