# Benchmarks

[English](benchmarks.md) · **Português** · [Español](benchmarks.es.md)

> **Para:** avaliadores, operadores · **Responde:** o que foi medido, em qual máquina, com quais configurações, e o que não foi medido

Cada número abaixo foi medido na máquina descrita aqui. Os resultados em outro hardware serão diferentes; quando isso acontecer, rode os comandos de novo e atualize este arquivo (com a nova máquina).

## Máquina

| Item | Valor |
|------|-------|
| CPU | Intel Core i7-13650HX, 10 núcleos / 20 threads, 24 MiB de L3 |
| Memória | cerca de 7,6 GiB visíveis para o ambiente (VM do WSL2), 2 GiB de swap |
| SO | Ubuntu 24.04.4 LTS no WSL2 (kernel 6.6.87.2-microsoft-standard-WSL2), x86_64, host Windows |
| Docker | Docker Desktop, engine 29.5.2, 20 CPUs e 8 GB disponíveis para os containers |
| Java / Maven | OpenJDK 21.0.2, Maven 3.9.9 |
| Disco | ext4 em um disco virtual (1 TB, 60 GB usados) |

Ressalvas: a máquina tem uma CPU de laptop rodando tudo em uma VM do WSL2 e também rodava containers sem relação durante as medições, então os números têm ruído e uma execução limpa pode ser mais rápida. Kafka, generator, normalizer e os jobs Spark compartilharam as mesmas 20 threads e 8 GB. São execuções únicas, não médias.

## Resultados

| O quê | Configuração | Resultado | Como foi medido |
|-------|--------------|-----------|-----------------|
| Vazão do generator | `generator` + Kafka de nó único no Compose, alvo de 5000 eventos/s, 6 partições | cerca de 4.800 eventos/s enviados, `failed` fica em 0 | contador `sent` do log `progress` ao longo de 10 s |
| O generator sobrevive a uma queda do Kafka | Kafka parado por 25 s e depois iniciado | `failed` fica em 0, o envio é retomado | log `progress` antes e depois |
| O normalizer acompanha | generator a 5000 eventos/s, depois parado | 347.955 eventos em `game-events`, 347.955 em `game-events-clean`, lag de consumidor 0 | offsets finais dos tópicos, contador de progresso do `normalizer` e `kafka-consumer-groups` |
| Job batch | 216.899 eventos limpos (cerca de 1 minuto de saída do generator), Spark em modo local em um container | 40 linhas em cerca de 10 s, 17.667 usuários distintos no total, igual a um recálculo independente em Python | log `done` do job e um script separado sobre o tópico |
| Correção do job de streaming | Stack leve: generator a 100 eventos/s (parcela muito atrasada 0), 2 partições do Kafka, cerca de 6 minutos; depois 413.301 eventos reprocessados a partir do offset mais antigo | 9 minutos fechados: todas as linhas de `minute_global` e `minute_by_country` (180) iguais a um recálculo independente em Python (compras, receita decimal, usuários distintos, partidas por país) | stack do `docker compose`; tópico exportado com `kafka-console-consumer`, Parquet copiado para fora do volume, comparado só nos minutos que o Spark tinha emitido |
| Esvaziamento do backlog pelo job de streaming | 413.301 eventos já em `game-events-clean` (generator a cerca de 2000 eventos/s por cerca de 3,5 minutos), job iniciado a partir de um checkpoint limpo, `local[2]`, limite de 2 CPUs e 1,5 GB, 8 partições de shuffle, trigger de 10 s | backlog inteiro em um micro-batch: `minute_global` pronto 16 s depois de a consulta iniciar (cerca de 25.000 eventos/s), `minute_by_country` pronto 36 s depois (cerca de 11.500 eventos/s, 1.239.903 linhas depois de a partida ser dividida por jogador); as duas consultas dividem as mesmas 2 CPUs | linhas do log `progress` e horários de `query started` |
| CPU do job de streaming parado | mesmo container, sem eventos novos | cerca de 0,5 % de uma CPU com 8 partições de shuffle; cerca de 200 % (o limite inteiro) com o padrão do Spark, 200 | `docker stats --no-stream`, mesmo job antes e depois da configuração |
| Latência do job de streaming | execução ao vivo a 100 eventos/s, 200 partições de shuffle | a linha de um minuto aparece 152 a 169 s depois do fim desse minuto: o watermark de 120 s mais 30 a 50 s de trigger e de tempo de batch | horário de modificação dos arquivos Parquet comparado ao fim do minuto |

## Configurações das execuções de streaming

