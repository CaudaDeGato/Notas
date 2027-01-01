package com.notas.offline.ui

import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.runtime.CompositionLocalProvider
import com.notas.offline.editorreader.LocalRiscarMarcados
import com.notas.offline.editorreader.LocalCobertura
import com.notas.offline.editorreader.NumeroQueRola
import com.notas.offline.editorreader.Origem
import com.notas.offline.editorreader.Pilha
import com.notas.offline.editorreader.Tela
import com.notas.offline.editorreader.mola
import com.notas.offline.editorreader.molaFirme
import com.notas.offline.editorreader.origem
import com.notas.offline.editorreader.rememberOrigem
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import com.notas.offline.indexgraph.TipoDeArquivo
import com.notas.offline.editorreader.ItemDeLista
import com.notas.offline.editorreader.ESPACO_DA_LISTA
import com.notas.offline.editorreader.destaqueEmTexto
import com.notas.offline.editorreader.R as REditor
import com.notas.offline.editorreader.BarraDeBaixo
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.key
import com.notas.offline.indexgraph.Modelos
import com.notas.offline.indexgraph.Ligacoes
import com.notas.offline.indexgraph.Modelo
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import com.notas.offline.editorreader.BotaoTexto
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import com.notas.offline.editorreader.Botao
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.notas.offline.editorreader.BotaoContorno
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notas.offline.Atalho
import com.notas.offline.editorreader.Escolha
import com.notas.offline.Ajustes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Snackbar
import com.notas.offline.EstadoNotas
import com.notas.offline.R
import com.notas.offline.NotasViewModel
import com.notas.offline.editorreader.BarraDaAba
import com.notas.offline.saf.Pasta
import com.notas.offline.syncreconcile.Sugestao

private enum class Aba(val nome: String, @param:DrawableRes val icone: Int) {
    ENTRADA("Entrada", R.drawable.ic_entrada),
    NOTAS("Notas", R.drawable.ic_notas),
    PENDENCIAS("Pendências", R.drawable.ic_pendencias),
    AJUSTES("Ajustes", R.drawable.ic_ajustes);

    /** No alto da tela cabe mais do que na barra. A aba das notas leva o nome escolhido para o app. */
    val titulo: String get() = when (this) {
        ENTRADA -> "Caixa de entrada"
        NOTAS -> Ajustes.nomeDoApp.nome
        else -> nome
    }
}

