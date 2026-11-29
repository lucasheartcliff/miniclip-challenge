# Plano de testes

[English](test-plan.md) · **Português** · [Español](test-plan.es.md)

> **Para:** desenvolvedores, avaliadores · **Responde:** quais testes existem para quê (`UT`, `IT`, `CT`, `E2E`, `NF`), onde cada tipo roda e como gerar o relatório de testes e criar as tags de nível

Como cada componente é verificado sozinho e como os componentes são verificados juntos. Os ids de requisito vêm de [`Requirements.md`](../Requirements.pt-BR.md); as decisões de comportamento, de [`assumptions.pt-BR.md`](assumptions.pt-BR.md).

## 1. Estratégia

Quatro camadas, das baratas e numerosas às caras e poucas (a pirâmide de testes):

| Camada | Escopo | Dependências | Roda |
|--------|--------|--------------|------|
| Unitário (`UT`) | Uma classe ou função | Nenhuma | Todo build |
| Integração de componente (`IT`) | Um módulo de ponta a ponta contra infraestrutura real | Kafka em container (Testcontainers); Spark em modo local; `TopologyTestDriver` para as topologias do Kafka Streams | Todo build no CI |
| Contrato (`CT`) | Os dados passados de um módulo para o próximo | JSON Schemas em `challenge/schemas/` mais o schema do evento limpo | Todo build |
| Sistema (`E2E`) | O stack inteiro como é entregue | `docker compose` com todos os serviços | CI (job próprio) e localmente antes de uma tag de release |

Regras:

- Nenhum mock na fronteira do Kafka em `IT` e `E2E`: é usado um broker real (padrão global de testes).
- O tempo é injetado (um `Clock`), nunca lido do relógio do sistema, para que janelas e watermarks sejam determinísticos.
- `IT` e `E2E` fazem asserções sobre saídas observáveis (conteúdo dos tópicos, linhas Parquet), não sobre estado interno.
- Um teste cita o requisito que cobre (`REQ-*`) no seu nome de exibição ou no Javadoc.
- Meta de cobertura para código novo: 100 %, medida nos testes unitários e de componente.

## 2. Testes unitários por componente

### `common`

| Id | Teste | Cobre |
|----|-------|-------|
| UT-C-1 | Cada schema aceita um evento válido e rejeita: campo obrigatório ausente, tipo errado, propriedade extra | REQ-EVT-6 |
| UT-C-2 | `user-id` aceita string e inteiro; rejeita vazio e com mais de 50 caracteres | REQ-EVT-6 |
| UT-C-3 | `match.game-tier` é lido como 1..5 apesar do `minimum` duplicado | premissas |
| UT-C-4 | A serialização JSON faz ida e volta de todo tipo de evento sem perder campos | REQ-EVT-6 |

### `generator`

| Id | Teste | Cobre |
|----|-------|-------|
| UT-G-1 | O primeiro evento emitido de um usuário é sempre `init` | REQ-EVT-2 |
| UT-G-2 | `match` só envolve dois usuários distintos que já enviaram `init` | REQ-EVT-3, REQ-EVT-4 |
| UT-G-3 | `in-app-purchase` só é emitido para usuários que já enviaram `init` | REQ-EVT-2, REQ-EVT-5 |
| UT-G-4 | Todo evento gerado valida contra o seu schema | REQ-EVT-6 |
| UT-G-5 | `time` é epoch em milissegundos vindo do relógio injetado | premissas |
| UT-G-6 | Os países são códigos ISO 3166-1 alpha-2 válidos | premissas |
| UT-G-7 | As taxas de eventos atrasados e as faixas de atraso seguem a configuração (aleatório com semente) | premissas |
| UT-G-8 | A mesma semente produz a mesma sequência de eventos | reprodutibilidade |
| UT-G-9 | Uma configuração inválida (taxa negativa, taxa > 1) falha na inicialização com uma mensagem clara | robustez |

### `normalizer`

