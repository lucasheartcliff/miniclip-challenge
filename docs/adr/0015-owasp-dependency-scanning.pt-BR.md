# ADR 0015: Varredura de dependências com o OWASP dependency-check, fora do CI

[English](0015-owasp-dependency-scanning.md) · **Português** · [Español](0015-owasp-dependency-scanning.es.md)

- Status: aceito (alterado: a varredura foi retirada do CI, issue #20)
- Issue: #2, #20

## Contexto

As regras do projeto exigem um scanner de vulnerabilidades de dependências que falhe com achados altos e críticos, normalmente em toda execução do CI. O scanner baixa a base do NVD (cerca de 430.000 registros). Sem uma chave de API do NVD isso leva mais de uma hora e não é confiável (HTTP 524, base fechada no meio do download), então o job de CI deixava todo pull request vermelho e bloqueava o job de Build por motivos que não tinham a ver com o código.

## Decisão

Usar o OWASP dependency-check no profile Maven `security` (`mvn -Psecurity verify`), falhando com CVSS >= 7. Ele roda no `setup.sh` e **não** faz parte do CI: o pipeline de CI é lint, test e build. É usada a versão 12.2.2: a 10.0.4 não consegue guardar CVEs de 2026 e a 13.0.0 falha sem chave de API. A chave do NVD é opcional e lida de `NVD_API_KEY`; a variável é removida quando está vazia, porque o scanner rejeita uma chave vazia.

O dono do projeto pediu a retirada do CI. Isso se afasta do padrão de que a varredura roda em toda execução do pipeline.

## Consequências

- Pull requests não são mais bloqueados pela disponibilidade do NVD.
- Uma dependência vulnerável não é pega automaticamente em um pull request; só é pega quando alguém roda o `setup.sh` ou o profile. Esse é o risco aceito.
- Para restaurar a verificação, volte a adicionar um job de CI que rode `mvn -B -ntp -Psecurity verify -DskipTests` com o secret de repositório `NVD_API_KEY` configurado.

## Alternativas consideradas

- Manter o job e adicionar o secret `NVD_API_KEY` (confiável, mas precisa de uma chave do dono).
- Um workflow agendado separado dos pull requests (mantém a varredura sem bloquear; não escolhido).
- OSV-Scanner ou uma ferramenta parecida que não depende do NVD (mais rápida, foge do padrão do projeto).
