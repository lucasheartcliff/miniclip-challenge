# ADR 0021: O job batch sobrescreve só o dia calculado (sobrescrita dinâmica de partição)

[English](0021-batch-dynamic-partition-overwrite.md) · **Português** · [Español](0021-batch-dynamic-partition-overwrite.es.md)

- Status: aceito
- Issue: #10, #13

## Contexto

O ADR 0012 diz que uma nova execução substitui o dia que ela calcula. O job escreve com `SaveMode.Overwrite` e `partitionBy("day")`. Com o modo padrão de sobrescrita de partição do Spark (`static`), o `Overwrite` apaga primeiro a pasta de saída inteira, o que apagaria todos os outros dias.

## Decisão

A sessão define `spark.sql.sources.partitionOverwriteMode=dynamic` (`BatchJob.session`). Só as partições presentes no novo resultado são substituídas, então reexecutar um dia nunca duplica linhas e nunca mexe em outro dia. Um dia sem eventos `init` produz um resultado vazio e, portanto, não substitui nada.

## Consequências

- Reexecutar é seguro e idempotente (IT-B-2, IT-B-3).
- Se o dia não produz linhas, uma partição anterior desse dia fica como estava; ela não é limpa.
- A configuração está na sessão, então qualquer outra escrita na mesma sessão também seria dinâmica.

## Alternativas consideradas

- Escrever em um caminho por dia e trocar as pastas: mais código e uma janela em que o dia fica faltando.
- Apagar a pasta do dia à mão antes de escrever: não é atômico com a escrita e precisa de código de sistema de arquivos.
- Acrescentar e deduplicar na leitura: deixa duplicatas no disco para todo leitor tratar.
