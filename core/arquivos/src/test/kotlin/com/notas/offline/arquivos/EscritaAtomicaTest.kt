package com.notas.offline.arquivos

import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class EscritaAtomicaTest {
    @TempDir lateinit var raiz: File
    private val alvo = Caminho.de("notas/bolo.md")
    private val disco by lazy { ArquivosEmDisco(raiz) }
    private val escrita by lazy { EscritaAtomica(disco) }

    private fun semear(caminho: Caminho, texto: String) {
        disco.criarPasta(caminho.pai)
        disco.criar(caminho) { it.write(texto.toByteArray()) }
    }

    private fun nomes() = disco.listar(alvo.pai).map { it.caminho.nome }

    @Test fun `cria e depois substitui sem deixar temporarios`() {
        val hash = escrita.gravarTexto(alvo, "um", Precondicao.NaoExiste)
        assertEquals("um".toByteArray().sha256(), hash)
        escrita.gravarTexto(alvo, "dois", Precondicao.SemMudancaDesde(hash))
        assertEquals("dois", disco.lerTexto(alvo))
        assertEquals(listOf("bolo.md"), nomes())
    }

    @Test fun `nao passa por cima de edicao externa`() {
        val hash = escrita.gravarTexto(alvo, "um", Precondicao.NaoExiste)
        File(raiz, alvo.texto).writeText("editado no PC")
        assertFailsWith<MudouForaDoApp> { escrita.gravarTexto(alvo, "dois", Precondicao.SemMudancaDesde(hash)) }
        assertFailsWith<ArquivoJaExiste> { escrita.gravarTexto(alvo, "dois", Precondicao.NaoExiste) }
        assertEquals("editado no PC", disco.lerTexto(alvo))
        assertEquals(listOf("bolo.md"), nomes())
    }

    @Test fun `detecta edicao externa feita durante a escrita`() {
        val hash = escrita.gravarTexto(alvo, "um", Precondicao.NaoExiste)
        assertFailsWith<MudouForaDoApp> {
            escrita.gravar(alvo, Precondicao.SemMudancaDesde(hash)) {
                it.write(1)
                File(raiz, alvo.texto).writeText("editado no PC")
            }
        }
        assertEquals("editado no PC", disco.lerTexto(alvo))
        assertEquals(listOf("bolo.md"), nomes())
    }

    /** Simula a morte do processo em cada operação que altera o disco. */
    @Test fun `em qualquer interrupcao sobra o antigo ou o novo inteiro`() {
        var passo = 1
        while (true) {
            File(raiz, "notas").deleteRecursively()
            val hash = escrita.gravarTexto(alvo, "antigo", Precondicao.NaoExiste)
            val falho = MorreNoPasso(disco, passo)
            runCatching { EscritaAtomica(falho).gravarTexto(alvo, "novo", Precondicao.SemMudancaDesde(hash)) }
            if (!falho.morto) break

            escrita.recuperar(alvo)
            assertEquals(listOf("bolo.md"), nomes(), "passo $passo")
            val conteudo = disco.lerTexto(alvo)
            assertEquals(true, conteudo == "antigo" || conteudo == "novo", "passo $passo: $conteudo")
            passo++
        }
        assertEquals(5, passo, "criar, renomear, renomear e excluir deveriam ter sido interrompidos")
    }

    @Test fun `gravacao que nao confere e descartada e mantem o original`() {
        val hash = escrita.gravarTexto(alvo, "antigo", Precondicao.NaoExiste)
        val corrompe = object : OperacoesArquivo by disco {
            override fun criar(caminho: Caminho, escrever: (OutputStream) -> Unit) {
                disco.criar(caminho, escrever)
                File(raiz, caminho.texto).appendText("lixo")
            }
        }
        assertFailsWith<GravacaoNaoConfere> {
            EscritaAtomica(corrompe).gravarTexto(alvo, "novo", Precondicao.SemMudancaDesde(hash))
        }
        assertEquals("antigo", disco.lerTexto(alvo))
        assertEquals(listOf("bolo.md"), nomes())
    }

    @Test fun `estado duvidoso e preservado`() {
        val novo = alvo.irmao("bolo.md" + EscritaAtomica.SUFIXO_NOVO)
        semear(novo, "talvez pela metade")
        assertEquals(mapOf(alvo to ResultadoRecuperacao.REQUER_ATENCAO), escrita.recuperarPasta(alvo.pai))
        assertNotNull(disco.info(novo))
        assertNull(disco.info(alvo))
        assertFailsWith<IOException> { escrita.gravarTexto(alvo, "x", Precondicao.NaoExiste) }
    }

    @Test fun `tmp do usuario nao e tocado`() {
        val doUsuario = Caminho.de("notas/planilha.tmp")
        semear(doUsuario, "meu")
        assertEquals(emptyMap(), escrita.recuperarPasta(alvo.pai))
        assertEquals("meu", disco.lerTexto(doUsuario))
    }

    @Test fun `caminho nao sai da raiz`() {
        assertFailsWith<IllegalArgumentException> { Caminho.de("notas/../../fora") }
        assertEquals("a/b", Caminho.de("/a//b/").texto)
    }

    @Test fun `garantir estrutura nao mexe no que existe`() {
        semear(Caminho.de("notas/velha.md"), "oi")
        repeat(2) { Estrutura.garantir(disco) }
        assertEquals("oi", disco.lerTexto(Caminho.de("notas/velha.md")))
        assertEquals(
            listOf(".nomedia", "_sistema", "caixa-de-entrada", "itens", "lixeira", "notas"),
            disco.listar(Caminho.RAIZ).map { it.caminho.nome },
        )
        assertEquals(0L, disco.info(Estrutura.FORA_DA_GALERIA)!!.tamanho)
    }

    @Test fun `armazenamento que recusa o nomedia nao impede o uso`() {
        val recusa = object : OperacoesArquivo by disco {
            override fun criar(caminho: Caminho, escrever: (OutputStream) -> Unit) = throw IOException("nome recusado")
        }
        Estrutura.garantir(recusa)
        assertEquals(true, disco.info(Estrutura.NOTAS)?.ehPasta)
    }
}

private class MorreNoPasso(private val real: OperacoesArquivo, private val passo: Int) : OperacoesArquivo by real {
    private var feitos = 0
    var morto = false
        private set

    private fun contar() {
        if (morto || ++feitos == passo) {
            morto = true
            throw IOException("processo morto")
        }
    }

    override fun criar(caminho: Caminho, escrever: (OutputStream) -> Unit) {
        if (!morto && feitos + 1 == passo) real.criar(caminho) { it.write("no".toByteArray()) } // pela metade
        contar()
        real.criar(caminho, escrever)
    }

    override fun renomear(caminho: Caminho, novoNome: String) { contar(); real.renomear(caminho, novoNome) }
    override fun excluirArquivo(caminho: Caminho) { contar(); real.excluirArquivo(caminho) }
}
