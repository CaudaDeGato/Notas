package com.notas.offline.ui

import com.notas.offline.editorreader.CampoDeTexto
import com.notas.offline.editorreader.BotaoDeBarra
import com.notas.offline.editorreader.AlternarDeBarra
import com.notas.offline.Ajustes
import com.notas.offline.editorreader.Camada
import com.notas.offline.editorreader.PaineisDoEditor
import com.notas.offline.editorreader.PosicaoDaLeitura
import com.notas.offline.editorreader.Voltar
import com.notas.offline.editorreader.fundoDoVoo
import com.notas.offline.editorreader.mola
import com.notas.offline.editorreader.molaFirme
import com.notas.offline.editorreader.rememberJanelasDoEditor
import com.notas.offline.editorreader.tituloEmVoo
import com.notas.offline.editorreader.trocaDeTexto
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.notas.offline.editorreader.BarraEmCartao
import com.notas.offline.editorreader.CampoDoTitulo
import com.notas.offline.editorreader.letraDoTitulo
import com.notas.offline.editorreader.BotaoTonal
import com.notas.offline.editorreader.ESPACO_DA_LISTA
import com.notas.offline.editorreader.ItemDeLista
import com.notas.offline.editorreader.CampoDeProcura
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import com.notas.offline.editorreader.Botao
import androidx.compose.material3.MaterialTheme
import com.notas.offline.editorreader.BotaoContorno
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.notas.offline.editorreader.BotaoTexto
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.notas.offline.EstadoNotas
import com.notas.offline.NotaAberta
import com.notas.offline.R
import com.notas.offline.NotasViewModel
import com.notas.offline.arquivos.Estrutura
import com.notas.offline.editorreader.AcoesLeitura
import com.notas.offline.editorreader.Comandos
import com.notas.offline.editorreader.DestinoDeLink
import com.notas.offline.editorreader.EditorMarkdown
import com.notas.offline.editorreader.ItemDeMenu
import com.notas.offline.editorreader.Leitura
import com.notas.offline.editorreader.Menu
import com.notas.offline.editorreader.FolhaDosCartoes
import com.notas.offline.editorreader.OrdemDosCartoes
import com.notas.offline.editorreader.PainelComLista
import com.notas.offline.editorreader.R as REditor
import com.notas.offline.editorreader.Salto
import com.notas.offline.editorreader.sumario
import com.notas.offline.indexgraph.Buscador
import com.notas.offline.indexgraph.Consulta
import com.notas.offline.indexgraph.LinkInterno
import com.notas.offline.indexgraph.Modelos
import com.notas.offline.indexgraph.Montagem
import com.notas.offline.indexgraph.NotaEmTexto
import com.notas.offline.indexgraph.Porcoes
import com.notas.offline.indexgraph.Recorte
import com.notas.offline.indexgraph.SecaoDaNota
import com.notas.offline.indexgraph.Tempos
import com.notas.offline.syncreconcile.Sugestao
import com.notas.offline.tempo
import java.io.File
import kotlinx.coroutines.launch

