package com.rafaelnm90.calorias

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min

/*
 * A aba Peso: o peso, a média de 7 dias e a meta (sem meta, o botão que leva a Ajustes),
 * o registro de um peso (de hoje ou de um dia passado), o resumo da semana, o gráfico e o
 * histórico. Registrar o peso mais recente também atualiza o perfil, e com ele a meta de
 * calorias.
 */

private val DATA_CURTA = DateTimeFormatter.ofPattern("dd/MM/yy")

/**
 * [aoAbrirAjustes] abre a aba Ajustes, onde se define o peso meta. [hojeTexto] muda quando o
 * app volta num dia novo, para a tela não ficar no dia anterior.
 */
@Composable
fun PesoTela(aoAbrirAjustes: () -> Unit, hojeTexto: String = hoje()) {
    val contexto = LocalContext.current
    val banco = remember { Banco.de(contexto) }
    val ajustes = remember { Ajustes.de(contexto) }
    val versao by banco.versao.collectAsStateWithLifecycle()
    val perfil by ajustes.perfil.collectAsStateWithLifecycle()
    val jornadaAjustes = remember { JornadaAjustes.de(contexto) }
    val jornada by jornadaAjustes.salva.collectAsStateWithLifecycle()
    val pesos = remember(versao) { banco.pesos() }
    val hojeData = LocalDate.parse(hojeTexto)
    val metaDeHoje = Calculos.metaKcal(perfil, hojeData.year)
    val resumo = remember(versao, perfil, hojeTexto) {
        val de = hojeData.minusDays(7).toString()
        val ate = hojeData.minusDays(1).toString()
        semana(banco.registrosEntre(de, ate), banco.metasEntre(de, ate), metaDeHoje, pesos, hojeData)
    }
    val movimento = remember(versao, hojeTexto) {
        movimentoDaSemana(banco.exerciciosEntre(hojeData.minusDays(6).toString(), hojeData.toString()), hojeData)
    }
    var texto by rememberSaveable { mutableStateOf("") }
    // Nulo = hoje, para a tela aberta de um dia para o outro não gravar no dia anterior.
    var diaEscolhido by rememberSaveable { mutableStateOf<String?>(null) }
    val diaDoPeso = diaEscolhido ?: hoje()
    var aviso by remember { mutableStateOf<String?>(null) }
    var apagando by remember { mutableStateOf<String?>(null) }

    val atual = pesos.lastOrNull()?.second ?: perfil.pesoKg
    val media = Balanca.media(pesos, hojeData)
    val meta = perfil.pesoMetaKg

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Peso", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Cartao {
                // Alinhados por baixo: os rótulos ficam na mesma linha com o botão, que é mais alto.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Valor(if (atual > 0) "${umaCasa(atual)} kg" else "—", "Último")
                    Valor(media?.let { "${umaCasa(it)} kg" } ?: "—", "Média 7 dias")
                    if (meta > 0) Valor("${umaCasa(meta)} kg", "Meta") else DefinirMeta(aoAbrirAjustes)
                }
                // Pela média: um dia sozinho sobe e desce com água e sal.
                val base = media ?: atual
                if (meta > 0 && base > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        Balanca.textoDaMeta(perfil.objetivo, base, meta, pesos) { umaCasa(it) },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Balanca.desdeOComeco(pesos)?.let { mudou ->
                    Text(
                        "Desde ${LocalDate.parse(pesos.first().first).format(DATA_CURTA)} (média de 7 dias): " +
                            variacaoDoPeso(mudou, ::umaCasa),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        item {
            Cartao {
                Text("Registrar peso", fontWeight = FontWeight.Bold)
                val data = LocalDate.parse(diaDoPeso)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { diaEscolhido = data.minusDays(1).toString() }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Dia anterior do peso")
                    }
                    Text(tituloDoDia(diaDoPeso), Modifier.weight(1f), textAlign = TextAlign.Center)
                    IconButton(
                        onClick = { diaEscolhido = data.plusDays(1).toString().takeIf { it < hoje() } },
                        enabled = data < hojeData,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Dia seguinte do peso")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CampoNumero(texto, { texto = it }, "Peso", Modifier.weight(1f), sufixo = "kg")
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = {
                        val kg = lerNumero(texto)
                        if (kg == null || kg < 20 || kg > 400) {
                            aviso = "Digite o peso em quilos, por exemplo 81,5."
                        } else {
                            // O dia sai na hora do toque: com o app aberto desde ontem, o de agora.
                            val dia = diaEscolhido ?: hoje()
                            banco.salvarPeso(dia, kg)
                            if (Balanca.ehOMaisRecente(pesos, dia)) ajustes.salvar(perfil.copy(pesoKg = kg))
                            texto = ""
                            diaEscolhido = null
                        }
                    }) { Text("Salvar") }
                }
                pesos.firstOrNull { it.first == diaDoPeso }?.let {
                    Text(
                        "Já há ${umaCasa(it.second)} kg nesse dia: salvar troca.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { CartaoDaSemana(resumo, movimento, metaDeHoje, jornada.montada && jornada.seguro) }
        if (pesos.size >= 2) {
            item {
                Cartao {
                    Text("Progresso", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Grafico(pesos, meta)
                }
            }
        }
        if (pesos.isNotEmpty()) {
            item { Text("Histórico", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(pesos.reversed()) { (dia, kg) ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(LocalDate.parse(dia).format(DATA_CURTA), Modifier.weight(1f))
                        Text("${umaCasa(kg)} kg", fontWeight = FontWeight.Bold)
                        IconButton(onClick = { apagando = dia }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Apagar")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }

    pesos.firstOrNull { it.first == apagando }?.let { (dia, kg) ->
        AlertDialog(
            onDismissRequest = { apagando = null },
            title = { Text("Apagar este peso?") },
            text = { Text("${LocalDate.parse(dia).format(DATA_CURTA)}: ${umaCasa(kg)} kg") },
            confirmButton = {
                TextButton(onClick = {
                    // O perfil acompanha o peso mais recente, que calcula as metas.
                    pesoDepoisDeApagar(pesos, dia)?.let { anterior -> ajustes.salvar(perfil.copy(pesoKg = anterior)) }
                    banco.apagarPeso(dia)
                    apagando = null
                }) { Text("Apagar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { apagando = null }) { Text("Cancelar") } },
        )
    }
    aviso?.let { Aviso(it) { aviso = null } }
}

@Composable
private fun Valor(valor: String, rotulo: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(valor, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(rotulo, style = MaterialTheme.typography.bodySmall)
    }
}

/** No lugar do peso meta que ainda não há: o toque leva a Ajustes, onde ele é digitado. */
@Composable
private fun DefinirMeta(aoTocar: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Margem curta dos lados: os três têm de caber na largura, mesmo com a letra grande.
        OutlinedButton(onClick = aoTocar, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Definir") }
        Text("Meta", style = MaterialTheme.typography.bodySmall)
    }
}

/** Os 7 dias até ontem: o comido contra a meta, a proteína, o peso e os exercícios. */
@Composable
private fun CartaoDaSemana(resumo: Semana, movimento: Movimento, metaDeHoje: Int, proteinaComTeto: Boolean) {
    var sobreOExercicio by rememberSaveable { mutableStateOf(false) }
    Cartao {
        Text("📅 Sua semana", fontWeight = FontWeight.Bold)
        // Um respiro entre as linhas: com a letra grande, algumas quebram em duas.
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            linhasDaSemana(resumo, metaDeHoje, proteinaComTeto, ::inteiro, ::umaCasa).forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            Text(textoDoMovimento(movimento), style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Pese-se ao menos 2 vezes por semana para o app conferir a meta com a balança.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { sobreOExercicio = !sobreOExercicio }, contentPadding = PaddingValues(0.dp)) {
            Text(if (sobreOExercicio) "Fechar ▴" else "Sobre a meta de exercício ▾")
        }
        if (sobreOExercicio) {
            Text(
                "A OMS indica, por semana, 2 dias de força e 150 minutos de caminhada ou outro aeróbico " +
                    "(o puxado, como corrida, conta em dobro).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * As pesagens, a linha da média de 7 dias e a meta tracejada, com os dias embaixo, o maior e o
 * menor peso à esquerda e o último ao lado do último ponto.
 */
@Composable
private fun Grafico(todos: List<Pair<String, Double>>, meta: Double) {
    val corLinha = MaterialTheme.colorScheme.primary
    val corPonto = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    val corMeta = MaterialTheme.colorScheme.tertiary
    // A média usa também as pesagens de antes das 90 mostradas.
    val medias = Balanca.tendencia(todos).takeLast(90)
    val pesos = todos.takeLast(90)
    val dias = pesos.map { LocalDate.parse(it.first).toEpochDay() }
    var menor = min(pesos.minOf { it.second }, medias.min())
    var maior = max(pesos.maxOf { it.second }, medias.max())
    if (meta > 0) {
        menor = min(menor, meta)
        maior = max(maior, meta)
    }
    // Folga em cima e embaixo para a linha não encostar na borda.
    val folga = max(0.5, (maior - menor) * 0.1)
    menor -= folga
    maior += folga

    // Os números dos lados são medidos antes, para o desenho deixar o lugar deles.
    val medidor = rememberTextMeasurer()
    val estiloDoLado = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val estiloDoUltimo = MaterialTheme.typography.labelMedium.copy(color = corLinha, fontWeight = FontWeight.Bold)
    val pesoMaior = pesos.maxOf { it.second }
    val pesoMenor = pesos.minOf { it.second }
    val textoMaior = medidor.measure(umaCasa(pesoMaior), estiloDoLado)
    // Com todos iguais, um número só.
    val textoMenor = if (umaCasa(pesoMenor) == umaCasa(pesoMaior)) null else medidor.measure(umaCasa(pesoMenor), estiloDoLado)
    val textoUltimo = medidor.measure("${umaCasa(pesos.last().second)} kg", estiloDoUltimo)

    val densidade = LocalDensity.current
    // Entre o número e o desenho: o raio do ponto e mais um pouco.
    val vao = with(densidade) { 8.dp.toPx() }
    val esquerda = max(textoMaior.size.width, textoMenor?.size?.width ?: 0) + vao
    val direita = textoUltimo.size.width + vao

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(180.dp),
    ) {
        val fim = size.width - direita
        fun y(kg: Double) = (size.height * (1 - (kg - menor) / (maior - menor))).toFloat()
        fun x(i: Int) = if (dias.last() == dias.first()) {
            (esquerda + fim) / 2
        } else {
            esquerda + (fim - esquerda) * (dias[i] - dias.first()) / (dias.last() - dias.first())
        }

        if (meta > 0) {
            drawLine(
                color = corMeta,
                start = Offset(esquerda, y(meta)),
                end = Offset(fim, y(meta)),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f)),
            )
        }
        for (i in 1 until medias.size) {
            drawLine(
                color = corLinha,
                start = Offset(x(i - 1), y(medias[i - 1])),
                end = Offset(x(i), y(medias[i])),
                strokeWidth = 2.dp.toPx(),
            )
        }
        // Por cima da linha, para a pesagem não sumir embaixo dela.
        pesos.forEachIndexed { i, (_, kg) ->
            drawCircle(corPonto, radius = 4.dp.toPx(), center = Offset(x(i), y(kg)))
        }

        // O maior e o menor peso à esquerda, cada um na sua altura.
        fun aEsquerda(texto: TextLayoutResult, alto: Float) =
            drawText(texto, topLeft = Offset(esquerda - vao - texto.size.width, alto))
        if (textoMenor == null) {
            aEsquerda(textoMaior, y(pesoMaior) - textoMaior.size.height / 2f)
        } else {
            val (doMaior, doMenor) =
                lugarDosPesos(y(pesoMaior), y(pesoMenor), textoMaior.size.height.toFloat(), size.height)
            aEsquerda(textoMaior, doMaior)
            aEsquerda(textoMenor, doMenor)
        }
        // O último peso ao lado do último ponto, sem sair do desenho.
        val alturaDoUltimo = textoUltimo.size.height
        val altoDoUltimo = (y(pesos.last().second) - alturaDoUltimo / 2f).coerceIn(0f, size.height - alturaDoUltimo)
        drawText(textoUltimo, topLeft = Offset(x(pesos.lastIndex) + vao, altoDoUltimo))
    }
    // As datas embaixo das pontas do desenho.
    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = with(densidade) { esquerda.toDp() },
                top = 4.dp,
                end = with(densidade) { direita.toDp() },
            ),
    ) {
        Text(
            LocalDate.parse(pesos.first().first).format(DATA_CURTA),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Text(LocalDate.parse(pesos.last().first).format(DATA_CURTA), style = MaterialTheme.typography.bodySmall)
    }
    Text(
        "● pesagem   ━ média de 7 dias" + if (meta > 0) "   ┅ meta ${umaCasa(meta)} kg" else "",
        style = MaterialTheme.typography.bodySmall,
    )
}
