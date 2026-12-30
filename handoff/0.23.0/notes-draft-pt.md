# Tyba 0.23.0

Sobre o `dev` 44214923f (banco 62; a 0.22.2 usa o 60).

## Novidades

- Tradução no próprio aparelho, sem provedor de IA: títulos, descrições, comentários e legendas. Nas Configurações você escolhe quem traduz cada tipo de texto.
- Ditado nos campos de texto, com o som processado no aparelho.
- Próximos: um calendário de lançamentos no Feed.
- Introdução para quem começa: fontes, o que trazer, preferências, tradução e ditado.
- Extensões: o que cada uma usou, saúde de cada uma, pedidos por endereço, e um pedido de permissão antes de abrir um navegador oculto.
- Player: momentos comentados na barra, legendas agrupadas por idioma e a escolhida é lembrada.
- Visual mais suave na página da série e um mesmo estilo de botões e menus.
- Revisão de textos cortados e alinhamento; várias correções e melhorias de desempenho.
- Segurança das extensões reforçada.

## O que saber antes de atualizar

- Atualize todos os aparelhos pareados: um aparelho na 0.22.x para de sincronizar com os novos até ser atualizado, e não há volta para a 0.22.x.
- Se você escolher um tradutor aqui e voltar a uma versão antiga, terá que escolher o provedor de novo.
- As correções de download já saíram na 0.22.2 (as notas do GitHub as listam de novo).

## Não testado em aparelho real

- Telas de tradução com os modelos num celular; o player relendo a legenda traduzida durante a reprodução; a biblioteca de tradução em Android ARM e no app do iPhone.
- Ditado: microfone em todas as plataformas, permissões, download do modelo, reconhecimento no celular e em português, e a permissão de microfone no app do macOS empacotado.
- O novo motor das extensões (quickjs-kt 1.1.5) num aparelho Android e no Windows, macOS e iOS.
- Sincronização entre dois aparelhos de verdade.

## Verificações

- Atualização de dois bancos pareados da 0.22.2 e sincronização depois: passou (inscrições, grupos, playlists, histórico, exclusão pendente).
- Um aparelho na versão antiga é recusado pela checagem de versão (coberto por testes do CI, não executado com o app antigo).
