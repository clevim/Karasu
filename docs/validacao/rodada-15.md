# Rodada 15: o último ponto da validação 14

Base: validação da rodada 14 (1d67e19). Compilou, nenhuma regressão no diff de pixels, e só
faltava um ponto para passar. Antes de mandar, esperei o CI passar neste commit.

## 1. Navegar: a pill continua sem tinta na volta da tela de erro

**Medido pela validação:** a folha não fica baixa. O texto das abas fica em 2371 a 2400, o topo
da folha em 2292 e o translationY em 0, em repouso, na volta e depois de fechar. Só a tinta fica
velha (`lastBottom` 2477 contra 2439). Na volta, `inputs()` é igual a `lastInputs` (121573), então
a releitura do `onDraw` da R14 não roda. Um único `dispatchOnPreDraw` corrige.

**Causa (conferida no código):** com a página da fonte por cima, a tinta fica escondida e
`compute()` sai cedo (`!visible`), sem recalcular o corpo. Só que o pré-desenho gravava
`lastInputs = inputs()` mesmo assim, ou seja, as posições de agora ao lado do corpo velho. Na volta
nada mudou de lugar, a comparação não vê diferença, e um quadro desenhado sem pré-desenho usa o
corpo calculado antes de esconder. A causa que escrevi na R14 (a folha baixa) estava errada.

**Comparação:** na R14 a rede de segurança comparava com `lastInputs`, que é justamente o valor
que ficava certo enquanto o corpo estava errado. Por isso a mudança não pegou.

**Mudança:** agora há um registro separado, `bodyInputs`, com as entradas de quando o corpo foi
calculado de fato. Com a tinta escondida ele fica NaN, então o próximo desenho recalcula o corpo.
O `onDraw` compara com `bodyInputs`. Ele só pede mais um quadro quando a forma muda, então uma
tinta escondida que continua sendo desenhada não gera quadros sem fim. O `onWindowFocusChanged` e
o `onVisibilityAggregated` da R14 ficam.

**Tirado:** a conferência da altura da folha antes de cada quadro (`inkPeekCheck`), da R14. Ela
partia de uma causa que a validação mostrou não existir. A função `sheetPadding` fica, só como
arrumação.

**Conferir:** o caminho 502, Retry quatro vezes, WebView, voltar. `lastBottom` deve ficar em 2439
mesmo desenhando a janela num bitmap sem `dispatchOnPreDraw`. Abrir e fechar a folha. Parado, a
tela não deve redesenhar o tempo todo.

## 2. Sonda: Cloudflare e o limite de 12 s (pista menor)

**Limite de tempo, conferido:** o caminho Rx da maioria das fontes (`asObservable`) faz
`call.execute()` bloqueante dentro do `subscribe`, antes de o `awaitSingle` registrar o
cancelamento. O `withTimeoutOrNull` só corta em pontos de suspensão, então essa fonte segurava a
vaga do semáforo até o timeout do próprio client dela. A validação estava certa.
**Mudança:** a chamada roda à parte (`async`) e a sonda espera por ela com o limite. Aos 12 s a
sonda desiste, conta a fonte como fora e libera a vaga. A chamada abandonada é cancelada, mas uma
bloqueante só termina no timeout do client da fonte, já fora da vaga.

**WebView, conferido:** sim, o `getPopularManga` passa pelo client completo da fonte, com o
`CloudflareInterceptor`. A R14 consultava antes só o endereço do site, sem o resolvedor. Agora a
sonda consulta também o endereço da própria lista (`popularMangaRequest`, onde a fonte monta um),
pelo mesmo client sem o resolvedor. Se houver desafio em qualquer dos dois, a fonte fica no ar ou
lenta e a lista não é pedida. **Fica de fora:** uma fonte que chama uma API própria (uma
KeiSource) que esteja atrás de um desafio que o site não tem. Nesse caso a chamada da fonte
encontra o desafio e o resolvedor abre a WebView, uma por host de cada vez. Isso está escrito no
código.

## Checklist para a validação

1. Navegar: 502, Retry quatro vezes, WebView, voltar. A pill com tinta, inclusive no desenho em bitmap.
2. Navegar: abrir e fechar a folha, rolar. Gotinha e pill como na R14.
3. Sonda: uma fonte bloqueante travada por 30 s libera a vaga aos 12 s (as outras 4 seguem).
4. Testes da R14 sem regressão.

## Compilação

Daqui não dá para compilar. O CI compilou e rodou os testes neste commit antes de eu mandar.
