# ADR 0026: Regras e mapeamentos podem ser montados no momento do deploy

[English](0026-rules-and-mappings-mounted-at-deploy-time.md) · **Português** · [Español](0026-rules-and-mappings-mounted-at-deploy-time.es.md)

- Status: aceito
- Issue: #34
- Parte de: [ADR 0004](0004-declarative-quality-rules.pt-BR.md), [ADR 0025](0025-rules-declare-new-field-never-overwrite-silently.pt-BR.md)

## Contexto

O REQ-SP-4 pede que outros campos e transformações possam ser adicionados. As regras (`quality-rules.json`) e os mapeamentos (`countries.csv`) eram lidos só do classpath. Uma regra nova ou um nome de país corrigido precisavam, portanto, de uma mudança de código e de um novo build da imagem. Lacuna G1 de `docs/gap-analysis-normalizer.html`.

## Decisão

- `NORMALIZER_RULES_FILE` nomeia um arquivo JSON de regras. Quando definido, o arquivo substitui por completo as regras entregues; nada é mesclado.
- `NORMALIZER_MAPPINGS_DIR` nomeia um diretório. Cada `<name>.csv` nele adiciona o mapeamento `<name>` ou substitui o mapeamento entregue com esse nome. Os mapeamentos entregues que o diretório não substitui continuam disponíveis.
- Sem as variáveis, o serviço se comporta como antes.
- Tudo é verificado antes de o serviço iniciar:
  - um caminho que não é um arquivo ou diretório legível;
  - uma regra inválida (ADR 0025);
  - um arquivo de mapeamento inválido (linha malformada, id duplicado), citado na mensagem;
  - um mapeamento que uma regra cita mas ninguém fornece;
  - o contrato do evento limpo do qual os jobs Spark dependem (autoteste na inicialização, #33).
- Sem recarga a quente: os arquivos são lidos uma vez na inicialização, então uma mudança precisa de um reinício. Uma mudança só vale para os eventos processados depois do reinício; os eventos que já estão em `game-events-clean` não são reescritos.
- Compose: o `compose.custom-rules.yml` opcional monta `./config/normalizer` somente leitura em `/config` e define as duas variáveis. O `docker compose up` padrão não muda.

## Consequências

- Uma mudança de regra ou de mapeamento passa a ser uma mudança de deploy: editar o arquivo, reiniciar o normalizer.
- Um arquivo de regras que substitui o entregue ainda precisa cumprir o contrato do evento limpo, ou o serviço não inicia. Um erro no deploy para o serviço em vez de corromper os relatórios.
- A imagem deixa de definir todo o comportamento. O log de inicialização registra de onde vieram as regras e os mapeamentos (campos `rules` e `mappings` da linha `starting`).
- Uma transformação nova ainda precisa de código (lacuna G2, aceita).

## Alternativas consideradas

- **Mesclar um arquivo de regras externo com o entregue.** Rejeitado: a ordem das regras importa, e não haveria como remover uma regra entregue.
- **Recarga a quente quando o arquivo muda.** Rejeitado: as regras mudariam no meio de uma transação exactly-once, e essa peça a mais não é necessária para este escopo.
- **Regras em um tópico Kafka ou em um banco de dados.** Rejeitado: uma dependência nova e uma segunda fonte da verdade para a configuração.
