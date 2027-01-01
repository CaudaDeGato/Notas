package com.notas.offline

import com.notas.offline.indexgraph.comCabecalho
import android.os.ParcelFileDescriptor
import android.content.ClipboardManager
import android.content.ClipData
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import java.io.InputStream
import com.notas.offline.backup.Conferencia
import com.notas.offline.backup.Backup
import com.notas.offline.backup.ArquivoDeBackup
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.delay
import com.notas.offline.indexgraph.LeitorLinks
import com.notas.offline.indexgraph.Consulta
import com.notas.offline.indexgraph.CorEscrita
import com.notas.offline.indexgraph.Buscador
import com.notas.offline.indexgraph.Achado
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.app.Application
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notas.offline.arquivos.Caminho
import com.notas.offline.arquivos.EntradaArquivo
import com.notas.offline.arquivos.EscritaAtomica
import com.notas.offline.arquivos.Estrutura
import com.notas.offline.arquivos.Fotografia
import com.notas.offline.arquivos.MudouForaDoApp
import com.notas.offline.arquivos.Precondicao
import com.notas.offline.arquivos.ResultadoRecuperacao
import com.notas.offline.arquivos.lerBytes
import com.notas.offline.arquivos.sha256
import com.notas.offline.arquivos.lerTexto
import com.notas.offline.captureocr.Entrada
import com.notas.offline.captureocr.Itens
import com.notas.offline.captureocr.ItensSemArquivos
import com.notas.offline.captureocr.TextoExtraido
import com.notas.offline.editorreader.Comandos
import com.notas.offline.editorreader.Detalhes
import com.notas.offline.indexgraph.Area
import com.notas.offline.indexgraph.LeituraMeta
import com.notas.offline.indexgraph.MetaItem
import com.notas.offline.indexgraph.MetaJson
import com.notas.offline.indexgraph.Modelo
import com.notas.offline.indexgraph.Modelos
import com.notas.offline.indexgraph.campos
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.notas.offline.editorreader.EstadoEditor
import com.notas.offline.indexgraph.Catalogo
import com.notas.offline.indexgraph.Documento
import com.notas.offline.indexgraph.Frontmatter
import com.notas.offline.indexgraph.LeitorDasNotas
import com.notas.offline.indexgraph.LinkInterno
import com.notas.offline.indexgraph.TextoPorArquivo
import com.notas.offline.indexgraph.TipoCampo
import com.notas.offline.indexgraph.IdEstavel
import com.notas.offline.editorreader.NotaEmPdf
import com.notas.offline.editorreader.dataOuNulo
import com.notas.offline.editorreader.porExtenso
import com.notas.offline.indexgraph.Montagem
import com.notas.offline.indexgraph.SecaoDaNota
import com.notas.offline.indexgraph.secoes
import com.notas.offline.indexgraph.tituloDaNota
import com.notas.offline.indexgraph.ListaDeCompras
import com.notas.offline.indexgraph.NomeArquivo
import com.notas.offline.indexgraph.Problema
import com.notas.offline.indexgraph.ConteudoDeTexto
import com.notas.offline.indexgraph.Recorte
import com.notas.offline.indexgraph.TipoDeArquivo
import com.notas.offline.saf.ArquivosSaf
import com.notas.offline.saf.Pasta
import com.notas.offline.saf.PastasEscolhidas
import com.notas.offline.saf.RecusaPasta
import com.notas.offline.saf.SemPermissao
import com.notas.offline.syncreconcile.Comparado
import com.notas.offline.syncreconcile.Conflito
import com.notas.offline.syncreconcile.Decisao
import com.notas.offline.syncreconcile.Pendencias
import com.notas.offline.syncreconcile.Reconciliador
import com.notas.offline.syncreconcile.Sugestao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.File
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Nota aberta. [caminho] nulo é uma nota nova, que só vira arquivo ao salvar. */
data class NotaAberta(
    val caminho: Caminho?,
    val titulo: String,
    /** Arquivo como foi lido. O cabeçalho não aparece no editor, para ninguém apagar o ID sem querer. */
    val conteudo: Frontmatter,
    /** SHA-256 de quando foi lida, para não passar por cima de uma edição feita fora do app. */
    val sha256: String?,
    /** Presente enquanto a nota está em edição. */
    val editor: EstadoEditor? = null,
    /** Falso quando o arquivo não está em UTF-8: regravá-lo estragaria os acentos. */
    val editavel: Boolean = true,
    val detalhes: Detalhes = Detalhes(),
    /** Presente nos documentos com pasta própria: título e campos moram nele. */
    val meta: MetaLido? = null,
    /** O documento tem pasta, mas o `meta.json` não pode ser lido; o título não tem onde ser gravado. */
    val tituloFixo: Boolean = false,
    val anexos: List<AnexoVisto> = emptyList(),
    /** Texto extraído de cada original, por nome de arquivo. */
    val textos: Map<String, String> = emptyMap(),
    val secao: String? = null,
    /** Cor escolhida em uma nota nova, que só ganha o ID, e com ele a cor, ao ser salva. */
    val corNova: CorDaNota? = null,
) {
    val temPasta: Boolean get() = meta != null || tituloFixo

    val id: IdEstavel? get() = meta?.meta?.id ?: conteudo.texto("id")?.let(IdEstavel::lerOuNulo)?.takeIf { it.ehItem }

    /** O editor trabalha só com `\n`; ao salvar, a quebra original do arquivo volta. */
    val corpo: String = conteudo.corpo.replace("\r\n", "\n")
    val temMudancas: Boolean get() = editor != null && (editor.texto != corpo || editor.titulo != titulo || editor.detalhes != detalhes)

    fun comCorpo(novo: String): Frontmatter =
        conteudo.comCorpo(if ("\r\n" in conteudo.corpo) novo.replace("\n", "\r\n") else novo)
}

class MetaLido(val meta: MetaItem, val texto: String) {
    val sha256: String get() = texto.toByteArray(Charsets.UTF_8).sha256()
}

/** Arquivo aberto dentro do app. [recorte] é a página do PDF ou o tempo do vídeo pedidos pelo link. */
data class ArquivoAberto(val caminho: Caminho, val recorte: Recorte? = null) {
    val tipo: TipoDeArquivo get() = TipoDeArquivo.de(caminho.nome)
}

/** [cortado] é verdadeiro quando o arquivo é grande demais para aparecer inteiro. */
class TextoLido(val texto: String, val cortado: Boolean)

/** Backup já conferido, esperando a decisão do usuário. */
class Conferido(val conferencia: Conferencia, val abrir: () -> InputStream)

/** Tarefa longa em curso. [parte] vai de 0 a 1, ou é nula quando não há como medir. */
data class Andamento(val texto: String, val parte: Float? = null)

data class AnexoVisto(val caminho: Caminho, val tamanho: Long, val medidas: Pair<Int, Int>? = null)

data class EstadoNotas(
    val pastaDasNotas: String? = null,
    val pastaBackups: String? = null,
    val lendo: Boolean = false,
    val catalogo: Catalogo = Catalogo(emptyList(), emptyList()),
    val pendencias: Pendencias = Pendencias(),
    val achados: List<Achado> = emptyList(),
    val buscas: List<String> = emptyList(),
    val lixeira: List<Documento> = emptyList(),
    /** Conteúdo da tela da lixeira; nulo quando ela está fechada. */
    val telaDaLixeira: List<Documento>? = null,
    val telaDasTags: Boolean = false,
    val telaDosModelos: Boolean = false,
    /** IDs das notas no topo das listas. */
    val fixadas: Set<String> = emptySet(),
    /** Cor própria das notas que têm uma, por ID. */
    val cores: Map<String, CorDaNota> = emptyMap(),
    /** Documentos marcados na aba à vista, para organizar juntos. */
    val selecao: Set<Caminho> = emptySet(),
    val atalho: Atalho? = null,
    val conflito: Comparado? = null,
    val aberta: NotaAberta? = null,
    /** Muda a cada nota que se abre a partir de outra tela, mas não quando a mesma nota é salva, editada ou movida. */
    val visita: Int = 0,
    /** Versões anteriores da nota aberta; nulo quando a tela delas está fechada. */
    val versoes: List<Versao>? = null,
    val arquivo: ArquivoAberto? = null,
    val backups: List<ArquivoDeBackup> = emptyList(),
    val lembrete: Boolean = false,
    val andamento: Andamento? = null,
    val conferido: Conferido? = null,
    /** Link quebrado em que o usuário tocou. */
    val linkQuebrado: LinkInterno? = null,
    /** O destino dele, quando está na lixeira. */
    val destinoNaLixeira: Documento? = null,
    /** Backups conferidos desde que o app abriu e que não batem com o manifesto, com os arquivos afetados. */
    val backupsAlterados: Map<String, List<String>> = emptyMap(),
    /** Foto ou PDF solto que o usuário tentou abrir. */
    val adotando: Documento? = null,
    /** Modelos do usuário, em `_sistema/templates/`. */
    val modelos: List<Modelo> = emptyList(),
    /** Originais na fila de extração de texto. */
    val extraindo: Int = 0,
    val salvando: Boolean = false,
    /** O arquivo mudou por fora enquanto era editado aqui; a tela pergunta o que fazer. */
    val mudouPorFora: Boolean = false,
    val mensagem: String? = null,
    /** O que o botão "Desfazer" da mensagem faz, quando ela tem um. */
    val desfazer: (() -> Unit)? = null,
) {
    fun corDe(nota: NotaAberta): CorDaNota? = nota.id?.let { cores[it.texto] } ?: nota.corNova

    val totalPendencias: Int get() = pendencias.conflitos.size + pendencias.sugestoes.size + catalogo.problemas.size + backupsAlterados.size

    /** Caixa de entrada, com as fixadas no topo e o mais novo primeiro. */
    val entrada: List<Documento> by lazy {
        catalogo.documentos.filter { it.area == Area.CAIXA_DE_ENTRADA }
            .sortedWith(compareBy<Documento> { it.id?.texto !in fixadas }.thenByDescending { it.modificadoEmMs })
    }
}

class NotasViewModel(app: Application) : AndroidViewModel(app) {
    private class Acesso(val pasta: String, val ops: ArquivosSaf) {
        val escrita = EscritaAtomica(ops)
        val reconciliador = Reconciliador(ops, escrita)
        val itensSemArquivos = ItensSemArquivos(ops, escrita)
        val itens = Itens(ops, escrita, medir = { caminho -> LeitorDeImagem.medidas { ops.abrirDescritor(caminho) } })
        val textos = TextoExtraido(ops, escrita)
        val buscas = ListaGuardada(ops, escrita, Estrutura.BUSCAS)
        val versoes = Versoes(ops, escrita)
        val fixadas = ListaGuardada(ops, escrita, Estrutura.FIXADAS)
        val cores = ListaGuardada(ops, escrita, Estrutura.CORES)
    }

    private val pastas = PastasEscolhidas(app)
    private val lembrete = Lembrete(app)
    private val rascunhos = Rascunhos(app.filesDir)
    private val umaPorVez = Disco.umaPorVez
    private val reconhecedor by lazy { Disco.criarReconhecedor() }
    /** Pastas já conferidas pela fila de extração, com a data de quando foram vistas. */
    private val conferidas = java.util.concurrent.ConcurrentHashMap<Caminho, Long>()
    private val semExtracao = java.util.concurrent.ConcurrentHashMap.newKeySet<Caminho>()
    private val miniaturas = Miniaturas(app)
    /** Fotos da nota já lidas, para não piscarem quando ela volta a aparecer. Cada leitura da pasta tira as que mudaram. */
    private val fotos = object : android.util.LruCache<Caminho, FotoLida>(96 * 1024 * 1024) {
        override fun sizeOf(key: Caminho, value: FotoLida) = value.imagem.asAndroidBitmap().allocationByteCount
    }
    private val fotosReduzidas = FotosReduzidas(app)
    /** [versao] muda quando o arquivo muda; nula se o armazenamento não diz a data. */
    private class FotoLida(val versao: String?, val imagem: ImageBitmap)
    private val poucasPorVez = Semaphore(2)
    private var acesso: Acesso? = null
    private var leitura: Job? = null