| Id | Teste | Cobre |
|----|-------|-------|
| UT-N-1 | A regra de maiúsculas transforma um campo string e deixa os outros campos intactos | REQ-SP-2 |
| UT-N-2 | A regra de id -> nome mapeia `BR` para `BRAZIL` no campo de destino e mantém o campo de origem | REQ-SP-3 |
| UT-N-3 | Um id sem mapeamento gera um resultado "unmapped", não uma exceção | premissas |
| UT-N-4 | Um `user-id` inteiro vira string | premissas |
| UT-N-5 | Uma regra para um campo novo é adicionada só com configuração, sem mudança de código | REQ-SP-4, REQ-SP-5 |
| UT-N-6 | Uma transformação nova é adicionada com uma classe mais uma entrada no registro; um nome de transformação desconhecido falha na inicialização | REQ-SP-4, REQ-SP-5 |
| UT-N-7 | As regras se aplicam em uma ordem definida; regras que sobrescrevem são idempotentes quando aplicadas duas vezes | correção |
| UT-N-8 | O arquivo de mapeamento não tem chaves duplicadas e todo código alpha-2 está em maiúsculas | qualidade dos dados |
| UT-N-9 | Cada regra declara `new-field`; combinações inválidas de `new-field`, `target` e `events` falham no carregamento; uma regra de campo novo nunca sobrescreve (`target-exists`) e uma lista `events` limita a regra a esses tipos de evento | REQ-SP-3, REQ-SP-4, ADR 0025 |
| UT-N-10 | Na inicialização, o normalizer limpa uma amostra de cada tipo de evento com as regras carregadas e se recusa a iniciar quando um campo que os jobs Spark leem (`CleanEventContract`) está ausente, tem o tipo errado, ou a amostra é rejeitada | contrato de dados, lacuna G6 |
| UT-N-11 | Uma regra com `"input": "event"` calcula um campo novo a partir de vários campos de um tipo de evento, vê os campos escritos por regras anteriores, não consegue mudar o evento e segue `target-exists`; `input`, `field`, `new-field` ou tipo de transformação inconsistentes falham no carregamento; regras construídas com `Normalizer.of` passam pelas mesmas verificações | REQ-SP-4, lacunas G3 e G4 |

### `batch-aggregator`

| Id | Teste | Cobre |
|----|-------|-------|
| UT-B-1 | Conta usuários distintos por `(day, country_name, platform)` | REQ-B-S3 |
| UT-B-2 | Um usuário com vários `init` na mesma combinação conta uma vez | premissas |
| UT-B-3 | Um usuário em duas combinações conta uma vez em cada | premissas |
| UT-B-4 | Os limites do dia são UTC (eventos às 23:59:59.999 e 00:00:00.000) | premissas |
| UT-B-5 | Só eventos `init` contribuem; compras e partidas são ignoradas | premissas |
| UT-B-6 | Uma entrada vazia produz um resultado vazio, não um erro | robustez |

### `streaming-aggregator`

| Id | Teste | Cobre |
|----|-------|-------|
| UT-S-1 | As compras por minuto são contadas corretamente | REQ-P-1 |
| UT-S-2 | A receita soma como um `DECIMAL(38,18)` exato, sem arredondamento (0.1 + 0.2 é 0.3; 0.999 e 12.345 são mantidos; ADR 0024) | REQ-P-2 |
| UT-S-3 | Os usuários distintos por minuto incluem `init`, usuários de compras e os dois jogadores da partida, com `user-b` contado quando as informações pós-partida estão ausentes | REQ-P-3 |
| UT-S-4 | A receita por país usa o país do estado | REQ-P-4 |
| UT-S-5 | Uma partida conta uma vez por país de jogador; jogadores do mesmo país contam uma vez | REQ-P-5 |
| UT-S-6 | Um usuário sem país conhecido conta no global e não por país; nenhum país substituto | premissas |
| UT-S-7 | O `init` mais recente prevalece no estado de país | premissas |
| UT-S-8 | As entradas do estado expiram depois do TTL | premissas |
| UT-S-9 | As janelas usam o tempo do evento; um evento além do watermark configurado é descartado e contado | premissas |
| UT-S-10 | O valor do watermark vem da configuração e muda quais eventos são descartados | premissas |