private enum class Modo { LEITURA, COZINHA, EDICAO }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaNota(nota: NotaAberta, estado: EstadoNotas, modelo: NotasViewModel, capturador: Capturador) {
    val editor = nota.editor
    var confirmarSaida by rememberSaveable { mutableStateOf(false) }
    var previa by rememberSaveable(editor == null) { mutableStateOf(false) }
    var colinha by rememberSaveable(editor == null) { mutableStateOf(false) }
    var buscando by rememberSaveable(editor == null) { mutableStateOf(false) }
    var anexando by rememberSaveable(editor == null) { mutableStateOf(false) }
    var cozinhando by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var colorindo by rememberSaveable(nota.caminho?.texto) { mutableStateOf(false) }
    var excluindo by rememberSaveable { mutableStateOf(false) }
    var ligacoes by rememberSaveable(nota.caminho?.texto) { mutableStateOf(false) }
    var nomeDoModelo by rememberSaveable { mutableStateOf<String?>(null) }
    val rende = nota.detalhes.campos["porcoes"]?.toIntOrNull()?.takeIf { nota.detalhes.tipo == Modelos.RECEITA.tipo && it > 0 }
    var porcoes by rememberSaveable(rende, nota.caminho?.texto) { mutableStateOf(rende) }
    val voltar = {
        when {
            cozinhando -> cozinhando = false
            nota.temMudancas -> confirmarSaida = true
            editor != null -> modelo.descartar()
            else -> modelo.fechar()
        }
    }
    // Fechar a nota é com a pilha de telas, que segue o gesto.
    Voltar(cozinhando || editor != null, voltar)
    val documento = remember(estado.catalogo, nota.caminho) { estado.catalogo.documentos.firstOrNull { it.nota == nota.caminho && it.nota != null } }
    // Em uma receita o botão da cozinha já ocupa o lugar, e o sumário vai sempre para o menu.
    val enxoval = nota.detalhes.tipo == Modelos.ENXOVAL.tipo
    val podeMudar = nota.editavel && nota.caminho != null
    var folhaDoEnxoval by rememberSaveable(nota.caminho?.texto) { mutableStateOf<FolhaDoEnxoval?>(null) }
    val sumarioNoMenu = Ajustes.sumarioNoMenu || nota.detalhes.tipo == Modelos.RECEITA.tipo
    val modo = when { editor != null -> Modo.EDICAO; cozinhando -> Modo.COZINHA; else -> Modo.LEITURA }

    val existe = remember(estado.catalogo) { { link: LinkInterno -> link.id?.let(estado.catalogo::abrir) != null } }

    val referencias = remember(estado.catalogo, nota.caminho) {
        documento?.let(estado.catalogo::referenciasA).orEmpty()
    }
    // Quantidades recalculadas para as porções escolhidas na tela.
    val corpo = remember(nota.corpo, rende, porcoes) {
        val atual = porcoes
        if (rende == null || atual == null) nota.corpo else Porcoes.escalar(nota.corpo, atual.toDouble() / rende)
    }
    val titulos = remember(corpo, nota.titulo) { sumario(corpo, nota.titulo) }
    var vendoSumario by rememberSaveable(nota.caminho?.texto) { mutableStateOf(false) }
    val cartoes = remember(nota.corpo, nota.titulo) { OrdemDosCartoes(nota.corpo, nota.titulo) }
    var organizando by rememberSaveable(nota.caminho?.texto) { mutableStateOf(false) }
    var separando by rememberSaveable(nota.caminho?.texto) { mutableStateOf(false) }
    var saltar by remember(nota.caminho?.texto) { mutableStateOf<Salto?>(null) }
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    val foco = LocalFocusManager.current

    // A nota se abre do alto. Entre ler e editar, o título volta inteiro; a busca precisa do espaço dele.
    val rolagem = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var abriuRolado by remember(editor == null) { mutableStateOf(false) }
    // O texto que abre no fim já está rolado, e o título fica na barra.
    val recolher = buscando || abriuRolado && !previa
    val situacao = listOf(editor != null, previa, buscando, abriuRolado)
    val anterior = remember { arrayOf(situacao) }
    LaunchedEffect(situacao) {
        if (anterior[0] == situacao) return@LaunchedEffect
        anterior[0] = situacao
        withFrameNanos { }
        rolagem.state.run {
            val alvo = if (recolher) heightOffsetLimit else 0f
            if (heightOffset != alvo) animate(heightOffset, alvo, animationSpec = molaFirme()) { valor, _ -> heightOffset = valor }
        }
    }
    val posicao = remember(editor == null) { PosicaoDaLeitura() }
    val janelas = rememberJanelasDoEditor(editor)
    // O editor que sai ainda aparece enquanto o texto troca.
    val ultimoEditor = remember { arrayOf(editor) }
    if (editor != null) ultimoEditor[0] = editor
    if (cozinhando) TelaSempreAcesa()

