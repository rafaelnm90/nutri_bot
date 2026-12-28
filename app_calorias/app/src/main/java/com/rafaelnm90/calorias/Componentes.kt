package com.rafaelnm90.calorias

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Peças usadas por várias telas: formato de números e datas em português,
 * o cartão branco, os diálogos de espera e de erro, o campo numérico, a foto
 * reduzida para a IA e a tabela TACO carregada uma vez.
 */

/** Atenção sem ser erro: peso cru ou em pó, açúcar sem dado, jejum esquecido. */
val COR_AVISO = Color(0xFF9A5B00)

/** Meta alcançada ou dentro do limite. */
val COR_OK = Color(0xFF1B7F5C)

val PT_BR: Locale = Locale.forLanguageTag("pt-BR")

/** 1886.4 -> "1.886" */
fun inteiro(v: Double): String = "%,d".format(PT_BR, v.roundToInt())

/** 82.0 -> "82,0" */
fun umaCasa(v: Double): String = "%.1f".format(PT_BR, v)

/** 0.05 -> "0,05" */
fun duasCasas(v: Double): String = "%.2f".format(PT_BR, v)

/** Para preencher um campo: 150.0 -> "150", 82.5 -> "82,5". */
fun paraCampo(v: Double): String =
    if (v == Math.floor(v)) v.toLong().toString() else "%.1f".format(PT_BR, v)

/** Lê o que a pessoa digitou, aceitando vírgula ou ponto. */
fun lerNumero(texto: String): Double? {
    val t = texto.trim()
    // "1.000" e "1.250,5" têm ponto de milhar; "1.5" (teclado sem vírgula) é decimal.
    val semMilhar = if (MILHAR.matches(t)) t.replace(".", "") else t
    return semMilhar.replace(",", ".").toDoubleOrNull()
}

private val MILHAR = Regex("""[1-9]\d{0,2}(\.\d{3})+(,\d*)?""")

/** Inteiro digitado: "1.800" e "1800" valem 1800 (em pt-BR o ponto separa milhar). */
fun lerInteiro(texto: String): Int? = texto.substringBefore(',').filter { it.isDigit() }.toIntOrNull()

fun hoje(): String = LocalDate.now().toString()

private val FORMATO_DIA = DateTimeFormatter.ofPattern("EEE, dd/MM", PT_BR)

fun tituloDoDia(dia: String): String {
    val data = LocalDate.parse(dia)
    val hoje = LocalDate.now()
    return when (data) {
        hoje -> "Hoje"
        hoje.minusDays(1) -> "Ontem"
        else -> data.format(FORMATO_DIA).replaceFirstChar { it.uppercase() }
    }
}

/** "12 h 05 min" */
fun duracao(ms: Long): String {
    val minutos = max(0L, ms / 60_000)
    return "%d h %02d min".format(minutos / 60, minutos % 60)
}

/** Bebida aparece em ml; o resto, em g. */
fun unidade(a: Alimento): String = if (a.pedeAgua || Bebidas.ehBebida(a.nome)) "ml" else "g"

@Composable
fun Cartao(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), content = conteudo)
    }
}

/**
 * Uma opção de escolha única, cada uma no seu quadro: com várias em sequência e textos de várias
 * linhas, é o quadro que diz qual bolinha é de qual texto. O quadro todo escolhe.
 */
@Composable
fun Opcao(titulo: String, marcada: Boolean, detalhe: String = "", aoEscolher: () -> Unit) {
    val cores = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(forma)
            .background(if (marcada) cores.primaryContainer.copy(alpha = 0.4f) else cores.surfaceContainerHigh)
            .border(if (marcada) 2.dp else 1.dp, if (marcada) cores.primary else cores.surfaceVariant, forma)
            .selectable(selected = marcada, role = Role.RadioButton, onClick = aoEscolher)
            .padding(12.dp),
    ) {
        // Sem clique próprio: quem responde ao toque (e ao leitor de tela) é o quadro.
        RadioButton(selected = marcada, onClick = null, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, fontWeight = if (detalhe.isEmpty()) null else FontWeight.Bold)
            if (detalhe.isNotEmpty()) {
                Text(detalhe, style = MaterialTheme.typography.bodySmall, color = cores.onSurfaceVariant)
            }
        }
    }
}