## 3. Testes de integração de componente

Cada um sobe a infraestrutura real de que precisa e verifica a saída observável do módulo.

| Id | Módulo | Teste | Cobre |
|----|--------|-------|-------|
| IT-G-1 | `generator` | Contra um Kafka real, os eventos aparecem em `game-events`, todos válidos pelo schema, com chave `user-id` | REQ-B-K2, REQ-B-K3 |
| IT-G-2 | `generator` | Consumindo o tópico desde o início, o primeiro registro de cada usuário é um `init` (ordem por partição preservada) | REQ-EVT-2 |
| IT-G-3 | `generator` | O tópico é criado automaticamente quando não existe | REQ-B-K4 |
| IT-G-4 | `generator` | Kafka indisponível no início: o producer tenta de novo com backoff e se recupera quando o Kafka volta | resiliência |
| IT-N-1 | `normalizer` | Um evento bruto publicado em `game-events` chega em `game-events-clean` com `platform` em maiúsculas e `country_name` adicionado | REQ-SP-2, REQ-SP-3, REQ-SP-6 |
| IT-N-2 | `normalizer` | Um id de país sem mapeamento chega sem alteração em `game-events-unknown` com `reason: unmapped-id`, e não em `clean` | REQ-SP-6 |
| IT-N-3 | `normalizer` | Um evento inválido pelo schema vai para `unknown` com `reason: schema-invalid` | premissas |
| IT-N-4 | `normalizer` | Bytes que não são JSON vão para `unknown` com `reason: malformed` e a aplicação continua rodando | premissas |
| IT-N-5 | `normalizer` | Nenhum evento aparece nos dois tópicos de saída, em um lote misto de eventos válidos e inválidos | premissas |
| IT-N-6 | `normalizer` | Depois de um reinício no meio de um lote não há duplicatas na saída (exactly-once) | premissas |
| IT-N-7 | `normalizer` | Com `NORMALIZER_RULES_FILE` e `NORMALIZER_MAPPINGS_DIR`, o serviço usa as regras montadas (uma regra extra com um mapeamento novo) e um mapeamento de países substituído | REQ-SP-4, lacuna G1 |
| IT-B-1 | `batch-aggregator` | Lendo um conjunto conhecido de eventos do Kafka, a saída Parquet tem as linhas e valores esperados | REQ-B-S3 |
| IT-B-2 | `batch-aggregator` | Rodar o mesmo dia duas vezes deixa as mesmas linhas (sobrescrita de partição, sem duplicatas) | premissas |
| IT-B-3 | `batch-aggregator` | Rodar dois dias diferentes não mexe na partição do outro dia | premissas |
| IT-S-1 | `streaming-aggregator` | Eventos conhecidos produzem as linhas globais por minuto esperadas em Parquet | REQ-P-1..3 |
| IT-S-2 | `streaming-aggregator` | Eventos conhecidos produzem as linhas por país e minuto esperadas (receita e partidas) | REQ-P-4, REQ-P-5 |
| IT-S-3 | `streaming-aggregator` | Um evento atrasado dentro do watermark atualiza o seu minuto antes de ele fechar; um além dele é descartado | premissas |
| IT-S-4 | `streaming-aggregator` | Depois de parar e reiniciar a partir do checkpoint, o estado de país e a saída estão intactos e nenhum minuto é duplicado | premissas |
| IT-S-5 | `streaming-aggregator` | Um minuto sem eventos não produz linha | premissas |
| IT-S-6 | `streaming-aggregator` | Na primeira inicialização ele reconstrói o estado de país a partir dos eventos `init` retidos | premissas |

## 4. Testes de contrato

| Id | Produtor -> consumidor | Teste |
|----|------------------------|-------|
| CT-1 | `generator` -> `normalizer` | Uma amostra grande de eventos gerados valida contra `challenge/schemas/` |
| CT-2 | `normalizer` -> jobs Spark | Todo evento em `game-events-clean` valida contra o schema do evento limpo (`platform` em maiúsculas, `user-id` string, `country_name` presente) |
| CT-3 | `normalizer` | O schema bruto e o schema limpo só diferem nos campos que as regras mudam |
| CT-4 | jobs Spark -> leitores | Os schemas da saída Parquet (nomes e tipos de colunas) batem com os datasets documentados em `assumptions.md` |