    val corDaNota = estado.corDe(nota)
    val esquema = corDaNota?.esquema ?: MaterialTheme.colorScheme
    FundoSobAsBarras(corDaNota)
    ComCores(emTransicao(esquema)) {
        Surface(Modifier.fillMaxSize().fundoDoVoo(MaterialTheme.colorScheme.surface), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
            // Na leitura, o cartão passa por trás da barra de gestos.
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).nestedScroll(rolagem.nestedScrollConnection)) {
                BarraEmCartao(editor?.titulo ?: nota.titulo, "Voltar", voltar, rolagem, acoes = {
                    AnimatedContent(
                        modo, contentAlignment = Alignment.CenterEnd, label = "botões",
                        transitionSpec = {
                            (fadeIn(molaFirme()) + scaleIn(mola(), 0.8f)) togetherWith (fadeOut(molaFirme()) + scaleOut(molaFirme(), 0.8f)) using SizeTransform(clip = false) { _, _ -> molaFirme() }
                        },
                    ) { visto ->
                        // Deixa entre o último ícone e a ponta do cartão o mesmo espaço da seta de voltar.
                        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            when (visto) {
                                Modo.EDICAO -> {
                                    AlternarDeBarra(REditor.drawable.ed_search, "Buscar na nota", buscando) { buscando = it }
                                    if (documento != null || nota.caminho == null) BotaoDeBarra(R.drawable.ic_paleta, "Cor da nota") { foco.clearFocus(); colorindo = true }
                                    AlternarDeBarra(REditor.drawable.ed_markdown, "Colinha de Markdown", colinha) { colinha = it }
                                    AlternarDeBarra(
                                        if (previa) REditor.drawable.ed_olho_fechado else REditor.drawable.ed_visibility, if (previa) "Voltar ao texto" else "Prévia", previa,
                                    ) { previa = it }
                                    Botao(modelo::salvar, Modifier.padding(horizontal = 4.dp), enabled = !estado.salvando) { Text("Salvar") }
                                }
                                Modo.COZINHA -> BotaoTonal({ cozinhando = false }, Modifier.padding(horizontal = 4.dp)) { Text("Sair da cozinha") }
                                Modo.LEITURA -> {
                                    if (nota.detalhes.tipo == Modelos.RECEITA.tipo) {
                                        BotaoDeBarra(R.drawable.ic_soup_kitchen, "Modo cozinha") { cozinhando = true }
                                    }
                                    if (titulos.size > 1 && !sumarioNoMenu && !enxoval) {
                                        BotaoDeBarra(REditor.drawable.ed_toc, "Sumário") { vendoSumario = true }
                                    }
                                    if (enxoval) {
                                        // A cor e o texto vão para o menu: aqui, criar um cômodo é o que mais se usa.
                                        if (podeMudar) Botao({ folhaDoEnxoval = FolhaDoEnxoval(FolhaDoEnxoval.Tipo.NOVO_COMODO) }, Modifier.padding(horizontal = 4.dp)) {
                                            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
                                            Text("Cômodo", Modifier.padding(start = 8.dp))
                                        }
                                    } else {
                                        if (documento != null) BotaoDeBarra(R.drawable.ic_paleta, "Cor da nota") { colorindo = true }
                                        BotaoDeBarra(REditor.drawable.ed_edit, "Editar", aoTocar = modelo::editar)
                                    }
                                    Box {
                                        BotaoDeBarra(R.drawable.ic_more_vert, "Mais opções") { menu = true }
                                        Menu(menu, { menu = false }) {
                                            val area = nota.caminho?.partes?.first()
                                            val receita = nota.detalhes.tipo == Modelos.RECEITA.tipo
                                            val fixada = documento?.id?.texto in estado.fixadas
                                            listOf(
                                                listOfNotNull(
                                                    if (enxoval) ItemDeMenu("Editar título e texto", aoTocar = modelo::editar) else null,
                                                    if (enxoval && documento != null) ItemDeMenu("Cor da nota") { colorindo = true } else null,
                                                    if (titulos.size > 1 && sumarioNoMenu && !enxoval) ItemDeMenu("Sumário") { vendoSumario = true } else null,
                                                    // Uma nota da lixeira não entra no mapa.
                                                    if (documento != null) ItemDeMenu("Ver ligações") { ligacoes = true } else null,
                                                    if (nota.editavel && !nota.tituloFixo) ItemDeMenu("Versões anteriores") { modelo.abrirVersoes() } else null,
                                                    if (documento != null) ItemDeMenu(if (fixada) "Desafixar do topo" else "Fixar no topo") { modelo.fixar(documento) } else null,
                                                ),
                                                listOfNotNull(
                                                    ItemDeMenu("Compartilhar como texto") { compartilharTexto(contexto, nota, corpo, porcoes) },
                                                    ItemDeMenu("Compartilhar como PDF") {
                                                        escopo.launch { modelo.pdfDaNota(nota, corpo, porcoes)?.let { compartilharPdf(contexto, nota.titulo, it) } }
                                                    },
                                                    if (documento != null && receita) ItemDeMenu("Fazer lista de compras") { modelo.listaDeCompras(listOf(documento to corpo)) } else null,
                                                    if (documento != null && nota.editavel && !nota.tituloFixo && titulos.isNotEmpty() && !enxoval) ItemDeMenu("Separar uma seção") { separando = true } else null,
                                                    if (cartoes.vale && podeMudar) ItemDeMenu(if (enxoval) "Organizar cômodos" else "Organizar cartões") { organizando = true } else null,
                                                    ItemDeMenu("Salvar como modelo") { nomeDoModelo = nota.titulo },
                                                ),
                                                listOfNotNull(
                                                    if (area == Estrutura.CAIXA_DE_ENTRADA.nome) ItemDeMenu("Tirar da caixa de entrada") { modelo.tirarDaEntrada() } else null,
                                                    if (area == Estrutura.LIXEIRA.nome) ItemDeMenu("Restaurar") { modelo.restaurarAberta() } else null,
                                                    if (area != Estrutura.LIXEIRA.nome) ItemDeMenu("Enviar para a lixeira") { excluindo = true } else null,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }) {
                    if (editor == null) letraDoTitulo().let { letra -> Text(nota.titulo, Modifier.tituloEmVoo(letra), style = letra) }
                    // Escrever no título com ele recolhido o traz de volta.
                    else CampoDoTitulo(editor, !estado.salvando && !nota.tituloFixo) { rolagem.state.heightOffset = 0f }
                }
                val origemDoLink = remember(estado.catalogo) { { link: LinkInterno -> link.id?.let(estado.catalogo::abrir)?.nota?.texto } }
                AnimatedContent(modo, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { trocaDeTexto() }, label = "modo da nota") { visto ->
                    if (visto == Modo.EDICAO) {
                        val escrito = ultimoEditor[0] ?: return@AnimatedContent
                        val acoes = remember(escrito, existe) {
                            AcoesLeitura(
                                existe = existe,
                                abrirLink = { modelo.avisarLinkNaEdicao() },
                                abrirArquivo = modelo::abrirRelativoNaEdicao,
                                alternarTarefa = { linha -> escrito.aplicar { e -> Comandos.alternarTarefa(e.texto, linha)?.let { e.copy(texto = it) } ?: e } },
                                imagem = modelo::imagem, imagemPronta = modelo::imagemPronta, copiarCor = modelo::copiarCor, copiar = modelo::copiarTexto,
                                detalheDoLink = { detalheDoLink(it, estado) },
                                alternarCartao = { linha -> escrito.aplicar { e -> Comandos.alternarCartao(e.texto, linha)?.let { e.copy(texto = it) } ?: e } },
                            )
                        }
                        EditorMarkdown(
                            escrito, acoes, janelas,
                            aoSalvar = modelo::salvar,
                            habilitado = !estado.salvando && editor != null,
                            mostrarPrevia = previa, buscando = buscando,
                            aoFecharBusca = { buscando = false },
                            comFoco = !colinha && !colorindo,
                            chegou = transition.currentState == EnterExitState.Visible,
                            aoAbrir = { abriuRolado = it },
                            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                            aoAnexar = { anexando = true },
                            aoReceberImagem = { modelo.receber("", listOf(imagemDoTeclado(contexto.contentResolver, it))) },
                        )
                    } else if (enxoval) {
                        TelaEnxoval(
                            nota.corpo, if (podeMudar) modelo::mudarEnxoval else null, { folhaDoEnxoval = it },
                            WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 32.dp,
                            if (!temRodape(nota, referencias)) null else { {
                                RodapeDaNota(nota, referencias, modelo, { escopo.launch { abrirFora(contexto, modelo, it.caminho) } }) { modelo.abrir(it) }
                            } },
                        )
                    } else {
                        val naCozinha = visto == Modo.COZINHA
                        val acoes = remember(existe, nota.editavel, nota.titulo) {
                            val abrirArquivo = { endereco: String ->
                                val segundos = if (endereco.startsWith(Tempos.ESQUEMA)) endereco.removePrefix(Tempos.ESQUEMA).toIntOrNull() else null
                                if (segundos == null) modelo.abrirRelativo(endereco) else modelo.avisar(ligarTemporizador(contexto, segundos, nota.titulo))
                            }
                            AcoesLeitura(
                                existe, modelo::abrirLink, if (nota.editavel) modelo::alternarTarefa else null, modelo::imagem, abrirArquivo,
                                modelo::imagemPronta, modelo::copiarCor, origemDoLink, { modelo.caminhoRelativo(it)?.let(::chaveDoArquivo) },
                                detalheDoLink = { detalheDoLink(it, estado) }, alternarCartao = if (nota.editavel) modelo::alternarCartao else null,
                                copiar = modelo::copiarTexto,
                            )
                        }
                        val densidade = LocalDensity.current
                        val texto = remember(corpo, naCozinha) { if (naCozinha) Tempos.marcar(corpo) else corpo }
                        CompositionLocalProvider(LocalDensity provides if (naCozinha) Density(densidade.density, densidade.fontScale * 1.4f) else densidade) {
                            Leitura(
                                texto, acoes, Modifier.fillMaxSize(), nota.secao, saltar = saltar,
                                aoSaltar = { noAlto -> rolagem.state.run { heightOffset = if (noAlto) 0f else heightOffsetLimit } },
                                nomeDaNota = nota.titulo,
                                folga = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 32.dp,
                                posicao = posicao,
                                // Sem nada para mostrar, ficam de fora, para não deixar espaço vazio no cartão.
                                topo = if (texto == corpo && !temTopo(nota, porcoes, naCozinha)) null else { {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        TopoDaNota(nota, porcoes, { porcoes = it }, naCozinha)
                                        if (texto != corpo) Texto("Toque em um tempo sublinhado para ligar o temporizador do Relógio.")
                                    }
                                } },
                                rodape = if (naCozinha || !temRodape(nota, referencias)) null else { {
                                    RodapeDaNota(nota, referencias, modelo, { escopo.launch { abrirFora(contexto, modelo, it.caminho) } }) { modelo.abrir(it) }
                                } },
                            )
                        }
                    }
                }
            }
        }
    }

    ComCores(emTransicao(corDaNota?.esquemaDosPaineis ?: MaterialTheme.colorScheme)) {
        if (editor != null) {
            val destinos = remember(estado.catalogo) {
                lazy {
                    estado.catalogo.documentos.sortedBy { it.titulo.lowercase() }
                        .map { DestinoDeLink(it.caminho.texto, it.titulo, it.caminho.texto, it.secoes.toList()) }
                }
            }
            PaineisDoEditor(editor, janelas, destinos::value, { destino, secao -> modelo.montarLink(destino.chave, secao) }, colinha) { colinha = false }
        }
        Camada(vendoSumario && editor == null, { vendoSumario = false }) {
            PainelComLista("Sumário", "Fechar", { vendoSumario = false }) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                    itemsIndexed(titulos) { i, t ->
                        ItemDeLista({ vendoSumario = false; saltar = Salto(t.bloco) }, i, titulos.size, Modifier.padding(start = ((t.nivel - 1) * 12).dp)) { Text(t.titulo) }
                    }
                }
            }
        }
        Camada(separando && editor == null, { separando = false }) { SepararSecao(nota, { separando = false }) { separando = false; modelo.separar(it) } }
        val centro = if (ligacoes && editor == null) documento?.caminho?.texto else null
        Camada(centro, { ligacoes = false }) { caminho ->
            // O mapa continua aberto embaixo, porque a nota tocada sai do cartão que está nele.
            MapaLocal(caminho, estado, modelo::abrir, modelo::abrirArquivo) { ligacoes = false }
        }
        Camada(estado.linkQuebrado, modelo::deixarLinkQuebrado) { link -> LinkQuebrado(link, estado, nota.editavel, modelo) }
        if (anexando) FolhaDeCaptura("Guardar junto desta nota", { anexando = false }) { OpcoesDeArquivo(capturador) { anexando = false } }
        if (organizando && editor == null) FolhaDosCartoes(cartoes, corDaNota?.esquema ?: MaterialTheme.colorScheme, { organizando = false }, modelo::organizarCartoes)
        folhaDoEnxoval?.takeIf { enxoval && podeMudar && editor == null }?.let { FolhaAberta(it, nota.corpo, { folhaDoEnxoval = null }, modelo::mudarEnxoval) }
        if (excluindo) AlertDialog(
            onDismissRequest = { excluindo = false },
            title = { Text("Enviar para a lixeira?") },
            text = {
                Text(
                    if (referencias.isEmpty()) "Nenhuma nota tem link para esta. Os arquivos vão para a pasta lixeira e não são excluídos."
                    else "Estas notas têm link para cá e ficarão com link quebrado:\n" + referencias.joinToString("\n") { "• ${it.titulo}" },
                )
            },
            confirmButton = { BotaoTexto({ excluindo = false; modelo.paraLixeira() }) { Text("Enviar para a lixeira") } },
            dismissButton = { BotaoTexto({ excluindo = false }) { Text("Cancelar") } },
        )
        nomeDoModelo?.let { nome ->
            AlertDialog(
                onDismissRequest = { nomeDoModelo = null },
                title = { Text("Salvar como modelo") },
                text = { CampoDeTexto(nome, { nomeDoModelo = it }, "Nome do modelo", Modifier.fillMaxWidth()) },
                confirmButton = { BotaoTexto({ nomeDoModelo = null; modelo.salvarComoModelo(nome) }) { Text("Salvar modelo") } },
                dismissButton = { BotaoTexto({ nomeDoModelo = null }) { Text("Cancelar") } },
            )
        }
        if (confirmarSaida) AlertDialog(
            onDismissRequest = { confirmarSaida = false },
            title = { Text("Descartar mudanças?") },
            text = { Text("O que você escreveu desde a última vez que salvou será perdido.") },
            confirmButton = { BotaoTexto({ confirmarSaida = false; modelo.descartar() }) { Text("Descartar") } },
            dismissButton = { BotaoTexto({ confirmarSaida = false }) { Text("Continuar editando") } },
        )
        if (estado.mudouPorFora) AlertDialog(
            onDismissRequest = modelo::continuarEditando,
            title = { Text("Esta nota mudou fora do app") },
            text = { Text("Nada foi gravado por cima. Você pode salvar o seu texto como uma nota nova e comparar as duas depois.") },
            confirmButton = { BotaoTexto(modelo::salvarComoNova) { Text("Salvar como nova") } },
            dismissButton = { BotaoTexto(modelo::continuarEditando) { Text("Continuar editando") } },
        )
    }
    // Este fica nas cores do app, para não mudar como as outras cores são vistas.
    if (colorindo) SeletorDeCor(corDaNota, { colorindo = false }) { if (documento == null) modelo.mudarCorDaNova(it) else modelo.mudarCor(documento, it) }
}

private fun detalheDoLink(link: LinkInterno, estado: EstadoNotas): String? {
    val destino = link.id?.let(estado.catalogo::abrir) ?: return null
    val lugar = when (val recorte = link.recorte) {
        is Recorte.Pagina -> "Página ${recorte.numero}"
        is Recorte.Secao -> "Seção ${recorte.slug.replace('-', ' ')}"
        is Recorte.Tempo -> "A partir de ${tempo(recorte.segundos)}"
        else -> null
    }
    return listOfNotNull(resumo(destino), lugar).joinToString("\n")
}

@Composable
private fun TelaSempreAcesa() {
    val tela = LocalView.current
    DisposableEffect(tela) {
        tela.keepScreenOn = true
        onDispose { tela.keepScreenOn = false }
    }
}

private fun compartilharTexto(contexto: Context, nota: NotaAberta, corpo: String, porcoes: Int?) {
    val texto = NotaEmTexto.montar(nota.titulo, corpo, nota.detalhes.campos, nota.detalhes.tags, porcoes)
    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, nota.titulo).putExtra(Intent.EXTRA_TEXT, texto)
    contexto.startActivity(Intent.createChooser(envio, "Compartilhar"))
}

private fun compartilharPdf(contexto: Context, titulo: String, arquivo: File) {
    val endereco = FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", arquivo)
    val envio = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_SUBJECT, titulo).putExtra(Intent.EXTRA_STREAM, endereco)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    envio.clipData = ClipData.newRawUri(titulo, endereco) // leva a permissão de leitura através da tela de escolha
    contexto.startActivity(Intent.createChooser(envio, "Compartilhar"))
}

