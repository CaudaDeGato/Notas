# Notas

App Android de notas pessoais, *local-first*: os arquivos ficam em uma pasta escolhida por você e continuam
legíveis sem o app. A especificação completa está em [docs/especificacao-mestre.md](docs/especificacao-mestre.md).

## Situação

| Etapa (seção 10.2) | Estado |
| :-- | :-- |
| 1. SAF, escrita atômica, leitura de `meta.json` e links | Pronta |
| 2. Reconciliação, tela de conflito, painel de pendências | Em teste |
| 3. Captura, OCR e templates | Em teste |
| 4. Busca avançada e grafo | Em teste |
| Editor e leitor Markdown (seção 7.1) | Em teste |
| 5. Backup e importação | Em teste |

## Compilar

Requer JDK 21 e o Android SDK 37.1.

```
./gradlew test                 # regras de arquivo, sem precisar de aparelho
./gradlew :app:assembleRelease # app/build/outputs/apk/release/app-release.apk
```

## Versões

Quando a main recebe um `versionName` novo, o GitHub roda os testes, gera o APK e o publica em
[Releases](https://github.com/CaudaDeGato/notas/releases). Suba também o `versionCode`.

A chave que assina o APK não fica no repositório. O workflow a lê de dois segredos do GitHub Actions: `KEYSTORE_B64`, só a chave
privada (PKCS#8 cifrado com senha) em Base64, e `KEYSTORE_SENHA`, a senha dela. O certificado público dessa chave é `app/assinatura.pem`.
Um APK compilado em outra máquina sai com a chave de depuração dela e não instala por cima do publicado.

Desde a 1.0.0 o identificador do app é `com.notas.offline`. As versões 0.x tinham outro, e para o Android são outro app: não
atualizam para a 1.0.0. O pacote do código tem o mesmo nome desde a 1.0.1.

## Decisões além da especificação

* **`:core:arquivos`**: módulo sem Android com o contrato de armazenamento e a escrita atômica. Permite testar
  quedas no meio da gravação sem aparelho. `:core:saf` implementa esse contrato.
* **Fora da galeria**: `Estrutura.garantir` cria um `.nomedia` vazio na raiz da pasta das notas, na escolha dela e em cada leitura em que ele faltar.
* **ID das notas**: arquivos em `notas/` e `caixa-de-entrada/` não têm `meta.json`, então o `id` fica no frontmatter.
* **ID dos anexos**: `meta.json` aceita `anexos: [{ "id": "att_...", "arquivo", "sha256", "tamanho" }]`, e nas imagens também
  `largura` e `altura`.
* **Temporários**: a troca usa `X.wiki-novo.tmp` e `X.wiki-antigo.tmp`, porque o SAF não renomeia por cima de um
  arquivo existente. Outros `.tmp` são tratados como arquivos do usuário.
* **Versão preterida em um conflito**: vai para `lixeira/conflito-...--aaaa-mm-dd/`. Não fica em `_sistema/`, que é
  descartável.
* **Assinatura de conteúdo**: arquivos acima de 16 MB não entram na camada 2, para a varredura não ficar lenta.
* **Título e campos**: em um documento com pasta, moram no `meta.json`; em uma nota solta, no cabeçalho.
* **`derivados/ocr.txt`**: um bloco `=== arquivo ===` por original. A fila de OCR não é guardada: o que falta é a
  diferença entre os originais e os blocos.
* **Anexar a uma nota solta** cria uma pasta para ela. O ID não muda, então os links continuam valendo.
* **Busca e ligações** ficam só na memória e são refeitos a cada leitura. As buscas guardadas vão em `_sistema/buscas.json`.
* **`nota.md` x `meta.json`**: se alguém editar o cabeçalho por fora e os dois discordarem, vale o arquivo mexido por
  último, e a divergência aparece em Pendências até a nota ser salva no app.
* **Restaurar** não apaga nada: a versão atual de cada arquivo trocado vai antes para `lixeira/restauracao--data/`.
* **Sem gravação nem transcrição de áudio** no app, por decisão de projeto em 23/12/2026, apesar da seção 6.3 da especificação.
* **Arquivos dentro do app**: imagens (`ImageDecoder`, que aplica a rotação da foto), vídeo e áudio (Media3), PDF
  (`androidx.pdf`, ainda beta, com o `PdfRenderer` do Android como reserva), CSV, JSON e código. Todo arquivo tem o botão
  de abrir com outro app. Do conteúdo de CSV, JSON e código, os primeiros 256 KB entram na busca.
* **Miniaturas** ficam no cache do app, não em `derivados/`: podem ser refeitas e não pesam na pasta nem nos backups. As fotos grandes
  da nota também, já reduzidas (`FotosReduzidas`, até 150 MB).
* **Leitura da pasta inteira**: lista cada pasta uma vez só (`Fotografia`) e cede a vez ao que a pessoa pediu, recomeçando depois
  (`Disco.naFrente` e `Disco.cedendoAVez`).
* **Sem notas privadas nem cofre** (seção 7.1), por decisão de projeto em 23/12/2026: fica para depois da versão 1.0. Um
  `privado` que já esteja em um arquivo continua lá, sem efeito.
* **Link em cartão**: um link interno sozinho em um parágrafo aparece como cartão na leitura. O arquivo continua com o
  mesmo `[[id|título]]` de sempre.
* **Imagens do teclado**: o editor completa a conexão do campo de texto do Compose com o teclado (`ImagensDoTeclado.kt`),
  porque esse campo só aceita texto.
* **Página de um link**: o total de páginas vem das marcas `[página N]` do `ocr.txt`. Sem texto extraído, a conferência
  só acontece ao abrir o PDF. O momento de um vídeo também só é conferido ao abrir.
* **Backup que não confere** aparece em Pendências até ser tirado da lista ou o app fechar, e fica registrado em
  `_sistema/logs/` com o tipo `manifesto`.
* **Sem aviso de troca de filtro** (seção 6.2), por decisão de projeto em 24/12/2026. Um `filtro_ate` já gravado fica no arquivo.
* **Campos a mais**: `origem_dominio` e `capturado_em` no que chega pelo compartilhar.
* **Rendimento e tempo** da receita são campos, não uma seção do texto.
* **Notas fixadas** ficam em `_sistema/fixadas.json`, por ID, para não mexer no texto das notas. Sobem na aba Notas e na Entrada. A ordem da lista é uma
  preferência do aparelho.
* **Tudo é nota na tela**, por decisão de projeto em 24/12/2026: `itens/` e `notas/` continuam no disco, mas o app não fala em "item" nem mostra a
  área nas listas. "Tirar da caixa de entrada" leva para `itens/` o que tem pasta e para `notas/` o que é solto.
* **Itens só com texto**: até a 0.10.1, mover para itens criava uma pasta sem necessidade. Na primeira leitura de cada pasta de notas, em silêncio, o app
  devolve a `notas/` as pastas de `itens/` que só têm `nota.md` e `meta.json`. O `meta.json` e o texto de antes ficam em `_sistema/migracao/`.
  Fica como está a pasta em que algo se perderia, a que tem duas versões e, até a vez seguinte, a que tem um rascunho aberto.
* **Restaurar da lixeira**: pasta volta para `itens/`, nota para `notas/` e arquivo solto para `caixa-de-entrada/`. O app
  não esvazia a lixeira.
* **Lista de compras** só soma ingredientes com a mesma medida e o mesmo nome. Não converte medidas.
* **Sem aba Explorar** (seções 5 e 9), por decisão de projeto em 24/12/2026: saíram o mapa geral, os filtros dele e a camada de
  diagnóstico. Conflitos, links quebrados e notas sem ligações aparecem em Pendências e nos filtros da busca, e o mapa de uma
  nota continua em "Ver ligações". No lugar dela ficou a **Entrada**, só com a caixa de entrada, onde o app abre. A antiga
  aba Início virou a aba **Notas**.
* **Menus e filtros** seguem o Material 3 Expressive pelos componentes `Menu`, `Filtro` e `Escolha` (`Menu.kt` e `Chips.kt`, em
  `feature/editor-reader`). Não usar `DropdownMenu` nem `FilterChip` direto nas telas.
* **Demais peças do Material 3 Expressive** ficam em `Pecas.kt`, no mesmo módulo: botões que mudam de forma ao toque, itens de lista em
  segmentos, campo de busca, barra do alto e painel de tela inteira. Use-as no lugar das peças originais do Material. Espera longa usa
  `LinearWavyProgressIndicator`, e espera curta usa `Carregando`.
* **Barras em cartão e caixas redondas**, por decisão de projeto em 31/12/2026: a barra do alto de toda tela (`BarraDoAlto`, `BarraEmCartao` e,
  nas abas, `BarraDaAba`), os botões do pé (`PeDeBotoes`) e os avisos são cartões soltos das bordas. Toda caixa de texto tem pontas redondas e a
  cor `caixaDeTexto`: se uma mudar de forma, todas mudam.
* **Entrada na edição**: o campo, os botões que não cabem na tela e o teclado só chegam depois da animação. Até lá, aparece um pedaço do texto no
  lugar do campo (`Campo`, em `Editor.kt`). Montar tudo durante a troca a fazia travar e a barra de baixo pular.
* **Fonte**: Google Sans Flex em todo o app (`Fonte.kt`), por decisão de projeto em 24/12/2026: arredondada em títulos e botões, reta no texto.
  O arquivo foi reduzido de 3,9 MB para 0,6 MB com `fonttools varLib.instancer wdth=100 wght=400:700 opsz=11:36 slnt=-10:0`. Código continua
  na fonte monoespaçada do Android, e o PDF de uma nota, na fonte padrão.
* **Aparência** (`Aparencia.kt` e `Tema.kt`), por decisão de projeto em 25/12/2026: temas Claro, Escuro e AMOLED e dez
  cores de destaque. No Escuro o fundo é cinza neutro, e no AMOLED é preto, sem tingimento, seja qual for o destaque. Seguir o sistema e
  usar as cores do papel de parede saíram, por decisão do mesmo dia: sem escolha, o app começa claro ou escuro conforme o aparelho na
  primeira abertura, e em Azul. A `PrincipalActivity` trata a troca de `uiMode` sozinha: se o Android
  recriasse a tela, ela piscaria. Os botões usam a cor exata; em letras, use
  `destaqueEmTexto`, que ajusta a cor só o necessário para dar leitura.
* **Cor da nota**, por decisão de projeto em 26/12/2026: cada nota pode ter uma de dez cores, no tom do Claro, do Escuro ou do AMOLED, normal ou
  invertida (`CorDaNota.kt`, `CoresDaNota.kt` e `SeletorDeCor.kt`). Ela troca o fundo, o cartão, as barras e também o destaque, e não acompanha a
  mudança de tema do app. Fica em `_sistema/cores.json`, uma linha por nota com ID, cor, tema e versão, para não mexer no texto nem na data da nota.
  Tudo o que se abre de dentro da nota (menus, painéis, janelas, versões, arquivos) usa a cor dela (`ComPaineisDaNota` e `esquemaDosPaineis`), menos
  o seletor de cor, que fica neutro para não enganar os olhos, e os avisos. Nas listas, o cartão tem a cor do cartão da nota, e a invertida ganha uma borda na cor
  forte só onde se confundiria com o fundo: a clara no tema Claro, a escura e a AMOLED nos temas Escuro e AMOLED (`pedeBorda`). Uma nota marcada fica nas cores do app, como as outras marcadas. Dentro da nota, use `onBackground` no que fica fora do cartão e
  `onSurface` no que fica dentro: as duas podem ser diferentes.
  O seletor abre pelo botão de paleta na barra da nota, na leitura e na edição. A cor de uma nota nova é gravada quando ela é salva.
* **Nome e ícone do app** (`Ajustes.kt`, `IconeDoApp.kt`): um `activity-alias` para cada par de nome e cor, 111 no total, gerados por
  `IconesNoManifesto` em `app/build.gradle.kts`. Para mudar um nome, mude lá e no enum `NomeDoApp`; um teste confere se os dois combinam. "Anotado
  amore" tem um alias só, com a foto, e não acompanha a cor de destaque. A troca só acontece quando o app sai da tela, e não
  quando ele abre a câmera ou a escolha de arquivo. A tela se chama `PrincipalActivity`, e `MainActivity` é o alias do ícone azul com o nome Notas: não mude esse
  nome, porque os ícones já postos na tela inicial apontam para ele.
  O menu Compartilhar do Android continua com o nome e o ícone padrão: desde o Android 10, ele só usa os da tag `application`.
* **Separadores**: toda nota fechada tem uma linha entre nome, texto e tags (`Separador`, em `Pecas.kt`).
* **Título na leitura**, por decisão de projeto em 26/12/2026: aparece inteiro abaixo dos botões, do tamanho de um título `#`
  (`BarraEmCartao`, em `Pecas.kt`), e volta a uma linha só, dentro da barra, ao rolar. Na edição é igual, e ali o título é o campo de escrita.
* **Fim da nota**, por decisão de projeto em 26/12/2026: tags, "Arquivos" e "Referenciado em", nesta ordem, ficam fora do cartão. As tags têm só contorno
  e não respondem ao toque; os botões de "Referenciado em" são cheios, na cor do cartão, e abrem a nota.
* **Novo cartão** (`QuebraDeCartao.kt`): `&nc;` sozinho na linha divide a leitura em vários cartões. É uma marca só deste app. Não vale dentro de código
  e não aparece no PDF, no texto compartilhado, no começo da nota nas listas nem na busca. Cada linha continua com o mesmo número, para as tarefas.
* **Cartão que fecha** (`CartaoQueFecha`, no mesmo arquivo, e `CartaoLido.kt`), ideia de 26/12/2026: `&fca;` (aberto) ou `&fcf;` (fechado) sozinho
  em uma linha, em qualquer lugar do cartão, põe nele uma seta. Tocar nela troca uma marca pela outra no arquivo, sem criar versão anterior. Fechado, só
  aparece a primeira linha, cortada com reticências; um título aparece inteiro. Sem marca, ou com uma linha só, não há seta. Ir a um título pelo Sumário abre o cartão só na tela. Onde o `&nc;` some, estas somem também.
* **Botões na nota** (`BotaoDaNota.kt`), ideia de 30/12/2026: `&bcopiar; texto | nome`, `&blink; endereço | nome` e `&bnota; [[id|título]] | nome`,
  cada um sozinho em uma linha. Só assim, porque um botão no meio de uma frase abriria um buraco entre as linhas. Em linhas seguidas, ficam lado a lado.
  Sem o que copiar ou abrir, a marca aparece como foi escrita. No PDF e no texto compartilhado sai o nome com o que o botão guarda; nas listas, só o nome.
* **Organizar cartões** (`OrdemDosCartoes.kt`): item do menu, só em nota com `&nc;`. "Concluir" grava a ordem no texto e oferece "Desfazer"; sair de outro jeito não muda nada.
* **Palavras na tela**: sempre "nota", nunca "documento", salvo no que se digitaliza; e "caixa de entrada" em tudo, menos na aba, que é "Entrada". Datas em 31/12/2026.
* **Onde "wiki" ainda aparece**: no nome Wiki, um dos que o app pode ter; nas chaves `pasta_wiki`, `visual_wiki` e `abrir_na_wiki`, porque mudá-las faria o aparelho
  esquecer a pasta e os ajustes; e no final dos arquivos temporários, para uma gravação interrompida ainda ser recuperada depois de atualizar.
* **Nome dos backups**: `notas-backup--aaaa-mm-dd.zip` desde a 1.0.2. A lista só mostra os que têm esse nome;
  os antigos ainda abrem por "Restaurar de outro arquivo".
* **Nomes na tela**: o alto da aba das notas mostra o nome escolhido para o app; a aba embaixo é sempre "Notas". A pasta e o identificador não mudam com essa escolha.
* **Barra das abas** (`BarraDeBaixo`, em `Pecas.kt`): cartão solto, como as barras da nota. A lista acaba acima dela. A barra da seleção é igual.
* **Caixas de texto** têm uma cor só delas, `caixaDeTexto` (o papel `surfaceDim`), diferente da janela, da tela e do cartão em todos os esquemas. Um teste mede todas as cores do app e das notas.
* **Modelos próprios** (seção 6): Ajustes, Gerenciar modelos, renomeia e exclui os de `_sistema/templates/`. Renomear muda só o `nome` do cabeçalho.
* **Filtro padrão**: a aba Notas começa em "Fora da caixa de entrada" (`FORA_DA_ENTRADA`), e a busca segue o filtro. "Tudo" inclui a Entrada.
* **Filtro da Entrada**: Tudo, Notas, Receitas, Manuais e Enxoval (`FiltroDaEntrada`). Começa em Tudo a cada abertura do app. "Notas" são as que não vieram
  de um modelo do app, mesmo que venham de um modelo próprio. A seleção segue o filtro, e o número na aba conta a caixa inteira.
* **Traço dos ícones**: 2 dp no tamanho de 24 dp, e 1,5 dp nos de 18 dp. A exceção é o Negrito, com 3,6 dp. Do Material Symbols, use a versão de 24 px.
* **Cor dos ícones**: a do título da nota, ou da tela (`onSurface` ou `onBackground`), nunca a de destaque. Um botão ligado se mostra pelo fundo.
* **Vão entre ícones**: em uma barra, use `BotaoDeBarra` ou `AlternarDeBarra`, que medem o desenho e deixam 24 dp visíveis (`VAO_ENTRE_ICONES`) entre um
  e outro, mesmo com larguras diferentes. A área de toque tem 48 dp de altura, e na largura vai até a metade do vão de cada lado.
* **Campos de texto**: use `CampoDeTexto`, que é o campo cheio e arredondado do Expressive.
* **Rolagem com a seleção** (`Rolagem.kt`): na edição, o campo tem o tamanho do que se vê e o texto rola dentro dele, para a seleção continuar com o
  dedo parado perto da borda. Na leitura, a rolagem começa um pouco antes da borda. Não volte o campo para dentro de um `verticalScroll`. Com o dedo fora do
  texto, a seleção para na última linha à vista enquanto a tela rola (`PontaDaSelecao`): o Compose apaga a alça que sai da área, e o gesto acabaria.
* **Itens riscados**: o ajuste "Riscar itens marcados" vale para a leitura. O arquivo não muda, e o PDF não é riscado.
* **Nota em cartão**, por decisão de projeto em 26/12/2026: na leitura o cartão acaba onde a nota acaba, com o título fora dele; na edição ele
  vai até a barra de formatação. As barras do alto e de formatação são cartões do mesmo estilo (`CartaoDeBotoes`). O texto rola por dentro do cartão, que `Leitura` desenha atrás da própria lista.
* **Título repetido**: um `#` no começo do texto, igual ao nome da nota, não aparece na leitura. O arquivo não muda, e a edição e a prévia
  mostram tudo. Um título com link ou imagem nunca é escondido.
* **Abertura** (`Abertura.kt`): o ícone do app se desenha ao lado de "Carregando", que rola e vira o nome da aba. Ao voltar para o app, ela só aparece
  se a leitura demorar mais de 0,6 s. Não empurra a lista.
* **Visualizações** da Entrada e das Notas: Lista, Cartões e Mural, uma escolha por aba, guardada no aparelho. Sem escolha, é o Mural. A capa é a primeira foto, PDF ou
  vídeo da nota. Em uma busca, Cartões troca a capa pelo trecho achado, porque a altura é fixa.
* **Cores no texto**: na leitura, `#2D9E44` ou `#FFF` vira um chip com a amostra (`CorEscrita.kt`). Com três dígitos precisa de uma letra, e
  dentro de código e de links continua texto. O arquivo não muda. Na busca, `#fff` procura a cor no texto se não houver uma tag com esse nome.
* **Barra do editor**: segurar um botão por um segundo mostra o nome dele. "Limpar formatação" tira negrito, itálico, tachado, código na linha,
  título e citação, e deixa listas, links, fotos e tabelas. "Comentário oculto" escreve `[//]: # (texto)`. Os símbolos entram como caracteres comuns.
* **Colinha de Markdown**: só entra em `Colinha.kt` o que a leitura mostra de verdade.
* **Enxoval** (`Enxoval.kt` e `TelaEnxoval.kt`), por decisão de projeto em 01/01/2027: um modelo com tela própria na leitura. O arquivo é Markdown comum: cada
  cômodo é um título `##` em um cartão (`&nc;` e `&fca;`), e cada item é uma tarefa, `- [ ] Copos · Normal · 12 × R$ 8,00`, com a descrição recuada na linha de
  baixo. Uma tarefa escrita à mão só com o nome também vale, como Normal e sem preço. O que não é item fica no arquivo, e a tela avisa. Um preço só, o de uma
  unidade; sem ele, o item não entra nos totais. A nota é criada já salva, só com os cômodos. Excluir um item ou cômodo tem "Desfazer" e guarda a versão
  anterior. O ícone do cômodo vem do nome dele (`iconeDoComodo`).
* **Compartilhar como texto** troca códigos como `&frac12;` pelo símbolo e tira comentários e linhas `[nome]: endereço`, como a leitura.
* **Versões anteriores**: ao salvar uma edição, o estado de antes vai para `_sistema/versoes/<id>/`, em Markdown comum. Ficam as
  5 últimas, por decisão de projeto em 24/12/2026. Marcar uma tarefa ou consertar um link não gera versão. Uma nota sem `id`
  ganha um na primeira edição. Excluir uma versão é definitivo, a única exclusão de verdade que o app faz na pasta das notas.
* **PDF de uma nota** é desenhado pelo próprio app (`NotaEmPdf.kt`) e fica no cache por até um dia.
* **Temporizador**: no modo cozinha, os tempos do texto viram links que pedem ao Relógio do aparelho um temporizador. Em
  "10 a 15 minutos" vale o menor.
* **Trocar uma tag** muda todos os documentos que a usam, menos os da lixeira e as versões anteriores.
* **Juntar notas**: a principal guarda ID, tipo e campos; as outras viram seções `##`, com os campos em lista. Os anexos são
  copiados e ganham IDs novos, e as notas originais vão inteiras para a lixeira. Os links de todas as notas são refeitos.
* **Separar uma seção**: a nota nova vai para a caixa de entrada, com cópia dos anexos citados e as mesmas tags. No lugar da
  seção fica um link em cartão. Nos dois casos, a nota de antes fica nas versões anteriores.
* **Atalhos do ícone** (`res/xml/atalhos.xml`) esperam a recuperação do rascunho e não substituem uma nota em edição.
* **Texto extraído** (`TextoPorArquivo.porNaNota`): "Copiar texto" leva o texto como foi lido. "Pôr na nota" o acrescenta no fim da nota, com
  "Desfazer", e põe uma barra invertida nos sinais que o Markdown e as marcas do app interpretariam. Listas continuam listas.
* **Sem internet**: o app não tem a permissão `INTERNET`. O OCR usa o modelo do ML Kit incluído no app, e o envio de
  estatísticas do ML Kit está desligado. Por isso a melhoria de OCR online (seção 6.3) não foi feita; a decisão
  sobre ela fica para depois da 1.0. O scanner é uma
  tela do Google Play Services, com a rede e as regras dele.

Os ícones do editor são do [Material Symbols](https://github.com/google/material-design-icons), de licença Apache 2.0
(`assets/licencas/material-symbols.txt`), alguns com o traço alterado. A fonte
[Google Sans Flex](https://github.com/googlefonts/googlesans-flex) usa a licença SIL OFL 1.1, que vai dentro do app em
`assets/licencas/google-sans-flex.txt`.
* **Movimento** fica em `Movimento.kt`, em `feature/editor-reader`. As telas por cima são itens de uma `Pilha`, e os painéis de uma tela
  usam `Camada`; as duas cuidam do gesto de voltar, então uma tela nova não deve ter `BackHandler` próprio (para sair de um modo, como a
  seleção, use `Voltar`). Para uma tela sair de um cartão, marque o cartão com `rememberOrigem` e `Modifier.origem` e dê a mesma chave à `Tela`.
* **Cores escritas** em RGB, HSL, CMYK e outros só valem com parênteses. A leitura fica em `CorEscrita.kt`; a cor do CMYK é aproximada.
* **Checklist na leitura**: a marca muda no toque e volta se a gravação falhar.