## 5. Testes de sistema (ponta a ponta)

Rodam contra o stack completo do `docker compose` pelo módulo [`e2e`](../e2e/README.pt-BR.md) (ADR 0023). Os eventos são publicados com uma entrada fixa e depois os resultados são lidos dos tópicos e do volume de Parquet. As verificações que dependem do tempo usam o tempo do evento, então não dependem de esperas no relógio (as poucas esperas fixas estão listadas no README do módulo).

Os resultados mais recentes estão em [`test-report.html`](test-report.html) e [`STATUS.pt-BR.md`](STATUS.pt-BR.md); este plano diz o que cada teste cobre, não se ele passou.

| Id | Teste | Cobre | Implementado como |
|----|-------|-------|-------------------|
| E2E-1 | `docker compose up` em um checkout limpo sobe todos os serviços e todos ficam saudáveis | REQ-DEL-1 | `StackSmokeE2E.e2e1_everyServiceIsUpAndStaysUp` (health check do Kafka; os outros serviços não têm, então "rodando e sem reiniciar") |
| E2E-2 | Caminho feliz: os eventos gerados fluem para `clean`, e os dois datasets Parquet ganham linhas dentro de um tempo limitado | REQ-GEN-4 | `StackSmokeE2E.e2e2_generatedEventsReachBothParquetDatasetsAndTheBatch` |
| E2E-3 | Entrada conhecida -> saída esperada exata: um conjunto fixo de eventos `init`, `match` e de compra produz linhas diárias e por minuto calculadas à mão | REQ-B-S3, REQ-P-* | `KnownInputE2E.e2e3_knownInputGivesTheExpectedRows` |
| E2E-4 | Consistência: para a mesma entrada, a soma das compras e da receita por minuto é igual aos totais calculados de forma independente a partir de `game-events-clean` | REQ-P-1, REQ-P-2 | `KnownInputE2E.e2e4_perMinuteTotalsEqualTheTotalsFromTheCleanTopic` |
| E2E-5 | Dados sujos nunca chegam aos relatórios: eventos inválidos e sem mapeamento injetados aparecem em `game-events-unknown` e em nenhuma saída Parquet | REQ-GEN-3 | `KnownInputE2E.e2e5_dirtyEventsNeverReachTheReports` |
| E2E-6 | Ordem: nenhum relatório conta, nos datasets por país, uma compra ou partida cujo usuário não tem `init` | REQ-EVT-2 | `KnownInputE2E.e2e6_usersWithoutInitAreNotInTheCountryDatasets` |
| E2E-7 | Resiliência: matar e reiniciar o normalizer e o job de streaming no meio da execução; a saída final é igual à de uma execução sem reinícios | premissas | `ResilienceE2E.e2e7_killingTheNormalizerAndTheStreamingJobDoesNotChangeTheOutput` (o Kafka não é reiniciado) |
| E2E-8 | Watermark configurável: com um valor maior, um evento atrasado que antes era descartado agora é contado | premissas | `WatermarkE2E.e2e8_aLargerWatermarkCountsTheLateEvent` (dois stacks: 10 s e 300 s) |
| E2E-9 | Caminho completo do país: um usuário com `init` em `BR` produz linhas rotuladas `BRAZIL` nos datasets diário, de receita e de partidas | REQ-SP-3, REQ-P-4, REQ-P-5 | `KnownInputE2E.e2e9_countryNameIsUsedInEveryDataset` |

Diferenças em relação ao plano acima: do E2E-3 ao E2E-9 são publicados eventos fixos em vez de usar o generator, para que as linhas esperadas possam ser calculadas à mão; o E2E-6 é verificado nas saídas (um usuário sem `init` está nos números globais e em nenhuma linha por país), não inspecionando a ordem da entrada.

