package com.experimentoslcs.wikilocal.editorreader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.experimentoslcs.wikilocal.indexgraph.Tempos
import com.experimentoslcs.wikilocal.indexgraph.dobrar

/** [leitura] muda o que a leitura recebe, para mostrar o que só acontece no modo cozinha. */
internal class Exemplo(val nome: String, val digitado: String, val dica: String? = null, val leitura: (String) -> String = { it })
internal class Grupo(val nome: String, val exemplos: List<Exemplo>)

/** Só entra aqui o que a leitura do app mostra de verdade. */
internal val COLINHA = listOf(
    Grupo("Texto", listOf(
        Exemplo("Negrito", "Isto é **importante**", "Se o negrito termina em dois-pontos ou outra pontuação, deixe um espaço depois dele: **Nota:** texto."),
        Exemplo("Itálico", "Isto é *suave*"),
        Exemplo("Negrito e itálico", "Isto é ***muito importante***"),
        Exemplo("Tachado", "Custa ~~50~~ 40 reais"),
        Exemplo("Juntar efeitos", "~~**cancelado**~~ e **[[itm_exemplo|Bolo de fubá]]**", "Um efeito pode ficar dentro do outro, em volta de links também."),
        Exemplo("Código na linha", "Use o comando `git status`"),
        Exemplo("Código que contém crase", "Digite ``a`b``", "Cerque com duas crases."),
        Exemplo("Parágrafos", "Primeira linha\nlinha seguinte\n\nOutro parágrafo", "Um Enter muda de linha. Dois separam parágrafos."),
        Exemplo("Linha em branco extra", "Primeiro parágrafo\n\n&nbsp;\n\nSegundo parágrafo", "Deixe o código sozinho na linha, com uma linha vazia antes e outra depois."),
        Exemplo("Recuo na primeira linha", "&emsp;Era uma vez uma casa no alto da serra."),
        Exemplo("Símbolos", "25 m&sup2;, H&#8322;O, &frac12; xícara, 180 &deg;C, sal &rarr; pimenta"),
        Exemplo("Cor", "Parede em #2D9E44 e rodapé em #FFF", "Escreva o código da cor, com 6 dígitos ou 3. O de 3 precisa de uma letra, então #123 fica como texto. Na nota, toque na cor para copiar."),
        Exemplo("Cor em RGB, HSL ou CMYK", "Porta rgb(45, 158, 68)\nTeto hsl(214, 82%, 51%)\nCapa cmyk(72%, 0%, 57%, 38%)", "Os parênteses são obrigatórios. Também valem hsv, hwb, lab, lch, oklab e oklch. A cor do CMYK é aproximada, porque depende da impressão."),
        Exemplo("Mostrar o símbolo", "\\*sem itálico\\* e 1\\. sem lista. Um link se escreve com `[[ ]]`.", "A barra invertida desliga o efeito do símbolo. Para os colchetes duplos ela não serve: ponha entre crases."),
        Exemplo("Comentário que some na leitura", "Este texto aparece.\n\n[//]: # (conferir a data depois)", "Deixe uma linha vazia antes e não use parênteses dentro do comentário."),
    )),
    Grupo("Títulos", listOf(
        Exemplo("Seis níveis", "# Título 1\n## Título 2\n### Título 3\n#### Título 4\n##### Título 5\n###### Título 6",
            "Deixe um espaço depois do #. Os títulos formam o sumário. Na leitura, o 5 e o 6 têm o mesmo tamanho."),
    )),
    Grupo("Listas", listOf(
        Exemplo("Com marcadores", "- arroz\n- feijão\n    - carioca\n    - preto", "Quatro espaços criam um nível abaixo."),
        Exemplo("Numerada", "1. Misturar\n2. Assar\n3. Servir"),
        Exemplo("Numerada com marcadores dentro", "1. Separar\n    - ovos\n    - leite\n2. Misturar", "Use quatro espaços. Com dois, a lista se quebra."),
        Exemplo("Começar em outro número", "5. Assar\n6. Servir", "Quando não começa do 1, a lista precisa de uma linha vazia antes."),
        Exemplo("Recomeçar a numeração", "1. Bater a massa\n2. Assar\n\n1) Ferver a calda\n2) Cobrir", "Deixe uma linha vazia e troque o ponto por parêntese."),
        Exemplo("Mais conteúdo dentro do item", "1. Misturar\n\n    Mexa até ficar liso.\n\n    > Sem bater demais.\n\n2. Assar",
            "Deixe uma linha vazia e comece com quatro espaços. Serve para parágrafo, foto, citação e bloco de código."),
        Exemplo("Checklist", "- [ ] comprar leite\n- [x] pagar a conta", "Na leitura, toque na caixa para marcar."),
        Exemplo("Subtarefas", "- [ ] arrumar a mala\n    - [x] roupas\n    - [ ] remédios"),
    )),
    Grupo("Links", listOf(
        Exemplo("Outra nota", "Veja [[itm_exemplo|Bolo de fubá]]", "Digite [[ e escolha a nota. O app preenche o código."),
        Exemplo("Outra nota em cartão", "[[itm_exemplo|Bolo de fubá]]", "O link vira cartão quando está sozinho no parágrafo."),
        Exemplo("Seção de uma nota", "Veja [[itm_exemplo|Bolo de fubá#sec=preparo]]", "Depois de escolher a nota, escolha a seção."),
        Exemplo("Página de PDF ou minuto de vídeo", "Veja [[att_exemplo1|Manual#pag=12]] e [[att_exemplo2|Vídeo#t=01m10s]]",
            "Serve também para áudio. O botão de copiar link, no leitor de PDF e no tocador, já monta o código."),
        Exemplo("Arquivo da pasta da nota", "[Manual, página 12](manual.pdf#pag=12) e [vídeo](<meu video.mp4>)", "Se o nome tem espaço, ponha entre < e >."),
        Exemplo("Página da internet", "[Wikipédia](https://pt.wikipedia.org)"),
        Exemplo("Endereço solto", "https://pt.wikipedia.org\nwww.wikipedia.org\nnome@exemplo.com"),
        Exemplo("E-mail, telefone e mapa", "[Escrever](mailto:nome@exemplo.com), [ligar](tel:+551100000000) e [ver no mapa](geo:0,0?q=Ouro+Preto)",
            "No endereço do mapa, use + no lugar dos espaços."),
        Exemplo("Endereço usado várias vezes", "O [bolo][site] e a [calda][site] vêm do mesmo lugar.\n\n[site]: https://exemplo.com", "A linha com o endereço não aparece na leitura."),
        Exemplo("Nota de rodapé", "A receita é antiga[^1]. A calda é nova[^calda].\n\n[^1]: Do caderno da família.\n\n[^calda]: De uma revista.",
            "Pode ser número ou nome. O texto aparece no lugar em que foi escrito."),
    )),
    Grupo("Botões", listOf(
        Exemplo("Botão de copiar", "&bcopiar; casa2026 | Senha do Wi-Fi", "Depois da barra vem o nome do botão. Sem nome, ele mostra o próprio texto."),
        Exemplo("Botão de link", "&blink; pt.wikipedia.org | Abrir a Wikipédia", "Abre uma página da internet."),
        Exemplo("Botão de nota", "&bnota; [[itm_exemplo|Bolo de fubá]] | Ver a receita", "O botão Botão, na barra do editor, mostra a lista de notas e preenche o código."),
        Exemplo("Botões lado a lado", "&bcopiar; casa2026 | Wi-Fi\n&bcopiar; 1234 | Portão",
            "Cada botão fica sozinho em uma linha. Em linhas seguidas, aparecem lado a lado; com uma linha vazia no meio, um embaixo do outro. São marcas só deste app: em outros programas, aparecem escritas."),
    )),
    Grupo("Blocos", listOf(
        Exemplo("Citação", "> Quem tem pressa come cru.\n>\n> > Citação dentro de outra."),
        Exemplo("Citação com lista e autor", "> Para um bom café:\n>\n> - água quente\n> - pó fresco\n>\n> *Dona Maria*", "Um > sozinho separa as partes."),
        Exemplo("Bloco de código", "```kotlin\nval ovos = 3\nprintln(ovos)\n```", "O nome da linguagem é opcional. É só uma etiqueta e não colore o código."),
        Exemplo("Mostrar ``` dentro de um bloco", "````\n```\nval ovos = 3\n```\n````", "Cerque com quatro crases."),
        Exemplo("Tabela", "| Item | Qtd. | Preço |\n| :--- | :---: | ---: |\n| Leite | 2 | 5,00 |\n| Ovos | 12 | 14,00 |",
            "Os dois-pontos alinham a coluna à esquerda, ao centro ou à direita."),
        Exemplo("Dentro da tabela", "| Item | Observação |\n| --- | --- |\n| **Leite** | integral<br>ou desnatado |\n| Medida | 1 \\| 2 xícaras |\n| Receita | [[itm_exemplo|Bolo de fubá]] |",
            "<br> muda de linha e \\| mostra a barra. Negrito e links funcionam."),
        Exemplo("Linha horizontal", "Antes\n\n---\n\nDepois", "Deixe uma linha em branco antes. Sem ela, o texto de cima vira título."),
        Exemplo("Novo cartão", "Antes de sair\n\n&nc;\n\nDia 1", "Sozinho na linha, começa outro cartão na leitura. É uma marca só deste app: em outros programas, ela aparece escrita."),
        Exemplo("Cartão que abre e fecha", "## Dia 1\n&fca;\n\nChegada às 14h.\n\n&nc;\n\n## Dia 2\n&fcf;\n\nMercado cedo.",
            "O código fica sozinho na linha, em qualquer lugar do cartão, e dá a ele uma seta. Com &fca; o cartão está aberto; com &fcf; está fechado e mostra só a primeira linha. Tocar na seta troca um pelo outro no texto. Também é uma marca só deste app."),
        Exemplo("Imagem", "![Descrição da foto](foto.jpg)",
            "O arquivo fica na pasta da nota ou em uma subpasta dela. A foto aparece abaixo do parágrafo. Não aparece dentro de tabela ou título, e as da internet não abrem."),
        Exemplo("Foto com legenda", "![Bolo pronto](<fotos/meu bolo.jpg>)\n\n*O bolo do domingo*", "A legenda é um parágrafo em itálico logo abaixo. Se o nome tem espaço, ponha entre < e >."),
    )),
    Grupo("Receitas", listOf(
        Exemplo("Quantidades que mudam com as porções", "## Ingredientes\n- 2 ovos\n- 1/2 xícara de leite",
            "Escreva a lista sob o título Ingredientes, em uma nota do tipo Receita com as porções preenchidas."),
        Exemplo("Temporizador no modo cozinha", "Asse por 30 minutos e deixe esfriar por 1 h 20 min.", "No modo cozinha, os tempos ficam sublinhados. Toque em um para ligar o Relógio.", Tempos::marcar),
    )),
    Grupo("Outros jeitos", listOf(
        Exemplo("Outros símbolos que o app entende",
            "__negrito__, _itálico_ e ~tachado~\n\n* item com asterisco\n\n+ item com mais\n\nTítulo com iguais\n===\n\n~~~\nbloco de código\n~~~\n\n***"),
    )),
)

