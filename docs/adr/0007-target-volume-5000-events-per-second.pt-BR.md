# ADR 0007: Volume-alvo de 5000+ eventos por segundo

[English](0007-target-volume-5000-events-per-second.md) · **Português** · [Español](0007-target-volume-5000-events-per-second.es.md)

- Status: aceito
- Issue: #6, #7, #13

## Contexto

O recrutador disse que o sistema é projetado para 5000+ eventos por segundo (REQ-CLR-3). Um rascunho anterior supunha cerca de 50 eventos por segundo.

## Decisão

O generator usa por padrão 5000 eventos por segundo, e a taxa é configurável. Regras de dimensionamento: os tópicos têm várias partições (padrão 6) para que o normalizer possa rodar uma stream thread por partição; o producer agrupa e comprime (`linger.ms`, `batch.size`, `lz4`); o Spark roda em modo local com todos os núcleos do host; uma verificação de carga (NF-5) confirma que não há lag de consumidor crescente, com uma versão de 60 segundos no job E2E e uma versão de 10 minutos antes da tag final.

## Consequências

O design precisa provar vazão, não só correção. Várias partições significam que a ordem é só por usuário. Contagens exatas de distintos por minuto precisam de estado limitado no Spark; a issue de streaming precisa escolher uma abordagem que funcione com dados em streaming e documentá-la. Um único laptop é o limite; os números são medidos e informados, não prometidos.

## Alternativas consideradas

Manter 50 eventos/s (contradiz o recrutador). Escalar horizontalmente com mais brokers e workers do Spark (fora do escopo de uma entrega autocontida).