## 6. Verificações não funcionais

| Id | Verificação | Como |
|----|-------------|------|
| NF-1 | As dependências não têm vulnerabilidades altas ou críticas | OWASP dependency-check, rodado pelo `setup.sh` e por `mvn -Psecurity verify`; falha com CVSS >= 7; não faz parte do CI (ADR 0015) |
| NF-2 | Os logs são JSON e não contêm dados sensíveis | Teste unitário do layout do log; revisão |
| NF-3 | Os scripts shell são `sh` POSIX válido | `shellcheck` na etapa de lint |
| NF-4 | `setup.sh` é idempotente | Rodar duas vezes à mão; a segunda execução não muda nada e sai com 0 (não roda no CI) |
| NF-5 | A vazão na taxa padrão (5000 eventos/s) roda por 10 minutos sem lag de consumidor crescente no normalizer e nos dois jobs Spark, e a saída é igual à contagem de entrada | Versão de 60 segundos no job E2E (`LoadE2E`, roda no CI); versão de 10 minutos manual antes da tag final (`-De2e.load.seconds=600`). Verifica só o normalizer: todo evento bruto está em `clean` ou `unknown`. O Spark não confirma offsets, então o lag dele não é lido, e as contagens no Parquet diferem da entrada por design (eventos atrasados são descartados) |

## 7. Onde cada camada roda

| Etapa no CI | Roda |
|-------------|------|
| Lint | formatação, `shellcheck` |
| Test | `UT`, `CT`, `IT` (o Testcontainers precisa de Docker no runner) |
| Build | compilar e empacotar os jars |
| E2E (job separado, depois do Build) | `E2E`, com o stack do Compose: `mvn -pl e2e -am verify -Pe2e` |

A varredura de vulnerabilidades de dependências (NF-1) não é uma etapa do CI: ela roda no `setup.sh` e com `mvn -Psecurity verify` (ADR 0015).

O E2E é um job separado porque é lento, e seus testes não fazem parte do `mvn verify` simples (ADR 0023). Ele precisa passar antes de uma tag de nível ser criada.

## 8. Mapeamento para as issues

Cada issue lista nos critérios de aceite os ids `UT`, `IT` e `CT` que precisa entregar. Os `E2E-*` são entregues pela issue de integração final, com `E2E-1` e `E2E-2` disponíveis assim que os dois primeiros serviços rodam no Compose.

## 9. Como criar as tags de nível

Uma tag de nível marca o primeiro commit em que aquele nível funciona de ponta a ponta no stack do Compose. O job batch do Beginner lê o tópico limpo que o normalizer produz (ADR 0013), então não consegue rodar com dados reais antes de o normalizer existir. Por isso as tags seguem a ordem de entrega: `level-2-semi-pro` no merge do normalizer (generator e normalizer funcionam), `level-1-beginner` no merge do batch (generator, normalizer e batch funcionam) e `level-3-pro` no merge final (job de streaming e suíte E2E). `level-2-semi-pro` é, portanto, ancestral de `level-1-beginner`: os níveis descrevem escopo, não cronologia.

As tags são criadas pelo dono depois dos merges, não pelo trabalho deste repositório. Encontre o commit de merge de cada PR de componente e marque-o nesta ordem:

```sh
git checkout main && git pull --ff-only
git log --first-parent --oneline          # encontre o commit de merge de cada PR de componente

# 1. Semi-Pro: generator e normalizer funcionam de ponta a ponta
git tag -a level-2-semi-pro <merge-commit-of-the-normalizer-PR> -m "Level 2: Kafka Streams data quality"
# 2. Beginner: o job batch diário, que lê a saída do normalizer
git tag -a level-1-beginner <merge-commit-of-the-batch-aggregator-PR> -m "Level 1: generator and daily batch"
# 3. Pro: o job de streaming e a integração final (suíte E2E, README, ADRs)
git tag -a level-3-pro <merge-commit-of-the-final-PR> -m "Level 3: Spark Streaming minute aggregations"

git push origin level-2-semi-pro level-1-beginner level-3-pro
```

