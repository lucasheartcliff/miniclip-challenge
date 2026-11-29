# ADR 0001: Entregar os três níveis

[English](0001-deliver-all-three-levels.md) · **Português** · [Español](0001-deliver-all-three-levels.es.md)

- Status: aceito
- Issue: #1, #13

## Contexto

O recrutador disse que completar Beginner, Semi-Pro e Pro depende do conforto do candidato (REQ-CLR-1).

## Decisão

Entregar os três níveis em um único repositório, organizado por componente e não por nível, para que nenhum código seja duplicado. Cada nível corresponde a módulos e é marcado com uma tag (`level-1-beginner`, `level-2-semi-pro`, `level-3-pro`). A ordem de entrega segue o fluxo dos dados: `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator`.

## Consequências

Mais escopo para revisar e testar. PRs menores, de um componente cada, mantêm cada revisão pequena. Uma tag de nível marca o primeiro commit em que aquele nível funciona de ponta a ponta no stack do Compose. O job batch do Beginner lê o tópico limpo que o normalizer produz (ADR 0013), então não consegue rodar com dados reais antes de o normalizer existir. Por isso as tags seguem a ordem de entrega: `level-2-semi-pro` no merge do normalizer (generator e normalizer funcionam), `level-1-beginner` no merge do batch (generator, normalizer e batch funcionam) e `level-3-pro` no merge final (job de streaming e suíte E2E). `level-2-semi-pro` é, portanto, ancestral de `level-1-beginner`: os níveis descrevem escopo, não cronologia.

## Alternativas consideradas

Parar no Beginner ou no Semi-Pro (menos para revisar, mas faltariam os requisitos do Pro). Uma pasta por nível (duplica o generator e o normalizer).