/** O Relógio toca mesmo com o app fechado ou a tela apagada. Devolve o que dizer à pessoa. */
private fun ligarTemporizador(contexto: Context, segundos: Int, titulo: String): String {
    val pedido = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, segundos)
        .putExtra(AlarmClock.EXTRA_MESSAGE, titulo).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    return try {
        contexto.startActivity(pedido)
        "Temporizador de ${Tempos.porExtenso(segundos)} enviado ao Relógio."
    } catch (_: ActivityNotFoundException) {
        "Não achei um aplicativo de relógio que aceite temporizadores."
    } catch (_: SecurityException) {
        "O aplicativo de relógio não aceitou o temporizador."
    }
}

/** Só lista seções que deixam algum texto na nota de origem. */
@Composable
private fun SepararSecao(nota: NotaAberta, fechar: () -> Unit, separar: (SecaoDaNota) -> Unit) {
    val secoes = remember(nota.corpo) {
        val linhas = nota.corpo.split('\n')
        Montagem.secoes(nota.corpo).filter { s -> (linhas.take(s.inicio) + linhas.drop(s.fim)).any { it.isNotBlank() } }
    }
    PainelComLista("Separar uma seção", "Cancelar", fechar) {
        Texto(
            if (secoes.isEmpty()) "Esta nota tem uma seção só, então não há o que separar."
            else "Escolha a seção que vira uma nota nova. No lugar dela fica um link, e os links para ela continuam valendo.",
        )
        LazyColumn(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
            itemsIndexed(secoes) { i, s ->
                ItemDeLista({ separar(s) }, i, secoes.size, Modifier.padding(start = ((s.nivel - 1) * 12).dp)) { Text(s.titulo) }
            }
        }
    }
}