@Composable
fun App(modelo: NotasViewModel, pedidoDeBackup: Int = 0) = CompositionLocalProvider(LocalRiscarMarcados provides Ajustes.riscarMarcados) {
    val estado by modelo.estado.collectAsStateWithLifecycle()
    val avisos = remember { SnackbarHostState() }
    val abertura = rememberAbertura(estado.lendo && estado.pastaDasNotas != null)
    LaunchedEffect(estado.mensagem, estado.desfazer) {
        val mensagem = estado.mensagem ?: return@LaunchedEffect
        val desfazer = estado.desfazer
        val resposta = if (desfazer == null) avisos.showSnackbar(mensagem, withDismissAction = true)
        else avisos.showSnackbar(mensagem, "Desfazer", withDismissAction = true, SnackbarDuration.Long)
        modelo.mensagemVista()
        if (resposta == SnackbarResult.ActionPerformed) desfazer?.invoke()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { modelo.atualizar() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { modelo.guardarRascunho() }

    var escolhendo by rememberSaveable { mutableStateOf(Pasta.NOTAS) }
    val seletor = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) modelo.escolherPasta(escolhendo, uri)
    }
    val escolher = { pasta: Pasta ->
        escolhendo = pasta
        seletor.launch(null)
    }

    // Fica aqui para que abrir e fechar uma nota volte à mesma aba.
    var aba by rememberSaveable { mutableStateOf(if (Ajustes.abrirNasNotas) Aba.NOTAS else Aba.ENTRADA) }
    LaunchedEffect(aba) { modelo.verEntrada(aba == Aba.ENTRADA) }

    LaunchedEffect(pedidoDeBackup) {
        if (pedidoDeBackup > 0) {
            aba = Aba.AJUSTES
            modelo.fazerBackup()
        }
    }

    val capturador = rememberCapturador(modelo::receber, modelo::avisar)
    var adicionando by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(estado.atalho) {
        val atalho = estado.atalho ?: return@LaunchedEffect
        modelo.atalhoAtendido()
        aba = if (atalho == Atalho.BUSCA) Aba.NOTAS else Aba.ENTRADA
        adicionando = false
        when (atalho) {
            Atalho.NOTA -> modelo.novaNota()
            Atalho.FOTO -> capturador.foto()
            Atalho.BUSCA -> modelo.focarBusca = true
        }
    }
    Box(Modifier.fillMaxSize()) {
        val aberta = estado.aberta
        val telas = buildList {
            if (estado.telaDasTags) add(Tela("tags", 0, modelo::fecharTags) {
                TelaTags(estado, modelo) { tag ->
                    modelo.fecharTags()
                    modelo.chip = ""
                    modelo.busca = if (tag.any(Char::isWhitespace)) "tag:\"$tag\"" else "#$tag"
                    aba = Aba.NOTAS
                }
            })
            if (estado.telaDosModelos) add(Tela("modelos", 0, modelo::fecharModelos) { TelaModelos(estado.modelos, modelo) })
            estado.telaDaLixeira?.let { lixeira -> add(Tela("lixeira", 1, modelo::fecharLixeira) { TelaLixeira(lixeira, modelo) }) }
            if (aberta != null) add(Tela("nota ${estado.visita}", 2, modelo::fechar, aberta.caminho?.texto) { TelaNota(aberta, estado, modelo, capturador) })
            if (aberta != null) estado.versoes?.let { versoes -> add(Tela("versões", 3, modelo::fecharVersoes) { ComPaineisDaNota(estado.corDe(aberta)) { TelaVersoes(aberta, versoes, estado.catalogo, modelo) } }) }
            estado.arquivo?.let { arquivo ->
                val foto = chaveDoArquivo(arquivo.caminho).takeIf { arquivo.tipo == TipoDeArquivo.IMAGEM }
                add(Tela("arquivo ${arquivo.caminho} ${arquivo.recorte}", 4, modelo::fecharArquivo, foto) { ComPaineisDaNota(aberta?.let(estado::corDe)) { TelaArquivo(arquivo, modelo) } })
            }
            estado.conflito?.let { conflito -> add(Tela("conflito", 5, modelo::adiarConflito) { TelaConflito(conflito, estado.salvando, modelo) }) }
        }
        Pilha(telas) {
            if (estado.pastaDasNotas == null) BoasVindas { escolher(Pasta.NOTAS) }
            else TelaPrincipal(aba, { aba = it }, estado, modelo, abertura, escolher) { adicionando = true }
        }
        // Embaixo, para não cobrir Voltar e Salvar, mas acima da barra das abas e da barra de formatação.
        val folga = when {
            estado.conflito != null || estado.arquivo != null || estado.pastaDasNotas == null -> 0.dp
            aberta == null && estado.telaDaLixeira == null && !estado.telaDasTags && !estado.telaDosModelos -> 80.dp
            aberta == null -> 0.dp
            aberta.editor != null -> 56.dp
            estado.versoes != null -> 72.dp
            else -> 0.dp
        }
        val folgaAgora by animateDpAsState(folga, molaFirme(), label = "folga do aviso")
        SnackbarHost(avisos, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = folgaAgora)) { Snackbar(it, shape = MaterialTheme.shapes.extraLarge) }
    }

    if (adicionando) FolhaDeCaptura("Adicionar", { adicionando = false }) {
        val nova = { molde: Modelo? -> adicionando = false; modelo.novaNota(molde) }
        ListaDeOpcoes(listOf(Opcao(R.drawable.ic_note_add, "Nova nota") { nova(null) }) + (Modelos.EMBUTIDOS + estado.modelos).map { molde ->
            val icone = when (molde) { Modelos.RECEITA -> R.drawable.ic_soup_kitchen; Modelos.MANUAL -> R.drawable.ic_menu_book; Modelos.ENXOVAL -> R.drawable.ic_chair; else -> REditor.drawable.ed_description }
            Opcao(icone, molde.nome) { nova(molde) }
        })
        OpcoesDeArquivo(capturador) { adicionando = false }
    }
    estado.conferido?.let { JanelaDeRestauracao(it, modelo) }
    estado.adotando?.let { documento ->
        AlertDialog(
            onDismissRequest = modelo::naoAdotar,
            title = { Text("Criar uma nota com este arquivo?") },
            text = { Text("${documento.caminho.nome} ainda é um arquivo solto. O app cria uma nota para ele e guarda o original sem mudanças.") },
            confirmButton = { BotaoTexto(modelo::adotar) { Text("Criar nota") } },
            dismissButton = { BotaoTexto({ modelo.naoAdotar(); modelo.abrirArquivo(documento.caminho) }) { Text("Só ver") } },
        )
    }
}

