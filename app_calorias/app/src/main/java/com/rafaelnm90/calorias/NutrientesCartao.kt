package com.rafaelnm90.calorias

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.floor
import kotlin.math.roundToInt

/*
 * O cartão "Nutrientes" do Diário: o dia ou a média por dia dos 7 dias, e, ao tocar num
 * nutriente, de onde ele veio e onde tem bastante. As contas ficam no Nutricao.kt.
 */

private val DIA_E_MES = DateTimeFormatter.ofPattern("dd/MM")

@Composable
internal fun NutrientesCartao(
    doDia: NutrientesVistos,
    daSemana: NutrientesVistos,
    periodo: Pair<LocalDate, LocalDate>,
    metas: List<MetaNutriente>,
    ehHoje: Boolean,
    aoTocar: (nome: String, naMedia: Boolean) -> Unit,
) {
    var aberto by rememberSaveable { mutableStateOf(false) }
    var naSemana by rememberSaveable { mutableStateOf(false) }
    var mineraisAbertos by rememberSaveable { mutableStateOf(false) }
    var vitaminasAbertas by rememberSaveable { mutableStateOf(false) }
    var calculoAberto by rememberSaveable { mutableStateOf(false) }

    val semana = aberto && naSemana
    val vistos = if (semana) daSemana else doDia
    // Os dias da média já acabaram: nada neles fica "a alcançar".
    val diaEmCurso = ehHoje && !semana
    fun situacaoDe(m: MetaNutriente) = situacaoDoNutriente(m, vistos.valor(m), diaEmCurso, vistos.faltaDado(m))
    val situacoes = metas.map { it to situacaoDe(it) }
    val resumo = resumoDosNutrientes(situacoes, vistos::valor, diaEmCurso, vistos.registros.isNotEmpty())

    Cartao {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { aberto = !aberto },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("🔬 Nutrientes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        !semana -> resumo
                        daSemana.registros.isEmpty() -> "Nenhum dia anotado nesses 7."
                        else -> "Na média: $resumo"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(if (aberto) "Fechar ▴" else "Ver ▾", color = MaterialTheme.colorScheme.primary)
        }
        if (!aberto) return@Cartao
        Row(
            Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !naSemana,
                onClick = { naSemana = false },
                label = { Text(if (ehHoje) "Hoje" else "Este dia") },
            )
            FilterChip(selected = naSemana, onClick = { naSemana = true }, label = { Text("Média de 7 dias") })
        }
        if (semana) {
            Text(
                textoDaMedia(periodo, daSemana.dias),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (daSemana.registros.isEmpty()) return@Cartao
        }
        Text(
            "Toque num nutriente para ver de onde ele vem.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        situacoes.filter { it.first.grupo == GrupoNutriente.CONTROLAR }.forEach { (m, s) ->
            LinhaNutriente(m, vistos.valor(m), s) { aoTocar(m.nome, semana) }
            avisoDoNutriente(m, vistos, semana)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = COR_AVISO)
            }
        }
        GrupoDeNutrientes(
            GrupoNutriente.MINERAIS, situacoes, mineraisAbertos, { mineraisAbertos = !mineraisAbertos },
            vistos::valor, { aoTocar(it.nome, semana) },
        )
        GrupoDeNutrientes(
            GrupoNutriente.VITAMINAS, situacoes, vitaminasAbertas, { vitaminasAbertas = !vitaminasAbertas },
            vistos::valor, { aoTocar(it.nome, semana) },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Valores estimados.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (calculoAberto) "Como o app calcula ▴" else "Como o app calcula ▾",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { calculoAberto = !calculoAberto }
                .padding(vertical = 8.dp),
        )
        if (calculoAberto) {
            Text(
                "A tabela TACO não traz o açúcar: no açúcar, mel, suco e refrigerante dela, o app conta o " +
                    "carboidrato; nos doces, não dá para saber (❔). E mede a comida preparada sem o sal. " +
                    "Minerais e vitaminas vêm da TACO e, no que ela não mediu, da tabela do IBGE.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun listaCurta(nomes: List<String>) =
    nomes.take(3).joinToString("; ") + if (nomes.size > 3) " e mais ${nomes.size - 3}" else ""

/** O que falta saber do açúcar e do sódio, no cartão e na janela de cada um. */
private fun avisoDoNutriente(m: MetaNutriente, vistos: NutrientesVistos, semana: Boolean): String? = when {
    m.nome == MetasNutrientes.ACUCAR && vistos.acucar.semDado.isNotEmpty() ->
        "Pelo menos isso: não dá para saber o açúcar de ${listaCurta(vistos.acucar.semDado)}."
    m.nome != MetasNutrientes.SODIO || !vistos.faltaDado(m) -> null
    // Na média, lançar sal agora não arruma os dias que passaram.
    semana -> "Pelo menos isso: falta o sal ou o sódio de parte da comida."
    else -> buildList {
        if (vistos.semSal.isNotEmpty()) {
            add(
                if (vistos.salLancado) {
                    "Pelo menos isso: pode faltar o sal de algum preparo (${listaCurta(vistos.semSal)})."
                } else {
                    "Pelo menos isso: falta o sal do preparo de ${listaCurta(vistos.semSal)}. Lance o sal " +
                        "no atalho do preparo."
                }
            )
        }
        if (vistos.semSodio.isNotEmpty()) {
            val comeco = if (vistos.semSal.isEmpty()) "Pelo menos isso: falta" else "Falta também"
            add("$comeco o sódio de ${listaCurta(vistos.semSodio)}.")
        }
        if (vistos.receitas.isNotEmpty()) {
            val comeco = if (isEmpty()) "Pelo menos isso: falta" else "Falta também"
            add("$comeco sal ou sódio na receita ${listaCurta(vistos.receitas)}.")
        }
    }.joinToString("\n")
}

/** Que dias entram na média, e quando eles são poucos para dizer muito. */
private fun textoDaMedia(periodo: Pair<LocalDate, LocalDate>, dias: Int): String {
    val (de, ate) = periodo
    val quando = "De ${de.format(DIA_E_MES)} a ${ate.format(DIA_E_MES)}"
    return when (dias) {
        0 -> "$quando não há nenhum dia anotado. Entra o dia com 3 refeições ou mais, ou com pelo menos 60% " +
            "da meta."
        1 -> "$quando: só 1 dia anotado, e um dia só engana."
        2 -> "$quando: média por dia de 2 dias anotados. Ainda é pouco."
        else -> "$quando: média por dia de $dias dias anotados."
    }
}

/** Minerais ou vitaminas, fechados mostrando só quantos estão na meta. */
@Composable
private fun GrupoDeNutrientes(
    grupo: GrupoNutriente,
    todas: List<Pair<MetaNutriente, SituacaoNutriente>>,
    aberto: Boolean,
    aoAlternar: () -> Unit,
    valorDe: (MetaNutriente) -> Double,
    aoTocar: (MetaNutriente) -> Unit,
) {
    val doGrupo = todas.filter { it.first.grupo == grupo }
    val cobrados = doGrupo.filter { !it.first.semCobranca }
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = aoAlternar)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(grupo.titulo, fontWeight = FontWeight.Bold)
            Text(
                "${cobrados.count { it.second == SituacaoNutriente.OK }} de ${cobrados.size} na meta",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(if (aberto) "Fechar ▴" else "Ver ▾", color = MaterialTheme.colorScheme.primary)
    }
    if (!aberto) return
    doGrupo.forEach { (m, s) -> LinhaNutriente(m, valorDe(m), s) { aoTocar(m) } }
    val notas = buildList {
        if (doGrupo.any { it.second == SituacaoNutriente.SEM_DADO }) {
            add("❔ Falta o dado de parte do que você comeu: o total real pode ser maior.")
        }
        if (doGrupo.any { it.second == SituacaoNutriente.SO_INFORMA }) {
            add("☀️ A vitamina D não entra na conta: a maior parte vem do sol, e a comida só completa.")
        }
    }
    if (notas.isNotEmpty()) {
        Text(
            notas.joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "1,2", "55", "3.500": uma casa só nos números pequenos que não são inteiros. */
private fun quantiaDeNutriente(v: Double) = if (v < 10 && v != floor(v)) umaCasa(v) else inteiro(v)

private fun alvoDe(m: MetaNutriente, valor: Double): String {
    val passouDoTeto = m.teto != null && valor > m.teto
    return when {
        passouDoTeto -> "máx. ${quantiaDeNutriente(m.teto!!)}"
        m.tipo == TipoMeta.MAXIMO -> "máx. ${quantiaDeNutriente(m.valor)}"
        else -> quantiaDeNutriente(m.valor)
    }
}

/** Um nutriente: o que entrou contra o alvo, o sinal e a barra. */
@Composable
private fun LinhaNutriente(m: MetaNutriente, valor: Double, situacao: SituacaoNutriente, aoTocar: () -> Unit) {
    val sinal = when (situacao) {
        SituacaoNutriente.OK -> "✅"
        SituacaoNutriente.A_ALCANCAR -> "⏳"
        SituacaoNutriente.FORA -> "❌"
        SituacaoNutriente.SEM_DADO -> "❔"
        SituacaoNutriente.SO_INFORMA -> "☀️"
    }
    Column(
        Modifier
            .clickable(onClick = aoTocar)
            .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${m.emoji} ${m.nome}", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(
                "${quantiaDeNutriente(valor)} / ${alvoDe(m, valor)} ${m.unidade} $sinal",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        LinearProgressIndicator(
            progress = { fracao(valor, m.teto ?: m.valor) },
            modifier = Modifier.fillMaxWidth(),
            color = when (situacao) {
                SituacaoNutriente.OK -> COR_OK
                SituacaoNutriente.A_ALCANCAR -> MaterialTheme.colorScheme.primary
                SituacaoNutriente.FORA -> MaterialTheme.colorScheme.error
                SituacaoNutriente.SEM_DADO -> COR_AVISO
                SituacaoNutriente.SO_INFORMA -> MaterialTheme.colorScheme.outline
            },
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
        )
    }
}

/** Quantos alimentos a janela lista antes de juntar o resto numa linha. */
private const val PARTES_LISTADAS = 6

/** Na janela, o que é menor que 1 aparece com duas casas: 0,05 mg de cobre não é "0,0". */
private fun quantiaNaJanela(v: Double) = if (v > 0 && v < 1) duasCasas(v) else quantiaDeNutriente(v)

/** Ao tocar num nutriente: de onde veio o que entrou e, num mínimo, onde há bastante dele. */
@Composable
internal fun DeOndeVemJanela(
    m: MetaNutriente,
    vistos: NutrientesVistos,
    hoje: NutrientesVistos,
    semana: Boolean,
    metas: List<MetaNutriente>,
    taco: List<Alimento>,
    jornada: JornadaSalva,
    aoFechar: () -> Unit,
) {
    val contexto = LocalContext.current
    val deOnde = remember(m, vistos) { deOndeVem(m, vistos) }
    val fontes = remember(m, vistos, hoje, taco, jornada) {
        ondeTemBastante(m, metas, taco, MedidasNoApp.de(contexto), comidoParaSugerir(vistos, hoje)) {
            Jornada.saiuDaRotina(jornada, it)
        }
    }
    val valor = vistos.valor(m)
    val porDia = if (semana) " por dia" else ""
    val aviso = avisoDoNutriente(m, vistos, semana)
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("${m.emoji} ${m.nome}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${quantiaNaJanela(valor)} / ${alvoDe(m, valor)} ${m.unidade}$porDia")
                Subtitulo("De onde veio (parte do total)")
                if (deOnde.partes.isEmpty()) {
                    val nada = when {
                        vistos.registros.isEmpty() -> "Nada lançado."
                        deOnde.semDado.isEmpty() && aviso == null ->
                            "Nada do que entrou na conta traz ${m.nome.replaceFirstChar { it.lowercase() }} em " +
                                "quantia que faça diferença."
                        else -> null
                    }
                    nada?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                deOnde.linhas(PARTES_LISTADAS).forEach {
                    val parte = (it.valor * 100 / deOnde.total).roundToInt()
                    LinhaDaJanela(it.nome, "${quantiaNaJanela(it.valor)} ${m.unidade} · $parte%")
                }
                val falta = aviso
                    ?: deOnde.semDado.takeIf { it.isNotEmpty() }?.let { "Sem esse dado: ${listaCurta(it)}." }
                falta?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = COR_AVISO,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (m.tipo != TipoMeta.MAXIMO) {
                    val teto = m.teto
                    when {
                        jornada.seguro -> Nota(
                            "Você respondeu sim na pergunta de saúde: antes de comer mais disto, veja com " +
                                "o seu médico.",
                        )
                        teto != null && valor > teto -> Nota("Você já passou do máximo.")
                        teto != null && hoje.valor(m) > teto -> Nota("Hoje você já passou do máximo.")
                        fontes.isNotEmpty() -> {
                            Subtitulo("Onde tem bastante")
                            fontes.forEach { f ->
                                val peso = "${paraCampo(f.porcoes.gramas)} ${unidade(f.alimento)}"
                                LinhaDaJanela(
                                    f.alimento.nome,
                                    "${quantiaNaJanela(f.valor)} ${m.unidade}",
                                    "${Medidas.descrever(f.porcoes)} ($peso) · " +
                                        "${inteiro(f.alimento.kcal(f.porcoes.gramas))} kcal",
                                )
                            }
                        }
                    }
                }
                if (m.semCobranca) Nota("☀️ A maior parte da vitamina D vem do sol.")
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
    )
}

@Composable
private fun Nota(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Subtitulo(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

/** Nome à esquerda (com a porção embaixo, se houver) e a quantidade à direita. */
@Composable
private fun LinhaDaJanela(nome: String, quantia: String, porcao: String? = null) {
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(nome, style = MaterialTheme.typography.bodyMedium)
            if (porcao != null) {
                Text(porcao, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(quantia, style = MaterialTheme.typography.bodySmall)
    }
}