/** [aoCancelar] nulo: o que se espera não pode ser interrompido (a cópia de segurança). */
@Composable
fun Esperando(mensagem: String, aoCancelar: (() -> Unit)? = null) {
    // O voltar do celular também cancela; um toque fora, não.
    Dialog(
        onDismissRequest = { aoCancelar?.invoke() },
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                    Text(mensagem)
                }
                if (aoCancelar != null) {
                    TextButton(onClick = aoCancelar, modifier = Modifier.align(Alignment.End)) { Text("Cancelar") }
                } else {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
fun Aviso(mensagem: String, aoTentarDeNovo: (() -> Unit)? = null, aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        confirmButton = {
            if (aoTentarDeNovo == null) {
                TextButton(onClick = aoFechar) { Text("OK") }
            } else {
                TextButton(onClick = {
                    aoFechar()
                    aoTentarDeNovo()
                }) { Text("Tentar de novo") }
            }
        },
        dismissButton = if (aoTentarDeNovo == null) {
            null
        } else {
            { TextButton(onClick = aoFechar) { Text("Fechar") } }
        },
        text = { Text(mensagem) },
        // Com o pedido guardado (a foto ou o texto), um toque fora não pode jogá-lo fora.
        properties = DialogProperties(dismissOnClickOutside = aoTentarDeNovo == null),
    )
}

/** Um pedido à internet que falhou, com o jeito de pedir de novo. */
class PedidoQueFalhou(val mensagem: String, val repetir: () -> Unit)

/**
 * Os pedidos à internet de uma tela, um por vez: a espera com "Cancelar" e, na falha,
 * o "Tentar de novo" do mesmo pedido (a foto ou o texto não se perdem).
 */
class Pedidos(private val escopo: CoroutineScope) {
    var esperando by mutableStateOf<String?>(null)
        private set
    var falha by mutableStateOf<PedidoQueFalhou?>(null)
    private var atual: Job? = null

    fun fazer(mensagem: String, bloco: suspend () -> Unit) {
        atual?.cancel()
        falha = null
        esperando = mensagem
        atual = escopo.launch {
            try {
                val motivo = falhaDoPedido(bloco)
                if (motivo != null) falha = PedidoQueFalhou(motivo) { fazer(mensagem, bloco) }
            } finally {
                // Cancelado ou trocado por outro pedido, a espera na tela já não é deste.
                if (atual === coroutineContext[Job]) esperando = null
            }
        }
    }

    fun cancelar() {
        atual?.cancel()
        atual = null
        esperando = null
    }
}

@Composable
fun rememberPedidos(): Pedidos {
    val escopo = rememberCoroutineScope()
    return remember { Pedidos(escopo) }
}

/** A espera e o aviso de falha dos [pedidos] da tela. */
@Composable
fun JanelasDosPedidos(pedidos: Pedidos) {
    pedidos.esperando?.let { Esperando(it) { pedidos.cancelar() } }
    pedidos.falha?.let { f -> Aviso(f.mensagem, aoTentarDeNovo = f.repetir) { pedidos.falha = null } }
}

/** Texto da IA (sugestão, rótulo, relatório) num diálogo com rolagem. */
@Composable
fun TextoDaIa(titulo: String, texto: String, aoFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = aoFechar,
        // Um toque fora jogaria fora a resposta da IA: só o Fechar ou o voltar.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(titulo) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // A IA às vezes ainda manda negrito do markdown: tira os asteriscos.
                Text(texto.replace("**", "").replace("*", "").replace("#", ""))
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
    )
}

