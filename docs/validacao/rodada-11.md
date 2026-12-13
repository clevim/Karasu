# Rodada 11

Base: teste à mão do Clevs no APK 0e5c88b (prints do Navegar com o Azuretoons, da tela de erro e
da Biblioteca com o menu aberto). Os nomes de categoria "Tdts" e "Fflg" são do Clevs, de propósito:
não são erro e ficam como estão.

## 1. Azuretoons "no ar" e erro 502 ao entrar

**Causa.** A checagem da rodada 10 pedia a raiz do site (`baseUrl`, https://azuretoons.com). O
Azuretoons lista as obras por uma API em outro caminho: `popularMangaRequest` e
`latestUpdatesRequest` fazem `GET https://azuretoons.com/api/obras`. A página inicial respondeu
(ponto verde) enquanto a API, atrás do Cloudflare, devolvia 502. Ou seja, a checagem media o site,
não o que a fonte usa.

**Correção** (`ui/source/SourceStatus.kt`):
- A sonda agora manda o próprio pedido da fonte para a primeira página de populares
  (`popularMangaRequest(1)`, protegido em `HttpSource`, chamado por reflexão). Fonte que monta a
  lista de outro jeito lança exceção nesse método, e aí a sonda volta para a raiz do site.
- O que acontece de verdade ao abrir a fonte também vale: `BrowseSourcePresenter.requestNext`
  chama `SourceStatusChecker.report(id, erro)`. Página que chegou, ou "nenhum resultado", é no ar;
  `HttpException` passa pela mesma regra (5xx fora, 429 lenta); falta de conexão, DNS, timeout e
  SSL são fora. Erro de leitura da página (JSON inesperado) não muda o ponto, porque não diz nada
  do site. O relato renova o prazo de 10 minutos, para a sonda não pôr o verde de volta logo depois.
- Teste novo em `SourceStatusRulesTest`: o resultado de abrir a fonte decide o ponto.

O Cloudflare 502 (`server: cloudflare`, código 502) continua fora: só 403 e 503 com Cloudflare
contam como desafio.

## 2. Toque no card abre Recentes

**Causa.** Desde f65fda2 o card da fonte (`binding.card`) tem um toque longo (menu de extensão).
Um View com toque longo consome todos os toques. O clique de item do FlexibleAdapter fica na raiz
da linha (`getContentView()`), atrás do card, e nunca disparava. Tocar no card não fazia nada, e
só o botão Recentes abria a fonte, sempre em Recentes.

**Correção** (`SourceHolder`): o card repassa o toque para o mesmo clique de item
(`binding.card.setOnClickListener { onClick(it) }`), que abre `BrowseSourceController(source)` em
Popular. O Recentes continua abrindo em Recentes. Vale para os cards de Para você também, que usam
o mesmo holder.

## 3. HTML cru na tela de erro

**Causa.** `awaitSuccess` lê até 512 bytes do corpo da resposta de erro e o põe na mensagem da
`HttpException` (útil para JSON de API, como "invalid_request"). Uma página de erro em HTML entrou
inteira na mensagem, e a tela mostrava as tags.

**Correção:**
- `HttpException` (core/main) só junta o corpo à mensagem quando ele não é marcação (não começa com
  `<`). Página HTML ou XML fica de fora: "HTTP error 502". O corpo continua em `body`. Teste novo em
  `HttpExceptionTest`.
- Na tela da fonte (`BrowseSourceController.getErrorMessage`), uma `HttpException` vira
  "O site respondeu com erro 502 (Bad gateway). Verifique o site no WebView". O nome do código vem
  de `HttpErrorText` (nomes padrão em inglês, incluindo os 52x do Cloudflare); código sem nome fica
  só com o número. Strings novas: `site_http_error_reason`, `site_http_error`.
- Efeito junto: com a mensagem curta, o segundo botão ("Abrir no WebView") deixa de ficar atrás da
  barra Popular/Recentes. No print só aparecia "Tentar novamente" porque as linhas de HTML
  empurravam os botões para baixo da barra.

## 4. Tinta líquida no "Tentar novamente"

Novo `karasu/presentation/component/InkPillButton.kt`, usado pelos botões da tela vazia/erro no
modo Sumi (`EmptyScreen`):
- Pill com borda fina, cortada em `CircleShape` desde o primeiro quadro.
- Ao tocar, uma gota da cor de destaque nasce onde o dedo encostou e se espalha até cobrir a pill
  (320ms, a mesma curva 0.2, 0, 0, 1 das pills Auto e Traduzir do leitor). A borda passa para a cor
  de destaque junto.
- A ação roda quando a tinta enche a pill, para ela ser vista antes da tela mudar; depois a tinta
  escorre (260ms). Dedo que sai da pill cancela e a tinta volta sem rodar a ação.

## 5. Menu da Biblioteca não fecha com swipe para baixo

**Causa provável.** O menu é a `FilterBottomSheet` (BottomSheetBehavior) com três estados: oculto,
recolhido (só a linha de filtros, `peekHeight` 60dp mais a barra) e aberto. Arrastar para baixo a
partir do aberto leva ao recolhido, não ao oculto. Com o menu todo aberto, o swipe parava na linha
de filtros, e o menu parecia não fechar. Só um segundo swipe o escondia. Isso bate com a nota da
rodada 9 ("Fling para recolher a pílula", sem dado na época).

**Correção** (`FilterBottomSheet`, só no Sumi):
- Enquanto o menu está aberto, `skipCollapsed = true`: um swipe para baixo, ou um arrasto solto na
  metade de baixo, vai direto ao oculto, e a gota volta para a barra pelo caminho de sempre do
  `hide()`. Arrasto solto no alto volta a abrir. Ao recolher ou ocultar, `skipCollapsed` volta a
  false, então o toque na barra continua passando pela linha de filtros primeiro.
- Rede de segurança: se um arrasto que começou no menu aberto ainda terminar no recolhido, o menu
  segue para o oculto.

**Para a validação conferir:** se o swipe não mexe no menu de jeito nenhum (nem até a linha de
filtros), a causa é outra (o gesto não chega ao BottomSheetBehavior) e preciso saber disso.

## Validação (checklist)

1. Navegar: com uma fonte cuja API está fora e a página inicial no ar, o ponto fica cinza (fora).
2. Navegar: abrir uma fonte que dá 502 deixa o ponto cinza ao voltar.
3. Tocar no card da fonte abre em Popular; tocar em Recentes abre em Recentes. Idem Para você.
4. Tela de erro de uma fonte com 502: texto curto "O site respondeu com erro 502 (Bad gateway).
   Verifique o site no WebView", sem HTML, e os dois botões visíveis acima da barra.
5. "Tentar novamente": a tinta nasce no ponto do toque, enche a pill redonda desde o 1º quadro, e
   a tela só recarrega depois.
6. Biblioteca, menu todo aberto: um swipe para baixo fecha até a gota, com a tinta.
7. Biblioteca: toque na barra ainda abre primeiro a linha de filtros, depois o menu inteiro.

## Ainda aberto

- Teste do menu (`InkOpeningFramesTest`, quadro f0): mesmos números da rodada 9 nos CIs de
  f2c655d e 0e5c88b. Precisa olhar `app/build/ink-frames/menu/f00.png`; o artefato não baixa daqui.
- LeakCanary: aguardando o print do leak trace pedido ao Clevs.
