# ADR 0012: Saídas em Parquet em um volume Docker com sobrescrita de partição

[English](0012-parquet-outputs-on-docker-volume.md) · **Português** · [Español](0012-parquet-outputs-on-docker-volume.es.md)

- Status: aceito
- Issue: #10, #12

## Contexto

O enunciado não diz onde os resultados agregados são guardados.

## Decisão

Os dois jobs Spark escrevem Parquet em um volume Docker, para que a saída sobreviva ao job e os testes possam lê-la de volta. A receita é um decimal exato, nunca um número de ponto flutuante; seu tipo é `DECIMAL(38,18)` e ela nunca é arredondada, veja o [ADR 0024](0024-revenue-kept-exactly-presentation-rounds.pt-BR.md) (antes era `DECIMAL(18,2)`). O job batch sobrescreve a partição do dia que calcula. Um minuto sem eventos não escreve nenhuma linha.

## Consequências

Simples, autocontido e testável. Não há camada de consulta; ler significa abrir os arquivos Parquet.

## Alternativas consideradas

Um banco de dados como o PostgreSQL (mais um serviço para rodar). Saída no console (não verificável por testes).