@Composable
fun CampoNumero(
    valor: String,
    aoMudar: (String) -> Unit,
    rotulo: String,
    modifier: Modifier = Modifier,
    sufixo: String? = null,
    ajuda: String? = null,
    erro: String? = null,
) {
    val embaixo = erro ?: ajuda
    OutlinedTextField(
        value = valor,
        onValueChange = { novo -> aoMudar(soNumero(novo)) },
        label = { Text(rotulo) },
        suffix = if (sufixo != null) {
            { Text(sufixo) }
        } else {
            null
        },
        supportingText = if (embaixo != null) {
            { Text(embaixo) }
        } else {
            null
        },
        isError = erro != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * O foco do campo de um diálogo: quando a janela dele aparece, o campo é focado e o teclado abre.
 * Chamar dentro do conteúdo do diálogo, onde a janela é a do próprio diálogo.
 */
@Composable
fun rememberFocoAoAbrir(): FocusRequester {
    val foco = remember { FocusRequester() }
    val janela = LocalWindowInfo.current
    LaunchedEffect(Unit) {
        // O teclado só abre depois que a janela do diálogo recebe o foco.
        snapshotFlow { janela.isWindowFocused }.first { it }
        foco.requestFocus()
    }
    return foco
}

/**
 * A quantidade já aberta no teclado e com o valor todo selecionado: é só digitar o número,
 * sem apagar o que veio sugerido.
 */
@Composable
fun CampoQuantidade(valor: String, aoMudar: (String) -> Unit, sufixo: String, ajuda: String? = null) {
    var campo by remember { mutableStateOf(TextFieldValue(valor, TextRange(0, valor.length))) }
    // Quem muda o número de fora (a medida caseira) manda: o campo acompanha, todo selecionado,
    // para o que se digitar substituir o número em vez de emendar nele.
    val mostrado = if (campo.text == valor) campo else TextFieldValue(valor, TextRange(0, valor.length))
    SideEffect { campo = mostrado }
    val foco = rememberFocoAoAbrir()
    OutlinedTextField(
        value = mostrado,
        onValueChange = { novo ->
            campo = novo.copy(text = soNumero(novo.text))
            aoMudar(campo.text)
        },
        label = { Text("Quantidade") },
        suffix = { Text(sufixo) },
        supportingText = if (ajuda != null) {
            { Text(ajuda) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(foco),
    )
}

/**
 * As medidas caseiras do alimento: um toque marca uma, e o − e o + ajustam de meia em meia. O
 * teclado se fecha para o botão de adicionar ficar à vista.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedidasCaseiras(medidas: List<Medida>, marcada: Porcoes?, sufixo: String, aoMarcar: (Porcoes) -> Unit) {
    if (medidas.isEmpty()) return
    val teclado = LocalSoftwareKeyboardController.current
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            medidas.forEach { m ->
                FilterChip(
                    selected = marcada?.medida == m,
                    onClick = {
                        teclado?.hide()
                        aoMarcar(marcada?.takeIf { it.medida == m } ?: Porcoes(m, 1.0))
                    },
                    label = { Text("${m.nome} · ${paraCampo(m.gramas)} $sufixo") },
                )
            }
        }
        if (marcada != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { aoMarcar(Medidas.menos(marcada)) },
                    enabled = Medidas.menos(marcada) != marcada,
                    modifier = Modifier.semantics { contentDescription = "Menos meia medida" },
                ) { Text("−", style = MaterialTheme.typography.titleLarge) }
                // Com o peso, o nome comprido quebra a linha em vez de empurrar o + para fora.
                Text(Medidas.descrever(marcada), Modifier.weight(1f, fill = false), fontWeight = FontWeight.Bold)
                TextButton(
                    onClick = { aoMarcar(Medidas.mais(marcada)) },
                    modifier = Modifier.semantics { contentDescription = "Mais meia medida" },
                ) { Text("+", style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

/** As gramas na lista da IA: ao tocar, o número todo já fica selecionado. */
@Composable
fun CampoGramas(valor: String, aoMudar: (String) -> Unit, sufixo: String, modifier: Modifier = Modifier) {
    var campo by remember { mutableStateOf(TextFieldValue(valor)) }
    var focado by remember { mutableStateOf(false) }
    // Quem muda o número de fora (a balança) manda: sem isto, o campo seguiria mostrando o antigo.
    val mostrado = if (campo.text == valor) campo else TextFieldValue(valor, TextRange(0, valor.length))
    SideEffect { campo = mostrado }
    LaunchedEffect(focado) {
        if (focado) {
            // O toque põe o cursor depois de focar: a seleção vem logo em seguida.
            delay(50)
            campo = campo.copy(selection = TextRange(0, campo.text.length))
        }
    }
    OutlinedTextField(
        value = mostrado,
        onValueChange = { novo ->
            campo = novo.copy(text = soNumero(novo.text))
            aoMudar(campo.text)
        },
        suffix = { Text(sufixo) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.onFocusChanged { focado = it.isFocused },
    )
}

private fun soNumero(texto: String): String = texto.filter { it.isDigit() || it == ',' || it == '.' }

object Imagens {
    /** A foto em JPEG com no máximo 1280 px no lado maior: chega rápido ao Gemini e basta para ele. */
    fun jpegReduzido(contexto: Context, uri: Uri, ladoMax: Int = 1280): ByteArray {
        val resolver = contexto.contentResolver
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, medidas) }
        var amostra = 1
        while (max(medidas.outWidth, medidas.outHeight) / (amostra * 2) >= ladoMax) amostra *= 2
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = amostra })
        } ?: throw ErroParaMostrar("Não deu para abrir a foto.")
        // O BitmapFactory ignora a orientação da foto, e o JPEG novo perde a marca.
        val orientacao = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val (graus, espelhar) = Gemini.orientacaoExif(orientacao)
        val escala = min(1.0, ladoMax.toDouble() / max(bitmap.width, bitmap.height)).toFloat()
        val matriz = Matrix().apply {
            setRotate(graus.toFloat())
            if (espelhar) postScale(-1f, 1f)
            postScale(escala, escala)
        }
        val final = if (matriz.isIdentity) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matriz, true)
        }
        return ByteArrayOutputStream().use { saida ->
            final.compress(Bitmap.CompressFormat.JPEG, 85, saida)
            saida.toByteArray()
        }
    }
}

object MedidasNoApp {
    @Volatile
    private var mapa: Map<String, List<Medida>>? = null

    /** As medidas caseiras do assets/medidas.json, por nome do alimento, lidas uma vez. */
    fun de(contexto: Context): Map<String, List<Medida>> =
        mapa ?: synchronized(this) {
            mapa ?: carregar(contexto).also { mapa = it }
        }

    private fun carregar(contexto: Context): Map<String, List<Medida>> =
        try {
            Medidas.ler(contexto.assets.open("medidas.json").bufferedReader().use { it.readText() })
        } catch (e: FileNotFoundException) {
            emptyMap()
        }
}

object TacoNoApp {
    @Volatile
    private var lista: List<Alimento>? = null

    /** A tabela TACO do assets/taco.json, lida uma vez. Vazia se o arquivo ainda não existe. */
    fun de(contexto: Context): List<Alimento> =
        lista ?: synchronized(this) {
            lista ?: carregar(contexto).also { lista = it }
        }

    private fun carregar(contexto: Context): List<Alimento> =
        try {
            Taco.ler(contexto.assets.open("taco.json").bufferedReader().use { it.readText() })
        } catch (e: FileNotFoundException) {
            emptyList()
        }
}
