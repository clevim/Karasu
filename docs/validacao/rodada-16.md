# Rodada 16

Base: b20536d (rodada 15). Dois ajustes, ambos a partir do relatório da validação 15.

## 1. Pill do Navegar sem tinta na volta da tela de erro

Repetiu? Sim, pela terceira rodada, mas cada vez com uma causa diferente, medida:
- R14: achei que a gaveta ficava baixa. Errado: a gaveta estava no lugar.
- R15: o pré-desenho gravava os dados com a tinta escondida e o compute tinha saído cedo. Corrigido com `bodyInputs`. A validação confirma que isso não é mais o problema (visible=true, entradas iguais).
- R16 (causa medida pela validação, conferida no código): na volta, `rise()` faz a pill nascer de novo como gota. O primeiro `compute()` grava a gota e o `bodyInputs`. Depois o `ValueAnimator` de subida só chama `invalidate()`. No Robolectric ele pula direto para o fim, sem pré-desenho. Como `riseT` não entrava em `inputs()`, o `onDraw` via entradas iguais e desenhava a gota do primeiro quadro (74 px, r=37).

Por que a correção da R15 não cobria: a rede de segurança do `onDraw` compara `inputs()`, que só somava posições de vistas. As animações da própria tinta (subida, ponte que volta a encher, pontas que recolhem) mudam a forma sem nenhuma vista se mexer.

Correção (InkGooView.inputs): soma `riseT * 47 + bridge * 53 + tips * 59`. Agora qualquer quadro desenhado sem pré-desenho, com a tinta animando, recalcula a forma. No aparelho cada passo do animador já passa por pré-desenho, então lá nada muda além de cobrir o caso.

Efeito colateral conferido: o `drawCheck` também compara `inputs()` com `lastInputs`. Durante a animação ele pede um quadro a mais, o que o animador já pede. Parada a animação, o pré-desenho iguala os dois e para.

## 2. Sonda: a lista era baixada duas vezes

Antes (R15): 3 pedidos por fonte com `popularMangaRequest`: o site, o endereço da lista (só para ver desafio) e a chamada da fonte, que baixava a mesma lista de novo.

Agora: o endereço da lista é baixado uma vez (`askList`), pelo cliente da própria fonte sem o solucionador do Cloudflare, e a mesma resposta é lida pelo `popularMangaParse` da fonte (reflexão, é protected). Dois pedidos por fonte.

O que a R15 resolveu continua:
- Desafio no endereço da lista: lido como no ar ou lenta, sem abrir WebView.
- Interceptadores da fonte (login, token, limite de taxa) continuam no caminho, porque o cliente é o da fonte.
- Erro do cliente da fonte ("Sessão expirada", "Login necessário") vira fora, via `fromProbe`.
- HTTP 429 vira lenta; 401 e outros 4xx viram fora; 5xx fora.
- Lista vazia vira fora.
- Tempo: o `callTimeout` de 12 s do cliente limita o pedido bloqueante.
- Fonte sem request (KeiSource, API própria, como a Argos): segue pela chamada da fonte com o tempo limite via async da R15.
- Se o parse não puder ser feito (fonte que tem request mas monta a lista de outro jeito), cai na chamada da fonte, como antes.

Risco que sobra: uma fonte que sobrescreve `getPopularManga`/`fetchPopularManga` e ainda assim devolve um request válido seria julgada pela lista do request. É raro e o resultado ainda diz se o site lista.

## 3. Cloudflare

Sem dado novo: precisa de rede real.

## Compilação

Não compilo localmente (sem Android SDK). O commit só foi reportado depois do CI ("Build app" e "Build test APK") passar.

## Para conferir

- Volta da tela de erro: a pill deve voltar com tinta cheia, corpo igual ao card.
- Sonda com fontes de request: 2 pedidos por fonte, mesmas cores de antes nos casos da R15.
- Fontes travadas continuam saindo como fora em cerca de 12 s.
