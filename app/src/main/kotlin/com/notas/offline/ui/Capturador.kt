package com.notas.offline.ui

import android.content.ClipboardManager
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.view.inputmethod.InputContentInfo
import androidx.compose.runtime.remember
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.notas.offline.captureocr.Entrada
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class Capturador(val foto: () -> Unit, val fotosSeguidas: () -> Unit, val digitalizar: () -> Unit, val midia: () -> Unit, val arquivos: () -> Unit, val colar: () -> Unit)

/** Liga a câmera, o scanner e os seletores de mídia e de arquivos do Android ao app. */
@Composable
fun rememberCapturador(aoReceber: (titulo: String, List<Entrada>) -> Unit, avisar: (String) -> Unit): Capturador {
    val contexto = LocalContext.current
    val atividade = LocalActivity.current
    val resolver = contexto.contentResolver
    // O Android pode encerrar o app enquanto a câmera está aberta; o caminho precisa sobreviver.
    var fotoEmCurso by rememberSaveable { mutableStateOf<String?>(null) }
    // Nula fora de uma sequência; cada foto tirada entra nela até a pessoa voltar da câmera sem fotografar.
    var sequencia by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var pedirFoto by remember { mutableStateOf({}) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { deuCerto ->
        val arquivo = fotoEmCurso?.let(::File)
        fotoEmCurso = null
        val tirada = arquivo?.takeIf { deuCerto && it.length() > 0 }
        val anteriores = sequencia
        if (anteriores != null && tirada != null) {
            sequencia = ArrayList(anteriores + tirada.path)
            pedirFoto()
        } else {
            sequencia = null
            val fotos = anteriores?.map(::File) ?: listOfNotNull(tirada)
            if (fotos.isNotEmpty()) aoReceber(
                "${if (fotos.size == 1) "Foto" else "Fotos"} de ${agora("dd/MM/yyyy HH:mm")}", fotos.map { Entrada(it.name, it::inputStream) },
            )
        }
    }
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { resposta ->
        val lido = GmsDocumentScanningResult.fromActivityResultIntent(resposta.data).takeIf { resposta.resultCode == Activity.RESULT_OK }
        val paginas = lido?.pages.orEmpty()
        val pdf = lido?.pdf?.uri
        val nome = "documento--${agora("yyyy-MM-dd-HHmmss")}"
        // Uma página fica melhor como imagem, que aparece dentro da nota; várias ficam juntas em um PDF.
        val entrada = when {
            paginas.size == 1 -> Entrada("$nome.jpg") { abrir(resolver, paginas.single().imageUri) }
            pdf != null -> Entrada("$nome.pdf") { abrir(resolver, pdf) }
            else -> null
        }
        if (entrada != null) aoReceber("Documento de ${agora("dd/MM/yyyy HH:mm")}", listOf(entrada))
    }
    val seletor = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val entradas = uris.map { entradaDe(resolver, it) }
            aoReceber(entradas.first().nome.substringBeforeLast('.').ifBlank { "Arquivo" }, entradas)
        }
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) {
            val videos = uris.count { uri -> try { resolver.getType(uri) } catch (_: RuntimeException) { null }?.startsWith("video/") == true }
            // O nome que o seletor dá costuma ser só um número; o título leva a data, como nas fotos da câmera.
            val nome = when {
                videos == 0 -> if (uris.size == 1) "Imagem" else "Imagens"
                videos == uris.size -> if (uris.size == 1) "Vídeo" else "Vídeos"
                else -> "Imagens e vídeos"
            }
            aoReceber("$nome de ${agora("dd/MM/yyyy HH:mm")}", uris.map { entradaDe(resolver, it) })
        }
    }

    pedirFoto = {
        val arquivo = novoArquivo(contexto, "foto", "jpg")
        fotoEmCurso = arquivo.path
        try {
            camera.launch(FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", arquivo))
        } catch (_: ActivityNotFoundException) {
            sequencia = null
            avisar("Nenhum aplicativo de câmera encontrado.")
        }
    }
    return Capturador(
        foto = { sequencia = null; pedirFoto() },
        fotosSeguidas = { sequencia = ArrayList(); pedirFoto() },
        digitalizar = {
            val opcoes = GmsDocumentScannerOptions.Builder()
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .setGalleryImportAllowed(true)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG, GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .build()
            if (atividade != null) GmsDocumentScanning.getClient(opcoes).getStartScanIntent(atividade)
                .addOnSuccessListener { scanner.launch(IntentSenderRequest.Builder(it).build()) }
                .addOnFailureListener { avisar("O scanner do Google não está disponível agora. Use a opção Tirar foto.") }
        },
        midia = { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
        arquivos = { seletor.launch(arrayOf("*/*")) },
        colar = {
            val copiado = contexto.getSystemService(ClipboardManager::class.java).primaryClip
            val uris = (0 until (copiado?.itemCount ?: 0)).mapNotNull { copiado?.getItemAt(it)?.uri }.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
            if (uris.isEmpty()) avisar("Não há imagem copiada. Copie uma imagem em outro aplicativo e tente de novo.")
            else aoReceber("Imagem de ${agora("dd/MM/yyyy HH:mm")}", uris.map { entradaDe(resolver, it) })
        },
    )
}

private fun agora(formato: String) = LocalDateTime.now().format(DateTimeFormatter.ofPattern(formato))

private fun novoArquivo(contexto: Context, base: String, extensao: String): File {
    val pasta = File(contexto.cacheDir, "fotos").apply { mkdirs() }
    // O que é de ontem já foi copiado para a pasta das notas.
    pasta.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 24 * 60 * 60 * 1000L }?.forEach { it.delete() }
    return File(pasta, "$base--${agora("yyyy-MM-dd-HHmmss")}.$extensao")
}

fun entradaDe(resolver: ContentResolver, uri: Uri): Entrada {
    // O endereço vem de outro aplicativo, que pode responder com qualquer erro.
    val nome = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (_: RuntimeException) {
        null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "arquivo"
    val extensao = try { resolver.getType(uri) } catch (_: RuntimeException) { null }?.let(android.webkit.MimeTypeMap.getSingleton()::getExtensionFromMimeType)
    return Entrada(if ('.' in nome || extensao == null) nome else "$nome.$extensao") { abrir(resolver, uri) }
}

/** Imagem colada pelo teclado. Guardar [conteudo] mantém a permissão de leitura até a cópia terminar. */
fun imagemDoTeclado(resolver: ContentResolver, conteudo: InputContentInfo): Entrada {
    val tipo = conteudo.description.filterMimeTypes("image/*")?.firstOrNull()
    val extensao = tipo?.let(android.webkit.MimeTypeMap.getSingleton()::getExtensionFromMimeType) ?: "png"
    return Entrada("imagem--${agora("yyyy-MM-dd-HHmmss")}.$extensao") { abrir(resolver, conteudo.contentUri) }
}

private fun abrir(resolver: ContentResolver, uri: Uri) = try {
    resolver.openInputStream(uri) ?: throw IOException("Não foi possível abrir o arquivo recebido.")
} catch (erro: SecurityException) {
    throw IOException("O outro aplicativo não liberou o arquivo.", erro)
}
