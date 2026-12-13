# Rodada 14: o que a validação 13 apontou

Base: validação da rodada 13 (8b45eca e aaf5b8c, mais a correção de compilação que veio depois no
9fed68c). Antes de mandar, esperei o build do CI passar neste commit (veja "Compilação" no fim).

## 1. Navegar: a pill fica sem tinta ao voltar da tela de erro de uma fonte

**Medido:** 502, Retry quatro vezes, WebView, voltar. A pill ficou sem tinta, com as palavras
soltas sobre um calombo e `lastBottom` em 2477, contra 2439 em repouso. A volta pela Fonte local
e o abrir e fechar da folha estavam certos.

**Causa:** são duas peças que só se encontram nesse caminho.
- A altura da folha fechada (o peek) só é calculada quando acontece um evento: troca de tela,
  retomada da activity ou a barra mexendo. Na volta da WebViewActivity, a MainActivity é retomada
  enquanto Navegar ainda não está na frente. Nessa ordem, um dos cálculos sai com a barra no meio
  do caminho e nenhum evento depois corrige. A folha fica 38px abaixo (cerca de 13dp a 3x) e a
  pill afunda na barra. Funde-se nela e perde a tinta, como acontece ao rolar a lista.
- A tinta só relê onde estão as abas no pré-desenho. Se o quadro que desenha a pill não passa por
  esse pré-desenho (a janela que volta já desenhada, ou o caso do Robolectric), ela desenha o que
  leu antes de sair.

**Comparação:** o pé e a junção da R13 estão certos (a validação viu isso no abrir e fechar). Desta
vez o problema não está na forma da pill, e sim em quando a altura e a tinta são recalculadas.

**Mudança:**
- Antes de cada quadro, com a folha fechada, o peek é conferido contra a barra e as abas de
  agora (`inkPeekCheck` em BrowseController). Só é gravado quando muda, então não entra em laço.
- A tinta relê as entradas no próprio `onDraw` quando algo mudou desde a última leitura. Também
  pede mais um quadro quando a janela volta a ter foco (`onWindowFocusChanged`) e quando volta a
  ficar visível (`onVisibilityAggregated`).
- O padding da barra virou uma função só (`sheetPadding`), usada nos dois lugares.

**Conferir:** repetir o caminho 502, Retry, WebView, voltar. A pill deve ficar com tinta, assentada
e com `lastBottom` igual ao de repouso. Rolar a lista e ver a barra descer e subir. Abrir e fechar
a folha. Em repouso, nenhum quadro extra (Profile GPU parado).

## 2. Onboarding: a 4ª prévia mostrava 20% e não 40%

**Medido:** prévias de 267px, passo de 339px. A 4ª começa em 1131 e é cortada em 1184, que é a
borda do card, não a da tela (1233).

**Causa:** a R13 calculava o espaço pela largura da própria linha, que avança 32dp além do
conteúdo para chegar à borda da tela. Mas o card do passo corta a linha 16dp antes dessa borda,
então sobravam 16dp a menos do que a conta supunha.

**Mudança:** o espaço agora é lido do que aparece na tela (`shownRoom`), da borda esquerda da
primeira prévia até onde a linha é cortada, seja quem for que corte (o card, a tela ou outro pai).
A leitura é feita no viewport, antes da rolagem, e não muda com a rolagem nem com as prévias.
Até a primeira medição, vale a conta antiga. A conta de largura e vão continua a mesma: a linha
termina em 40% de uma prévia, com largura entre 96 e 124dp e vão entre 12 e 20dp.

**Comparação:** R10 e R12 só mexiam no vão; a R13 passou a mexer na largura, mas usava um espaço
maior do que o visível. Agora o espaço vem da tela.

## 3. Pontos de status

### a) Client da própria fonte