/** Abre por completo, sem parar na metade e esconder as últimas opções. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun folhaInteira() = rememberModalBottomSheetState(skipPartiallyExpanded = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolhaDeCaptura(titulo: String, fechar: () -> Unit, opcoes: @Composable () -> Unit) = ModalBottomSheet(fechar, sheetState = folhaInteira()) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text(titulo, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.headlineSmallEmphasized)
        opcoes()
    }
}

@Composable
fun OpcoesDeArquivo(capturador: Capturador, fechar: () -> Unit) = ListaDeOpcoes(listOf(
    Opcao(R.drawable.ic_photo_camera, "Tirar foto") { fechar(); capturador.foto() },
    Opcao(R.drawable.ic_burst_mode, "Tirar várias fotos", "Volte da câmera para terminar") { fechar(); capturador.fotosSeguidas() },
    Opcao(R.drawable.ic_document_scanner, "Digitalizar documento") { fechar(); capturador.digitalizar() },
    Opcao(R.drawable.ic_photo_library, "Escolher mídia", "Fotos, vídeos e GIFs") { fechar(); capturador.midia() },
    Opcao(REditor.drawable.ed_attach_file, "Escolher arquivo", "PDF, áudio e outros") { fechar(); capturador.arquivos() },
    Opcao(REditor.drawable.ed_content_copy, "Colar imagem copiada") { fechar(); capturador.colar() },
))

class Opcao(@param:DrawableRes val icone: Int, val nome: String, val detalhe: String? = null, val aoTocar: () -> Unit)

@Composable
fun ListaDeOpcoes(opcoes: List<Opcao>, modifier: Modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) = Column(modifier, Arrangement.spacedBy(ESPACO_DA_LISTA)) {
    opcoes.forEachIndexed { i, opcao ->
        ItemDeLista(
            opcao.aoTocar, i, opcoes.size, inicio = { Icon(painterResource(opcao.icone), null) },
            detalhe = opcao.detalhe?.let { { Text(it) } },
        ) { Text(opcao.nome) }
    }
}

@Composable
private fun BoasVindas(aoEscolher: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(28.dp).widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom),
        ) {
            Text("Suas notas moram em uma pasta sua", style = MaterialTheme.typography.displaySmallEmphasized)
            Text(
                "Escolha ou crie uma pasta. O app cria nela as subpastas que faltarem e não altera o que já existe. " +
                    "Tudo continua legível no Meus Arquivos e no PC.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val altura = ButtonDefaults.MediumContainerHeight
            Button(aoEscolher, ButtonDefaults.shapesFor(altura), Modifier.fillMaxWidth().height(altura), contentPadding = ButtonDefaults.contentPaddingFor(altura)) {
                Text("Escolher pasta", style = ButtonDefaults.textStyleFor(altura))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TelaPrincipal(
    aba: Aba, mudarAba: (Aba) -> Unit, estado: EstadoNotas, modelo: NotasViewModel, abertura: Abertura, escolher: (Pasta) -> Unit,
    adicionar: () -> Unit,
) {
    val ilhas = remember(estado.catalogo) { Ligacoes(estado.catalogo).let { l -> estado.catalogo.documentos.count(l::ehIlha) } }
    val selecionando = (aba == Aba.ENTRADA || aba == Aba.NOTAS) && estado.selecao.isNotEmpty()
    // As marcadas que aparecem enquanto a barra da seleção sai.
    val comSelecao = remember { arrayOf(estado) }
    if (selecionando) comSelecao[0] = estado
    val cobertura = LocalCobertura.current
    // Uma barra por aba, para que a rolagem de uma não encolha o título da outra.
    val rolagem = key(aba) { TopAppBarDefaults.exitUntilCollapsedScrollBehavior() }
    Scaffold(Modifier.nestedScroll(rolagem.nestedScrollConnection), topBar = {
        BarraDaAba(aba.titulo, rolagem, acoes = {
            AnimatedContent(aba, transitionSpec = { fadeIn(molaFirme()) togetherWith fadeOut(molaFirme()) }, label = "visualização") { vista ->
                if (vista == Aba.ENTRADA) BotaoDeVisualizacao(modelo.visualDaEntrada, modelo::verEntradaComo)
                if (vista == Aba.NOTAS) BotaoDeVisualizacao(modelo.visualDasNotas, modelo::verNotasComo)
            }
        }) { TituloDaAba(aba.titulo, abertura) }
    }, bottomBar = {
        // Desce quando um cartão se abre, e volta com ele.
        Box(Modifier.graphicsLayer { translationY = size.height * cobertura().coerceIn(0f, 1f) }) {
            AnimatedContent(
                selecionando, contentAlignment = Alignment.BottomCenter, label = "barra de baixo",
                transitionSpec = {
                    (slideInVertically(molaFirme()) { it } + fadeIn(molaFirme())) togetherWith (slideOutVertically(molaFirme()) { it } + fadeOut(molaFirme())) using
                        SizeTransform(clip = false) { _, _ -> molaFirme() }
                },
            ) { marcando ->
                if (marcando) BarraDaSelecao(comSelecao[0], modelo, ativa = selecionando)
                else BarraDasAbas(aba, mudarAba, estado.entrada.size, estado.totalPendencias, adicionar)
            }
        }
    }) { bordas ->
        // A lista acaba acima da barra, para não aparecer nas bordas em volta dela.
        Box(Modifier.fillMaxSize().padding(bottom = bordas.calculateBottomPadding())) {
            val margem = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = bordas.calculateTopPadding() + 8.dp,
                bottom = 24.dp,
            )
            // Cada aba começa do alto, com o título inteiro, e entra do lado em que está na barra.
            AnimatedContent(aba, Modifier.fillMaxSize(), label = "aba", transitionSpec = {
                val sentido = if (targetState > initialState) 1 else -1
                (slideInHorizontally(mola()) { sentido * it / 6 } + fadeIn(tween(180, delayMillis = 40))) togetherWith
                    (slideOutHorizontally(molaFirme()) { -sentido * it / 6 } + fadeOut(tween(100))) using SizeTransform(clip = false) { _, _ -> snap() }
            }) { vista ->
                // A aba que sai não acompanha o título da outra.
                val guardada = remember { arrayOf(margem) }
                if (transition.targetState == EnterExitState.Visible) guardada[0] = margem
                val margemDela = guardada[0]
                val rolagemDaAba = rememberLazyListState()
                if (vista == Aba.ENTRADA || vista == Aba.NOTAS) GradeDeNotas(vista == Aba.ENTRADA, estado, modelo, margemDela)
                else LazyColumn(Modifier.fillMaxSize(), rolagemDaAba, contentPadding = margemDela, verticalArrangement = Arrangement.spacedBy(if (vista == Aba.PENDENCIAS) 8.dp else ESPACO_DA_LISTA)) {
                    when (vista) {
                        Aba.PENDENCIAS -> {
                            if (estado.totalPendencias == 0) item(key = "nada") { Texto("Nenhum problema encontrado nos arquivos.") }
                            items(estado.pendencias.conflitos.comChaves { "conflito ${it.a} ${it.b}" }, key = { it.first }) { (_, conflito) ->
                                Cartao(Modifier.animateItem()) {
                                    Text(conflito.titulo, style = MaterialTheme.typography.titleMedium)
                                    Texto("Duas versões: ${conflito.a} e ${conflito.b}")
                                    Botao({ modelo.abrirConflito(conflito) }) { Text("Resolver") }
                                }
                            }
                            items(estado.pendencias.sugestoes.comChaves { "sugestão ${it.arquivo} ${it.titulo}" }, key = { it.first }) { (_, sugestao) ->
                                CartaoSugestao(sugestao, modelo, Modifier.animateItem())
                            }
                            items(estado.catalogo.problemas.comChaves { "problema ${it.caminho} ${it.descricao}" }, key = { it.first }) { (_, problema) ->
                                val documento = estado.catalogo.documentos.firstOrNull { it.caminho == problema.caminho && it.nota != null }
                                val origem = rememberOrigem(documento?.nota?.texto)
                                Cartao(Modifier.animateItem(), origem) {
                                    Text(problema.descricao, style = MaterialTheme.typography.titleMedium)
                                    Texto(problema.caminho.texto)
                                    if (documento != null) BotaoContorno({ origem?.tocar(); modelo.abrir(documento) }) { Text("Abrir a nota") }
                                }
                            }
                            items(estado.backupsAlterados.toList(), key = { "backup ${it.first}" }) { (nome, arquivos) ->
                                Cartao(Modifier.animateItem()) {
                                    Text("Backup com arquivos alterados", style = MaterialTheme.typography.titleMedium)
                                    Texto("$nome\nNão conferem: ${arquivos.take(5).joinToString()}" + if (arquivos.size > 5) " e mais ${arquivos.size - 5}." else ".")
                                    Texto("Faça um backup novo. Este continua na pasta, sem mudanças.")
                                    BotaoContorno({ modelo.dispensarBackup(nome) }) { Text("Tirar da lista") }
                                }
                            }
                            if (ilhas > 0) item(key = "ilhas") {
                                Cartao(Modifier.animateItem()) {
                                    Text(if (ilhas == 1) "1 nota sem ligações" else "$ilhas notas sem ligações", style = MaterialTheme.typography.titleMedium)
                                    Texto("Nenhuma outra leva a elas, e elas não levam a nenhuma. Não é um erro; ligar ajuda a encontrar depois.")
                                    BotaoContorno({ modelo.chip = ""; modelo.busca = "orfao"; mudarAba(Aba.NOTAS) }) { Text("Ver quais são") }
                                }
                            }
                        }
                        else -> {
                            item { NomeDaSecao("Aparência") }
                            item { CartaoAparencia() }
                            item { NomeDaSecao("Nome do app") }
                            item { CartaoDoNome() }
                            item(key = "gif") { GifDoNome(rolagemDaAba, "gif") }
                            item { NomeDaSecao("Abertura") }
                            item {
                                val contexto = LocalContext.current
                                Cartao {
                                    Text("Abrir o app em", style = MaterialTheme.typography.titleMedium)
                                    Escolha(listOf(false to Aba.ENTRADA.titulo, true to Aba.NOTAS.nome), Ajustes.abrirNasNotas, Modifier.fillMaxWidth(), preencher = true) {
                                        Ajustes.mudarAbertura(contexto, it)
                                    }
                                }
                            }
                            item { NomeDaSecao("Nota") }
                            item {
                                val contexto = LocalContext.current
                                Column(verticalArrangement = Arrangement.spacedBy(ESPACO_DA_LISTA)) {
                                    ItemComChave(
                                        "Sumário no menu", Ajustes.sumarioNoMenu, { Ajustes.mudarSumario(contexto, it) }, 0, 2,
                                        detalhe = "O ícone do sumário sai da barra da nota e vai para o menu de três pontos",
                                    )
                                    ItemComChave(
                                        "Riscar itens marcados", Ajustes.riscarMarcados, { Ajustes.mudarRiscar(contexto, it) }, 1, 2,
                                        detalhe = "O texto das caixas de seleção marcadas aparece com tachado",
                                    )
                                }
                            }
                            item {
                                Secao("Pastas", listOf(
                                    Opcao(R.drawable.ic_pasta, "Pasta das notas", estado.pastaDasNotas ?: "Ainda não escolhida") { escolher(Pasta.NOTAS) },
                                    Opcao(R.drawable.ic_pasta, "Pasta de backups", estado.pastaBackups ?: "Ainda não escolhida") { escolher(Pasta.BACKUPS) },
                                ))
                            }
                            item { NomeDaSecao("Backup") }
                            item { CartaoBackup(estado, modelo) }
                            item { OpcoesDeBackup(estado, modelo) }
                            item {
                                Secao("Organizar", listOf(
                                    Opcao(R.drawable.ic_label, "Gerenciar tags", "Veja todas, renomeie e junte as repetidas", modelo::abrirTags),
                                    Opcao(REditor.drawable.ed_description, "Gerenciar modelos", "Renomeie ou exclua os que você salvou", modelo::abrirModelos),
                                    Opcao(R.drawable.ic_delete, "Abrir a lixeira", "Veja o que está nela e traga de volta o que precisar", modelo::abrirLixeira),
                                ))
                            }
                            item {
                                Box(Modifier.padding(16.dp)) {
                                    Texto(estado.catalogo.documentos.size.let { if (it == 1) "1 nota lida" else "$it notas lidas" } + ". O índice é refeito a partir dos arquivos sempre que o app abre.")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Durante a abertura, o ícone e "Carregando" ficam no lugar do título, sem empurrar a lista. */
