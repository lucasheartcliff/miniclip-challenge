# ADR 0024: A receita é mantida exatamente como enviada; arredondar é papel da camada de apresentação

[English](0024-revenue-kept-exactly-presentation-rounds.md) · **Português** · [Español](0024-revenue-kept-exactly-presentation-rounds.es.md)

- Status: aceito (substitui a parte "`DECIMAL(18,2)`" do [ADR 0012](0012-parquet-outputs-on-docker-volume.pt-BR.md))
- Issue: #13

## Contexto

O schema do desafio só exige que o `purchase_value` de um evento `in-app-purchase` seja um número não negativo: não há limite de casas decimais. O job de streaming o lia como `DECIMAL(18,2)`. Testar esse job (uma revisão de QA dos testes) mostrou o que isso faz com valores de mais de duas casas, que o schema aceita:

| Valor enviado | Receita escrita |
|---------------|-----------------|
| `0.999` | `1.00` (arredondado para cima) |
| `0.005` | `0.01` |
| `12.345` | `12.35` |
| `12345678901234567.89`, `1e20` | `0.00`, enquanto a compra ainda era contada |

O generator deste projeto só envia preços com duas casas (0.99, 4.99, 9.99, 14.99, 19.99), então o pipeline nunca produziu esses valores sozinho. Um producer real poderia: uma moeda com três casas decimais (dinar do Kuwait ou do Bahrein), um preço depois de imposto ou conversão, ou um erro de arredondamento do lado de quem envia. O dono decidiu que o pipeline precisa manter os valores como eles são, e que arredondar e formatar são responsabilidade da camada de apresentação, que não faz parte deste sistema (nem do Spark).

## Decisão

O pipeline mantém `purchase_value` com precisão total e nunca o arredonda nem o rejeita pelo número de casas decimais.

- O normalizer já mantém os decimais exatos: as árvores JSON são lidas com `BigDecimal` (`EventJson`), então um valor com muitos dígitos sai de `game-events-clean` como entrou.
- O job de streaming lê cada valor como `DECIMAL(28,18)` (10 dígitos inteiros, 18 decimais) e soma como `DECIMAL(38,18)` (20 dígitos inteiros, 18 decimais). A coluna Parquet `revenue` de `minute_global` e `minute_by_country` é, portanto, `decimal(38,18)`. A entrada mais estreita deixa à soma 10 dígitos de folga: com 20 dígitos inteiros na entrada, dois valores grandes no mesmo minuto estouram a soma, o que falha no modo ANSI do Spark e faria o job falhar de novo no mesmo offset a cada reinício (uma poison pill, apontada pela revisão automática de segurança desta mudança).
- Quem lê os datasets recebe uma escala fixa de 18 (`7.000000000000000000`). Arredondar para o número de casas da moeda, e qualquer formatação, é feito por quem apresenta os dados.

## Consequências

- A receita de um minuto é exatamente a soma dos valores dos seus eventos, para valores dentro da faixa representável.
- O tipo da coluna `revenue` mudou de `decimal(18,2)` para `decimal(38,18)`. Nenhum leitor neste repositório depende do tipo antigo (os testes e o leitor do E2E foram atualizados); um leitor fora dele precisa ser atualizado.
- Os datasets, sozinhos, não parecem mais dinheiro: um consumidor que mostre `revenue` como está vai mostrar 18 casas decimais. Essa é a divisão de responsabilidades pretendida, e a camada de apresentação precisa ser feita para isso.
- Não representável: um único valor com mais de 10 dígitos inteiros (dez bilhões), ou com mais de 18 decimais (a 19ª casa em diante é arredondada). Esse valor é lido como ausente, então a compra é contada e sua receita fica de fora; nada falha. Não é um preço realista e é aceito como limite, dito aqui para que ninguém suponha o contrário. Cabe uma soma de até cerca de 10^10 compras do maior valor aceito.
- Uma compra com um número muito grande de casas decimais continua sendo um evento válido: nada vai para `game-events-unknown` por causa dela.

## Alternativas consideradas

- **Manter `DECIMAL(18,2)`** (o comportamento anterior): arredonda sem nenhum aviso, contra a decisão do dono e contra a afirmação do ADR 0012 de que a receita é exata.
- **Rejeitar valores com mais de duas casas decimais para `game-events-unknown`**: seguro para a contabilidade, mas tira compras reais dos relatórios e fixa as casas decimais da moeda dentro do pipeline.
- **Unidades menores inteiras** (centavos): precisa do expoente da moeda, que os eventos não trazem.
- **Double**: perde a exatidão (0.1 + 0.2), o que o ADR 0012 proíbe.
- **Um `maximum` em `purchase_value` no normalizer** (mandar valores absurdos para `game-events-unknown`): acabaria com a inconsistência de uma compra contada sem receita, mas adiciona uma regra de negócio ao pipeline; fica como possível continuação.
- **Strings mais uma soma do lado da apresentação**: empurra a agregação, que é o trabalho deste sistema, para o consumidor.
