# e2e

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** desenvolvedores · **Responde:** o que a suíte de ponta a ponta verifica, como rodá-la e o que suas execuções encontraram

Testes de ponta a ponta do pipeline inteiro sobre o `docker-compose.yml` real.

**Status: E2E-1 a E2E-9 passam localmente; no runner do GitHub (2026-11-25) os 10 passam, NF-5 (5000 eventos/s) incluído. A primeira execução no CI falhou no E2E-8 por uma suposição de tempo, já corrigida (veja Esperas).** A suíte rodou em 2026-11-24 com um perfil de recursos leve (veja `docs/benchmarks.md` para a máquina): uma execução completa das quatro classes passou em 9 de 9 testes em 5 min 58 s. Execuções anteriores da mesma suíte tinham falhado, e cada falha era um defeito real que foi corrigido (listados abaixo). Um vídeo de demonstração dessa execução foi feito com as ferramentas em `~/projects/e2e-demo-tools` (fora do repositório). Veja [`docs/STATUS.md`](../docs/STATUS.pt-BR.md).

## Como funciona

- O `ComposeContainer` do Testcontainers (versão do BOM do POM pai) sobe o arquivo compose real em modo local: o CLI do Docker do host constrói as imagens a partir dos jars dos módulos e roda os serviços. Cada classe de teste sobe o próprio stack e remove seus volumes no final (`down -v`), então as classes não veem os dados umas das outras.
- Os testes publicam eventos conhecidos em `game-events` com um producer Kafka no host (`localhost:29092`, o listener EXTERNAL, só loopback) e leem de volta `game-events-clean` e `game-events-unknown`.
- A saída Parquet é copiada para fora do volume com `docker compose cp streaming-aggregator:/data/output ...` e lida com o Spark em modo local dentro da JVM de teste. A cópia é repetida até as linhas esperadas existirem (uma cópia feita enquanto o job escreve pode ser inconsistente; o polling tenta de novo).
- Todo o resto de que os cenários precisam (matar e iniciar serviços, rodar o job batch, salvar logs) é um comando `docker compose -p miniclip-e2e ...` simples, porque o `ComposeContainer` só inicia e para.
- As verificações usam o **tempo do evento**: os eventos trazem timestamps fixos de 2026, e um evento final bem mais tardio fecha os minutos testados. Os testes não esperam minutos de relógio. As únicas esperas fixas estão listadas em "Esperas" abaixo.
- Escala pequena: 3 partições, generator a 20 eventos/s (5000 só no teste de carga), trigger de streaming de 2 s, os limites de memória e CPU do arquivo compose.
- O módulo não depende dos outros módulos: ele só fala com o Kafka e com os arquivos Parquet.

## Rodar

Precisa de Docker com o plugin `docker compose`, Java 21 e Maven (`./setup.sh` instala os runtimes). Os jars dos módulos precisam existir antes, porque o arquivo compose constrói as imagens a partir deles.

```sh
mvn -B -ntp package -DskipTests          # constrói os jars de que as imagens precisam (grandes: incluem o Spark)
mvn -B -ntp -pl e2e -am verify -Pe2e     # roda os testes E2E
```

O `-am` só adiciona o POM pai (este módulo não depende de nenhum outro), então nenhum teste de outro módulo roda. O `mvn verify` simples não roda estes testes: os nomes deles terminam em `E2E`, que o Surefire e o Failsafe não selecionam, e só o profile `e2e` inclui `**/*E2E.java`.

`JAVA_VERSION` é lido do ambiente, ou do `.tool-versions` por meio de `scripts/java-version.sh` (o arquivo compose o exige). Os logs de todos os serviços de todas as classes são salvos em `e2e/target/e2e-logs/<class-stack>.log`.

| Propriedade | Padrão | Significado |
|-------------|--------|-------------|
| `-De2e.load.seconds=600` | 60 | Duração da verificação de carga (NF-5); use 600 à mão antes da tag final |

## Testes