@Composable
private fun TituloDaAba(titulo: String, abertura: Abertura) {
    val nome = @Composable { texto: String ->
        // O nome mais comprido do app só cabe em uma linha com a letra menor.
        val letra = LocalTextStyle.current
        Text(texto, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = letra.fontSize, stepSize = 0.5.sp))
    }
    if (abertura.ativa) TituloAbrindo(abertura) { nome(titulo) }
    else AnimatedContent(titulo, transitionSpec = { fadeIn(tween(160, delayMillis = 90)) togetherWith fadeOut(tween(90)) }, label = "título da aba") { nome(it) }
}

@Composable
private fun NomeDaSecao(nome: String) =
    Text(nome, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp), MaterialTheme.colorScheme.destaqueEmTexto, style = MaterialTheme.typography.titleSmallEmphasized)

@Composable
private fun Secao(nome: String, opcoes: List<Opcao>) = Column {
    NomeDaSecao(nome)
    ListaDeOpcoes(opcoes, Modifier)
}

/** Um cartão solto das bordas, como as barras da nota, com duas abas de cada lado do botão de adicionar. */
@Composable
private fun BarraDasAbas(aba: Aba, mudarAba: (Aba) -> Unit, naEntrada: Int, pendencias: Int, adicionar: () -> Unit) = BarraDeBaixo(Modifier.selectableGroup()) {
    Aba.entries.forEachIndexed { i, item ->
        if (i == Aba.entries.size / 2) Box(Modifier.weight(1f), Alignment.Center) {
            FloatingActionButton(adicionar, elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)) {
                Icon(painterResource(R.drawable.ic_adicionar), "Adicionar")
            }
        }
        ShortNavigationBarItem(
            item == aba, { mudarAba(item) }, modifier = Modifier.weight(1f),
            icon = {
                BadgedBox(badge = {
                    if (item == Aba.PENDENCIAS && pendencias > 0) Badge { NumeroQueRola(pendencias) }
                    // Outra cor, porque ter o que organizar não é um problema.
                    if (item == Aba.ENTRADA && naEntrada > 0) Badge(containerColor = MaterialTheme.colorScheme.primary) { NumeroQueRola(naEntrada) }
                }) { Icon(painterResource(item.icone), null) }
            },
            label = { Text(item.nome, maxLines = 1, softWrap = false) },
            colors = MaterialTheme.colorScheme.onSurface.let { ShortNavigationBarItemDefaults.colors(selectedTextColorTopIconPosition = it, unselectedIconColor = it, unselectedTextColor = it) },
        )
    }
}

