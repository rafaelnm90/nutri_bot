package com.rafaelnm90.calorias

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

/*
 * O cartão da jornada de hábitos no Diário, entre o check-in e o Resumo, só no dia de hoje:
 * o convite para montar; a etapa em curso, curta, com a semana (um toque corrige cada dia), as
 * semanas boas seguidas, o teto da semana, hoje e os botões dos hábitos que o diário não vê e, no
 * começo de cada semana, a semana passada (que também aceita correção); atrás de "Detalhes", a
 * meta, a legenda, a semana passada e as trocas; "Começar a próxima" depois da vitória; e os
 * mantidos numa linha, conferidos nos últimos 7 dias. Tudo é recontado do diário a cada leitura
 * (Nutricao.kt, Jornada); só a vitória fica gravada.
 */

/** O dia que está sendo corrigido, com o hábito dele (a etapa ou um mantido). */
private data class Correcao(val habito: Habito, val reduzir: Boolean, val dia: DiaDaEtapa)

/**
 * [hojeTexto]: o dia que o Diário mostra, que é sempre o de hoje (o cartão só aparece nele).
 * O Diário passa o dia para o cartão acompanhar a virada do dia: sem isso, na virada nada do
 * que o cartão recebe muda, o Compose pula o cartão e a semana fica no dia anterior.
 */
