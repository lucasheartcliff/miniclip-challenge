# ADR 0010: Tempo do evento, dias em UTC e um watermark configurável

[English](0010-event-time-utc-configurable-watermark.md) · **Português** · [Español](0010-event-time-utc-configurable-watermark.es.md)

- Status: aceito
- Issue: #10, #12

## Contexto

Janelas e dias precisam ser bem definidos, e eventos podem chegar atrasados.

## Decisão

`time` é epoch em milissegundos. Um dia é um dia UTC. As janelas usam o tempo do evento, nunca o relógio de processamento. O job por minuto usa um watermark cujo atraso é configurável (padrão 2 minutos); uma janela fecha quando o watermark passa por ela, então uma linha emitida é final. Eventos além do watermark ficam fora da agregação e são contados em uma métrica registrada no log. O generator atrasa uma pequena parte dos eventos, dentro e além do watermark, para que os dois comportamentos fiquem visíveis.

## Consequências

Os resultados são reproduzíveis e independem de quando o job roda. Um watermark maior aceita eventos mais atrasados e atrasa a saída de cada minuto na mesma medida.

## Alternativas consideradas

Tempo de processamento (não reproduzível). Permitir atualizações tardias de linhas já emitidas (os consumidores veriam linhas mudarem).