Antes de criar a tag, rode as verificações daquele ponto do histórico. A suíte E2E só faz parte do último.

## 10. Relatório de testes

[`test-report.html`](test-report.html) lista cada método de teste encontrado no código com o seu resultado vindo dos relatórios XML do Maven. Ele é gerado por [`scripts/TestReport.java`](../scripts/TestReport.java), um programa Java de arquivo único (não precisa de outro runtime):

```sh
# a partir de uma execução local (resultados tomados como atuais)
mvn verify
java scripts/TestReport.java docs/test-report.html

# a partir do CI de um commit, com resultados de integração e E2E, sem rodar nada pesado localmente
gh run download <run-id> -n test-reports -D /tmp/reports      # relatórios unitários e de integração
gh run download <run-id> -n e2e-logs -D /tmp/reports/e2e/target   # relatórios do E2E (o artefato tem raiz em e2e/target)
java scripts/TestReport.java docs/test-report.html /tmp/reports@<commit-the-run-tested>
```

Um resultado está **desatualizado** quando o código que ele exercita mudou entre o commit em que os testes rodaram e o commit atual.

## 11. Revisão de QA de 2026-11-24

Uma revisão de QA sênior da lista de testes procurou testes faltando. O que ela encontrou, e o que aconteceu com cada item:

| Prioridade | Teste faltando | Por que importa | Status |
|------------|----------------|-----------------|--------|
| P0 | Testes de regressão para os bugs de inicialização e de desligamento | normalizer antes do seu tópico, saída do normalizer em ERROR, streaming sem o seu tópico, flush do generator no SIGTERM | Feito em parte: `GracefulStop` e `FatalErrorPolicy` têm testes unitários; a ordem de inicialização ainda precisa de Docker |
| P0 | Números na configuração do generator | NaN e Infinity passavam pela proteção da taxa; a semente e o máximo de usuários saturavam | Feito: os números são interpretados de forma estrita (bug corrigido) |
| P0 | Um evento com data no futuro envenena o watermark | um evento no ano 2100 move o watermark e os eventos normais seguintes são descartados como atrasados | Em aberto: precisa de uma regra de produto sobre quão longe do relógio o tempo de um evento pode estar |
| P0 | Reexecução de um dia cujos eventos sumiram; primeira execução de um dia vazio | a partição antiga ficava; uma primeira execução falhava com `UNABLE_TO_INFER_SCHEMA` | Feito: dois bugs encontrados por testes que falhavam, corrigidos |
| P1 | Duas execuções do batch do mesmo dia ao mesmo tempo | condição de corrida na sobrescrita da partição | Em aberto |
| P1 | Duas partidas dos mesmos jogadores no mesmo milissegundo; uma partida contra si mesmo | a chave da partida é `time\|a\|b` | Feito: partida contra si mesmo testada; a colisão é um limite documentado (não há id de partida no schema) |
| P1 | Reinício do broker Kafka, partição de rede | a suíte E2E só mata o normalizer e o job de streaming | Em aberto: precisa de Docker |
| P1 | Duas instâncias do normalizer; SIGKILL em um lote grande | exactly-once só foi testado com uma instância e poucos dados | Em aberto: precisa de Docker |
| P1 | Dados hostis e de limite | limites de tamanho, unicode, inteiros enormes, chaves duplicadas, payloads de 1 MB, bytes aleatórios | Feito no nível unitário (validador e normalizer, 3.000 payloads aleatórios); não através de um Kafka real |
| P2 | Testes diferenciais e metamórficos das agregações | um modelo de referência contra o Spark em streams aleatórios | Feito: batch e streaming, sementes fixas; nenhum defeito encontrado |
| P2 | Carga e longa duração | NF-5 a 5000 eventos/s por uma hora ou mais | Feito em parte: o NF-5 passou por 60 s no CI; nenhum teste de longa duração |
| P2 | Qualidade da suíte de testes | testes de mutação, as classes `Main`, pausas fixas | Em aberto, exceto algumas verificações por mutação pontuais |