/** Os grupos só com os exemplos que têm todas as palavras, sem ligar para acentos. O nome do grupo também conta. */
internal fun procurarNaColinha(texto: String): List<Grupo> {
    val palavras = dobrar(texto).split(' ').filter { it.isNotBlank() }
    return COLINHA.map { grupo ->
        Grupo(grupo.nome, grupo.exemplos.filter { e ->
            val alvo = dobrar(listOfNotNull(grupo.nome, e.nome, e.digitado, e.dica).joinToString("\n"))
            palavras.all { it in alvo }
        })
    }.filter { it.exemplos.isNotEmpty() }
}

@Composable
internal fun PainelColinha(fechar: () -> Unit) = PainelComLista("Colinha de Markdown", "Fechar", fechar) {
    val cores = MaterialTheme.colorScheme
    val acoes = remember(cores) {
        val imagem = imagemDeExemplo(cores.primaryContainer, cores.primary)
        AcoesLeitura(existe = { true }, abrirLink = {}, alternarTarefa = null, imagem = { imagem })
    }
    // O teclado aberto pela nota cobriria metade da colinha. Ao fechá-la, o editor pede o foco de volta.
    val foco = LocalFocusManager.current
    val teclado = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        foco.clearFocus()
        teclado?.hide()
    }
    var procura by rememberSaveable { mutableStateOf("") }
    val grupos = remember(procura) { procurarNaColinha(procura) }
    CampoDeProcura(
        procura, { procura = it }, "Buscar na colinha", Modifier.padding(bottom = 8.dp),
        fim = if (procura.isEmpty()) null else { { BotaoIcone({ procura = "" }) { Icon(painterResource(R.drawable.ed_close), "Limpar") } } },
    )
    if (grupos.isEmpty()) Text("Nenhum exemplo encontrado.", Modifier.padding(top = 16.dp))
    // Cada busca começa do alto.
    key(procura) {
        LazyColumn(contentPadding = PaddingValues(bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            grupos.forEach { grupo ->
                item { Text(grupo.nome, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized) }
                items(grupo.exemplos) { CartaoExemplo(it, acoes) }
            }
        }
    }
}

@Composable
private fun CartaoExemplo(exemplo: Exemplo, acoes: AcoesLeitura) = Card(
    Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val rotulo = MaterialTheme.typography.labelLarge
        val suave = MaterialTheme.colorScheme.onSurfaceVariant
        Text(exemplo.nome, style = MaterialTheme.typography.titleMedium)
        Text("Você digita", style = rotulo, color = suave)
        Text(
            exemplo.digitado,
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp),
            style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace,
        )
        Text("Fica assim", style = rotulo, color = suave)
        TrechoLido(remember(exemplo) { exemplo.leitura(exemplo.digitado) }, acoes)
        exemplo.dica?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = suave) }
    }
}

private fun imagemDeExemplo(fundo: Color, sol: Color): ImageBitmap = ImageBitmap(600, 200).also {
    val tela = Canvas(it)
    tela.drawRect(0f, 0f, 600f, 200f, Paint().apply { color = fundo })
    tela.drawCircle(androidx.compose.ui.geometry.Offset(300f, 110f), 56f, Paint().apply { color = sol })
}