@Composable
fun JornadaCartao(salva: JornadaSalva, versao: Int, aoMontar: () -> Unit, hojeTexto: String = hoje()) {
    val contexto = LocalContext.current
    val banco = remember { Banco.de(contexto) }
    val jornada = remember { JornadaAjustes.de(contexto) }
    val ajustes = remember { Ajustes.de(contexto) }
    val perfil by ajustes.perfil.collectAsStateWithLifecycle()
    val etapa = salva.etapa
    val inicio = salva.inicioEtapa
    // Em Reduzir, o dia na meta é o que fica dentro do teto.
    val reduzir = Jornada.emReduzir(salva)
    var corrigindo by remember { mutableStateOf<Correcao?>(null) }
    // O primeiro dia da semana passada aberta, e não um sim ou não: se a semana passada muda com
    // o diálogo aberto (a virada para a segunda-feira), ele fecha e não reabre sozinho depois.
    var semanaAberta by remember { mutableStateOf<String?>(null) }
    var mantidosAbertos by remember { mutableStateOf(false) }
    var passando by remember { mutableStateOf(false) }
    // Saveable: o "Detalhes" aberto continua aberto depois de rolar o Diário para longe.
    var detalhes by rememberSaveable { mutableStateOf(false) }

    // A água e as metas do período, para as etapas de água e proteína.
    fun medidas(de: String, ate: String): MedidasDoDia {
        val padrao = Calculos.metaKcal(perfil, LocalDate.parse(hojeTexto).year)
        return MedidasDoDia(
            aguaMl = banco.aguaEntre(de, ate),
            metaAguaMl = Calculos.metaAguaMl(perfil),
            metaAguaDoDia = Calculos.metasDeAgua(perfil, banco.pesos(), banco.metasAguaEntre(de, ate), de, ate, hojeTexto),
            protMinima = Calculos.protMinimaDosDias(banco.metasEntre(de, ate), hojeTexto),
            protMinimaPadrao = Calculos.faixaProt(Calculos.metaMacros(padrao)).min,
        )
    }

    val momento = Jornada.momento(salva)
    // Relê o período a cada gravação no banco (versao), a cada toque (salva), na mudança do perfil
    // (as metas) e na virada do dia.
    val progresso = remember(versao, salva, hojeTexto, perfil) {
        if (momento == MomentoDaJornada.EM_CURSO && etapa != null && inicio != null) {
            // Com a data do celular antes do início, a etapa fica no primeiro dia, com os registros dele.
            val ate = maxOf(inicio, hojeTexto)
            Jornada.progresso(
                etapa, inicio, hojeTexto, banco.registrosEntre(inicio, ate),
                Jornada.toquesDo(salva, etapa), salva.seguro, reduzir, medidas(inicio, ate),
            )
        } else {
            null
        }
    }
    val mantidos = remember(versao, salva, hojeTexto, perfil) {
        if (momento == MomentoDaJornada.MONTAR || Jornada.mantidos(salva).isEmpty()) {
            emptyList()
        } else {
            val de = LocalDate.parse(hojeTexto).minusDays(6).toString()
            Jornada.conferirMantidos(salva, hojeTexto, banco.registrosEntre(de, hojeTexto), medidas(de, hojeTexto))
        }
    }
    val vencidaEm = progresso?.vencidaEm
    // A vitória é gravada uma vez: depois, um deslize lançado num dia passado não a desfaz.
    LaunchedEffect(vencidaEm) {
        if (vencidaEm != null && etapa != null) jornada.vencer(etapa, vencidaEm)
    }

    Cartao {
        when {
            momento == MomentoDaJornada.MONTAR -> {
                Text("🧭 Jornada de hábitos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Um hábito por vez, começando pela bebida com açúcar. O app confere pelo seu diário.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = aoMontar) { Text("Montar a jornada") }
            }
            momento == MomentoDaJornada.SEM_ETAPA || etapa == null -> {
                Text("🧭 Jornada de hábitos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Nenhuma etapa em curso.", style = MaterialTheme.typography.bodyMedium)
                ProximaEtapa(salva) { jornada.proxima() }
            }
            // A vitória aparece já na leitura que a achou, antes de ser gravada.
            momento == MomentoDaJornada.VENCIDA || vencidaEm != null -> {
                Text(
                    "Jornada de hábitos",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "🏆 Etapa vencida: ${etapa.titulo}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (salva.seguro) "Você passou de etapa." else "Duas semanas boas seguidas!",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(Jornada.TEXTO_LALLY, style = MaterialTheme.typography.bodySmall)
                ProximaEtapa(salva) { jornada.proxima() }
            }
            progresso != null -> EtapaEmCurso(
                salva = salva,
                etapa = etapa,
                p = progresso,
                aoTocarDia = { corrigindo = Correcao(etapa, reduzir, it) },
                aoVerSemanaPassada = { semanaAberta = it.dias.first().dia },
                aoPassar = { passando = true },
                aoMarcarHoje = { jornada.tocar(hojeTexto, etapa, it) },
            )
        }
        LinhaDosMantidos(mantidos) { mantidosAbertos = true }
        // Só a etapa em curso tem Detalhes.
        if (etapa != null && progresso != null && vencidaEm == null) {
            TextButton(onClick = { detalhes = !detalhes }, modifier = Modifier.align(Alignment.End)) {
                Text(if (detalhes) "Fechar ▴" else "Detalhes ▾")
            }
            if (detalhes) {
                DetalhesDaEtapa(salva, etapa, progresso, aoVerSemanaPassada = { semanaAberta = it.dias.first().dia })
            }
        }
    }

    if (etapa != null) {
        // A semana passada vem do progresso de agora: depois de um toque, ela já aparece
        // corrigida. Com a vitória, o progresso some e o diálogo fecha junto.
        progresso?.ultimaCompleta?.takeIf { it.dias.first().dia == semanaAberta }?.let { s ->
            SemanaPassada(
                s = s,
                etapa = etapa,
                reduzir = reduzir,
                aoTocarDia = { corrigindo = Correcao(etapa, reduzir, it) },
                aoFechar = { semanaAberta = null },
            )
        }
    }
    if (mantidosAbertos && mantidos.isNotEmpty()) {
        QuadroDosMantidos(mantidos, aoTocarDia = { c, d -> corrigindo = Correcao(c.habito, c.reduzir, d) }) {
            mantidosAbertos = false
        }
    }
    // Vem depois das semanas para abrir por cima delas.
    corrigindo?.let { c ->
        CorrigirDia(
            d = c.dia,
            habito = c.habito,
            reduzir = c.reduzir,
            aoEscolher = { estado ->
                jornada.tocar(c.dia.dia, c.habito, estado)
                corrigindo = null
            },
            aoFechar = { corrigindo = null },
        )
    }
    // Modo seguro: sem contagem de semanas, a pessoa passa de etapa quando quiser.
    if (passando && etapa != null) {
        val proxima = Jornada.proximaEtapa(salva)
        AlertDialog(
            onDismissRequest = { passando = false },
            title = { Text("Passar de etapa?") },
            text = {
                Text(
                    "${etapa.titulo} vai para os mantidos." +
                        if (proxima != null) " A próxima, ${proxima.titulo}, começa quando você tocar em Começar a próxima."
                        else ""
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    jornada.vencer(etapa, hojeTexto)
                    passando = false
                }) { Text("Passar") }
            },
            dismissButton = { TextButton(onClick = { passando = false }) { Text("Cancelar") } },
        )
    }
}

/** A próxima etapa, com o toque para começá-la; sem nenhuma, o aviso de que acabaram. */
@Composable
private fun ProximaEtapa(salva: JornadaSalva, aoComecar: () -> Unit) {
    val proxima = Jornada.proximaEtapa(salva)
    Spacer(Modifier.height(8.dp))
    if (proxima == null) {
        Text(
            Jornada.textoSemEtapas(salva.seguro, venceu = salva.vencidas.isNotEmpty()),
            style = MaterialTheme.typography.bodyMedium,
        )
    } else {
        Text("Próxima etapa: ${proxima.titulo}", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = aoComecar) { Text("Começar a próxima") }
    }
}

/**
 * A etapa em curso, curta: a semana com um toque em cada dia, as semanas boas seguidas (ou, no
 * modo seguro, o botão de passar de etapa), o teto da semana, hoje, os botões de hoje e, no começo
 * da semana, a semana passada. O resto fica em [DetalhesDaEtapa]. Nada de vermelho: o deslize é
 * laranja e não apaga o que já foi conquistado.
 */
@Composable
private fun EtapaEmCurso(
    salva: JornadaSalva,
    etapa: Habito,
    p: ProgressoEtapa,
    aoTocarDia: (DiaDaEtapa) -> Unit,
    aoVerSemanaPassada: (SemanaDaEtapa) -> Unit,
    aoPassar: () -> Unit,
    aoMarcarHoje: (EstadoDia) -> Unit,
) {
    Text(
        "🧭 Etapa ${Jornada.numeroDaEtapa(salva)} de ${Jornada.totalDeEtapas(salva)}: ${etapa.titulo}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(8.dp))
    DiasDaSemana(p.atual.dias, hoje = p.hoje.dia, aoTocarDia = aoTocarDia)
    Spacer(Modifier.height(8.dp))
    if (salva.seguro) {
        Text(Jornada.TEXTO_MODO_SEGURO_CARTAO, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = aoPassar) { Text("Passar de etapa") }
    } else {
        Text(
            "Semanas boas seguidas: ${p.seguidas} de ${Jornada.SEMANAS_PARA_VENCER}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
        )
        if (p.venceAmanha) Text(Jornada.TEXTO_VENCE_AMANHA, style = MaterialTheme.typography.bodySmall)
    }
    Jornada.textoDaSemana(p)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    Text(Jornada.textoHoje(p, salva.seguro), style = MaterialTheme.typography.bodyMedium)
    // O diário não vê o cigarro, o beliscar nem o comer depois do jantar: o dia é marcado aqui.
    Jornada.botoesDeHoje(etapa)?.let { (sem, com) ->
        val marcado = p.hoje.estado.takeIf { p.hoje.tocado }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotaoDoDia("✅ $sem", marcado == EstadoDia.NA_META, Modifier.weight(1f)) { aoMarcarHoje(EstadoDia.NA_META) }
            BotaoDoDia("🔸 $com", marcado == EstadoDia.DESLIZE, Modifier.weight(1f)) { aoMarcarHoje(EstadoDia.DESLIZE) }
        }
    }
    if (!salva.seguro && Jornada.semanaPassadaAVista(p)) {
        p.ultimaCompleta?.let { s -> LinhaDaSemanaPassada(s, etapa, p.reduzir) { aoVerSemanaPassada(s) } }
    }
}

/**
 * O que fica atrás de "Detalhes": a meta, a semana e a legenda dos dias, a semana passada (quando
 * não está à vista no cartão) e as trocas. No modo seguro não há semanas que contem.
 */
@Composable
private fun DetalhesDaEtapa(
    salva: JornadaSalva,
    etapa: Habito,
    p: ProgressoEtapa,
    aoVerSemanaPassada: (SemanaDaEtapa) -> Unit,
) {
    Text(Jornada.textoMeta(salva), style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(8.dp))
    Text("Semana ${p.atual.numero} da etapa", style = MaterialTheme.typography.labelMedium)
    Text(
        Jornada.legendaDaSemana(etapa, p.reduzir),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!salva.seguro && !Jornada.semanaPassadaAVista(p)) {
        p.ultimaCompleta?.let { s -> LinhaDaSemanaPassada(s, etapa, p.reduzir) { aoVerSemanaPassada(s) } }
    }
    if (etapa.troca.isNotEmpty()) {
        // Na água e na proteína não há o que trocar: é a dica de como bater a meta.
        val rotulo = if (etapa.grupo == GrupoHabito.CONSTRUIR) "💡 Dica" else "🔄 Trocas"
        Spacer(Modifier.height(8.dp))
        Text("$rotulo: ${etapa.troca}", style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * A semana que fechou. No primeiro dia da semana nova, o último dia da anterior já ficou nela: o
 * toque na linha abre os 7 dias para corrigir (DECISOES.md, "Jornada de hábitos").
 */
@Composable
private fun LinhaDaSemanaPassada(s: SemanaDaEtapa, etapa: Habito, reduzir: Boolean, aoTocar: () -> Unit) {
    val corDoToque = MaterialTheme.colorScheme.primary
    Text(
        buildAnnotatedString {
            append(Jornada.textoSemanaPassada(s, etapa, reduzir))
            append(" ")
            withStyle(SpanStyle(color = corDoToque)) {
                append(Jornada.TEXTO_VER_SEMANA_PASSADA)
            }
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = aoTocar)
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun BotaoDoDia(texto: String, marcado: Boolean, modifier: Modifier, aoTocar: () -> Unit) {
    if (marcado) {
        Button(aoTocar, modifier) { Text(texto, style = MaterialTheme.typography.labelMedium) }
    } else {
        OutlinedButton(aoTocar, modifier) { Text(texto, style = MaterialTheme.typography.labelMedium) }
    }
}

/**
 * Os 7 dias de uma semana, com a letra, o número e o símbolo de cada um. O toque abre a
 * correção do dia; o dia futuro aparece, mas ainda não aceita toque. [hoje] fica em negrito.
 */
@Composable
private fun DiasDaSemana(dias: List<DiaDaEtapa>, hoje: String?, aoTocarDia: (DiaDaEtapa) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        dias.forEach { d ->
            Column(
                Modifier
                    .weight(1f)
                    .clickable(enabled = !d.futuro) { aoTocarDia(d) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    Jornada.letraDoDia(d.dia),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (d.dia == hoje) FontWeight.Bold else FontWeight.Normal,
                )
                Text(
                    d.dia.takeLast(2),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(Jornada.simboloDoDia(d), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/**
 * A semana que acabou de fechar, para corrigir um dia que ficou errado (na segunda-feira, o
 * domingo). O toque em cada dia abre a mesma correção da semana atual, por cima deste diálogo.
 */
@Composable
private fun SemanaPassada(
    s: SemanaDaEtapa,
    etapa: Habito,
    reduzir: Boolean,
    aoTocarDia: (DiaDaEtapa) -> Unit,
    aoFechar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Semana ${s.numero} da etapa") },
        text = {
            Column {
                DiasDaSemana(s.dias, hoje = null, aoTocarDia = aoTocarDia)
                Spacer(Modifier.height(8.dp))
                Text(Jornada.textoSemanaPassada(s, etapa, reduzir), style = MaterialTheme.typography.bodyMedium)
                Text(
                    Jornada.legendaDaSemana(etapa, reduzir),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
    )
}

/** Os mantidos ("Já não faço" e as etapas vencidas) numa linha; o toque abre os 7 dias de cada um. */
@Composable
private fun LinhaDosMantidos(mantidos: List<Conferencia>, aoAbrir: () -> Unit) {
    if (mantidos.isEmpty()) return
    Spacer(Modifier.height(8.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    Text(
        Jornada.linhaDosMantidos(mantidos),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().clickable(onClick = aoAbrir).padding(vertical = 8.dp),
    )
}

/** Os últimos 7 dias de cada mantido, com a correção em cada dia. */
@Composable
private fun QuadroDosMantidos(
    mantidos: List<Conferencia>,
    aoTocarDia: (Conferencia, DiaDaEtapa) -> Unit,
    aoFechar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text("Mantidos, últimos 7 dias") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                mantidos.forEach { c ->
                    Text(Jornada.textoConferencia(c), style = MaterialTheme.typography.bodyMedium)
                    DiasDaSemana(c.dias, hoje = c.dias.lastOrNull()?.dia) { aoTocarDia(c, it) }
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    "Toque num dia para corrigir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
    )
}

/**
 * Correção de um dia: o toque vale mais que o que o diário achou. [aoEscolher] com null apaga a
 * correção e o dia volta ao que o diário diz. [reduzir]: o hábito está em Reduzir, e os textos
 * falam do teto.
 */
@Composable
private fun CorrigirDia(
    d: DiaDaEtapa,
    habito: Habito,
    reduzir: Boolean,
    aoEscolher: (EstadoDia?) -> Unit,
    aoFechar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(tituloDoDia(d.dia)) },
        text = {
            Column {
                val naMeta = Jornada.rotuloDoDia(habito, EstadoDia.NA_META, reduzir)
                val deslize = Jornada.rotuloDoDia(habito, EstadoDia.DESLIZE, reduzir)
                if (!Jornada.soPorToque(habito)) {
                    Text("Pelo diário: ${Jornada.rotuloDoDia(habito, d.peloDiario, reduzir)}.")
                    if (d.tocado) Text("Você corrigiu para: ${Jornada.rotuloDoDia(habito, d.estado, reduzir)}.")
                } else if (d.tocado) {
                    Text("Marcado: ${Jornada.rotuloDoDia(habito, d.estado, reduzir)}.")
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { aoEscolher(EstadoDia.NA_META) }) {
                    Text("✅ ${naMeta.replaceFirstChar { it.uppercase() }}")
                }
                TextButton(onClick = { aoEscolher(EstadoDia.DESLIZE) }) {
                    Text("🔸 ${deslize.replaceFirstChar { it.uppercase() }}")
                }
                if (d.tocado) {
                    TextButton(onClick = { aoEscolher(null) }) {
                        Text(if (Jornada.soPorToque(habito)) "Apagar a marcação" else "Voltar ao que o diário diz")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } },
    )
}