@Composable
private fun CartaoSugestao(sugestao: Sugestao, modelo: NotasViewModel, modifier: Modifier) = Cartao(modifier) {
    Text(
        when (sugestao) {
            is Sugestao.Religar -> "Este arquivo é \"${sugestao.titulo}\"?"
            is Sugestao.Anexar -> "Juntar à nota \"${sugestao.titulo}\"?"
        },
        style = MaterialTheme.typography.titleMedium,
    )
    Texto("${sugestao.arquivo}\n" + if (sugestao.porConteudo) "O conteúdo é igual ao que ele tinha." else "O nome é parecido.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Botao({ modelo.aceitar(sugestao) }) { Text("Vincular") }
        BotaoContorno({ modelo.ignorar(sugestao) }) { Text("Ignorar") }
    }
}

/** Chaves para o cartão deslizar quando outro sai da lista. Uma chave repetida derrubaria o app, então as iguais são numeradas. */
private fun <T> List<T>.comChaves(chave: (T) -> String): List<Pair<String, T>> {
    val vistas = mutableMapOf<String, Int>()
    return map { item -> chave(item).let { c -> "$c ${vistas.merge(c, 1, Int::plus)}" } to item }
}

/** Com [origem], a nota aberta a partir dele sai do cartão. */
@Composable
fun Cartao(modifier: Modifier = Modifier, origem: Origem? = null, conteudo: @Composable () -> Unit) = Card(
    modifier.fillMaxWidth().origem(origem, MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainerHigh),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { conteudo() }
}