**Causa:** a sonda da R13 montava o pedido e a leitura da lista por reflexão
(`popularMangaRequest` e `popularMangaParse`) e mandava pelo client do app. Isso deixava de fora
os interceptadores da fonte (login, token, cabeçalhos, limite de pedidos). Pior: uma fonte que
monta a lista de outro jeito, como uma API própria ou uma KeiSource da extlib 1.6, nem chegava a
ser lida. Só o endereço do site era consultado, e ele respondia.

**Argos Scan, lido na extensão (keiyoushi, src/pt/argosscan):** é uma KeiSource. A lista vem de
`getPopularMangaList` pela API (`api.argoscomics.online/projects`). O interceptador do client
dela lança `IOException("Login necessário...")` quando falta o cookie `session`, e
`IOException("Sessão expirada...")` quando a API responde 401 ou 403. A sonda da R13 consultava
só o site, que respondia, e por isso a fonte aparecia "no ar".

**Mudança:** a sonda agora faz a mesma chamada que abrir a fonte faz,
`source.getPopularManga(1)`, com limite de 12 s. Passa pelo client da fonte, pelos
interceptadores dela e pelo jeito dela de montar a lista. Só vêm títulos e endereços das capas,
nenhuma capa é baixada. Continuam até 4 sondas em paralelo, uma a cada 10 minutos por fonte.

**Cloudflare:** pela fonte, um desafio abriria a WebView escondida, o que a sonda não pode fazer.
Por isso ela consulta primeiro o endereço do site pelo client da fonte, sem o resolvedor do
Cloudflare. Se aparecer desafio, a fonte fica no ar (ou lenta) sem pedir a lista, como antes. Se
não, a lista é pedida. Um desafio que surja só entre as duas consultas pode abrir a WebView. É
raro, e mesmo assim só uma vez por site, pela trava que já existe.

### b) "Sessão expirada" como um título da lista

No Argos isso não acontece: a extensão lança erro, a sonda pega o erro e a fonte fica **fora**.
Uma página de erro que uma fonte devolvesse como se fosse um título não tem como ser separada de
um título de verdade por regra geral. Fica como limite conhecido, escrito no código.

**Regras (`SourceStatusRules.fromProbe`):** a lista no tempo deixa a fonte no ar; acima de 3 s, lenta;
vazia, fora. Erro HTTP é julgado pelo código (429 lenta, o resto fora). Qualquer outro erro, como
"Sessão expirada" ou "Login necessário", deixa a fonte fora. Fonte sem lista própria ("Not used" ou
"unsupported") é julgada pela resposta do site.

**Achado no caminho:** `HttpException` é um `IllegalStateException`. Na primeira versão do
`fromProbe`, um 429 caía na regra do "Not used" e virava fora. Os testes pegaram isso, e a regra do
HTTP agora vem antes.

**Testes:** `SourceStatusRulesTest` 12/12 no harness local: os três casos da lista, os dois erros
do Argos, 401, 429, fonte sem lista e o reconhecimento do desafio.

## Checklist para a validação

1. Navegar: 502, Retry quatro vezes, WebView, voltar. Pill com tinta, assentada, `lastBottom` igual ao de repouso.
2. Navegar: abrir e fechar a folha, rolar a lista. A pill acompanha a barra.
3. Onboarding: as duas linhas terminam numa prévia cortada a cerca de 40% na borda do card.
4. Pontos: Argos sem login ou com sessão expirada fica fora. Uma fonte com interceptador próprio
   fica igual na sonda e ao abrir.
5. Testes: SourceStatusRulesTest, InkFillTest, InkGeometryTest e InkOpeningFramesTest.

## Ainda sem dado

Abertura da folha com o pescoço rompendo, tempo do enchimento antes da ação e LeakCanary.

## Compilação

Daqui não dá para compilar o app: não há SDK do Android e os servidores de pacotes do Google estão
bloqueados nesta máquina. Os testes de regras e de geometria rodaram no harness local. A rodada só
foi mandada depois que o CI compilou o app e rodou os testes neste commit.
