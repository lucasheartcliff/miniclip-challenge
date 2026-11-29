# ADR 0028: Documentação em inglês, português e espanhol

[English](0028-documentation-in-three-languages.md) · **Português** · [Español](0028-documentation-in-three-languages.es.md)

- Status: aceito
- Issue: #54, #55, #56, #57

## Contexto

Todos os documentos do repositório estavam escritos só em inglês. O dono do projeto pediu que a documentação inteira exista em inglês, português do Brasil e espanhol, para que quem avalia possa lê-la na língua que preferir. Os vídeos de demonstração ficam de fora: as legendas deles continuam em inglês.

## Decisão

- Cada documento do projeto tem duas traduções ao lado, com um sufixo de língua: `README.md`, `README.pt-BR.md`, `README.es.md`. Isso cobre os READMEs da raiz e dos módulos, o `Requirements.md`, tudo em `docs/` e os ADRs.
- O inglês continua sendo a fonte da verdade. Uma mudança em um documento atualiza as suas três versões no mesmo commit.
- Cada versão começa, abaixo do título, com uma linha que aponta para as três línguas. Os links dentro de uma tradução apontam para a mesma língua; as âncoras seguem os títulos traduzidos.
- Ids (`REQ-*`, `UT-*`, números de ADR), código, comandos, nomes de campos e de tópicos e mensagens literais (linhas de log, erros) nunca são traduzidos, para que possam ser buscados em qualquer versão.
- Não traduzidos: `AGENTS.md` e `CLAUDE.md` (instruções para agentes e ferramentas), o template de issue, os relatórios HTML gerados, o enunciado e os schemas do desafio, e as legendas dos vídeos de demonstração.
- `scripts/CheckDocs.java` falha quando um documento em inglês não tem tradução ou quando uma tradução não tem original em inglês. As verificações de ids e de rastreabilidade continuam lendo os arquivos em inglês.

## Consequências

- Quem lê pode usar a documentação em três línguas.
- Toda mudança de documentação custa três edições. Uma tradução pode se afastar do texto em inglês no conteúdo mesmo com o CheckDocs passando, porque só a presença dos arquivos e os links são verificados; é a revisão que pega uma frase desatualizada.
- O número de arquivos Markdown triplica (de 49 para 147, mais este ADR).

## Alternativas consideradas

- **Uma pasta por língua** (`docs/pt-BR/...`): mantém cada língua junta, mas os links relativos entre o código e os documentos seriam diferentes por língua, e os READMEs dos módulos sairiam dos seus módulos.
- **Traduzir só o caminho de leitura do avaliador**: menos para manter, mas o dono pediu toda a documentação.
- **Tradução automática na leitura** (um navegador ou serviço): nada para manter, mas sem controle sobre termos, ids e código, que precisam continuar iguais.