    /** Texto e chip da busca. Ficam aqui para continuarem valendo depois de abrir uma nota. */
    var busca by mutableStateOf("")
    var chip by mutableStateOf(FORA_DA_ENTRADA)
    var focarBusca by mutableStateOf(false)
    /** Continua valendo depois de abrir uma nota, e volta a Tudo quando o app recomeça. */
    var filtroDaEntrada by mutableStateOf(FiltroDaEntrada.TUDO)
        private set
    private val preferencias = app.getSharedPreferences("lista", android.content.Context.MODE_PRIVATE)
    var ordem by mutableStateOf(Ordem.entries.firstOrNull { it.name == preferencias.getString("ordem", null) } ?: Ordem.RECENTES)
        private set
    var visualDaEntrada by mutableStateOf(visualGuardada("visual_entrada"))
        private set
    var visualDasNotas by mutableStateOf(visualGuardada("visual_wiki"))
        private set
    private var recuperacao: Job? = null
    /** O editor a que pertence o rascunho guardado. */
    @Volatile private var rascunhoDe: EstadoEditor? = null
    private var naEntrada = true

    private val _estado = MutableStateFlow(EstadoNotas())
    val estado: StateFlow<EstadoNotas> = _estado

    init {
        conectar()
        recuperarRascunho()
        lembrete.manter()
        viewModelScope.launch {
            @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
            _estado.map { it.aberta?.editor }.distinctUntilChanged()
                .flatMapLatest { editor -> if (editor == null) emptyFlow() else snapshotFlow { Triple(editor.texto, editor.titulo, editor.detalhes) } }
                .debounce(1_500).collect { guardarRascunho() }
        }
        viewModelScope.launch { manterBusca() }
        viewModelScope.launch(Dispatchers.IO) { manterTextos() }
    }

    fun escolherPasta(pasta: Pasta, uri: Uri) {
        when (pastas.escolher(pasta, uri)) {
            RecusaPasta.SEM_PERMISSAO -> avisar("O Android não liberou o acesso a essa pasta. Tente outra.")
            RecusaPasta.UMA_DENTRO_DA_OUTRA -> avisar("A pasta de backups precisa ficar fora da pasta das notas.")
            null -> conectar()
        }
    }

    private fun conectar() {
        val pastaDasNotas = pastas.atual(Pasta.NOTAS)
        val mudou = acesso?.pasta != pastaDasNotas?.toString()
        _estado.update {
            val base = if (mudou) EstadoNotas(mensagem = it.mensagem) else it
            base.copy(
                pastaDasNotas = pastaDasNotas?.let(pastas::nome),
                pastaBackups = pastas.atual(Pasta.BACKUPS)?.let(pastas::nome),
                lembrete = lembrete.ligado,
            )
        }
        if (mudou) {
            fotos.evictAll()
            conferidas.clear()
            semExtracao.clear()
        }
        if (mudou) acesso = pastaDasNotas?.let { Acesso(it.toString(), ArquivosSaf(getApplication<Application>().contentResolver, it)) }
        atualizar()
    }

    /** Relê tudo do disco. A tela chama ao voltar para o app, pois os arquivos podem ter mudado por fora. */
    fun atualizar() {
        val acesso = acesso ?: return
        // Uma leitura que ainda não terminou daria o mesmo resultado que esta.
        leitura?.cancel()
        leitura = noDisco(aoTerminar = { it.copy(lendo = false) }, esperarAVez = Disco::cedendoAVez) {
            val contexto = currentCoroutineContext()
            // Abrir uma nota ou receber uma foto não espera a pasta inteira ser lida.
            val foto = Fotografia(acesso.ops) { contexto.ensureActive(); Disco.cederAVez() }
            _estado.update { it.copy(lendo = true) }
            Estrutura.garantir(acesso.ops)
            val duvidosas = recuperarGravacoes(acesso, foto)
            if (corrigirItensSemArquivos(acesso)) foto.esquecer()
            val lido = LeitorDasNotas(foto).ler()
            fotos.snapshot().forEach { (caminho, lida) -> if (lida.versao == null || lida.versao != foto.info(caminho)?.let(::versaoDe)) fotos.remove(caminho) }
            val catalogo = lido.copy(problemas = duvidosas + lido.problemas)
            _estado.update { it.copy(catalogo = catalogo) }
            val pendencias = Reconciliador(foto, acesso.escrita).varrer(catalogo)
            val modelos = lerModelos(acesso)
            val buscas = acesso.buscas.ler()
            val fixadas = acesso.fixadas.ler().toSet()
            val cores = CorDaNota.ler(acesso.cores.ler())
            if (_estado.value.telaDaLixeira != null) {
                val lixeira = LeitorDasNotas(acesso.ops).lerLixeira()
                _estado.update { if (it.telaDaLixeira == null) it else it.copy(telaDaLixeira = lixeira) }
            }
            // Um problema na pasta de backups não pode impedir o uso das notas.
            val backups = try { backup()?.listar().orEmpty() } catch (_: IOException) { emptyList() }
            _estado.update { it.copy(backups = backups) }
            _estado.update { it.copy(pendencias = pendencias, modelos = modelos, buscas = buscas, fixadas = fixadas, cores = cores) }
        }
    }

    // --- Buscar ---

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun manterBusca() {
        // Trocar só o que está digitado aproveita o texto já preparado para busca.
        val buscadores = _estado.map { it.catalogo to it.pendencias }.distinctUntilChanged { a, b -> a.first === b.first && a.second === b.second }
            .map { (catalogo, pendencias) -> Buscador(catalogo, pendencias.conflitos.flatMap { listOf(it.documento, it.b) }.toSet()) }
        val disposicao = combine(snapshotFlow { ordem }, _estado.map { it.fixadas }.distinctUntilChanged()) { ordem, fixadas -> ordem to fixadas }
        combine(buscadores, snapshotFlow { filtroEmUso() to busca }, disposicao) { buscador, texto, como -> Triple(buscador, texto, como) }
            .mapLatest { (buscador, texto, como) ->
                val consulta = Consulta.ler("${texto.first} ${texto.second}")
                if (!consulta.vazia) delay(120) // espera a próxima letra
                val lixeira = if (consulta.pedeLixeira) lerLixeira() else emptyList()
                withContext(Dispatchers.Default) { ordenar(buscador.buscar(consulta, lixeira), como.first, como.second, texto.second.isNotBlank()) } to lixeira
            }.collect { (achados, lixeira) -> 
                // Só continua marcado o que ainda está à vista, para nada ser movido sem a pessoa ver.
                _estado.update {
                    val novo = it.copy(achados = achados, lixeira = lixeira)
                    novo.copy(selecao = it.selecao intersect aVista(novo).map { d -> d.caminho }.toSet())
                }
             }
    }

    /** Quem escreve uma pasta na busca já disse onde procurar, e "Fora da caixa de entrada" poderia contradizer. */
    private fun filtroEmUso() = if (chip == FORA_DA_ENTRADA && "pasta:" in busca) "" else chip

    private suspend fun lerLixeira(): List<Documento> {
        val acesso = acesso ?: return emptyList()
        return try {
            withContext(Dispatchers.IO) { Disco.naFrente { LeitorDasNotas(acesso.ops).lerLixeira() } }
        } catch (_: IOException) {
            emptyList()
        }
    }

    fun guardarBusca(texto: String) = mudarBuscas { (it + texto.trim()).distinct() }
    fun esquecerBusca(texto: String) = mudarBuscas { it - texto }

    private fun mudarBuscas(mudar: (List<String>) -> List<String>) {
        val acesso = acesso ?: return
        noDisco {
            val novas = mudar(acesso.buscas.ler())
            acesso.buscas.gravar(novas)
            _estado.update { it.copy(buscas = novas) }
        }
    }

    fun ordenarPor(nova: Ordem) {
        ordem = nova
        preferencias.edit().putString("ordem", nova.name).apply()
    }

    private fun visualGuardada(chave: String) = Visualizacao.entries.firstOrNull { it.name == preferencias.getString(chave, null) } ?: Visualizacao.MURAL

    fun verEntradaComo(nova: Visualizacao) {
        visualDaEntrada = nova
        preferencias.edit().putString("visual_entrada", nova.name).apply()
    }

    fun verNotasComo(nova: Visualizacao) {
        visualDasNotas = nova
        preferencias.edit().putString("visual_wiki", nova.name).apply()
    }

    // --- Atalhos do ícone ---

    /** Espera a recuperação do rascunho, para um atalho nunca passar por cima do que não foi salvo. */
    fun pedirAtalho(atalho: Atalho) {
        viewModelScope.launch {
            recuperacao?.join()
            when {
                _estado.value.pastaDasNotas == null -> Unit
                _estado.value.aberta?.editor != null -> avisar("Salve ou descarte esta nota antes de usar o atalho.")
                else -> _estado.update { it.copy(atalho = atalho, aberta = null, arquivo = null, conflito = null, telaDaLixeira = null, versoes = null, telaDasTags = false, telaDosModelos = false) }
            }
        }
    }

    fun atalhoAtendido() = _estado.update { it.copy(atalho = null) }

    // --- Lixeira ---

    fun abrirLixeira() {
        val acesso = acesso ?: return
        noDisco {
            val lixeira = LeitorDasNotas(acesso.ops).lerLixeira()
            _estado.update { it.copy(telaDaLixeira = lixeira) }
        }
    }

    fun fecharLixeira() = _estado.update { it.copy(telaDaLixeira = null) }

    private fun deVolta(caminho: Caminho) =
        if (caminho.partes.first() == Estrutura.CAIXA_DE_ENTRADA.nome) "De volta na caixa de entrada." else "De volta nas Notas."

    fun restaurarDaLixeira(documento: Documento) {
        val acesso = acesso ?: return
        noDisco {
            avisar(deVolta(acesso.itens.restaurar(documento)))
            atualizar()
        }
    }

    // --- Tags ---

    fun abrirTags() = _estado.update { it.copy(telaDasTags = true) }
    fun fecharTags() = _estado.update { it.copy(telaDasTags = false) }

    /** Renomeia, junta ou tira tags em todos os documentos que as usam, menos nos da lixeira. */
    fun trocarTags(de: List<String>, para: String?) = emLote(
        _estado.value.catalogo.documentos.filter { doc -> doc.tags.any { it in de } },
        if (para == null) de.joinToString(" e ") { "#$it" }.let { Feito("ficou sem $it", "ficaram sem $it") } else Feito("ficou com #$para", "ficaram com #$para"),
    ) { acesso, documento -> acesso.itens.trocarTags(documento, de, para) }

    // --- Modelos ---

    fun abrirModelos() = _estado.update { it.copy(telaDosModelos = true) }
    fun fecharModelos() = _estado.update { it.copy(telaDosModelos = false) }

    /** Muda só o nome no cabeçalho; o arquivo continua no lugar. */
    fun renomearModelo(modelo: Modelo, nome: String) = mudarModelo(modelo, "Modelo renomeado.") { acesso, caminho ->
        val texto = acesso.ops.lerTexto(caminho)
        val novo = Frontmatter.ler(texto).com("nome", nome).toString()
        acesso.escrita.gravarTexto(caminho, novo, Precondicao.SemMudancaDesde(texto.toByteArray(Charsets.UTF_8).sha256()))
    }

