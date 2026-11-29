# Status do projeto

[English](STATUS.md) · **Português** · [Español](STATUS.es.md)

> **Para:** avaliadores, o dono do projeto · **Responde:** o que foi entregue, como cada parte foi verificada e o que falta

Atualizado em 2026-11-29. Diz o que está pronto, quão bem cada parte foi verificada e o que falta. Os números vêm de [`benchmarks.pt-BR.md`](benchmarks.pt-BR.md); as decisões por trás do design estão em [`adr/`](adr/README.pt-BR.md).

## Resumo

Os três níveis estão implementados e com merge no `main` (PR #30, commit de merge `08c7535`). O CI passou nos quatro jobs (lint, test, build, end-to-end) no runner do GitHub antes do merge. O job end-to-end rodou a suíte E2E completa, **10 de 10 testes**, incluindo o teste de carga de 5000 eventos/s (NF-5, 60 s). As lacunas do normalizer encontradas pela análise de lacunas foram depois resolvidas ou aceitas (PRs #36, #37, #38, também com merge depois de CI verde). Nenhum branch além do `main` ficou no remoto.

| Issue | O quê | Até onde foi verificado |
|-------|-------|-------------------------|
| #2, #14 | Estrutura inicial do Maven, script de setup, CI; PRD, requisitos, plano | CI; `setup.sh` nunca rodou de ponta a ponta (veja abaixo) |
| #17 | ADRs, meta de 5000 eventos/s, registro do uso de IA | documentos |
| #20 | CI sem o job de varredura de dependências | CI; o histórico de `ci.yml` foi reescrito com aprovação |
| #5 | `common`: eventos, validação de schema, JSON | testes unitários, 97 % de cobertura |
| #6, #7 | `generator`: núcleo da simulação e serviço Kafka | testes unitários e de integração; uma verificação por mutação; rodou no Compose; sobreviveu a uma queda do Kafka |
| #4 | Docker Compose com Kafka | script de smoke, persistência dos volumes, rodou no Compose |
| #8, #9 | `normalizer`: motor de regras, topologia Kafka Streams | testes de integração; rodou no Compose: 347.955 eventos entrando, 347.955 saindo, lag 0 |
| #10 | `batch-aggregator` | testes de integração; rodou no Compose; igual a um recálculo independente |
| #11, #12 | Streaming: estado de usuário para país, agregações por minuto | testes unitários e de integração, incluindo reinício a partir do checkpoint; rodou no Compose; resultado exatamente igual a um recálculo independente em 9 minutos fechados |
| #13 | ADRs, README final, módulo E2E, job e2e no CI | E2E-1 a E2E-9 passam localmente; 10 de 10 (com NF-5) passam no CI |
| #31 | Toda regra de qualidade declara `new-field`; um campo novo nunca sobrescreve (`target-exists`); filtro opcional `events` ([ADR 0025](adr/0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)) | testes unitários; CI incluindo E2E |
| #33, #34, #35 | Lacunas do normalizer: contrato com os jobs Spark verificado na inicialização; regras e mapeamentos montados no deploy ([ADR 0026](adr/0026-rules-and-mappings-mounted-at-deploy-time.pt-BR.md)); transformações de evento e regras construídas em código ([ADR 0027](adr/0027-event-level-transformations.pt-BR.md)). Status por lacuna: [`gap-analysis-normalizer.html`](gap-analysis-normalizer.html) | testes unitários, uma verificação por mutação, um teste de integração novo; CI incluindo E2E |
| #29 | Scripts que gravam um vídeo de demonstração legendado por componente e um do sistema inteiro ([`demo/README.md`](../demo/README.pt-BR.md)); os vídeos estão no repositório em [`demo/videos/`](../demo/videos/) (#52) | os cinco vídeos gravados de novo em 2026-11-29 no perfil leve, depois de o `mvn verify` passar (321 testes); shellcheck no CI |
| #54 a #57 | Todo documento em inglês, português do Brasil e espanhol, com uma linha de línguas abaixo de cada título ([ADR 0028](adr/0028-documentation-in-three-languages.pt-BR.md)); os vídeos continuam em inglês | `CheckDocs` no CI (links, as duas traduções presentes); as âncoras das traduções conferidas uma vez com um script |

## Verificado em execução real

Detalhes, configurações e a máquina estão em [`benchmarks.pt-BR.md`](benchmarks.pt-BR.md).

- Generator: cerca de 4.800 eventos/s em 6 partições; nenhuma falha enquanto o Kafka ficou parado por 25 s.
- Normalizer: 347.955 eventos em `game-events`, 347.955 em `game-events-clean`, lag de consumidor 0.
- Job batch: 40 linhas e 17.667 usuários distintos sobre 216.899 eventos, igual a um recálculo separado em Python.
- Job de streaming: resultado exatamente igual a um recálculo separado em 9 minutos fechados (413.301 eventos), nos dois datasets; backlog esvaziado a cerca de 25 mil eventos/s (global) e 11,5 mil (por país) com 2 CPUs e 1,5 GB.
- Suíte E2E no CI (runner hospedado pelo GitHub): 10 de 10, NF-5 incluído (o normalizer roteou todos os eventos de 60 s a 5000 eventos/s). A primeira execução no CI expôs uma suposição de tempo no E2E-8 (uma pausa fixa de 10 s); agora ele espera o log de progresso do job de streaming.
- Bugs que só rodar as coisas encontrou: o normalizer ficava morto depois de iniciar antes de o seu tópico de origem existir, e o job de streaming caía com um tópico ausente; `close()` esperava minutos por eventos atrasados; `setTimeoutTimestamp` é inválido para timeouts em tempo de processamento; um número como `1e999` derrubava o normalizer (poison pill); um `init` e um evento no mesmo milissegundo davam um país que dependia da ordem de chegada; as 200 partições de shuffle do Spark mantinham 2 CPUs ocupadas mesmo parado; o container sem root não conseguia escrever em um volume novo; e, no módulo E2E, um nome de projeto do Compose aleatório e uma `AnalysisException` do Spark não tratada.

## Não verificado

- **Uma carga sustentada de 10 minutos** (o NF-5 rodou só 60 s, no CI).
- **`setup.sh` de ponta a ponta.** A varredura de dependências que ele roda baixa a base do NVD, o que leva mais de uma hora sem uma chave de API; só os passos antes da varredura, e o passo do `JAVA_VERSION` em uma cópia, foram testados.
- **Varredura de dependências no CI.** Não está no CI (ADR 0015); as dependências do Spark e do Kafka nunca foram varridas.
- Latência de uma linha de minuto com 8 partições de shuffle (medida só com 200: 152 a 169 s com um watermark de 120 s); eventos entregues muito atrasados (desligados de propósito nas verificações); as classes `Main` dos serviços (rodadas só no Compose, então a cobertura dos módulos é de 88 a 90 %).
- Toda medição local é uma execução única em um laptop compartilhado.

## Tags de nível

Criadas em 2026-11-27 pela regra da seção 9 de [`test-plan.pt-BR.md`](test-plan.pt-BR.md), depois de os testes unitários passarem em cada commit marcado (a suíte E2E só faz parte do último, rodada no CI para o PR #30):

| Tag | Commit | O que funciona a partir dali |
|-----|--------|------------------------------|
| `level-2-semi-pro` | `9130045` (#26, topologia do normalizer) | generator e normalizer |
| `level-1-beginner` | `e563951` (#27, job batch) | generator, normalizer e batch diário |
| `level-3-pro` | `08c7535` (#30, merge final) | o pipeline inteiro, suíte E2E incluída |

As correções das lacunas do normalizer (#33 a #35) vieram depois de `level-3-pro` e só estão no `main`.

## O que falta

1. **CI e segurança.** Decidir se a varredura de dependências volta (configurar o secret de repositório `NVD_API_KEY` e depois adicionar o job de volta, como o ADR 0015 descreve).
2. **Perguntas em aberto ao recrutador** (`Q1` a `Q15` em [`assumptions.pt-BR.md`](assumptions.pt-BR.md)): só volume, níveis, eventos inválidos e uso de IA têm resposta; o resto continua como premissa.
3. **Opcional: o teste de carga de 10 minutos.** `mvn -B -ntp -pl e2e -am verify -Pe2e -Dit.test=LoadE2E -De2e.load.seconds=600`. Precisa de uma máquina livre; pare os outros containers Docker antes.

## Retomar

```sh
git checkout main && git pull
./setup.sh                      # lento na primeira vez (varredura de dependências); defina NVD_API_KEY no .env para acelerar
KAFKA_PARTITIONS=2 GENERATOR_EVENTS_PER_SECOND=100 \
  docker compose up -d --build kafka generator normalizer streaming-aggregator    # execução leve
docker compose down -v          # sempre ao terminar
```

Trabalho novo sai do `main`; o CI roda nos pull requests para o `main`.
