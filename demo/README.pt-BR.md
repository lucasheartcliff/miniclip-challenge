# Vídeos de demonstração

[English](README.md) · **Português** · [Español](README.es.md)

> **Para:** avaliadores · **Responde:** o que os vídeos de demonstração mostram e como gravá-los

Scripts que gravam vídeos curtos e legendados do pipeline para quem só vai assistir: um vídeo por componente e um do sistema inteiro. Os vídeos publicados estão no repositório em [`videos/`](videos/); as saídas de trabalho de uma gravação (`out/`) são ignoradas pelo git. As legendas dos vídeos estão em inglês.

## Os vídeos

Os vídeos do repositório foram gravados em 2026-11-29. Clique em um arquivo para assistir.

| # | Vídeo | Comando | O que mostra |
|---|-------|---------|--------------|
| 1 | [`01-generator.mp4`](videos/01-generator.mp4) | `demo/record.sh generator` | Eventos publicados em `game-events`: todo usuário começa com `init`, chave pelo id do usuário, taxa constante, logs de progresso em JSON |
| 2 | [`02-normalizer.mp4`](videos/02-normalizer.mp4) | `demo/record.sh normalizer` | Eventos válidos e sujos escritos à mão: `country_name` adicionado, maiúsculas, id numérico para string; eventos `schema-invalid`, `unmapped-id` e `malformed` em `game-events-unknown` com o seu header `reason` |
| 3 | [`03-batch.mp4`](videos/03-batch.mp4) | `demo/record.sh batch` | O job Spark diário sobre uma entrada conhecida: usuários distintos por país e plataforma iguais ao cálculo à mão, e um dia sem eventos |
| 4 | [`04-streaming.mp4`](videos/04-streaming.mp4) | `demo/record.sh streaming` | O job por minuto sobre uma entrada conhecida: compras, receita, usuários distintos, receita e partidas por país; um usuário sem `init` não tem linha por país; um evento atrasado é descartado |
| 5 | [`05-system.mp4`](videos/05-system.mp4) | `demo/record.sh system` | Tudo junto, com o generator como única fonte; uso de recursos dos containers; o normalizer e o job de streaming mortos e reiniciados (clean + unknown igual ao bruto); o batch diário de hoje |

`demo/record.sh` sem argumento grava os cinco, um depois do outro. Cada vídeo abre com uma tela de título (o que o componente faz, onde ele fica no fluxo de dados) e as especificações da máquina que o rodou, e fecha com um resumo.

## O que é real e o que não é

Os comandos rodam de verdade em um stack real do Docker Compose, e cada linha no vídeo é saída desses comandos (mensagens do Kafka, linhas Parquet lidas com o DuckDB, estatísticas dos containers). Não é uma gravação de tela: a saída é registrada com horários em um arquivo cast (`demo/out/<name>.cast.tsv`) e reproduzida em uma página renderizada como vídeo, então as esperas são encurtadas e cada bloco fica na tela tempo suficiente para ser lido. O relógio na tela mostra o tempo decorrido **real**. Só as legendas (para onde olhar, e os valores esperados calculados à mão para a entrada conhecida) são escritas à mão.

A escala é pequena de propósito (o laptop em que foi feito fica sobrecarregado com facilidade): 3 partições, 20 eventos/s (50 no vídeo 5), os limites leves de CPU e memória da suíte E2E, um stack por vez, removido com os seus volumes no fim de cada cenário. A meta de 5000 eventos/s **não** é mostrada. No vídeo 5 o watermark do streaming é de 20 s em vez de 120 s, para que as primeiras linhas apareçam em minutos; a tela de título diz isso.

## Como gravá-los

Precisa de Docker com o plugin compose, Node 18+ e `ffmpeg`, além dos jars dos módulos (as imagens são construídas a partir deles). O script instala o Playwright em `demo/node_modules` (ignorado pelo git). Os arquivos Parquet são lidos com a imagem `duckdb/duckdb`, baixada no primeiro uso.

```sh
mvn -B package -DskipTests      # constrói os jars dos módulos
demo/record.sh                  # todos os vídeos, em demo/out/<scenario>.mp4 (e .webm)
demo/record.sh normalizer       # ou um: generator | normalizer | batch | streaming | system
cp demo/out/*.mp4 demo/videos/  # para publicar uma gravação nova: substitui os vídeos do repositório
```

Mantenha a carga baixa: não rode outros containers pesados ao mesmo tempo.

## Arquivos

| Caminho | Papel |
|---------|-------|
| `record.sh` | Ponto de entrada: verifica as ferramentas e os jars, roda um cenário, renderiza o seu vídeo |
| `scenarios/*.sh` | Um script por vídeo: títulos, legendas e os comandos reais |
| `lib/cast.sh` | Utilitários: perfil leve, subir e derrubar o stack, producer e consumer Kafka, DuckDB sobre o volume de Parquet, registros do cast |
| `render.js`, `page.html` | Transformam um cast em vídeo (Playwright e `ffmpeg`) |
| `data/` | A entrada conhecida: os mesmos eventos e resultados calculados à mão do `e2e/` (`KnownScenario`) |
| `videos/` | Os vídeos publicados (`.mp4`), no repositório |
| `out/` | Casts, logs e vídeos da última gravação (ignorados pelo git) |

## Vídeo mais antigo

`e2e-demo.mp4` (se existir na sua cópia) é uma reprodução de 90 segundos de uma execução da suíte E2E que passou, feita com ferramentas fora do repositório (`~/projects/e2e-demo-tools`, veja [`docs/STATUS.md`](../docs/STATUS.pt-BR.md)). Os scripts acima não o substituem: eles mostram os próprios componentes.