    fun excluirModelo(modelo: Modelo) = mudarModelo(modelo, "Modelo excluído.") { acesso, caminho -> acesso.ops.excluirArquivo(caminho) }

    private fun mudarModelo(modelo: Modelo, feito: String, mudar: (Acesso, Caminho) -> Unit) {
        val acesso = acesso ?: return
        val arquivo = modelo.arquivo ?: return
        noDisco {
            mudar(acesso, Estrutura.TEMPLATES / arquivo)
            _estado.update { it.copy(modelos = lerModelos(acesso)) }
            avisar(feito)
        }
    }

    // --- Fixar e organizar várias ---

    fun fixar(documento: Documento) {
        val acesso = acesso ?: return
        noDisco {
            val aberta = _estado.value.aberta?.takeIf { it.editor == null && it.caminho == documento.nota }
            val id = acesso.reconciliador.garantirId(documento).texto
            // O ID novo muda o arquivo; sem reler, salvar esta nota acusaria uma edição de fora.
            if (documento.id == null && aberta != null) reler(acesso, aberta)
            val antes = acesso.fixadas.ler()
            acesso.fixadas.gravar(if (id in antes) antes - id else antes + id)
            avisar(if (id in antes) "Não está mais fixada." else if (documento.area == Area.CAIXA_DE_ENTRADA) "Fixada no topo da caixa de entrada." else "Fixada no topo das Notas.")
            atualizar()
        }
    }

    /** Nulo volta às cores do app. A tela muda na hora, e o arquivo da nota não muda. */
    fun mudarCor(documento: Documento, cor: CorDaNota?) {
        val acesso = acesso ?: return
        fun mostrarCor(id: String) = _estado.update { it.copy(cores = if (cor == null) it.cores - id else it.cores + (id to cor)) }
        documento.id?.let { mostrarCor(it.texto) }
        noDisco {
            val aberta = _estado.value.aberta?.takeIf { it.caminho == documento.nota }
            // No segundo toque seguido, a nota pode ter acabado de ganhar o ID.
            val tinha = documento.id ?: aberta?.id
            // Reler durante a edição esconderia uma mudança feita fora do app, e salvar passaria por cima dela.
            if (tinha == null && aberta?.editor != null && acesso.ops.sha256(aberta.caminho!!) != aberta.sha256) throw MudouForaDoApp(aberta.caminho)
            val id = (tinha ?: acesso.reconciliador.garantirId(documento)).texto
            // O ID novo muda o arquivo; sem reler, salvar esta nota acusaria uma edição de fora.
            if (tinha == null && aberta != null) reler(acesso, aberta)
            gravarCor(acesso, id, cor)
            mostrarCor(id)
            if (tinha == null) atualizar()
        }
    }

    /** Atualiza a nota aberta com o que está no arquivo, sem mexer no que está sendo escrito nem reabrir a que já se fechou. */
    private fun reler(acesso: Acesso, aberta: NotaAberta) {
        val lida = lerNota(acesso, aberta.caminho!!, aberta.titulo)
        _estado.update { e -> e.copy(aberta = e.aberta?.let { if (it.caminho == lida.caminho) lida.copy(editor = it.editor) else it }) }
    }

    private fun gravarCor(acesso: Acesso, id: String, cor: CorDaNota?) =
        acesso.cores.gravar(acesso.cores.ler().filter { CorDaNota.idDe(it) != id } + listOfNotNull(cor?.escrita(id)))

    /** A cor de uma nota nova, que ainda não é arquivo. */
    fun mudarCorDaNova(cor: CorDaNota?) = _estado.update { e -> e.copy(aberta = e.aberta?.let { if (it.caminho == null) it.copy(corNova = cor) else it }) }

    /** Diz qual lista está na tela. A seleção vale só para ela. */
    fun verEntrada(sim: Boolean) {
        if (naEntrada == sim) return
        naEntrada = sim
        desmarcarTudo()
    }

    /** Só continua marcado o que o filtro novo ainda mostra, para nada ser movido sem a pessoa ver. */
    fun filtrarEntrada(filtro: FiltroDaEntrada) {
        filtroDaEntrada = filtro
        _estado.update { e -> e.copy(selecao = e.selecao intersect aVista(e).map { it.caminho }.toSet()) }
    }

    fun entradaFiltrada(estado: EstadoNotas): List<Documento> = estado.entrada.filter(filtroDaEntrada::mostra)

    /** Documentos da lista em que se pode marcar: a caixa de entrada, com o filtro dela, ou o resultado da busca. */
    fun aVista(estado: EstadoNotas): List<Documento> = if (naEntrada) entradaFiltrada(estado) else estado.achados.map { it.documento }

    fun marcar(caminho: Caminho) = _estado.update { it.copy(selecao = if (caminho in it.selecao) it.selecao - caminho else it.selecao + caminho) }
    fun marcarTudo() = _estado.update { e -> e.copy(selecao = aVista(e).map { it.caminho }.toSet()) }
    fun desmarcarTudo() = _estado.update { it.copy(selecao = emptySet()) }

    private fun selecionados(): List<Documento> = _estado.value.let { e -> aVista(e).filter { it.caminho in e.selecao } }

    fun selecaoParaLixeira() {
        val marcados = selecionados()
        val fora = marcados.filter { it.area != Area.LIXEIRA }
        if (marcados.isNotEmpty() && fora.isEmpty()) {
            desmarcarTudo()
            return avisar(if (marcados.size == 1) "Esta nota já está na lixeira." else "Estas notas já estão na lixeira.")
        }
        emLote(fora, Feito("foi para a lixeira", "foram para a lixeira")) { acesso, documento -> acesso.itens.paraLixeira(documento.caminho) }
    }

    fun tirarSelecaoDaEntrada() = emLote(selecionados().filter { it.area == Area.CAIXA_DE_ENTRADA }, Feito("saiu da caixa de entrada", "saíram da caixa de entrada")) { acesso, documento ->
        acesso.itens.tirarDaEntrada(documento)
    }

    fun marcarSelecao(tags: List<String>) = emLote(
        selecionados(), tags.joinToString(" e ") { "#$it" }.let { Feito("recebeu $it", "receberam $it") },
    ) { acesso, documento -> acesso.itens.marcar(documento, tags) }

    /** O que aconteceu com uma nota e com várias, para o aviso. */
    private class Feito(private val uma: String, private val varias: String) {
        fun com(quantas: Int) = when (quantas) { 0 -> "Nenhuma nota $uma."; 1 -> "1 nota $uma."; else -> "$quantas notas $varias." }
    }

    /** Faz o que der: um documento com problema não impede os outros. */
    private fun emLote(escolhidos: List<Documento>, feito: Feito, acao: (Acesso, Documento) -> Unit) {
        val acesso = acesso ?: return
        desmarcarTudo()
        noDisco {
            val falhas = mutableListOf<String>()
            escolhidos.forEach { documento ->
                val emConflito = _estado.value.pendencias.conflitos.any { it.bloqueia(documento.caminho) }
                if (emConflito) falhas += "${documento.titulo}: tem duas versões para resolver" else try {
                    acao(acesso, documento)
                } catch (erro: SemPermissao) {
                    throw erro
                } catch (erro: IOException) {
                    falhas += "${documento.titulo}: ${erro.message}"
                }
            }
            val certos = escolhidos.size - falhas.size
            avisar(feito.com(certos) + if (falhas.isEmpty()) "" else " Não deu com ${falhas.size}: ${falhas.first()}")
            atualizar()
        }
    }

    /** Abre no editor, ainda sem salvar, um checklist com os ingredientes das receitas marcadas. */
    fun comprasDaSelecao() {
        val receitas = selecionados()
        desmarcarTudo()
        listaDeCompras(receitas.map { it to it.texto })
    }

    fun listaDeCompras(receitas: List<Pair<Documento, String>>) {
        val acesso = acesso ?: return
        val comLista = receitas.filter { ListaDeCompras.juntar(listOf(it.second)).isNotEmpty() }
        if (comLista.isEmpty()) return avisar("Não achei ingredientes. Eles precisam estar em lista, sob o título Ingredientes.")
        noDisco {
            val links = comLista.map { (doc, _) -> LinkInterno(acesso.reconciliador.garantirId(doc), doc.titulo, null).paraTexto() }
            val corpo = ListaDeCompras.juntar(comLista.map { it.second }).joinToString("\n") { "- [ ] $it" } +
                "\n\n## Receitas\n" + links.joinToString("\n") { "- $it" } + "\n"
            val editor = EstadoEditor.novo(corpo, "Lista de compras de ${LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}")
            mostrar(NotaAberta(null, "", Frontmatter.ler(""), null, editor))
            if (comLista.size < receitas.size) (receitas.size - comLista.size).let { n ->
                avisar(if (n == 1) "1 nota sem ingredientes em lista ficou de fora." else "$n notas sem ingredientes em lista ficaram de fora.")
            }
            atualizar()
        }
    }

    // --- Abrir ---

    fun abrir(documento: Documento, secao: String? = null) {
        val acesso = acesso ?: return
        noDisco {
            val conflito = _estado.value.pendencias.conflitos.firstOrNull { it.bloqueia(documento.caminho) }
            val caminho = documento.nota
            when {
                conflito != null -> comparar(acesso, conflito)
                caminho == null && acesso.ops.info(documento.caminho)?.ehPasta == false -> _estado.update { it.copy(adotando = documento) }
                caminho == null -> avisar("\"${documento.titulo}\" ainda não tem texto para abrir.")
                else -> {
                    val nota = lerNota(acesso, caminho, documento.titulo).copy(secao = secao)
                    _estado.update { it.copy(aberta = nota, visita = it.visita + 1) }
                }
            }
        }
    }

    fun abrirLink(link: LinkInterno) {
        val destino = link.id?.let(_estado.value.catalogo::abrir)
        if (destino == null) {
            _estado.update { it.copy(linkQuebrado = link, destinoNaLixeira = null) }
            if (link.id != null) viewModelScope.launch {
                val achado = Catalogo(lerLixeira().filter { it.nota != null }, emptyList()).abrir(link.id!!)
                _estado.update { if (it.linkQuebrado == link) it.copy(destinoNaLixeira = achado) else it }
            }
            return
        }
        // Um link para anexo aponta para o próprio arquivo; o de página ou de tempo, para o único arquivo do item que serve.
        val anexo = destino.anexos.firstOrNull { it.id == link.id }?.let { destino.caminho / it.arquivo }
        val recorte = link.recorte
        val arquivo = if (anexo != null) anexo.takeIf { TipoDeArquivo.de(it.nome) != TipoDeArquivo.OUTRO } else when (recorte) {
            is Recorte.Pagina -> destino.arquivos.singleOrNull { TipoDeArquivo.de(it) == TipoDeArquivo.PDF }
            is Recorte.Tempo -> destino.arquivos.singleOrNull { TipoDeArquivo.de(it).let { t -> t == TipoDeArquivo.VIDEO || t == TipoDeArquivo.AUDIO } }
            else -> null
        }?.let { destino.caminho / it }
        if (arquivo != null) return abrirArquivo(arquivo, recorte)
        abrir(destino, (recorte as? Recorte.Secao)?.slug)
        when (recorte) {
            is Recorte.Pagina -> avisar("A página ${recorte.numero} é de um arquivo que não está mais nesta nota, ou há mais de um PDF nele.")
            is Recorte.Tempo -> avisar("O trecho começa em ${tempo(recorte.segundos)}, mas a nota não tem um único vídeo ou áudio.")
            else -> Unit
        }
    }

    fun abrirArquivo(caminho: Caminho, recorte: Recorte? = null) = _estado.update { it.copy(arquivo = ArquivoAberto(caminho, recorte)) }
    fun fecharArquivo() = _estado.update { it.copy(arquivo = null) }

