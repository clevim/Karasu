# Rodada 25: avisos (snackbars) acima da barra, no estilo Sumi

## O que o Clevs viu (APK da R24, 43262e1)
Ao tocar em atualizar a biblioteca, o aviso "Atualizando biblioteca" aparecia atrás da barra
inferior em pílula: só um retângulo claro saindo pelos lados e por baixo da pílula.

## Causa
- A barra inferior (R.id.bottom_nav, InkBottomNavigationView) é desenhada pela activity por cima
  de todas as telas. O snackbar vive no layout da própria tela, então fica sempre embaixo da barra
  na ordem de desenho, qualquer que seja a elevação dele (os 15dp que a biblioteca punha não
  valem entre pais diferentes).
- Com a pílula flutuante, as telas correm por baixo da barra. Snackbar sem âncora, ou ancorado numa
  vista que fica dentro ou embaixo da barra, nasce no pé da tela, atrás da pílula.
- Na biblioteca, updateLibrary() ancora em anchorView(): a pílula de categorias se estiver visível,
  senão a folha de filtros. No caso do Clevs a pílula de categorias não estava na tela, então a âncora
  foi a folha de filtros, que no design novo espera dobrada dentro da barra. "Acima da folha" virou
  "atrás da barra".
- O fundo claro é a cor inversa (colorSurfaceInverse = colorOnBackground) do overlay de tinta.

## Correção
- ViewExtensions.snack(): todo snackbar das telas em View passa por snackAnchorClearOfBar().
  Se a barra está na tela (visível, com altura, não escondida pela rolagem) e a âncora dada deixaria
  o aviso mais baixo que o topo da barra (ou não há âncora, ou ela está escondida), a âncora passa a
  ser a barra. Âncoras que já ficam acima da barra (pílula de categorias, folha aberta) continuam.
  Telas sem barra (detalhes do mangá, leitor) não mudam.
- Visual Sumi (applyInkLook): papel elevado como os menus (colorPrimaryVariant, filete
  colorOutlineVariant de 1dp, cantos de 20dp como InkShapes.MENU), texto colorOnBackground, ação na
  cor de destaque (colorSecondary), margens laterais de 16dp iguais às da pílula, elevação mínima
  de 6dp. Animação: a padrão (desliza), que mantém o formato final desde o 1º quadro.
- Compose: InkSnackbarHost com o mesmo papel, usado em Regras de categoria e Sobre.

## O que validar
1. Biblioteca, atualizar (com e sem a pílula de categorias, folha de filtros fechada e aberta):
   aviso inteiro acima da pílula, nada aparecendo atrás dela.
2. Toque longo numa capa no modo só capas: aviso com o título acima da barra.
3. Outras telas com barra (Recentes, Navegar): avisos acima da barra.
4. Telas sem barra: aviso no pé da tela, como antes.
5. Tema claro e escuro: papel com filete, texto legível, ação na cor de destaque.
6. Rolar até a barra sumir com um aviso aberto: o aviso não fica preso num buraco.