- `JAVA_VERSION=21 KAFKA_PARTITIONS=2 GENERATOR_VERY_LATE_SHARE=0`; `GENERATOR_EVENTS_PER_SECOND=100` para as execuções de correção e latência, `2000` para encher o backlog.
- Limites do Compose como estão no repositório: Kafka 1,5 CPU e 1 GB, generator 0,5 CPU e 384 MB, normalizer 1 CPU e 768 MB, streaming-aggregator 2 CPUs e 1,5 GB (`-Xmx768m`, `local[2]`).
- Watermark de 120 s, trigger de 10 s. Cada número é uma execução em um laptop que também rodava containers sem relação, então trate os números como ordem de grandeza.
- A CPU do job de streaming parado foi descoberta por este benchmark: com o padrão de 200 partições de shuffle, `minute_by_country` ficou com 134 entradas (arquivos Parquet minúsculos) depois de esvaziar o backlog, e com 15 usando 8 partições.
- A primeira execução de correção (100 eventos/s, 39.377 eventos, 5 minutos fechados) mostrou 2 diferenças por país de uma partida no primeiro minuto: um `init` e uma partida no mesmo milissegundo. Elas foram corrigidas tratando o `init` primeiro, e o reprocessamento acima é a nova verificação.
- Memória vista no `docker stats`: streaming-aggregator 0,7 a 1,0 GB, Kafka cerca de 0,55 a 0,7 GB, normalizer cerca de 0,14 GB, generator cerca de 0,1 GB.

## Execução E2E, perfil de recursos leve

Uma execução completa das quatro classes E2E em 2026-11-24, na máquina acima, com o perfil leve do E2E: Kafka 1 CPU e 768 MB, normalizer 0,5 CPU e 512 MB, job de streaming 1 CPU e 1,25 GB com Spark `local[1]` e 4 partições de shuffle, generator 0,25 CPU e 256 MB, job batch 1 CPU e 1,25 GB; 3 partições, generator a 20 eventos/s; a JVM de teste limitada a 512 MB. O teste de carga de 5000 eventos/s (NF-5) não fez parte dela.

| Resultado | Valor |
|-----------|-------|
| Testes | 9 de 9 passaram (E2E-1 a E2E-9) |
| Tempo total da execução | 5 min 58 s: `KnownInputE2E` 64 s, `StackSmokeE2E` 89 s, `WatermarkE2E` 90 s, `ResilienceE2E` 110 s |

Picos amostrados com `docker stats` a cada 10 s (69 amostras; um pico mais curto pode passar despercebido). A CPU é uma porcentagem de um núcleo, então 104 % é cerca de um núcleo:

| Serviço | Pico de CPU | Pico de memória |
|---------|-------------|-----------------|
| kafka | 104 % | 450 MiB |
| streaming-aggregator | 104 % | 557 MiB |
| batch-aggregator (rodado sob demanda) | 99 % | 376 MiB |
| normalizer | 50 % | 123 MiB |
| generator | 24 % | 72 MiB |

Execução única em um laptop compartilhado. A mesma suíte com os limites padrão (mais pesados) não foi medida, porque deixou a máquina lenta demais para usar.

## NF-5 no CI, runner hospedado pelo GitHub

O teste de carga da suíte E2E (`LoadE2E`, NF-5) no GitHub Actions, execução de CI `45741205167` para o commit `62225eb`. Rodou em 2026-11-26.

| Máquina | Valor |
|---------|-------|
| Runner | `ubuntu-latest` hospedado pelo GitHub, imagem `ubuntu-26.04` versão 20261122.9.1, um runner padrão de um repositório privado |
| Memória | 7.931 MB, como informado pelo Docker ao Testcontainers |
| CPU | 2 vCPUs, segundo a documentação do GitHub para esse tamanho de runner. Não medido |
| Java | 21.0.2, do `.tool-versions` |

O teste faz o seguinte:
- sobe o Kafka, o generator, o normalizer e o job de streaming com os limites leves do E2E (veja `Stack.java` em `e2e/`), com 6 partições e o generator configurado para 5000 eventos/s;
- deixa rodar por 60 s e para o generator;
- verifica que todo evento em `game-events` chega a `game-events-clean` ou `game-events-unknown`, e que nenhum é unknown.

| Resultado | Valor |
|-----------|-------|
| Desfecho | passou: todo evento bruto foi roteado, nenhum para `unknown` |
| Tempo do teste | 86,9 s, incluindo a inicialização, os 60 s de carga e o esvaziamento |
| Eventos produzidos e a taxa que o generator alcançou | não registrados pelo teste |

É uma execução única em um runner de CI compartilhado, então trate-a como uma verificação de que o pipeline acompanha por 60 s, não como uma medição de vazão.

## Ainda não medido

- Carga sustentada por 10 minutos (NF-5 no [plano de testes](test-plan.pt-BR.md)), e a taxa que o generator realmente alcança no CI.
- O job de streaming sob uma carga ao vivo sustentada acima de 100 eventos/s (acima disso só foi medido o esvaziamento do backlog), e sua latência com 8 partições de shuffle.
- Comportamento em mais de uma máquina ou com o broker Kafka em hardware separado.
