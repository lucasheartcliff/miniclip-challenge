# Uso de ferramentas de IA

[English](ai-usage.md) · **Português** · [Español](ai-usage.es.md)

> **Para:** avaliadores · **Responde:** qual ferramenta de IA foi usada, para quê e como o trabalho dela foi controlado

O recrutador permite ferramentas de IA nesta avaliação se o uso for descrito. Este documento diz o que foi usado, onde e como. Ele é atualizado conforme o trabalho avança.

## Ferramenta

Claude Code (o agente de linha de comando da Anthropic), conduzido de forma interativa pelo candidato no terminal, com as instruções do projeto no `CLAUDE.md` global do candidato (issue antes do trabalho, worktree por issue, testes, documentação, sem push a menos que pedido).

## Como foi usada

| Área | Atividade | Onde |
|------|-----------|------|
| Planejamento | Ler o PDF do desafio, listar os requisitos, rascunhar o PRD, o plano de testes e a divisão em issues de cerca de 400 linhas | `Requirements.md`, `docs/PRD.md`, `docs/test-plan.md`, issues do GitHub |
| Decisões | Propor opções e trade-offs para os pontos em aberto do enunciado; o candidato escolheu | `docs/assumptions.md`, `docs/adr/` |
| Estrutura inicial | Escrever os POMs do Maven, o `setup.sh` e o workflow de CI; depurar falhas de CI (versão da action do asdf, versão do dependency-check) | `pom.xml`, `setup.sh`, `.github/workflows/ci.yml` |
| Implementação | Escrever o código e os testes dos componentes, uma issue e um pull request por vez | `common`, `generator`, `normalizer`, `batch-aggregator`, `streaming-aggregator` |
| Integração final | Escrever o módulo `e2e` (testes sobre o Compose), o README final, os ADRs 0017-0023 e o mapeamento do plano de testes; rodar a suíte em um perfil leve e corrigir o que ela encontrou | `e2e`, `README.md`, `docs/adr/`, `docs/test-plan.md` |
| Revisão e QA | Revisão de código do branch de integração, uma passada de QA sênior sobre a lista de testes, testes de propriedade, diferenciais e de limites; correção dos defeitos que eles expuseram | todos os módulos, `docs/test-plan.md` |
| Regras do normalizer | Implementar a regra do dono de que cada regra de qualidade declara se escreve um campo novo, uma análise de lacunas dos requisitos do Semi-Pro e o fechamento das lacunas (contrato com os jobs Spark, regras montadas no deploy, transformações de evento), ADRs 0024-0027 | `normalizer`, `common`, `docs/gap-analysis-normalizer.html`, `docs/adr/` |
| Demo e relatórios | Scripts que gravam os vídeos de demonstração, o gerador do relatório de testes, o trabalho de status e de documentação | `demo/`, `scripts/TestReport.java`, `docs/` |
| Trabalho no repositório | Criar labels, issues, branches, worktrees e pull requests com os CLIs `gh` e `git` | GitHub |

## Controle

- O candidato decide o escopo e a arquitetura, responde às perguntas em aberto e aprova cada passo; os merges são feitos por instrução do candidato.
- Toda mudança passa por um pull request e pelo CI antes do merge.
- Os commits feitos com ajuda de IA levam um trailer `Co-Authored-By: Claude`, então podem ser encontrados com `git log --grep "Co-Authored-By: Claude"`.
- As afirmações sobre comportamento são apoiadas por testes ou pela saída de comandos, não só pela palavra do assistente. Onde algo não pôde ser verificado, o pull request diz isso (por exemplo, a varredura de dependências sem uma chave de API do NVD).