    /** Endereço de um link ou imagem do Markdown, relativo à nota aberta. */
    fun abrirRelativo(endereco: String) {
        val caminho = caminhoRelativo(endereco) ?: return
        val nota = _estado.value.catalogo.documentos.firstOrNull { it.nota == caminho }
        val recorte = RECORTE.find(endereco)?.let { LeitorLinks.encontrar("[[x${it.value}]]").singleOrNull()?.recorte }
        if (nota != null) abrir(nota, (recorte as? Recorte.Secao)?.slug) else abrirArquivo(caminho, recorte)
    }

    private fun levaANota(endereco: String) = caminhoRelativo(endereco)?.let { caminho -> _estado.value.catalogo.documentos.any { it.nota == caminho } } == true

    /** Na prévia da edição, abrir outra nota perderia o que está sendo escrito. */
    fun avisarLinkNaEdicao() = avisar("Para abrir este link, salve a nota antes.")

    /** Fotos e outros arquivos abrem por cima da edição, que continua embaixo. */
    fun abrirRelativoNaEdicao(endereco: String) = if (levaANota(endereco)) avisarLinkNaEdicao() else abrirRelativo(endereco)

    /** Link de uma versão antiga: outra nota fecha a tela das versões, e um arquivo abre por cima dela. */
    fun abrirLinkDaVersao(link: LinkInterno) {
        if (link.id?.let(_estado.value.catalogo::abrir) == null) return avisar("O destino deste link não existe mais.")
        abrirLink(link)
        if (_estado.value.arquivo == null) fecharVersoes()
    }

    fun abrirRelativoDaVersao(endereco: String) {
        if (levaANota(endereco)) fecharVersoes()
        abrirRelativo(endereco)
    }

    /** Foto grande, em resolução para ampliar, ou animação. */
    suspend fun desenhoDe(caminho: Caminho): Drawable? = lendo { LeitorDeImagem.desenho(it.ops.lerBytes(caminho), 4096) }

    suspend fun textoDe(caminho: Caminho): TextoLido? = lendo { acesso ->
        val bytes = acesso.ops.abrirLeitura(caminho).use { it.readNBytes(LIMITE_NA_TELA + 1) }
        val cortado = bytes.size > LIMITE_NA_TELA
        TextoLido(ConteudoDeTexto.decodificar(if (cortado) bytes.copyOf(LIMITE_NA_TELA) else bytes), cortado)
    }

    /** [versao] muda quando o arquivo muda, para a miniatura ser refeita. */
    suspend fun miniatura(caminho: Caminho, versao: Long, capa: Boolean = false): ImageBitmap? = poucasPorVez.withPermit {
        lendo { acesso ->
            miniaturas.obter("${acesso.pasta}/$caminho?$versao", TipoDeArquivo.de(caminho.nome), capa) { acesso.ops.abrirDescritor(caminho) }?.asImageBitmap()
        }
    }

    /** A mesma miniatura, só se já estiver na memória. */
    fun miniaturaPronta(caminho: Caminho, versao: Long, capa: Boolean = false): ImageBitmap? =
        acesso?.let { miniaturas.pronta("${it.pasta}/$caminho?$versao", capa)?.asImageBitmap() }

    private suspend fun <T> lendo(acao: (Acesso) -> T): T? = withContext(Dispatchers.IO) {
        try { acesso?.let(acao) } catch (_: IOException) { null }
    }

    /** Bloqueante. */
    fun descritorDe(caminho: Caminho): ParcelFileDescriptor? = acesso?.ops?.abrirDescritor(caminho)

    /** Para limpezas que precisam acontecer depois de a tela sair. */
    fun depois(acao: suspend () -> Unit) { Disco.escopo.launch { acao() } }

