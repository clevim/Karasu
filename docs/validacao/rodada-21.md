# Rodada 21

Base: 92fc2aa (rodada 20, a validação passou nos 5 pontos). Riscos que o agente da 20ª validação achou só lendo o código e que a validação confirmou. No Robolectric o animador termina num quadro, então eles não se reproduzem lá.

## A1. Cancelar o acomodar deixava as páginas no meio (alta, rara)

Repetiu? É o mesmo sintoma da rodada 17 (páginas paradas no meio), por um caminho novo que a rodada 20 abriu.

Causa: na rodada 20, `cancelBackSettle` passou a chamar `animate().cancel()` nas views que estavam deslizando. Só que `ViewPropertyAnimator.cancel()` não roda o `withEndAction`, e era o end action que chamava `handleOnBackCancelled` (página no lugar, página de baixo transparente, sombra escondida). Quando o gesto novo deslizava, o progresso dele cobria o erro. Quando não deslizava (teclado aberto, modo de ação, busca aberta, página raiz, folha), as páginas ficavam em valores parciais na tela.

Correção (`MainActivity`): o acomodar agora roda por `settleSlide`, que guarda junto das views o estado final (`backSettleFinish`). `finishBackSettleSlide` cancela os animadores e aplica esse estado na hora. No caso de pôr de volta, isso é a página em x 0 e alfa 1 mais `handleOnBackCancelled`. No caso de acomodar o topo, é a página em x 0 e alfa 1 mais a sombra escondida com alfa 0,25. `cancelBackSettle` usa essa forma. O fim normal da animação aplica o mesmo estado quando a última view chega.

Para conferir: começar um gesto de voltar com o teclado aberto (ou com uma seleção ativa) no meio do acomodar de 150 ms. Nenhuma página fica deslocada ou pela metade.

## A2. Voltar sem gesto no meio do acomodar podia deixar o topo invisível (média)

Causa: um pop que não vem de gesto (seta da barra, navegação de 3 botões) não cancelava o acomodar. O `onChangeStarted` põe `to.alpha = 1`, mas o animador do acomodar continuava levando aquela página (que era a de baixo) para alfa 0. Ela podia terminar invisível.

Correção: `onChangeStarted` chama `finishBackSettleSlide()` antes de qualquer outra coisa. O acomodar termina no estado final e depois a troca posiciona as páginas dela (`to.alpha = 1`). O agendamento pendente da rodada 18 continua: ele confere de novo quem está no topo antes de agir.

Para conferir: durante o acomodar, tocar na seta da barra ou no voltar de 3 botões. A página que fica no topo aparece inteira.

## A3. Entradas antigas na lista de views (baixa)

Causa: a lista era uma `MutableList`, então uma view podia entrar duas vezes. Hoje não tinha efeito por causa do `clear()`.

Correção: virou um conjunto (`mutableSetOf`), limpo sempre junto com o estado final.

## Latente: contorno do interruptor sem fallback

Causa: `ThemeOverlay.Karasu.SwitchOutline` lia `?attr/karasuSwitchOutline`. Num tema que não descende do `Theme.Base`, o atributo não existe e o `colorOutline` ficaria sem valor.

Correção: o overlay usa a cor direto (`@color/ink_switch_outline`), o mesmo valor que o `Theme.Base` dá ao atributo, que o Compose lê.

## Compilação

Não compilo aqui (sem SDK Android). O Clevs pediu para seguir sem esperar o teste dele no aparelho. O commit só vai para validação com o build do app, o APK de teste e os testes verdes no CI.