@Composable
private fun LinkQuebrado(link: LinkInterno, estado: EstadoNotas, editavel: Boolean, modelo: NotasViewModel) {
    val rotulo = link.rotulo
    var filtro by rememberSaveable { mutableStateOf(rotulo) }
    val achados = remember(estado.catalogo, filtro) {
        Buscador(estado.catalogo).buscar(Consulta.ler(filtro)).map { it.documento }.filter { it.nota != null }
    }
    PainelComLista("Link quebrado", "Deixar assim", modelo::deixarLinkQuebrado) {
        Text("O destino de \"$rotulo\" não existe mais." + if (editavel) " Escolha outra nota ou tire o link e deixe só o texto." else "")
        estado.destinoNaLixeira?.let { doc ->
            Cartao {
                Text("Ela está na lixeira", style = MaterialTheme.typography.titleMedium)
                Texto("${doc.titulo}\n${doc.caminho}")
                Botao(modelo::trazerDestinoDeVolta) { Text("Trazer de volta") }
            }
        }
        estado.pendencias.sugestoes.filterIsInstance<Sugestao.Religar>().firstOrNull { it.id == link.id }?.let { sugestao ->
            Cartao {
                Text("Pode ser este arquivo", style = MaterialTheme.typography.titleMedium)
                Texto(sugestao.arquivo.texto + if (sugestao.porConteudo) "\nO conteúdo é igual ao que ele tinha." else "\nO nome é parecido.")
                Botao({ modelo.deixarLinkQuebrado(); modelo.aceitar(sugestao) }) { Text("Vincular") }
            }
        }
        if (editavel) {
            BotaoContorno({ modelo.consertarLink(null) }, Modifier.padding(vertical = 8.dp)) { Text("Tirar o link") }
            CampoDeProcura(filtro, { filtro = it }, "Buscar nota", Modifier.padding(bottom = 8.dp))
            if (achados.isEmpty()) Text("Nenhuma nota encontrada.", Modifier.padding(top = 16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                itemsIndexed(achados, key = { _, doc -> doc.caminho.texto }) { i, doc -> ItemDeLista({ modelo.consertarLink(doc) }, i, achados.size) { Text(doc.titulo) } }
            }
        }
    }
}
