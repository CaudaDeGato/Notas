package com.notas.offline.backup

import com.notas.offline.arquivos.ArquivosEmDisco
import com.notas.offline.arquivos.Caminho
import com.notas.offline.arquivos.EscritaAtomica
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupTest {
    private val tmp = Files.createTempDirectory("backup").toFile()
    private val pastaDasNotas = File(tmp, "notas").apply { mkdir() }
    private val pasta = File(tmp, "backups").apply { mkdir() }
    private val ops = ArquivosEmDisco(pastaDasNotas)
    private val backup = Backup(ops, EscritaAtomica(ops), ArquivosEmDisco(pasta), Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.UTC))

    @AfterTest fun limpar() { tmp.deleteRecursively() }

    private fun por(caminho: String, texto: String) = File(pastaDasNotas, caminho).apply { parentFile.mkdirs() }.writeText(texto)
    private fun ler(caminho: String) = File(pastaDasNotas, caminho).readText()
    private fun encher() {
        por("notas/pão de queijo.md", "acentuação")
        por("itens/geladeira/nota.md", "nota")
        por("itens/geladeira/derivados/ocr.txt", "ocr")
        por("_sistema/indice.json", "{}")
        File(pastaDasNotas, "lixeira").mkdir()
    }

    /** Refaz o .zip trocando o conteúdo de alguns arquivos; `null` tira o arquivo. */
    private fun adulterado(origem: Caminho, mudar: (String, ByteArray) -> ByteArray?): ByteArray {
        val saida = ByteArrayOutputStream()
        ZipOutputStream(saida).use { zip ->
            ZipFile(File(pasta, origem.texto)).use { lido ->
                lido.entries().asSequence().forEach { e ->
                    mudar(e.name, lido.getInputStream(e).readBytes())?.let { zip.putNextEntry(ZipEntry(e.name)); zip.write(it); zip.closeEntry() }
                }
            }
        }
        return saida.toByteArray()
    }

    @Test fun `backup confere no computador e nunca substitui outro`() {
        encher()
        por("notas/x.md.wiki-novo.tmp", "pela metade")
        File(pasta, "notas-backup--2026-12-19.zip.wiki-novo.tmp").writeText("interrompido")
        File(pasta, "outro-backup--2026-12-18.zip").writeText("nome antigo") // fica na pasta, mas não entra na lista
        var ultimo = 0 to 0
        assertEquals("notas-backup--2026-12-20.zip", backup.criar { feitos, total -> ultimo = feitos to total }.texto)
        assertEquals(4 to 4, ultimo)
        assertEquals("notas-backup--2026-12-20--2.zip", backup.criar().texto)
        assertEquals(listOf("notas-backup--2026-12-20--2.zip", "notas-backup--2026-12-20.zip"), backup.listar().map { it.caminho.texto })
        assertEquals(3, pasta.list()!!.size)

        val solto = File(tmp, "solto").apply { mkdir() }
        ZipFile(File(pasta, "notas-backup--2026-12-20.zip")).use { zip ->
            assertTrue(zip.getEntry("lixeira/").isDirectory)
            zip.entries().asSequence().filter { !it.isDirectory }.forEach { e ->
                File(solto, e.name).apply { parentFile.mkdirs() }.writeBytes(zip.getInputStream(e).readBytes())
            }
        }
        val conferencia = ProcessBuilder("sha256sum", "--strict", "-c", Manifesto.NOME).directory(solto).redirectErrorStream(true).start()
        val resposta = conferencia.inputStream.readBytes().toString(Charsets.UTF_8)
        assertEquals(0, conferencia.waitFor(), resposta)
    }

    @Test fun `restaurar guarda a versao atual e mantem o que so existe na pasta das notas`() {
        encher()
        val feito = backup.criar()
        por("itens/geladeira/nota.md", "mudou depois")
        File(pastaDasNotas, "notas/pão de queijo.md").delete()
        por("notas/nova.md", "só na pasta das notas")
        por("_sistema/indice.json", "índice atual")
        val conferencia = backup.conferir(feito)
        assertTrue(conferencia.tudoConfere)
        val resumo = backup.restaurar(conferencia.integros) { backup.abrir(feito) }
        assertEquals(Restaurados(1, 1, 1, Caminho.de("lixeira/restauracao--2026-12-20")), resumo)
        assertEquals("nota", ler("itens/geladeira/nota.md"))
        assertEquals("acentuação", ler("notas/pão de queijo.md"))
        assertEquals("só na pasta das notas", ler("notas/nova.md"))
        assertEquals("índice atual", ler("_sistema/indice.json"))
        assertEquals("mudou depois", ler("lixeira/restauracao--2026-12-20/itens/geladeira/nota.md"))
    }

    @Test fun `divergencia aparece e so os integros sao recuperados`() {
        encher()
        val zip = adulterado(backup.criar()) { nome, bytes ->
            when (nome) {
                "itens/geladeira/nota.md" -> "estragado".toByteArray()
                "itens/geladeira/derivados/ocr.txt" -> null
                else -> bytes
            }
        }
        val conferencia = backup.conferir { zip.inputStream() }
        assertFalse(conferencia.tudoConfere)
        assertEquals(listOf("itens/geladeira/nota.md"), conferencia.divergentes)
        assertEquals(listOf("itens/geladeira/derivados/ocr.txt"), conferencia.faltando)
        val resumo = backup.recuperar(conferencia.integros) { zip.inputStream() }
        assertEquals(2, resumo.novos)
        assertEquals("acentuação", File(pasta, "recuperacao--2026-12-20/notas/pão de queijo.md").readText())
        assertFalse(File(pasta, "recuperacao--2026-12-20/itens").exists())
        assertEquals("nota", ler("itens/geladeira/nota.md"))
    }

    @Test fun `zip sem manifesto, invalido ou malicioso`() {
        encher()
        val sem = adulterado(backup.criar()) { nome, bytes -> bytes.takeIf { nome != Manifesto.NOME } }
        assertFalse(backup.conferir { sem.inputStream() }.let { it.temManifesto || it.tudoConfere })
        assertEquals(4, backup.conferir { sem.inputStream() }.semRegistro.size)
        assertFailsWith<IOException> { backup.conferir { "não sou zip".byteInputStream() } }
        val mau = ByteArrayOutputStream().also { s -> ZipOutputStream(s).use { it.putNextEntry(ZipEntry("../fora.txt")); it.write(1); it.closeEntry() } }.toByteArray()
        assertFailsWith<IOException> { backup.conferir { mau.inputStream() } }
        assertFailsWith<IOException> { backup.restaurar(mapOf("../fora.txt" to "x")) { mau.inputStream() } }
        assertFalse(File(tmp, "fora.txt").exists())
    }

    @Test fun `manifesto escapa nomes como o sha256sum`() {
        val hashes = mapOf("a\\b\nc.md" to "a".repeat(64), "simples.md" to "b".repeat(64))
        assertEquals("\\${"a".repeat(64)}  a\\\\b\\nc.md\n${"b".repeat(64)}  simples.md\n", Manifesto.escrever(hashes))
        assertEquals(hashes, Manifesto.ler(Manifesto.escrever(hashes)))
    }
}