| Id | Teste | Classe e método | Status |
|----|-------|-----------------|--------|
| E2E-1 | Todos os serviços estão rodando, o broker saudável, nenhum container reiniciou | `StackSmokeE2E.e2e1_everyServiceIsUpAndStaysUp` | passou (2026-11-24) |
| E2E-2 | Os eventos gerados chegam a `clean`, os dois datasets por minuto ganham linhas, o batch diário de hoje os lê | `StackSmokeE2E.e2e2_generatedEventsReachBothParquetDatasetsAndTheBatch` | passou (2026-11-24) |
| E2E-3 | Uma entrada conhecida dá as linhas diárias e por minuto calculadas à mão | `KnownInputE2E.e2e3_knownInputGivesTheExpectedRows` | passou (2026-11-24) |
| E2E-4 | As compras e a receita por minuto são iguais aos totais calculados a partir de `game-events-clean` | `KnownInputE2E.e2e4_perMinuteTotalsEqualTheTotalsFromTheCleanTopic` | passou (2026-11-24) |
| E2E-5 | Eventos inválidos pelo schema, sem mapeamento e malformados estão em `game-events-unknown` com o seu motivo e em nenhum relatório | `KnownInputE2E.e2e5_dirtyEventsNeverReachTheReports` | passou (2026-11-24) |
| E2E-6 | Um usuário sem `init` conta no global e em nenhuma linha por país | `KnownInputE2E.e2e6_usersWithoutInitAreNotInTheCountryDatasets` | passou (2026-11-24) |
| E2E-7 | Normalizer e job de streaming mortos no meio da execução: a saída é igual à da execução sem reinícios, sem duplicatas em `clean` | `ResilienceE2E.e2e7_killingTheNormalizerAndTheStreamingJobDoesNotChangeTheOutput` | passou (2026-11-24) |
| E2E-8 | Um watermark maior conta um evento atrasado que um pequeno descarta (dois stacks, 10 s e 300 s) | `WatermarkE2E.e2e8_aLargerWatermarkCountsTheLateEvent` | passou (2026-11-24) |
| E2E-9 | Um usuário com `init` em `BR` aparece como `BRAZIL` nos datasets diário, de receita e de partidas | `KnownInputE2E.e2e9_countryNameIsUsedInEveryDataset` | passou (2026-11-24) |
| NF-5 | Carga a 5000 eventos/s: o normalizer roteia todos os eventos de entrada | `LoadE2E.nf5_theNormalizerRoutesEveryEventOfTheLoad` | passou no runner do GitHub (2026-11-25, 60 s), nunca rodou localmente |

A entrada calculada à mão e as linhas esperadas estão documentadas no Javadoc de [`KnownScenario`](src/test/java/com/miniclip/challenge/e2e/KnownScenario.java).

## O que não é coberto, e por quê

- **"Saudável" do E2E-1**: só o Kafka tem health check no `docker-compose.yml`. Para os outros serviços o teste verifica "rodando e sem reiniciar"; o funcionamento deles é provado pelo E2E-2. Adicionar health checks a eles seria uma mudança no arquivo compose fora desta issue.
- **Texto "os dois datasets Parquet" do E2E-2**: o teste verifica os dois datasets por minuto do stream e, depois de rodar o job batch de hoje, o dataset diário.
- **E2E-3 e E2E-9 na saída do generator**: eles usam eventos fixos publicados, não a saída do generator, para que as linhas esperadas possam ser calculadas à mão. A validade do generator é coberta pelos testes do `generator` e pelo E2E-2.
- **NF-5, lag do job de streaming**: o Spark Structured Streaming não confirma offsets em um grupo de consumidores, então o Kafka não tem lag para ler dele. O teste verifica o normalizer (todo evento bruto está em `clean` ou `unknown`, e nenhum em `unknown`). Uma verificação de que as contagens de linhas no Parquet igualam a entrada não está implementada: o generator envia eventos atrasados que o job de streaming descarta por design, então a igualdade não vale.
- **NF-5, job batch**: não faz parte do teste de carga.
- **E2E-7, reinício do Kafka**: não coberto; só o normalizer e o job de streaming são mortos.

## Esperas

Onde existe um sinal, os testes fazem polling com timeout (`Wait.until`). Restam esperas fixas em dois lugares: uma janela de 20 s no E2E-1 para que um loop de quedas apareça na contagem de reinícios, e a duração da carga no NF-5. O E2E-8 pausava 10 s para que o evento atrasado fosse lido por um micro-batch posterior ao que moveu o watermark; no runner do GitHub o job Spark ainda estava iniciando depois de 10 s, um batch leu os dois eventos e o atrasado foi contado. Agora ele espera o próprio log de progresso do job (escrito no fim de cada batch) mostrar que os eventos anteriores foram lidos.

## O que as execuções reais encontraram

As primeiras execuções desta suíte encontraram defeitos, todos corrigidos. A maioria estava na suíte; três estavam no produto:

- **Suíte:** o Testcontainers dá ao projeto do Compose um sufixo aleatório (os utilitários usavam um nome fixo e não encontravam nada); uma pasta Parquet ainda sem arquivo lança uma `AnalysisException` do Spark, que não é `RuntimeException` e escapava da nova tentativa; e um dataset de streaming copiado não podia ser lido no host, porque o log `_spark_metadata` do sink de arquivos lista os caminhos absolutos **do container**, então o Spark não encontrava nenhum dos arquivos (o log agora é removido da cópia descartável antes da leitura).
- **Produto, inicialização a frio (E2E-1 e E2E-2):** o normalizer iniciava antes de o generator ter criado `game-events`, ia para `ERROR` (`MissingSourceTopic`) e ficava vivo sem fazer nada, então o Docker nunca o reiniciava; e o job de streaming caía quando `game-events-clean` ainda não existia. Os dois agora esperam o seu tópico de origem, e o normalizer sai em um erro fatal para que o Docker o reinicie.

## Uso de recursos

A suíte usa um perfil leve de propósito (o laptop em que foi escrita fica sobrecarregado com facilidade): limites pequenos de CPU e memória por serviço (veja `Stack.java`), Spark em `local[1]`, 4 partições de shuffle e uma JVM de teste de 512 MB. Os picos medidos durante a execução que passou estão em [`docs/benchmarks.md`](../docs/benchmarks.pt-BR.md). Rode uma classe por vez com `-Dit.test=<Class>`; pule o `LoadE2E` a menos que a máquina esteja livre.