    /** Copia `[[att_...|arquivo#pag=N]]`, pronto para colar em outra nota. */
    fun copiarLink(arquivo: Caminho, recorte: Recorte?) {
        val anexo = _estado.value.catalogo.documentos.firstOrNull { it.caminho == arquivo.pai }?.anexos?.firstOrNull { it.arquivo == arquivo.nome }
            ?: return avisar("Este arquivo foi posto na pasta por fora do app e ainda não tem ID para receber links.")
        val texto = LinkInterno(anexo.id, arquivo.nome.substringBeforeLast('.'), recorte).paraTexto()
        getApplication<Application>().getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("link", texto))
        avisar("Link copiado. Cole em qualquer nota.")
    }

    /** Copia o código como está escrito na nota. */
    fun copiarCor(codigo: String) {
        getApplication<Application>().getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("cor", codigo))
        avisar("Código ${CorEscrita.tipo(codigo)} copiado.")
    }

    /** Copia o texto de um botão da nota. */
    fun copiarTexto(texto: String) {
        getApplication<Application>().getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("texto", texto))
        avisar("Texto copiado.")
    }

    fun deixarLinkQuebrado() = _estado.update { it.copy(linkQuebrado = null, destinoNaLixeira = null) }

    /** Traz da lixeira o destino do link quebrado. O ID volta com ele, então os links voltam a valer. */
    fun trazerDestinoDeVolta() {
        val acesso = acesso ?: return
        val documento = _estado.value.destinoNaLixeira ?: return
        deixarLinkQuebrado()
        noDisco {
            avisar(deVolta(acesso.itens.restaurar(documento)))
            atualizar()
        }
    }

    /** Troca todas as ocorrências do link quebrado por um link para [destino], ou pelo próprio texto se for nulo. */
    fun consertarLink(destino: Documento?) {
        val acesso = acesso ?: return
        val link = _estado.value.linkQuebrado ?: return
        deixarLinkQuebrado()
        noDisco {
            val nota = _estado.value.aberta?.takeIf { it.editor == null && it.editavel } ?: return@noDisco
            val novo = destino?.let { LinkInterno(acesso.reconciliador.garantirId(it), link.rotulo.ifEmpty { it.titulo }, null).paraTexto() } ?: link.rotulo
            val corpo = StringBuilder(nota.corpo)
            LeitorLinks.encontrar(nota.corpo).filter { it.id == link.id && it.rotulo == link.rotulo && it.recorte == link.recorte }
                .asReversed().forEach { corpo.replace(it.posicao.first, it.posicao.last + 1, novo) }
            mostrar(gravar(acesso, nota, nota.comCorpo(corpo.toString())))
            atualizar()
        }
    }

    private fun lerNota(acesso: Acesso, caminho: Caminho, titulo: String? = null): NotaAberta {
        val bytes = acesso.ops.lerBytes(caminho)
        val texto = bytes.toString(Charsets.UTF_8)
        val conteudo = Frontmatter.ler(texto)
        val temPasta = caminho.nome == Estrutura.NOTA && caminho.partes.size > 2
        val arquivoMeta = if (temPasta) acesso.ops.info(caminho.irmao(Estrutura.META)) else null
        val meta = arquivoMeta?.let { info ->
            val t = acesso.ops.lerTexto(info.caminho)
            val notaMaisNova = (acesso.ops.info(caminho)?.modificadoEmMs ?: 0) > info.modificadoEmMs
            (MetaJson.ler(t) as? LeituraMeta.Valida)?.let { MetaLido(it.meta.comCabecalho(conteudo, notaMaisNova).first, t) }
        }
        return NotaAberta(
            caminho, meta?.meta?.titulo ?: titulo ?: tituloDaNota(caminho, conteudo), conteudo, bytes.sha256(),
            editavel = texto.toByteArray(Charsets.UTF_8).contentEquals(bytes),
            detalhes = meta?.meta?.let { m -> Detalhes(m.tipo, m.campos.keys.mapNotNull { k -> m.campo(k)?.let { k to it } }.toMap(), m.tags) }
                ?: Detalhes(conteudo.texto("tipo"), conteudo.campos(), conteudo.lista("tags")),
            meta = meta,
            tituloFixo = temPasta && meta == null,
            anexos = if (temPasta) acesso.itens.anexosDe(caminho.pai).map { arquivo -> AnexoVisto(arquivo.caminho, arquivo.tamanho, meta?.meta?.anexos?.firstOrNull { it.arquivo == arquivo.caminho.nome }?.medidas) } else emptyList(),
            textos = if (temPasta) acesso.textos.ler(caminho.pai) else emptyMap(),
        )
    }

    /** Imagem com caminho relativo à nota aberta, reduzida para caber na memória. */
    suspend fun imagem(endereco: String): ImageBitmap? {
        val caminho = caminhoRelativo(endereco) ?: return null
        return lendo { acesso ->
            val info = acesso.ops.info(caminho) ?: return@lendo null
            val versao = versaoDe(info)
            fotos[caminho]?.takeIf { versao != null && it.versao == versao }?.let { return@lendo it.imagem }
            val chave = versao?.takeIf { info.tamanho >= FotosReduzidas.MINIMO }?.let { "${acesso.pasta}/$caminho?$it" }
            val lida = chave?.let(fotosReduzidas::ler) ?: LeitorDeImagem.bitmap(acesso.ops.lerBytes(caminho), 2048).also { nova ->
                if (chave != null) viewModelScope.launch(Dispatchers.IO) { fotosReduzidas.guardar(chave, nova) }
            }
            lida.asImageBitmap().also { fotos.put(caminho, FotoLida(versao, it)) }
        }
    }

    private fun versaoDe(arquivo: EntradaArquivo): String? = if (arquivo.modificadoEmMs > 0) "${arquivo.modificadoEmMs}-${arquivo.tamanho}" else null

    /** A mesma imagem, só se já estiver na memória. */
    fun imagemPronta(endereco: String): ImageBitmap? = caminhoRelativo(endereco)?.let { fotos[it]?.imagem }

    private fun resolver(base: Caminho, relativo: String): Caminho? {
        val partes = base.partes.toMutableList()
        relativo.split('/').forEach {
            when (it) {
                "", "." -> Unit
                ".." -> if (partes.removeLastOrNull() == null) return null
                else -> partes += it
            }
        }
        return Caminho.de(partes.joinToString("/"))
    }

    // --- Editar ---

    fun novaNota(modelo: Modelo? = null) {
        if (modelo?.tipo == Modelos.ENXOVAL.tipo) return novoEnxoval(modelo!!)
        val corpo = modelo?.corpo.orEmpty()
        val detalhes = Detalhes(modelo?.tipo)
        val editor = EstadoEditor.novo(corpo, detalhesIniciais = detalhes)
        // Em um modelo, a escrita começa no primeiro item vazio.
        if (modelo != null) editor.selecionar(corpo.indexOf(ITEM_VAZIO).let { if (it < 0) 0 else it + ITEM_VAZIO.length })
        mostrar(NotaAberta(null, "", Frontmatter.ler("").comCorpo(corpo), null, editor, detalhes = detalhes))
    }

    fun editar() {
        val nota = _estado.value.aberta ?: return
        if (!nota.editavel) avisar("Este arquivo não está em UTF-8. Converta-o no PC para poder editar aqui.")
        else {
            // Desfazer agora mudaria o arquivo por baixo do que está sendo escrito.
            if (_estado.value.desfazer != null) mensagemVista()
            mostrar(nota.copy(editor = EstadoEditor.novo(nota.corpo, nota.titulo, nota.detalhes), secao = null))
        }
    }

    fun descartar() {
        mostrar(_estado.value.aberta?.takeIf { it.caminho != null }?.copy(editor = null))
        apagarRascunho()
    }

    fun fechar() = mostrar(null)

    fun salvar() {
        val nota = _estado.value.aberta ?: return
        val editor = nota.editor ?: return
        val acesso = acesso ?: return
        if (_estado.value.salvando) return
        if (!nota.temMudancas || nota.caminho == null && editor.texto.isBlank() && editor.titulo.isBlank() && editor.detalhes == nota.detalhes) {
            descartar()
            if (nota.caminho == null) avisar("Você não escreveu nada, então a nota não foi criada.")
            return
        }
        _estado.update { it.copy(salvando = true) }
        noDisco(aoTerminar = { it.copy(salvando = false) }) {
            val titulo = editor.titulo.trim()
            val salva = if (nota.caminho == null) criar(acesso, titulo, nota) else atualizarNota(acesso, nota, titulo, editor)
            mostrar(salva)
            apagarRascunho()
            guardarVersao(acesso, nota, salva)
            atualizar()
        }
    }

    /** Saída para quando o arquivo mudou por fora: as duas versões ficam nas notas. */
    fun salvarComoNova() {
        val nota = _estado.value.aberta ?: return
        val titulo = nota.editor?.titulo?.ifBlank { nota.titulo } ?: return
        nota.editor.titulo = "$titulo (minha versão)"
        mostrar(NotaAberta(null, "", Frontmatter.ler(""), null, editor = nota.editor, corNova = _estado.value.corDe(nota)))
        continuarEditando()
        salvar()
    }

    fun continuarEditando() = _estado.update { it.copy(mudouPorFora = false) }

    fun alternarTarefa(linha: Int) = alternar(linha, Comandos::alternarTarefa)

    /** Fecha ou abre o cartão pela marca dele. */
    fun alternarCartao(linha: Int) = alternar(linha, Comandos::alternarCartao)

    /** A marca muda na tela no toque. Se a gravação falhar, ela volta. [trocar] repetido desfaz. */
    private fun alternar(linha: Int, trocar: (String, Int) -> String?) {
        val acesso = acesso ?: return
        val caminho = _estado.value.aberta?.takeIf { it.editor == null && it.editavel }?.caminho ?: return
        val marca = alternarNaTela(caminho, linha, trocar) ?: return
        noDisco {
            var gravou = false
            try {
                val bytes = acesso.ops.lerBytes(caminho)
                val conteudo = Frontmatter.ler(bytes.toString(Charsets.UTF_8))
                val antes = conteudo.corpo.replace("\r\n", "\n")
                val sha256 = bytes.sha256()
                // A nota pode já estar fechada. Aberta, o arquivo tem de ser o mesmo que ela mostra.
                val aberta = _estado.value.aberta?.takeIf { it.caminho == caminho }
                val corpo = trocar(antes, linha)
                if (aberta != null && aberta.sha256 != sha256 || corpo == null || antes.lines()[linha] != marca) throw MudouForaDoApp(caminho)
                val novo = conteudo.comCorpo(if ("\r\n" in conteudo.corpo) corpo.replace("\n", "\r\n") else corpo)
                val gravado = acesso.escrita.gravarTexto(caminho, novo.toString(), Precondicao.SemMudancaDesde(sha256))
                gravou = true
                _estado.update { e -> e.copy(aberta = e.aberta?.let { if (it.caminho == caminho) it.copy(sha256 = gravado) else it }) }
            } finally {
                if (!gravou) alternarNaTela(caminho, linha, trocar)
            }
        }
    }

    /** Muda a marca só na nota à vista e devolve como a linha era. Repetir desfaz. */
    private fun alternarNaTela(caminho: Caminho, linha: Int, trocar: (String, Int) -> String?): String? {
        var antes: String? = null
        _estado.update { e ->
            val nota = e.aberta?.takeIf { it.caminho == caminho }
            val novo = nota?.let { trocar(it.corpo, linha) }
            antes = if (novo == null) null else nota.corpo.lines()[linha]
            if (novo == null) e else e.copy(aberta = nota.copy(conteudo = nota.comCorpo(novo)))
        }
        return antes
    }

    /** [corpo] é o texto da nota aberta com os cartões em outra ordem. */
    fun organizarCartoes(corpo: String) {
        val acesso = acesso ?: return
        val vista = _estado.value.aberta?.takeIf { it.editor == null && it.editavel && it.caminho != null } ?: return
        if (corpo == vista.corpo) return
        noDisco {
            // Uma caixa marcada logo antes já pode ter mudado o arquivo.
            val nota = _estado.value.aberta?.takeIf { it.caminho == vista.caminho && it.corpo == vista.corpo } ?: throw MudouForaDoApp(vista.caminho!!)
            val nova = gravar(acesso, nota, nota.comCorpo(corpo))
            mostrar(nova)
            _estado.update { it.copy(mensagem = "Cartões em nova ordem.", desfazer = { voltarTexto(nota, nova) }) }
            atualizar()
        }
    }

    /** O [texto] extraído de um anexo entra no fim da nota aberta. */
    fun porNaNota(texto: String) {
        val acesso = acesso ?: return
        val caminho = _estado.value.aberta?.takeIf { it.editor == null && it.editavel }?.caminho ?: return
        // Dois toques seguidos não põem o texto duas vezes.
        if (_estado.value.salvando) return
        _estado.update { it.copy(salvando = true) }
        noDisco(aoTerminar = { it.copy(salvando = false) }) {
            val nota = _estado.value.aberta?.takeIf { it.caminho == caminho && it.editor == null } ?: return@noDisco
            val nova = gravar(acesso, nota, nota.comCorpo(TextoPorArquivo.porNaNota(nota.corpo, texto)))
            trocarNaTela(nova)
            _estado.update { it.copy(mensagem = "Texto posto no fim da nota.", desfazer = { voltarTexto(nota, nova) }) }
            atualizar()
        }
    }

    /** Só se a nota ainda estiver à vista, na leitura. */
    private fun trocarNaTela(nova: NotaAberta) = _estado.update { e ->
        e.copy(aberta = e.aberta?.let { if (it.caminho == nova.caminho && it.editor == null) it.copy(conteudo = nova.conteudo, sha256 = nova.sha256) else it })
    }

    // --- Enxoval ---

    /** Já nasce salvo: a tela dele não passa pelo editor. */
    private fun novoEnxoval(modelo: Modelo) {
        val acesso = acesso ?: return
        if (_estado.value.salvando) return
        _estado.update { it.copy(salvando = true) }
        noDisco(aoTerminar = { it.copy(salvando = false) }) {
            mostrar(lerNota(acesso, acesso.itens.criarNota(modelo.nome, modelo.corpo) { it.com("tipo", modelo.tipo!!) }, modelo.nome))
            atualizar()
        }
    }

    /**
     * Grava [corpo] no enxoval aberto. A tela muda no toque e, se a gravação falhar, volta ao que está no arquivo. Com [aviso], que é
     * o de uma exclusão, dá para desfazer, e o texto de antes fica nas versões anteriores. [soMarca] é para o que não muda a busca.
     */
    fun mudarEnxoval(corpo: String, aviso: String? = null, soMarca: Boolean = false) {
        val acesso = acesso ?: return
        val vista = _estado.value.aberta?.takeIf { it.editor == null && it.editavel && it.caminho != null } ?: return
        if (corpo == vista.corpo) return
        val caminho = vista.caminho!!
        // Desfazer uma exclusão agora apagaria também esta mudança.
        if (_estado.value.desfazer != null) mensagemVista()
        _estado.update { e -> e.copy(aberta = e.aberta?.let { if (it.caminho == caminho) it.copy(conteudo = it.comCorpo(corpo)) else it }) }
        noDisco {
            var gravou = false
            try {
                val nota = lerNota(acesso, caminho, vista.titulo)
                val aberta = _estado.value.aberta?.takeIf { it.caminho == caminho }
                // Os toques são gravados em ordem, então o arquivo tem de estar como a tela estava antes deste.
                if (aberta != null && aberta.sha256 != nota.sha256 || nota.corpo != vista.corpo) throw MudouForaDoApp(caminho)
                val nova = gravar(acesso, nota, nota.comCorpo(corpo))
                gravou = true
                _estado.update { e -> e.copy(aberta = e.aberta?.let { if (it.caminho == caminho) it.copy(sha256 = nova.sha256) else it }) }
                if (aviso != null) {
                    guardarVersao(acesso, nota, nova)
                    _estado.update { it.copy(mensagem = aviso, desfazer = { voltarTexto(nota, nova) }) }
                }
                if (!soMarca) atualizar()
            } finally {
                if (!gravou) try { reler(acesso, vista) } catch (_: IOException) { }
            }
        }
    }

    private fun voltarTexto(antes: NotaAberta, depois: NotaAberta) {
        val acesso = acesso ?: return
        noDisco {
            val volta = gravar(acesso, depois, antes.conteudo)
            trocarNaTela(volta)
            atualizar()
        }
    }

    private fun gravar(acesso: Acesso, nota: NotaAberta, conteudo: Frontmatter): NotaAberta {
        val hash = acesso.escrita.gravarTexto(nota.caminho!!, conteudo.toString(), Precondicao.SemMudancaDesde(nota.sha256!!))
        return nota.copy(conteudo = conteudo, sha256 = hash)
    }

    private fun atualizarNota(acesso: Acesso, nota: NotaAberta, tituloDigitado: String, editor: EstadoEditor): NotaAberta {
        val titulo = tituloDigitado.ifEmpty { nota.titulo }
        val meta = nota.meta
        if (meta == null) {
            var conteudo = nota.comCorpo(editor.texto).comDetalhes(nota.detalhes, editor.detalhes)
            if (titulo != nota.titulo) conteudo = conteudo.com("titulo", titulo)
            // As versões anteriores são guardadas pelo ID.
            if (!nota.tituloFixo && conteudo.texto("id") == null) conteudo = conteudo.com("id", IdEstavel.novoItem().texto)
            return gravar(acesso, nota, conteudo).copy(titulo = titulo, detalhes = editor.detalhes, editor = null)
        }
        val caminhoMeta = nota.caminho!!.irmao(Estrutura.META)
        // Confere os dois arquivos antes de mudar qualquer um deles.
        if (acesso.ops.sha256(caminhoMeta) != meta.sha256) throw MudouForaDoApp(caminhoMeta)
        // O que também está no cabeçalho da nota acompanha a mudança, para os dois arquivos não discordarem.
        val noCabecalho = nota.conteudo.valores.keys
        var conteudo = nota.comCorpo(editor.texto)
        if ("titulo" in noCabecalho) conteudo = conteudo.com("titulo", titulo)
        if ("tipo" in noCabecalho) conteudo = editor.detalhes.tipo?.let { conteudo.com("tipo", it) } ?: conteudo.sem("tipo")
        if ("tags" in noCabecalho && nota.conteudo.lista("tags") != editor.detalhes.tags) conteudo = conteudo.comLista("tags", editor.detalhes.tags)
        nota.conteudo.campos().keys.forEach { chave -> conteudo = editor.detalhes.campos[chave]?.let { conteudo.com(chave, it) } ?: conteudo.sem(chave) }
        val salva = if (conteudo.toString() == nota.conteudo.toString()) nota else gravar(acesso, nota, conteudo)
        // Se a gravação seguinte falhar, tentar de novo não pode acusar a própria mudança como externa.
        mostrar(salva)
        // Campos que o app não sabe mostrar (listas, objetos) ficam como estão.
        val campos = meta.meta.campos.filterKeys { meta.meta.campo(it) == null || it in editor.detalhes.campos } +
            editor.detalhes.campos.filter { meta.meta.campo(it.key) != it.value }.mapValues { Itens.valorDoCampo(it.key, it.value) }
        val texto = MetaJson.alterar(meta.texto, mapOf(
            "titulo" to JsonPrimitive(titulo),
            "tipo" to JsonPrimitive(editor.detalhes.tipo),
            "tags" to JsonArray(editor.detalhes.tags.map(::JsonPrimitive)),
            "campos" to JsonObject(campos),
            "atualizado_em" to JsonPrimitive(OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
        ))
        acesso.escrita.gravarTexto(caminhoMeta, texto, Precondicao.SemMudancaDesde(meta.sha256))
        return lerNota(acesso, nota.caminho, titulo)
    }

    // --- Versões anteriores ---

    /** Guarda como a nota era. A nota já foi salva, então uma falha aqui só gera um aviso. */
    private fun guardarVersao(acesso: Acesso, antes: NotaAberta, depois: NotaAberta) {
        if (antes.caminho == null) return
        val id = depois.id ?: return
        try {
            acesso.versoes.guardar(id, antes.titulo, antes.corpo, antes.detalhes)
        } catch (erro: SemPermissao) {
            throw erro
        } catch (_: IOException) {
            avisar("A nota foi salva, mas não consegui guardar a versão anterior dela.")
        }
    }

    fun abrirVersoes() {
        val acesso = acesso ?: return
        noDisco {
            val nota = _estado.value.aberta?.takeIf { it.editor == null } ?: return@noDisco
            val versoes = nota.id?.let(acesso.versoes::listar).orEmpty()
            _estado.update { it.copy(versoes = versoes) }
        }
    }

    fun fecharVersoes() = _estado.update { it.copy(versoes = null) }

    fun excluirVersoes(quais: List<Versao>) {
        val acesso = acesso ?: return
        noDisco {
            quais.forEach { versao ->
                acesso.versoes.excluir(versao)
                _estado.update { e -> e.copy(versoes = e.versoes?.minus(versao)) }
            }
            avisar(if (quais.size == 1) "Versão excluída." else "${quais.size} versões excluídas.")
        }
    }

    /** O texto de agora também vira uma versão, então dá para desfazer. */
    fun voltarPara(versao: Versao) {
        val acesso = acesso ?: return
        noDisco {
            val nota = _estado.value.aberta?.takeIf { it.editor == null && it.editavel } ?: return@noDisco
            val detalhes = versao.detalhes.copy(campos = versao.detalhes.campos + nota.detalhes.campos.filterNot { Versoes.cabe(it.key, it.value) })
            val editor = EstadoEditor.novo(versao.corpo, versao.titulo, detalhes)
            if (!nota.copy(editor = editor).temMudancas) return@noDisco avisar("A nota já está igual a esta versão.")
            val salva = atualizarNota(acesso, nota, versao.titulo, editor)
            _estado.update { it.copy(aberta = salva, versoes = null) }
            avisar("Voltou. O texto que estava antes ficou nas versões anteriores.")
            guardarVersao(acesso, nota, salva)
            atualizar()
        }
    }

    // --- Juntar e separar ---

    /**
     * As [outras] entram no fim da [principal], cada uma como uma seção, e vão para a lixeira. Os anexos são copiados e os
     * links de todas as notas passam a apontar para o lugar novo. Nada é movido antes de a nota juntada estar gravada.
     */
    fun juntar(principal: Documento, outras: List<Documento>) {
        val acesso = acesso ?: return
        desmarcarTudo()
        noDisco {
            val todas = listOf(principal) + outras
            todas.forEach { doc ->
                if (doc.nota == null) throw IOException("\"${doc.titulo}\" ainda não tem texto para juntar.")
                if (_estado.value.pendencias.conflitos.any { it.bloqueia(doc.caminho) }) throw IOException("\"${doc.titulo}\" tem duas versões para resolver antes, em Pendências.")
            }
            todas.map { lerNota(acesso, it.nota!!, it.titulo) }.firstOrNull { !it.editavel || it.tituloFixo }
                ?.let { throw IOException("\"${it.titulo}\" tem um arquivo que o app não consegue alterar.") }
            val ids = todas.map { acesso.reconciliador.garantirId(it) }
            val lidas = outras.map { lerNota(acesso, it.nota!!, it.titulo) }

            val originais = outras.flatMap { doc -> if (doc.temPasta) acesso.itens.anexosDe(doc.caminho).map { it.caminho } else emptyList() }
            val (caminho, nomes) = if (originais.isEmpty()) principal.nota!! to emptyList()
            else acesso.itens.anexar(principal.nota!!, originais.map { Entrada(it.nome) { acesso.ops.abrirLeitura(it) } })
            val levados = originais.zip(nomes).toMap()
            val alvo = lerNota(acesso, caminho, principal.titulo)

            val junta = Montagem.juntar(alvo.corpo, lidas.map { nota ->
                Montagem.Parte(nota.titulo, camposEmLinhas(nota), Montagem.mudarDePasta(nota.corpo, nota.caminho!!.pai, caminho.pai, levados))
            })
            val idsNovos = alvo.meta?.meta?.anexos.orEmpty().associate { it.arquivo to it.id }
            fun idNovo(arquivo: Caminho) = levados[arquivo]?.let(idsNovos::get)
            val mudar = { link: LinkInterno ->
                val i = ids.drop(1).indexOf(link.id)
                val recorte = link.recorte
                if (i < 0) outras.firstNotNullOfOrNull { doc -> doc.anexos.firstOrNull { it.id == link.id }?.let { idNovo(doc.caminho / it.arquivo) } }?.let { link.copy(id = it) }
                else {
                    // Uma página ou um tempo só fazem sentido no arquivo a que se referiam.
                    val arquivo = when (recorte) {
                        is Recorte.Pagina -> outras[i].arquivos.singleOrNull { TipoDeArquivo.de(it) == TipoDeArquivo.PDF }
                        is Recorte.Tempo -> outras[i].arquivos.singleOrNull { TipoDeArquivo.de(it).let { t -> t == TipoDeArquivo.VIDEO || t == TipoDeArquivo.AUDIO } }
                        else -> null
                    }?.let { idNovo(outras[i].caminho / it) }
                    if (arquivo != null) link.copy(id = arquivo)
                    else link.copy(id = ids[0], recorte = Recorte.Secao(junta.secao(i, (recorte as? Recorte.Secao)?.slug)))
                }
            }
            val tags = (alvo.detalhes.tags + lidas.flatMap { it.detalhes.tags }).distinct()
            val editor = EstadoEditor.novo(Montagem.trocarLinks(junta.corpo, mudar), alvo.titulo, alvo.detalhes.copy(tags = tags))
            val pronta = atualizarNota(acesso, alvo, alvo.titulo, editor)
            mostrar(pronta)
            guardarVersao(acesso, alvo, pronta)
            val falhas = religar(acesso, todas, mudar)
            outras.forEach { acesso.itens.paraLixeira(it.caminho) }
            avisar((if (outras.size == 1) "Juntei. A outra nota está na lixeira." else "Juntei. As outras ${outras.size} notas estão na lixeira.") + falhas)
            atualizar()
        }
    }

    /** Tira [secao] da nota aberta e põe no lugar um link para a nota nova. Os anexos citados nela são copiados. */
    fun separar(secao: SecaoDaNota) {
        val acesso = acesso ?: return
        comDocumento { _, documento, aberta ->
            if (!aberta.editavel || aberta.tituloFixo) throw IOException("O app não consegue alterar o arquivo desta nota.")
            val id = acesso.reconciliador.garantirId(documento)
            val nota = lerNota(acesso, aberta.caminho!!, aberta.titulo)
            if (secao !in Montagem.secoes(nota.corpo)) throw IOException("A nota mudou. Abra-a de novo e tente outra vez.")
            val partes = Montagem.separar(nota.corpo, secao)

            val base = nota.caminho!!.pai
            val citados = if (nota.temPasta) Montagem.citados(partes.nova, base) else emptySet()
            val originais = if (nota.temPasta) acesso.itens.anexosDe(base).map { it.caminho }.filter { it in citados } else emptyList()
            val solta = acesso.itens.criarNota(secao.titulo, "") { if (nota.detalhes.tags.isEmpty()) it else it.comLista("tags", nota.detalhes.tags) }
            val (caminho, nomes) = if (originais.isEmpty()) solta to emptyList()
            else acesso.itens.anexar(solta, originais.map { Entrada(it.nome) { acesso.ops.abrirLeitura(it) } })
            val nova = lerNota(acesso, caminho, secao.titulo)
            val idDaNova = nova.id ?: throw IOException("Não foi possível criar a nota nova.")
            val mudar = { link: LinkInterno ->
                val slug = (link.recorte as? Recorte.Secao)?.slug
                when {
                    link.id != id || slug == null -> null
                    slug in partes.levadas -> link.copy(id = idDaNova)
                    slug == secao.slug && slug !in secoes(partes.resto) -> link.copy(id = idDaNova, recorte = null)
                    else -> null
                }
            }
            val texto = Montagem.mudarDePasta(partes.nova, base, caminho.pai, originais.zip(nomes).toMap())
            gravar(acesso, nova, nova.comCorpo(Montagem.trocarLinks(texto, mudar)))
            val resto = Montagem.trocarLinks(partes.restoCom(LinkInterno(idDaNova, secao.titulo, null).paraTexto()), mudar)
            val pronta = gravar(acesso, nota, nota.comCorpo(resto))
            _estado.value.cores[id.texto]?.let { cor ->
                gravarCor(acesso, idDaNova.texto, cor)
                _estado.update { it.copy(cores = it.cores + (idDaNova.texto to cor)) }
            }
            mostrar(pronta)
            guardarVersao(acesso, nota, pronta)
            avisar("Separei. A nota nova está na caixa de entrada." + religar(acesso, listOf(documento), mudar))
        }
    }

    /** Troca os links no resto das notas. Devolve o que acrescentar ao aviso se alguma nota não pôde ser alterada. */
    private fun religar(acesso: Acesso, menos: List<Documento>, mudar: (LinkInterno) -> LinkInterno?): String {
        val foraDaLista = menos.map { it.caminho }.toSet()
        val falhas = _estado.value.catalogo.documentos.filter { doc -> doc.nota != null && doc.caminho !in foraDaLista && doc.links.any { mudar(it) != null } }.count { doc ->
            try {
                val bytes = acesso.ops.lerBytes(doc.nota!!)
                val texto = bytes.toString(Charsets.UTF_8)
                val conteudo = Frontmatter.ler(texto)
                val legivel = texto.toByteArray(Charsets.UTF_8).contentEquals(bytes)
                if (legivel) acesso.escrita.gravarTexto(doc.nota!!, conteudo.comCorpo(Montagem.trocarLinks(conteudo.corpo, mudar)).toString(), Precondicao.SemMudancaDesde(bytes.sha256()))
                !legivel
            } catch (erro: SemPermissao) {
                throw erro
            } catch (_: IOException) {
                true
            }
        }
        return if (falhas == 0) "" else " Não consegui corrigir os links de ${if (falhas == 1) "1 nota" else "$falhas notas"}; veja em Pendências."
    }

    private fun camposEmLinhas(nota: NotaAberta): List<String> {
        val nomes = Modelos.doTipo(nota.detalhes.tipo)?.campos.orEmpty().associateBy { it.chave }
        return nota.detalhes.campos.filter { it.value.isNotBlank() }.map { (chave, valor) ->
            val campo = nomes[chave]
            "${campo?.nome ?: chave.replace('_', ' ').replaceFirstChar(Char::uppercase)}: ${if (campo?.tipo == TipoCampo.DATA) dataOuNulo(valor)?.porExtenso() ?: valor else valor}"
        }
    }

    // --- Compartilhar ---

    /** Monta o PDF no cache do app. As fotos entram reduzidas, para o arquivo não ficar enorme. */
    suspend fun pdfDaNota(nota: NotaAberta, corpo: String, porcoes: Int?): File? = withContext(Dispatchers.IO) {
        val pasta = File(getApplication<Application>().cacheDir, "compartilhar").apply { mkdirs() }
        // Quem recebeu um PDF há pouco ainda pode estar lendo.
        pasta.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 24 * 60 * 60 * 1000L }?.forEach { it.delete() }
        val arquivo = File(pasta, NomeArquivo.slug(nota.titulo).ifEmpty { "nota" } + ".pdf")
        val campos = Modelos.doTipo(nota.detalhes.tipo)?.campos.orEmpty().mapNotNull { campo ->
            val valor = if (campo.chave == "porcoes") porcoes?.toString() else nota.detalhes.campos[campo.chave]
            valor?.let { "${campo.nome}: ${if (campo.tipo == TipoCampo.DATA) dataOuNulo(it)?.porExtenso() ?: it else it}" }
        }
        val resumo = campos + listOfNotNull(nota.detalhes.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" })
        try {
            arquivo.outputStream().use { saida ->
                NotaEmPdf(Disco.criarFolhas()) { endereco ->
                    try {
                        caminhoRelativo(endereco)?.let { caminho -> acesso?.ops?.lerBytes(caminho)?.let { LeitorDeImagem.bitmap(it, 1200) } }
                    } catch (_: IOException) {
                        null
                    }
                }.escrever(nota.titulo, resumo, corpo, saida)
            }
            arquivo
        } catch (erro: IOException) {
            arquivo.delete()
            avisar("Não foi possível criar o PDF: ${erro.message}")
            null
        }
    }

    private fun Frontmatter.comDetalhes(antes: Detalhes, depois: Detalhes): Frontmatter {
        var novo = this
        if (depois.tipo != antes.tipo) novo = depois.tipo?.let { novo.com("tipo", it) } ?: novo.sem("tipo")
        if (depois.tags != antes.tags) novo = if (depois.tags.isEmpty()) novo.sem("tags") else novo.comLista("tags", depois.tags)
        (antes.campos.keys + depois.campos.keys).forEach { chave ->
            val valor = depois.campos[chave]
            if (valor != antes.campos[chave]) novo = if (valor == null) novo.sem(chave) else novo.com(chave, valor)
        }
        return novo
    }

    private fun criar(acesso: Acesso, tituloDigitado: String, nova: NotaAberta): NotaAberta {
        val editor = nova.editor!!
        val titulo = tituloDigitado.ifEmpty {
            editor.texto.lineSequence().map { it.trimStart('#', '>', '-', '*', ' ').trim() }.firstOrNull { it.isNotEmpty() }?.take(80) ?: "Sem título"
        }
        val caminho = acesso.itens.criarNota(titulo, editor.texto) { it.comDetalhes(Detalhes(), editor.detalhes) }
        return lerNota(acesso, caminho, titulo).also { criada ->
            val cor = nova.corNova ?: return@also
            val id = criada.id?.texto ?: return@also
            gravarCor(acesso, id, cor)
            _estado.update { it.copy(cores = it.cores + (id to cor)) }
        }
    }

    // --- Capturar e organizar ---

    /** Arquivos vindos da câmera, do scanner ou do seletor: entram na nota em edição ou viram um documento novo. */
    fun receber(titulo: String, entradas: List<Entrada>) {
        val acesso = acesso ?: return
        if (entradas.isEmpty() || _estado.value.salvando) return
        _estado.update { it.copy(salvando = true) }
        noDisco(aoTerminar = { it.copy(salvando = false) }) {
            val nota = _estado.value.aberta?.takeIf { it.editor != null }
            if (nota == null) {
                val caminho = acesso.itens.criarComAnexos(titulo, "", emptyMap(), entradas)
                val lida = lerNota(acesso, caminho, titulo)
                mostrar(lida.copy(editor = EstadoEditor.novo(lida.corpo, lida.titulo, lida.detalhes)))
            } else {
                val editor = nota.editor!!
                val gravada = if (nota.caminho == null) criar(acesso, editor.titulo.trim(), nota) else nota
                val caminho = gravada.caminho!!
                // Reler depois de anexar traz hashes novos; sem esta conferência, uma edição externa passaria despercebida.
                if (acesso.ops.sha256(caminho) != gravada.sha256) throw MudouForaDoApp(caminho)
                gravada.meta?.let { if (acesso.ops.sha256(caminho.irmao(Estrutura.META)) != it.sha256) throw MudouForaDoApp(caminho) }
                val (novoCaminho, nomes) = acesso.itens.anexar(caminho, entradas)
                mostrar(lerNota(acesso, novoCaminho, gravada.titulo).copy(editor = editor))
                withContext(Dispatchers.Main) {
                    if (editor.titulo.isBlank()) editor.titulo = gravada.titulo
                    editor.aplicar { Comandos.bloco(it, nomes.joinToString("\n\n", transform = Itens::referencia)) }
                }
            }
            atualizar()
        }
    }

    /** Documento salvo pela tela de compartilhamento. */
    fun abrirCaminho(texto: String) {
        val acesso = acesso ?: return
        val caminho = try { Caminho.de(texto) } catch (_: IllegalArgumentException) { return }
        noDisco {
            if (_estado.value.aberta?.editor != null) avisar("Salvei na caixa de entrada. Termine esta nota e abra a outra por lá.")
            else lerNota(acesso, caminho).let { nota -> _estado.update { it.copy(aberta = nota, visita = it.visita + 1) } }
        }
    }

    fun naoAdotar() = _estado.update { it.copy(adotando = null) }

    fun adotar() {
        val acesso = acesso ?: return
        val documento = _estado.value.adotando ?: return
        naoAdotar()
        noDisco {
            mostrar(lerNota(acesso, acesso.itens.adotar(documento.caminho, documento.titulo), documento.titulo))
            atualizar()
        }
    }

    fun tirarDaEntrada() = comDocumento { acesso, documento, nota ->
        mostrar(lerNota(acesso, acesso.itens.tirarDaEntrada(documento), nota.titulo))
        avisar("A nota saiu da caixa de entrada.")
    }

    fun restaurarAberta() = comDocumento { acesso, documento, _ ->
        val caminho = acesso.itens.restaurar(documento)
        mostrar(null)
        avisar(deVolta(caminho))
    }

    fun paraLixeira() = comDocumento { acesso, documento, _ ->
        acesso.itens.paraLixeira(documento.caminho)
        mostrar(null)
        avisar("A nota foi para a lixeira. Nada foi excluído.")
    }

    fun salvarComoModelo(nome: String) {
        val acesso = acesso ?: return
        val nota = _estado.value.aberta ?: return
        noDisco {
            val modelo = Modelo(nota.detalhes.tipo, nome.trim().ifEmpty { nota.titulo }, nota.corpo)
            val base = NomeArquivo.slug(modelo.nome).ifEmpty { "modelo" }
            val caminho = generateSequence(1) { it + 1 }.map { Estrutura.TEMPLATES / if (it == 1) "$base.md" else "$base--$it.md" }
                .first { acesso.ops.info(it) == null }
            acesso.escrita.gravarTexto(caminho, Modelos.escrever(modelo), Precondicao.NaoExiste)
            avisar("Modelo salvo. Ele aparece no botão +.")
            atualizar()
        }
    }

    /** Endereço de um anexo para abrir em outro aplicativo. */
    suspend fun enderecoDe(caminho: Caminho): Uri? = withContext(Dispatchers.IO) {
        try { acesso?.ops?.uriDe(caminho) } catch (_: IOException) { null }
    }

    fun caminhoRelativo(endereco: String): Caminho? {
        val base = _estado.value.aberta?.caminho?.pai ?: return null
        return try { resolver(base, Uri.decode(endereco.replace(RECORTE, ""))) } catch (_: IllegalArgumentException) { null }
    }

    private fun comDocumento(acao: (Acesso, Documento, NotaAberta) -> Unit) {
        val acesso = acesso ?: return
        val nota = _estado.value.aberta?.takeIf { it.editor == null } ?: return
        val documento = _estado.value.let { it.catalogo.documentos + it.lixeira + it.telaDaLixeira.orEmpty() }.firstOrNull { it.nota == nota.caminho }
            ?: return avisar("A lista ainda está sendo lida. Tente de novo em instantes.")
        noDisco {
            acao(acesso, documento, nota)
            atualizar()
        }
    }

    private fun lerModelos(acesso: Acesso): List<Modelo> = acesso.ops.listar(Estrutura.TEMPLATES)
        .filter { !it.ehPasta && it.caminho.extensao == "md" }
        .mapNotNull { try { Modelos.ler(it.caminho.nome, acesso.ops.lerTexto(it.caminho)).copy(arquivo = it.caminho.nome) } catch (_: IOException) { null } }

    /**
     * Lê, um por vez e sem travar o app, o texto dos originais que ainda não têm bloco em `derivados/ocr.txt`.
     * Acompanha o catálogo: uma mudança no meio da fila é tratada logo depois dela.
     */
    private suspend fun manterTextos() {
        _estado.map { it.catalogo }.distinctUntilChanged { a, b -> a === b }.collect { catalogo ->
            val acesso = acesso ?: return@collect
            try {
                val fila = catalogo.documentos.filter { it.temPasta && conferidas[it.caminho] != it.modificadoEmMs }.flatMap { doc ->
                    val nomes = umaPorVez.withLock { acesso.textos.faltam(doc.caminho, acesso.itens.anexosDe(doc.caminho).map { it.caminho.nome }) }
                    conferidas[doc.caminho] = doc.modificadoEmMs
                    nomes.map { doc.caminho / it }
                }.filter { it !in semExtracao }
                fila.forEachIndexed { i, original ->
                    if (this.acesso !== acesso) return@collect // o usuário trocou de pasta
                    _estado.update { it.copy(extraindo = fila.size - i) }
                    extrair(acesso, original)
                }
                if (fila.isNotEmpty()) atualizar() // o texto novo entra na busca
            } catch (_: IOException) {
                // A pasta mudou no meio; a próxima atualização recomeça de onde parou.
                conferidas.clear()
            } finally {
                _estado.update { it.copy(extraindo = 0) }
            }
        }
    }

    private suspend fun extrair(acesso: Acesso, original: Caminho) {
        val copia = File(getApplication<Application>().cacheDir, "extracao/${original.nome}").apply { parentFile!!.mkdirs() }
        try {
            copia.outputStream().use { saida -> acesso.ops.abrirLeitura(original).use { it.copyTo(saida) } }
            val texto = reconhecedor.ler(copia)
            umaPorVez.withLock {
                // O documento pode ter sido movido enquanto o texto era lido.
                if (acesso.ops.info(original) == null) return@withLock
                acesso.textos.acrescentar(original.pai, original.nome, texto)
                val textos = acesso.textos.ler(original.pai)
                _estado.update { e -> e.copy(aberta = e.aberta?.let { if (it.temPasta && it.caminho?.pai == original.pai) it.copy(textos = textos) else it }) }
            }
        } catch (erro: Exception) {
            if (erro is kotlinx.coroutines.CancellationException || erro is SemPermissao) throw erro
            semExtracao += original // tenta de novo só na próxima vez que o app abrir
        } catch (_: LinkageError) {
            semExtracao += original // aparelho sem suporte ao OCR local
        } finally {
            copia.delete()
        }
    }

    /** Texto do link para [caminho]. Dá um ID ao destino se ele ainda não tiver. */
    suspend fun montarLink(caminho: String, secao: String?): String? {
        val acesso = acesso ?: return null
        val destino = _estado.value.catalogo.documentos.firstOrNull { it.caminho.texto == caminho } ?: return null
        return try {
            val id = withContext(Dispatchers.IO) { Disco.naFrente { acesso.reconciliador.garantirId(destino) } }
            if (destino.id == null) atualizar()
            LinkInterno(id, destino.titulo, secao?.let(Recorte::Secao)).paraTexto()
        } catch (erro: IOException) {
            avisar("Não foi possível criar o link: ${erro.message}")
            null
        }
    }

    // --- Rascunho ---

    fun guardarRascunho() {
        val acesso = acesso ?: return
        val nota = _estado.value.aberta ?: return
        val editor = nota.editor ?: return
        if (_estado.value.salvando) return
        if (!nota.temMudancas) {
            // Quem desfez tudo não quer o texto de volta. O rascunho de outra edição não é tocado.
            if (rascunhoDe === editor) apagarRascunho()
            return
        }
        rascunhoDe = editor
        val rascunho = Rascunho(acesso.pasta, nota.caminho, nota.sha256, editor.titulo, editor.texto, editor.detalhes, nota.corNova)
        Disco.escopo.launch { runCatching { rascunhos.guardar(rascunho) } }
    }

    private fun apagarRascunho() {
        rascunhoDe = null
        Disco.escopo.launch { runCatching { rascunhos.apagar() } }
    }

    private fun recuperarRascunho() {
        val acesso = acesso ?: return
        recuperacao = noDisco {
            val rascunho = rascunhos.ler()?.takeIf { it.pasta == acesso.pasta } ?: return@noDisco
            val editor = EstadoEditor.novo(rascunho.texto, rascunho.titulo, rascunho.detalhes)
            val original = rascunho.caminho?.takeIf { acesso.ops.info(it) != null }
            val nota = if (original == null) NotaAberta(null, "", Frontmatter.ler(""), null, editor, corNova = rascunho.cor)
            else lerNota(acesso, original).copy(sha256 = rascunho.sha256, editor = editor)
            if (_estado.value.aberta == null) {
                rascunhoDe = editor
                mostrar(nota)
                avisar("Recuperei o texto que você ainda não tinha salvado.")
            }
        }
    }

    // --- Backup ---

    private fun backup(): Backup? {
        val acesso = acesso ?: return null
        val pasta = pastas.atual(Pasta.BACKUPS) ?: return null
        // A trava é por arquivo: dá para continuar usando as notas durante um backup longo.
        return Backup(acesso.ops, acesso.escrita, ArquivosSaf(getApplication<Application>().contentResolver, pasta)) { acao ->
            runBlocking { umaPorVez.withLock { acao() } }
        }
    }

    fun ligarLembrete(sim: Boolean) {
        lembrete.ligar(sim)
        _estado.update { it.copy(lembrete = sim) }
    }

    fun fazerBackup() = comBackup("Fazendo o backup...") { backup ->
        val feito = backup.criar { feitos, total -> _estado.update { it.copy(andamento = Andamento("Copiando $feitos de $total arquivos", feitos / total.toFloat())) } }
        lembrete.backupFeito()
        avisar("Backup conferido e salvo: $feito")
    }

    fun conferirBackup(arquivo: ArquivoDeBackup) = conferir(arquivo.caminho.nome) { backup -> { backup.abrir(arquivo.caminho) } }

    fun conferirArquivo(uri: Uri) = conferir("O arquivo que você escolheu") {
        { getApplication<Application>().contentResolver.openInputStream(uri) ?: throw IOException("Não foi possível abrir o arquivo escolhido.") }
    }

    private fun conferir(nome: String, origem: (Backup) -> () -> InputStream) = comBackup("Conferindo os arquivos do backup...") { backup ->
        val abrir = origem(backup)
        val conferencia = backup.conferir(abrir)
        val ruins = if (conferencia.temManifesto) conferencia.divergentes + conferencia.faltando + conferencia.semRegistro.keys else emptyList()
        if (ruins.isNotEmpty()) registrarManifesto(ruins, null)
        _estado.update {
            it.copy(
                conferido = Conferido(conferencia, abrir),
                backupsAlterados = if (ruins.isEmpty()) it.backupsAlterados - nome else it.backupsAlterados + (nome to ruins),
            )
        }
    }

    private fun registrarManifesto(arquivos: List<String>, decisao: String?) = runBlocking {
        umaPorVez.withLock { acesso?.reconciliador?.registrarManifesto(arquivos, decisao) }
    }

    /** Tira o aviso da lista. O arquivo do backup não é tocado. */
    fun dispensarBackup(nome: String) {
        val arquivos = _estado.value.backupsAlterados[nome] ?: return
        _estado.update { it.copy(backupsAlterados = it.backupsAlterados - nome) }
        noDisco { acesso?.reconciliador?.registrarManifesto(arquivos, "dispensado") }
    }

    fun cancelarRestauracao() = _estado.update { it.copy(conferido = null) }

    fun restaurar(aceitos: Map<String, String>) {
        val abrir = _estado.value.conferido?.abrir ?: return
        cancelarRestauracao()
        comBackup("Restaurando...") { backup ->
            val r = backup.restaurar(aceitos, abrir)
            avisar("Restaurado: ${r.novos} novos, ${r.trocados} trocados e ${r.iguais} já iguais." + (r.pasta?.let { " As versões anteriores estão em $it." } ?: ""))
        }
    }

    fun recuperarIntegros() {
        val conferido = _estado.value.conferido ?: return
        cancelarRestauracao()
        comBackup("Extraindo os arquivos íntegros...") { backup ->
            val r = backup.recuperar(conferido.conferencia.integros, conferido.abrir)
            registrarManifesto(conferido.conferencia.divergentes + conferido.conferencia.faltando, "recuperar_integros")
            avisar("${r.novos} arquivos extraídos em ${r.pasta}, na pasta de backups.")
        }
    }

    private fun comBackup(texto: String, acao: (Backup) -> Unit) {
        if (_estado.value.andamento != null) return
        val backup = backup() ?: return avisar("Escolha antes a pasta de backups, em Ajustes.")
        _estado.update { it.copy(andamento = Andamento(texto)) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { acao(backup) }
            } catch (erro: IOException) {
                avisar(erro.message ?: "Não foi possível acessar o backup.")
            } catch (erro: SecurityException) {
                avisar("O Android não liberou o acesso a esse arquivo.")
            } finally {
                _estado.update { it.copy(andamento = null) }
                atualizar()
            }
        }
    }

    // --- Pendências ---

    fun abrirConflito(conflito: Conflito) {
        val acesso = acesso ?: return
        noDisco { comparar(acesso, conflito) }
    }

    /** "Deixar para depois": o conflito continua na lista e volta a abrir na próxima tentativa. */
    fun adiarConflito() = _estado.update { it.copy(conflito = null) }

    fun resolver(decisao: Decisao) {
        val acesso = acesso ?: return
        val comparado = _estado.value.conflito ?: return
        if (_estado.value.salvando) return
        _estado.update { it.copy(salvando = true) }
        noDisco(aoTerminar = { it.copy(salvando = false, conflito = null) }) {
            try {
                acesso.reconciliador.resolver(comparado, decisao)
                avisar(if (decisao == Decisao.SEPARAR) "Agora são duas notas separadas." else "Resolvido. A outra versão está na pasta lixeira.")
            } catch (_: MudouForaDoApp) {
                avisar("Uma das versões mudou agora há pouco. Nada foi alterado: abra o conflito de novo.")
            }
            atualizar()
        }
    }

    fun aceitar(sugestao: Sugestao) = comReconciliador { it.aceitar(sugestao) }
    fun ignorar(sugestao: Sugestao) = comReconciliador { it.ignorar(sugestao) }

    private fun comReconciliador(acao: (Reconciliador) -> Unit) {
        val acesso = acesso ?: return
        noDisco {
            acao(acesso.reconciliador)
            atualizar()
        }
    }

    private fun comparar(acesso: Acesso, conflito: Conflito) {
        val comparado = acesso.reconciliador.comparar(conflito)
        _estado.update { it.copy(conflito = comparado) }
    }

    fun mensagemVista() = _estado.update { it.copy(mensagem = null, desfazer = null) }

    /** Uma vez por pasta das notas, em silêncio. O que não terminar é tentado de novo na leitura seguinte. Diz se pode ter mudado algo. */
    private fun corrigirItensSemArquivos(acesso: Acesso): Boolean {
        val correcoes = getApplication<Application>().getSharedPreferences("correcoes", android.content.Context.MODE_PRIVATE)
        val chave = "itens-sem-arquivos ${acesso.pasta}"
        if (correcoes.getBoolean(chave, false)) return false
        // Um rascunho aponta para o caminho da nota; movê-la agora o faria virar outra nota.
        val rascunho = rascunhos.ler()?.takeIf { it.pasta == acesso.pasta }?.caminho
        if (acesso.itensSemArquivos.corrigir(setOfNotNull(_estado.value.aberta?.caminho, rascunho))) correcoes.edit().putBoolean(chave, true).apply()
        return true
    }

    private fun recuperarGravacoes(acesso: Acesso, foto: Fotografia): List<Problema> {
        fun pastasDe(raiz: Caminho): List<Caminho> =
            listOf(raiz) + foto.listar(raiz).filter { it.ehPasta }.flatMap { pastasDe(it.caminho) }
        return (listOf(Estrutura.SISTEMA, Estrutura.LOGS) +
            listOf(Estrutura.CAIXA_DE_ENTRADA, Estrutura.ITENS, Estrutura.NOTAS).flatMap(::pastasDe))
            .filter { pasta -> foto.listar(pasta).any { !it.ehPasta && EscritaAtomica.ehTemporario(it.caminho.nome) } }
            .flatMap { acesso.escrita.recuperarPasta(it).entries }
            .also { if (it.isNotEmpty()) foto.esquecer() }
            .filter { it.value == ResultadoRecuperacao.REQUER_ATENCAO }
            .map { Problema(it.key, "Gravação interrompida; os arquivos .tmp foram preservados para conferência") }
    }

    private fun noDisco(
        aoTerminar: (EstadoNotas) -> EstadoNotas = { it }, esperarAVez: suspend (suspend () -> Unit) -> Unit = { Disco.naFrente(it) }, acao: suspend () -> Unit,
    ): Job =
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { esperarAVez(acao) }
            } catch (erro: SemPermissao) {
                _estado.update { it.copy(pastaDasNotas = null) }
                avisar(erro.message!!)
            } catch (_: MudouForaDoApp) {
                if (_estado.value.aberta?.editor != null) _estado.update { it.copy(mudouPorFora = true) }
                else avisar("Esta nota mudou fora do app. Nada foi gravado: feche e abra a nota de novo.")
            } catch (erro: IOException) {
                avisar(erro.message ?: "Não foi possível acessar o arquivo.")
            } finally {
                _estado.update(aoTerminar)
            }
        }

    companion object {
        /** O filtro com que a aba das notas começa. Escolha de 26/12/2026. */
        const val FORA_DA_ENTRADA = "-pasta:caixa-de-entrada"
        private const val ITEM_VAZIO = "- [ ] "
        private const val LIMITE_NA_TELA = 2 * 1024 * 1024
        /** Só o que é mesmo um recorte: `#` também pode fazer parte do nome do arquivo. */
        private val RECORTE = Regex("#(?:pag|sec|t)=[^#]*$|(?<=\\.md)#[^#]*$")
    }

    private fun mostrar(nota: NotaAberta?) = _estado.update { it.copy(aberta = nota, visita = if (it.aberta == null && nota != null) it.visita + 1 else it.visita) }
    fun avisar(texto: String) = _estado.update { it.copy(mensagem = texto, desfazer = null) }
}

/** `1:05` ou `1:02:03`. */
fun tempo(segundos: Int): String =
    if (segundos >= 3600) "%d:%02d:%02d".format(segundos / 3600, segundos / 60 % 60, segundos % 60) else "%d:%02d".format(segundos / 60, segundos % 60)
