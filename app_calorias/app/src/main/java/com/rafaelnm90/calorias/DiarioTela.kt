package com.rafaelnm90.calorias

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/*
 * A aba Diário, de cima para baixo: o dia (as setas trocam), os avisos (versão nova, perfil,
 * check-in semanal das fases e peso), o cartão da jornada de hábitos (só hoje, com a jornada
 * ligada), o resumo (calorias na faixa, macros e água), o jejum enquanto conta, as quatro
 * refeições, os exercícios, os nutrientes, as ferramentas de IA (sugerir refeição, ler rótulo,
 * relatório do dia) e o jejum parado. Num dia passado não há jornada, jejum nem ferramentas.
 */

private val COR_OK = Color(0xFF1B7F5C)
private val COR_AGUA = Color(0xFF2B8CC4)

private fun minutosDoDia() = LocalTime.now().let { it.hour * 60 + it.minute }

@Composable
fun DiarioTela(
    dia: String,
    aoMudarDia: (String) -> Unit,
    aoAdicionar: (Refeicao) -> Unit,
    aoAbrirAjustes: () -> Unit,
    aoMontarJornada: () -> Unit,
    lista: LazyListState = rememberLazyListState(),
) {
    val contexto = LocalContext.current
    val banco = remember { Banco.de(contexto) }
    val ajustes = remember { Ajustes.de(contexto) }
    val versao by banco.versao.collectAsStateWithLifecycle()
    val perfil by ajustes.perfil.collectAsStateWithLifecycle()
    val jornadaAjustes = remember { JornadaAjustes.de(contexto) }
    val jornada by jornadaAjustes.salva.collectAsStateWithLifecycle()

    val registros = remember(versao, dia) { banco.registrosDoDia(dia) }
    // A TACO dá a categoria (os registros não a guardam) e os valores de agora; lida fora da tela.
    val taco by produceState(emptyList<Alimento>()) {
        value = withContext(Dispatchers.IO) { TacoNoApp.de(contexto) }
    }
    // Para o "Repetir de ontem": o mesmo que se comeu no dia anterior, com o que foi corrigido.
    val anteriores = remember(versao, dia, taco) {
        val ontem = banco.registrosDoDia(LocalDate.parse(dia).minusDays(1).toString())
        val agora = comValoresDeAgora(ontem.map { it.alimento to it.gramas }, banco.meusAlimentos(), taco)
        ontem.zip(agora) { r, (a, _) -> r.copy(alimento = a) }
    }
    val atualizacao by Atualizador.estado.collectAsStateWithLifecycle()
    var atualizacaoAdiada by remember(dia) { mutableStateOf(Atualizador.adiada(contexto)) }
    // Os itens ficam guardados quando o quadro do nome abre: o dia pode virar antes do Salvar.
    var salvandoRefeicao by remember { mutableStateOf<List<Pair<Alimento, Double>>?>(null) }
    val exercicios = remember(versao, dia) { banco.exerciciosDoDia(dia) }
    val agua = remember(versao, dia) { banco.aguaMl(dia) }
    val ano = LocalDate.now().year
    val metaKcal = Calculos.metaKcal(perfil, ano)
    // Um dia passado é julgado pela meta que valeu nele, como na "Sua semana".
    val metaDoDia = remember(versao, dia, metaKcal) {
        if (dia == hoje()) metaKcal else banco.metasEntre(dia, dia)[dia] ?: metaKcal
    }
    val total = registros.somar()
    // O que foi lançado antes dos minerais e vitaminas novos, da TACO, ganha os da tabela de agora.
    val comNutrientes = remember(registros, taco) { comNutrientesDaTabela(registros, taco) }
    val micros = comNutrientes.somarMicros()
    val acucar = remember(registros) { Acucar.doDia(registros) }
    // Os registros não guardam a categoria: o aviso de peso cru a acha na TACO pelo nome.
    val categorias = remember(taco) { categoriaPorNome(taco) }
    // No modo seguro (que inclui doença nos rins), proteína demais continua fora.
    val proteinaComTeto = jornada.montada && jornada.seguro
    val gastas = exercicios.sumOf { it.kcal }
    // O basal entra no "Gastas" do resumo (o relatório da IA segue só com o exercício). Hoje ele
    // cresce com a hora, e o resumo se atualiza sozinho com o app aberto.
    var minutos by remember(dia) { mutableIntStateOf(minutosDoDia()) }
    LaunchedEffect(dia) {
        while (true) {
            delay(30_000)
            // Na virada da meia-noite, a troca do dia é do App: aqui só o relógio de hoje.
            if (dia == hoje()) minutos = minutosDoDia()
        }
    }
    val basalDoDia = remember(versao, dia, perfil) {
        if (perfil.preenchido) Calculos.basalDoDia(perfil, banco.pesos(), dia, hoje(), ano) else null
    }
    val basal = basalDoDia?.let { if (dia == hoje()) Calculos.basalAteAgora(it, minutos) else it }
    val aguaExtra = registros.aguaExtraMl()
    // A meta de um dia passado é a que valeu nele; a de hoje, a de agora.
    val metaAguaBase = remember(versao, dia, perfil) {
        if (dia == hoje()) {
            Calculos.metaAguaMl(perfil)
        } else {
            Calculos.metasDeAgua(perfil, banco.pesos(), banco.metasAguaEntre(dia, dia), dia, dia, hoje()).getValue(dia)
        }
    }
    val metaAgua = metaAguaBase + aguaExtra
    val ehHoje = dia == hoje()
    // O jejum contando fica logo abaixo do resumo; parado, vai para o fim.
    val emJejum = remember(versao) { banco.jejumAtual() != null }
    // A meta de cada dia fica anotada: o resumo da semana e a jornada comparam cada dia com a dele.
    LaunchedEffect(dia, metaKcal, metaAguaBase) { if (dia == hoje()) banco.anotarMeta(dia, metaKcal, metaAguaBase) }
    val sobreOPeso = remember(versao, perfil, dia) {
        if (dia != hoje()) {
            null
        } else {
            val agora = LocalDate.now()
            val de = agora.minusDays(DIAS_ENTRE_AJUSTES).toString()
            val ontem = agora.minusDays(1).toString()
            avisoDoPeso(perfil, banco.pesos(), banco.registrosEntre(de, ontem), banco.metasEntre(de, ontem), agora)
        }
    }
    val movimento = remember(versao, dia) {
        if (dia != hoje()) {
            null
        } else {
            val agora = LocalDate.now()
            movimentoDaSemana(banco.exerciciosEntre(agora.minusDays(6).toString(), agora.toString()), agora)
        }
    }

    var editando by remember { mutableStateOf<Registro?>(null) }
    val pedidos = rememberPedidos()
    var aviso by remember { mutableStateOf<String?>(null) }
    var textoIa by remember { mutableStateOf<Pair<String, String>?>(null) }
    var escolhendoFotoRotulo by remember { mutableStateOf(false) }
    var descrevendoTreino by remember { mutableStateOf(false) }
    var apagandoTreino by remember { mutableStateOf<Exercicio?>(null) }

    /** Chama a IA com a mensagem de espera e mostra o texto que ela devolver. */
    fun pedirTexto(titulo: String, mensagem: String, pedido: suspend () -> String) {
        if (perfil.chaveGemini.isBlank()) {
            aviso = "Para usar a IA, cadastre a chave do Gemini em Ajustes."
            return
        }
        pedidos.fazer(mensagem) { textoIa = titulo to pedido() }
    }

    fun sugerirRefeicao() {
        val alvo = Sugestao.alvo(metaKcal, total.kcal, LocalTime.now().hour)
        if (alvo == null) {
            aviso = "Você já atingiu (ou está muito perto) da sua meta de hoje! Que tal focar na hidratação e no descanso?"
            return
        }
        val consumido = "proteínas ${inteiro(total.prot)} g, carboidratos ${inteiro(total.carb)} g, " +
            "gorduras ${inteiro(total.gord)} g, fibras ${inteiro(micros.fibra)} g, " +
            "vitamina C ${inteiro(micros.vitaminaC)} mg, zinco ${umaCasa(micros.zinco)} mg"
        // O que a pessoa eliminou na jornada fica fora das sugestões; desligada, a lista vem vazia.
        val evitar = Jornada.evitarNaSugestao(jornada)
        val situacao = situacaoDaSugestao(
            total.prot,
            Calculos.faixaProt(Calculos.metaMacros(metaKcal)),
            proteinaComTeto,
            micros.fibra,
            MetasNutrientes.FIBRA_MINIMA,
            total,
            Calculos.metaMacros(metaKcal),
        )
        pedirTexto("💡 Sugestões para o ${alvo.periodo}", "Pensando em sugestões…") {
            Gemini.sugerirRefeicao(perfil.chaveGemini, alvo, perfil.objetivo, consumido, evitar, situacao)
        }
    }

    fun analisarRotulo(uri: Uri) = pedirTexto("🛒 Rótulo", "Lendo as letrinhas miúdas do rótulo…") {
        val jpeg = withContext(Dispatchers.IO) { Imagens.jpegReduzido(contexto, uri, ladoMax = 1600) }
        Gemini.lerRotulo(perfil.chaveGemini, jpeg)
    }

    val uriRotulo = remember {
        val pasta = File(contexto.cacheDir, "fotos").apply { mkdirs() }
        FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", File(pasta, "rotulo.jpg"))
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) analisarRotulo(uriRotulo)
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) analisarRotulo(uri)
    }

    fun registrarTreino(descricao: String) {
        if (perfil.chaveGemini.isBlank()) {
            aviso = "Para usar a IA, cadastre a chave do Gemini em Ajustes."
            return
        }
        pedidos.fazer("Avaliando o seu treino…") {
            val (treino, resposta) = Gemini.estimarExercicio(perfil.chaveGemini, descricao, perfil.pesoKg)
            if (treino != null) {
                banco.adicionarExercicio(dia, treino)
                aviso = "✅ Treino registrado: ${treino.descricao}, ${treino.minutos} min, ~${treino.kcal} kcal."
            } else {
                aviso = resposta.ifBlank { "Não entendi o exercício. Descreva de outro jeito (ex.: 40 min de esteira)." }
            }
        }
    }

    LazyColumn(
        state = lista,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Com chave, o que está aberto num quadro continua aberto quando os de cima aparecem ou somem.
        item(key = "dia") { CabecalhoDia(dia, aoMudarDia) }
        val pronta = atualizacao as? EstadoDaAtualizacao.Pronta
        if (pronta != null && !atualizacaoAdiada) {
            item(key = "atualizacao") {
                CartaoDaAtualizacao(pronta) {
                    Atualizador.adiar(contexto)
                    atualizacaoAdiada = true
                }
            }
        }
        if (!perfil.preenchido && perfil.metaManualKcal == null) {
            item(key = "perfil") { AvisoPerfil(aoAbrirAjustes) }
        }
        if (ehHoje && CheckIn.pendente(perfil, LocalDate.now())) {
            val diasNaFase3 = diasDemaisNaFase3(perfil, LocalDate.now())
            val mudandoRapido = (sobreOPeso as? AvisoDoPeso.DaBalanca)?.aviso?.tipo == SinalDaBalanca.RAPIDO_DEMAIS
            // O dia na chave: a resposta de um check-in antigo não volta no seguinte.
            item(key = "checkin-$dia") {
                CheckInCartao(perfil.fase, diasNaFase3, mudandoRapido) { fase -> ajustes.concluirCheckIn(fase) }
            }
        }
        sobreOPeso?.let { sobre ->
            item(key = "peso") { CartaoDoPeso(sobre, perfil) { ajustes.salvar(it) } }
        }
        if (ehHoje && jornada.ligada) {
            item(key = "jornada") { JornadaCartao(jornada, versao, aoMontarJornada, hojeTexto = dia) }
        }
        item(key = "resumo") {
            val doBasal = basal?.let { it.roundToInt() to basalDoDia!!.roundToInt() }
            Resumo(total, metaDoDia, Calculos.metaMacros(metaDoDia), gastas, doBasal, ehHoje, proteinaComTeto) {
                AguaNoResumo(agua, metaAgua, aguaExtra, perfil.copoMl, ehHoje) { banco.somarAgua(dia, it) }
            }
        }
        val jejumNoModoSeguro = jornada.montada && jornada.seguro
        if (ehHoje && emJejum) itemDoJejum(banco, perfil.metaJejumHoras, versao, jejumNoModoSeguro)
        items(Refeicao.entries, key = { it.name }) { r ->
            RefeicaoCartao(
                refeicao = r,
                registros = registros.filter { it.refeicao == r },
                aoAdicionar = { aoAdicionar(r) },
                aoTocar = { editando = it },
                aviso = { Preparo.aviso(it, it.categoria ?: categorias[it.nome]) },
                anterior = anteriores.filter { it.refeicao == r },
                rotuloDeRepetir = if (ehHoje) "Repetir de ontem" else "Repetir do dia anterior",
                aoRepetir = { itens -> banco.adicionarVarios(dia, r, itens.map { it.alimento to it.gramas }) },
                aoSalvar = {
                    salvandoRefeicao = registros.filter { it.refeicao == r }.map { it.alimento to it.gramas }
                },
            )
        }
        item(key = "exercicios") {
            ExerciciosCartao(
                exercicios,
                movimento,
                aoAdicionar = { descrevendoTreino = true },
                aoTocar = { apagandoTreino = it },
            )
        }
        item(key = "nutrientes") {
            NutrientesCartao(
                micros, MetasNutrientes.de(perfil, ano), comNutrientes, acucar,
                Sodio.semSalNoDia(registros), Sodio.semDadoNoDia(registros), Sodio.receitasSemSodioNoDia(registros),
                Sodio.salLancado(registros), ehHoje,
            )
        }
        if (ehHoje) {
            item(key = "ferramentas") {
                Ferramentas(
                    aoSugerir = { sugerirRefeicao() },
                    aoLerRotulo = { escolhendoFotoRotulo = true },
                    aoRelatorio = {
                        pedirTexto("📈 Relatório do dia", "Revendo as anotações do seu dia…") {
                            Gemini.relatorioDoDia(
                                perfil.chaveGemini, perfil.objetivo, metaKcal, total, agua, metaAgua, gastas, proteinaComTeto,
                                hora = LocalTime.now().hour,
                            )
                        }
                    },
                )
            }
        }
        if (ehHoje && !emJejum) itemDoJejum(banco, perfil.metaJejumHoras, versao, jejumNoModoSeguro)
    }

    salvandoRefeicao?.let { itens ->
        PedirTexto(
            titulo = "Salvar como…",
            exemplo = "Ex.: Meu café de sempre",
            botao = "Salvar",
            aoEnviar = { nome ->
                banco.salvarRefeicao(nome, itens)
                Toast.makeText(contexto, "Salva: aparece em Refeições salvas, no +.", Toast.LENGTH_LONG).show()
            },
            aoFechar = { salvandoRefeicao = null },
        )
    }
    editando?.let { r ->
        EditarRegistro(
            registro = r,
            aoSalvar = { gramas, refeicao ->
                banco.mudarGramas(r.id, gramas)
                if (refeicao != r.refeicao) banco.mudarRefeicao(r.id, refeicao)
            },
            aoApagar = { banco.apagarRegistro(r.id) },
            aoFechar = { editando = null },
        )
    }
    if (escolhendoFotoRotulo) {
        AlertDialog(
            onDismissRequest = { escolhendoFotoRotulo = false },
            title = { Text("Ler rótulo") },
            text = { Text("Fotografe a lista de ingredientes da embalagem. A IA marca cada um e sugere marcas mais saudáveis.") },
            confirmButton = {
                TextButton(onClick = {
                    escolhendoFotoRotulo = false
                    camera.launch(uriRotulo)
                }) { Text("Tirar foto") }
            },
            dismissButton = {
                TextButton(onClick = {
                    escolhendoFotoRotulo = false
                    galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Escolher da galeria") }
            },
        )
    }
    if (descrevendoTreino) {
        PedirTexto(
            titulo = "Qual foi o treino?",
            exemplo = "Ex.: corri na esteira por 40 minutos",
            botao = "Registrar",
            aoEnviar = { registrarTreino(it) },
            aoFechar = { descrevendoTreino = false },
        )
    }
    apagandoTreino?.let { e ->
        AlertDialog(
            onDismissRequest = { apagandoTreino = null },
            title = { Text(e.descricao) },
            text = { Text("${e.minutos} min, ~${e.kcal} kcal gastas.") },
            confirmButton = {
                TextButton(onClick = {
                    banco.apagarExercicio(e.id)
                    apagandoTreino = null
                }) { Text("Apagar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { apagandoTreino = null }) { Text("Cancelar") } },
        )
    }
    textoIa?.let { (titulo, texto) -> TextoDaIa(titulo, texto) { textoIa = null } }
    JanelasDosPedidos(pedidos)
    aviso?.let { Aviso(it) { aviso = null } }
}

@Composable
private fun CabecalhoDia(dia: String, aoMudarDia: (String) -> Unit) {
    val data = LocalDate.parse(dia)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { aoMudarDia(data.minusDays(1).toString()) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Dia anterior")
        }
        Text(
            tituloDoDia(dia),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .weight(1f)
                .clickable { aoMudarDia(hoje()) },
        )
        IconButton(
            onClick = { aoMudarDia(data.plusDays(1).toString()) },
            enabled = data.isBefore(LocalDate.now()),
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Próximo dia")
        }
    }
}

@Composable
private fun AvisoPerfil(aoAbrirAjustes: () -> Unit) {
    Cartao {
        Text("Complete seu perfil", fontWeight = FontWeight.Bold)
        Text(
            "Com altura, peso e objetivo, o app calcula a sua meta de calorias e de água. Até lá, a meta é 2.000 kcal.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = aoAbrirAjustes) { Text("Abrir Ajustes") }
    }
}

@Composable
private fun CheckInCartao(fase: Fase, diasNaFase3: Long?, mudandoRapido: Boolean, aoEscolherFase: (Fase) -> Unit) {
    var sensacao by rememberSaveable { mutableStateOf<Sensacao?>(null) }
    val conselho = sensacao?.let { CheckIn.conselho(it, fase, diasNaFase3, mudandoRapido) }
    Cartao {
        Text("🗓️ Check-in semanal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val c = conselho
        if (c == null) {
            Text(
                "Você completou 7 dias na Fase ${fase.numero} (${fase.nome}). Como estão a fome e a energia nos últimos dias?",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (diasNaFase3 != null) {
                Text(
                    "🚨 São $diasNaFase3 dias na Fase 3: passou das 2 semanas. O mais seguro é voltar para a Fase 2.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(8.dp))
            Sensacao.entries.forEach { s ->
                OutlinedButton(
                    onClick = { sensacao = s },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(s.titulo)
                }
            }
        } else {
            Text("📝 ${c.diagnostico}", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text(c.recomendacao, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            c.fases.forEach { f ->
                val rotulo = when {
                    f == fase -> "🧘 Manter a Fase ${f.numero}"
                    f.numero < fase.numero -> "🔙 Recuar para a Fase ${f.numero} (${f.nome})"
                    else -> "🚀 Avançar para a Fase ${f.numero} (${f.nome})"
                }
                Button(onClick = { aoEscolherFase(f) }, modifier = Modifier.fillMaxWidth()) { Text(rotulo) }
            }
            if (Fase.DRASTICA in c.fases && fase != Fase.DRASTICA) {
                Text(
                    "🚨 A Fase 3 é extrema: não use por mais de 2 semanas seguidas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** O aviso sobre o peso (meta atingida, Fase 3 longa, peso parado...). Nada muda sem o toque. */
@Composable
private fun CartaoDoPeso(sobre: AvisoDoPeso, perfil: Perfil, aoSalvar: (Perfil) -> Unit) {
    val hoje = hoje()
    Cartao {
        when (sobre) {
            is AvisoDoPeso.ChegouNaMeta -> {
                AvisoComTitulo(
                    "🎉 Você chegou ao peso meta",
                    "Média de 7 dias: ${umaCasa(sobre.media)} kg (meta ${umaCasa(perfil.pesoMetaKg)} kg). Agora é " +
                        "ficar aí: em Manter o peso, a meta de calorias passa a ser o seu gasto do dia." +
                        if (perfil.metaManualKcal != null) " A sua é digitada à mão: confira em Ajustes." else "",
                )
                BotaoCheio("Passar para Manter o peso") { aoSalvar(perfil.copy(objetivo = Objetivo.MANTER)) }
                BotaoVazado("Ainda não") { aoSalvar(perfil.copy(metaAdiada = hoje)) }
            }
            is AvisoDoPeso.SubiuEmManter -> {
                AvisoComTitulo(
                    "⚖️ Peso acima da meta",
                    "A média de 7 dias está ${umaCasa(sobre.kg)} kg acima do peso meta. Se quiser emagrecer, " +
                        "mude o objetivo em Ajustes.",
                )
                BotaoVazado("Entendi") { aoSalvar(perfil.copy(metaAdiada = hoje)) }
            }
            is AvisoDoPeso.MuitoTempoNaFase3 -> {
                AvisoComTitulo(
                    "🚨 ${sobre.dias} dias na Fase 3",
                    "A Fase 3 é para uso pontual. Por mais de 2 semanas, " +
                        if (perfil.objetivo == Objetivo.PERDER) "aumenta o risco de perder músculo."
                        else "o que se ganha vira mais gordura.",
                )
                BotaoCheio("Voltar para a Fase 2") { aoSalvar(perfil.copy(fase = Fase.IDEAL)) }
                BotaoVazado("Continuar por enquanto") { aoSalvar(perfil.copy(fase3Adiada = hoje)) }
            }
            is AvisoDoPeso.DaBalanca -> {
                val a = sobre.aviso
                val emagrecer = perfil.objetivo == Objetivo.PERDER
                val (titulo, texto) = textoDaBalanca(a, perfil) { umaCasa(it) }
                AvisoComTitulo(titulo, texto)
                val respondido = perfil.copy(balancaVista = hoje)
                if (a.ajusteKcal != 0) {
                    val verbo = if (a.ajusteKcal < 0) "Baixar" else "Subir"
                    BotaoCheio("$verbo a meta em ${abs(a.ajusteKcal)} kcal") {
                        aoSalvar(respondido.copy(ajusteKcal = perfil.ajusteKcal + a.ajusteKcal))
                    }
                    val recusa = if (a.tipo != SinalDaBalanca.RAPIDO_DEMAIS && emagrecer) "Prefiro andar mais" else "Agora não"
                    BotaoVazado(recusa) { aoSalvar(respondido) }
                } else {
                    BotaoVazado("Entendi") { aoSalvar(respondido) }
                }
            }
        }
    }
}

@Composable
private fun AvisoComTitulo(titulo: String, texto: String) {
    Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(texto, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun BotaoCheio(texto: String, aoTocar: () -> Unit) {
    Button(onClick = aoTocar, modifier = Modifier.fillMaxWidth()) { Text(texto) }
}

@Composable
private fun BotaoVazado(texto: String, aoTocar: () -> Unit) {
    OutlinedButton(onClick = aoTocar, modifier = Modifier.fillMaxWidth()) { Text(texto) }
}

/** "Últimos 7 dias: força em 1 dia (meta 2) · aeróbico 90 min (meta 150)". */
fun textoDoMovimento(m: Movimento): String =
    "Últimos 7 dias: 💪 força em ${m.diasDeForca} ${if (m.diasDeForca == 1) "dia" else "dias"} " +
        "(meta ${Treino.META_DIAS_DE_FORCA}) · 🚶 aeróbico ${m.minutosAerobicos} min " +
        "(meta ${Treino.META_MINUTOS_AEROBICOS})" + if (m.cumprido) " ✅" else ""

@Composable
private fun Resumo(
    total: Macros,
    metaKcal: Int,
    meta: Macros,
    exercicio: Int,
    /** O basal gasto e o do dia inteiro; null sem o perfil preenchido. */
    basal: Pair<Int, Int>?,
    ehHoje: Boolean,
    proteinaComTeto: Boolean,
    rodape: @Composable () -> Unit = {},
) {
    val passou = passouDaMeta(total.kcal, metaKcal)
    val faixa = Calculos.faixaKcal(metaKcal)
    Cartao {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Numero(inteiro(total.kcal), "Consumidas")
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { fracao(total.kcal, metaKcal.toDouble()) },
                    modifier = Modifier.size(120.dp),
                    strokeWidth = 10.dp,
                    color = if (total.kcal > faixa.max) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        inteiro(abs(passou).toDouble()),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(if (passou > 0) "Acima da meta" else "Restantes", style = MaterialTheme.typography.bodySmall)
                }
            }
            Numero(inteiro((exercicio + (basal?.first ?: 0)).toDouble()), "Gastas")
        }
        Spacer(Modifier.height(8.dp))
        val icone = sinalDaFaixa(total.kcal, faixa, diaEmCurso = ehHoje)
        val frase = fraseDaFaixa(total.kcal, metaKcal, ehHoje) { inteiro(it.toDouble()) }
        val cor = when {
            total.kcal > faixa.max -> MaterialTheme.colorScheme.error
            total.kcal < faixa.min -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> COR_OK
        }
        Text(
            "🎯 Faixa do dia: ${inteiro(faixa.min)} a ${inteiro(faixa.max)} kcal (meta ${inteiro(metaKcal.toDouble())})",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
        )
        Text("$icone $frase", style = MaterialTheme.typography.bodyMedium, color = cor)
        if (basal != null) {
            Text(
                textoDoGasto(basal.first, basal.second, exercicio, ehHoje) { inteiro(it.toDouble()) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val proteina = Calculos.faixaProt(meta)
            BarraMacro(
                nome = "Proteína",
                valor = total.prot,
                icone = sinalDaProteina(total.prot, proteina, proteinaComTeto, diaEmCurso = ehHoje),
                cheia = if (proteinaComTeto) proteina.max else proteina.min,
                passou = proteinaComTeto && total.prot > proteina.max,
                alvo = if (proteinaComTeto) {
                    "${inteiro(proteina.min)} a ${inteiro(proteina.max)} g"
                } else {
                    "mín. ${inteiro(proteina.min)} g"
                },
                modifier = Modifier.weight(1f),
            )
            BarraDaFaixa("Carboidratos", total.carb, Calculos.faixaCarb(meta), Modifier.weight(1f))
            BarraDaFaixa("Gordura", total.gord, Calculos.faixaGord(meta), Modifier.weight(1f))
        }
        lembreteDaFaixa(total.kcal, metaKcal, ehHoje)?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        rodape()
    }
}

/** A água do dia, dentro do resumo: a barra, o copo a menos e a mais e, com bebida, a meta maior. */
@Composable
private fun AguaNoResumo(agua: Int, metaMl: Int, extraMl: Int, copoMl: Int, ehHoje: Boolean, aoSomar: (Int) -> Unit) {
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
    Text(textoDaAgua(agua, metaMl) { inteiro(it.toDouble()) }, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(6.dp))
    LinearProgressIndicator(
        progress = { fracao(agua.toDouble(), metaMl.toDouble()) },
        modifier = Modifier.fillMaxWidth(),
        color = COR_AGUA,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
    )
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        OutlinedButton(onClick = { aoSomar(-copoMl) }, enabled = agua > 0) { Text("− $copoMl ml") }
        Button(onClick = { aoSomar(copoMl) }) { Text("+ $copoMl ml") }
    }
    if (extraMl > 0) {
        Text(
            textoDaAguaExtra(extraMl, ehHoje) { inteiro(it.toDouble()) },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RowScope.Numero(valor: String, rotulo: String) {
    // Divide a sobra do anel: numa largura fixa, "Consumidas" quebrava no meio com letra grande.
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
        Text(valor, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(rotulo, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

/** Carboidratos e gordura: a faixa de sempre, com ❌ acima dela. */
@Composable
private fun BarraDaFaixa(nome: String, valor: Double, faixa: Faixa, modifier: Modifier) {
    BarraMacro(
        nome = nome,
        valor = valor,
        icone = when {
            valor in faixa -> "✅"
            valor > faixa.max -> "❌"
            else -> ""
        },
        cheia = faixa.max,
        passou = valor > faixa.max,
        alvo = "${inteiro(faixa.min)} a ${inteiro(faixa.max)} g",
        modifier = modifier,
    )
}

@Composable
private fun BarraMacro(
    nome: String,
    valor: Double,
    icone: String,
    cheia: Double,
    passou: Boolean,
    alvo: String,
    modifier: Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(nome, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { fracao(valor, cheia) },
            modifier = Modifier.fillMaxWidth(),
            color = if (passou) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
        )
        Spacer(Modifier.height(4.dp))
        Text("${inteiro(valor)} g $icone".trim(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        Text(alvo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun fracao(valor: Double, meta: Double): Float =
    if (meta <= 0) 0f else (valor / meta).toFloat().coerceIn(0f, 1f)

@Composable
private fun NutrientesCartao(
    micros: Micros,
    metas: List<MetaNutriente>,
    registros: List<Registro>,
    acucar: AcucarDoDia,
    semSal: List<String>,
    semSodio: List<String>,
    receitas: List<String>,
    salLancado: Boolean,
    ehHoje: Boolean,
) {
    var aberto by rememberSaveable { mutableStateOf(false) }
    var mineraisAbertos by rememberSaveable { mutableStateOf(false) }
    var vitaminasAbertas by rememberSaveable { mutableStateOf(false) }
    var calculoAberto by rememberSaveable { mutableStateOf(false) }
    fun valorDe(m: MetaNutriente) = if (m.nome == MetasNutrientes.ACUCAR) acucar.gramas else m.ler(micros)
    val semAcucar = acucar.semDado.isNotEmpty()
    val faltaSodio = semSal.isNotEmpty() || semSodio.isNotEmpty() || receitas.isNotEmpty()
    fun faltaDado(m: MetaNutriente) = when (m.nome) {
        MetasNutrientes.ACUCAR -> semAcucar
        MetasNutrientes.SODIO -> faltaSodio
        else -> faltaDadoNoDia(m, registros)
    }
    val situacoes = metas.map { it to situacaoDoNutriente(it, valorDe(it), ehHoje, faltaDado(it)) }
    fun nomes(lista: List<String>) =
        lista.take(3).joinToString("; ") + if (lista.size > 3) " e mais ${lista.size - 3}" else ""

    /** O que falta saber do açúcar e do sódio, embaixo de cada um. */
    fun aviso(m: MetaNutriente): String? = when {
        m.nome == MetasNutrientes.ACUCAR && semAcucar ->
            "Pelo menos isso: não dá para saber o açúcar de ${nomes(acucar.semDado)}."
        m.nome == MetasNutrientes.SODIO && faltaSodio -> buildList {
            if (semSal.isNotEmpty()) {
                add(
                    if (salLancado) {
                        "Pelo menos isso: pode faltar o sal de algum preparo (${nomes(semSal)})."
                    } else {
                        "Pelo menos isso: falta o sal do preparo de ${nomes(semSal)}. Lance o sal " +
                            "no atalho do preparo."
                    }
                )
            }
            if (semSodio.isNotEmpty()) {
                val comeco = if (semSal.isEmpty()) "Pelo menos isso: falta" else "Falta também"
                add("$comeco o sódio de ${nomes(semSodio)}.")
            }
            if (receitas.isNotEmpty()) {
                val comeco = if (isEmpty()) "Pelo menos isso: falta" else "Falta também"
                add("$comeco sal ou sódio na receita ${nomes(receitas)}.")
            }
        }.joinToString("\n")
        else -> null
    }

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
                    resumoDosNutrientes(situacoes, ::valorDe, ehHoje, registros.isNotEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(if (aberto) "Fechar ▴" else "Ver ▾", color = MaterialTheme.colorScheme.primary)
        }
        if (aberto) {
            Spacer(Modifier.height(8.dp))
            situacoes.filter { it.first.grupo == GrupoNutriente.CONTROLAR }.forEach { (m, s) ->
                LinhaNutriente(m, valorDe(m), s)
                aviso(m)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = COR_AVISO) }
            }
            GrupoDeNutrientes(
                GrupoNutriente.MINERAIS, situacoes, mineraisAbertos, { mineraisAbertos = !mineraisAbertos }, ::valorDe,
            )
            GrupoDeNutrientes(
                GrupoNutriente.VITAMINAS, situacoes, vitaminasAbertas, { vitaminasAbertas = !vitaminasAbertas }, ::valorDe,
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
}

/** Minerais ou vitaminas, fechados mostrando só quantos estão na meta. */
@Composable
private fun GrupoDeNutrientes(
    grupo: GrupoNutriente,
    todas: List<Pair<MetaNutriente, SituacaoNutriente>>,
    aberto: Boolean,
    aoAlternar: () -> Unit,
    valorDe: (MetaNutriente) -> Double,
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
    doGrupo.forEach { (m, s) -> LinhaNutriente(m, valorDe(m), s) }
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

/** Um nutriente: o que entrou contra o alvo, o sinal e a barra. */
@Composable
private fun LinhaNutriente(m: MetaNutriente, valor: Double, situacao: SituacaoNutriente) {
    val passouDoTeto = m.teto != null && valor > m.teto
    val alvo = when {
        passouDoTeto -> "máx. ${quantiaDeNutriente(m.teto!!)}"
        m.tipo == TipoMeta.MAXIMO -> "máx. ${quantiaDeNutriente(m.valor)}"
        else -> quantiaDeNutriente(m.valor)
    }
    val sinal = when (situacao) {
        SituacaoNutriente.OK -> "✅"
        SituacaoNutriente.A_ALCANCAR -> "⏳"
        SituacaoNutriente.FORA -> "❌"
        SituacaoNutriente.SEM_DADO -> "❔"
        SituacaoNutriente.SO_INFORMA -> "☀️"
    }
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${m.emoji} ${m.nome}", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(
                "${quantiaDeNutriente(valor)} / $alvo ${m.unidade} $sinal",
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

@Composable
private fun Ferramentas(aoSugerir: () -> Unit, aoLerRotulo: () -> Unit, aoRelatorio: () -> Unit) {
    // Os três com a mesma altura, a do rótulo que ocupar mais linhas.
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotaoFerramenta("💡", "Sugerir refeição", Modifier.weight(1f).fillMaxHeight(), aoSugerir)
        BotaoFerramenta("🛒", "Ler rótulo", Modifier.weight(1f).fillMaxHeight(), aoLerRotulo)
        BotaoFerramenta("📈", "Relatório do dia", Modifier.weight(1f).fillMaxHeight(), aoRelatorio)
    }
}

@Composable
private fun BotaoFerramenta(emoji: String, rotulo: String, modifier: Modifier, aoTocar: () -> Unit) {
    // Cantos menos redondos e texto no meio: o botão em pílula cortava o rótulo de duas linhas.
    OutlinedButton(
        onClick = aoTocar,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(6.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, style = MaterialTheme.typography.titleLarge)
            Text(rotulo, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

private val HORA = DateTimeFormatter.ofPattern("HH:mm")

/** O item do jejum, o mesmo nos dois lugares do Diário em que ele pode aparecer. */
private fun LazyListScope.itemDoJejum(banco: Banco, metaHoras: Int, versao: Int, seguro: Boolean) {
    item(key = "jejum") { JejumCartao(banco, metaHoras, versao, seguro) }
}

@Composable
private fun JejumCartao(banco: Banco, metaHoras: Int, versao: Int, seguro: Boolean) {
    val atual = remember(versao) { banco.jejumAtual() }
    val ultimo = remember(versao) { banco.ultimoJejumEncerrado() }
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pedindoHora by remember { mutableStateOf(false) }
    var pedindoFim by remember { mutableStateOf(false) }
    var confirmandoFim by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            agora = System.currentTimeMillis()
        }
    }

    // Ao começar e ao encerrar o cartão muda de lugar (em jejum, abaixo do resumo; fora dele, no
    // fim): o aviso diz o que aconteceu, para o toque não parecer perdido.
    val contexto = LocalContext.current
    fun avisar(texto: String) = Toast.makeText(contexto, texto, Toast.LENGTH_LONG).show()
    fun comecar(inicio: Long = System.currentTimeMillis()) {
        banco.iniciarJejum(inicio)
        avisar("Jejum iniciado. O cartão fica abaixo do resumo.")
    }
    fun encerrar(fim: Long = System.currentTimeMillis()) {
        val inicio = atual?.inicio ?: return
        banco.encerrarJejum(fim)
        avisar("Jejum encerrado: ${duracao(fim - inicio)}.")
    }

    Cartao {
        if (atual != null) {
            val passou = agora - atual.inicio
            val metaMs = metaHoras * 3_600_000L
            val fim = LocalDateTime.ofInstant(Instant.ofEpochMilli(atual.inicio + metaMs), ZoneId.systemDefault())
            val esquecido = jejumEsquecido(atual.inicio, metaHoras, agora)
            Text("⏳ Em jejum", fontWeight = FontWeight.Bold)
            Text(duracao(passou), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { fracao(passou.toDouble(), metaMs.toDouble()) },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (esquecido) {
                    "Passou bem da meta. Se você já comeu, diga a que horas, para o jejum não ficar errado."
                } else if (passou >= metaMs) {
                    "Meta de $metaHoras h cumprida! 🎉"
                } else {
                    "Meta de $metaHoras h: termina às ${fim.format(HORA)}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (esquecido) COR_AVISO else Color.Unspecified,
            )
            Spacer(Modifier.height(8.dp))
            if (esquecido) Button(onClick = { pedindoFim = true }) { Text("Comi às…") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (esquecido) {
                    OutlinedButton(onClick = { encerrar() }) { Text("Encerrar agora") }
                } else {
                    // Antes da meta, um toque sem querer encerraria o jejum sem volta.
                    Button(onClick = { if (passou >= metaMs) encerrar() else confirmandoFim = true }) {
                        Text("Encerrar jejum")
                    }
                }
                OutlinedButton(onClick = { pedindoHora = true }) { Text("Mudar início") }
            }
        } else {
            Text("⏱️ Jejum", fontWeight = FontWeight.Bold)
            val fimUltimo = ultimo?.fim
            if (ultimo != null && fimUltimo != null) {
                Text("Último jejum: ${duracao(fimUltimo - ultimo.inicio)}", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { comecar() }) { Text("Começar jejum") }
            // Como link, na linha de baixo: dois botões lado a lado ficam espremidos com letra grande.
            TextButton(onClick = { pedindoHora = true }) { Text("Comecei antes") }
        }
        // No modo seguro da jornada o jejum não é bloqueado, mas o cartão pede orientação.
        if (seguro) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Pela sua resposta de saúde, faça jejum só com orientação médica.",
                style = MaterialTheme.typography.bodySmall,
                color = COR_AVISO,
            )
        }
    }

    if (confirmandoFim && atual != null) {
        AlertDialog(
            onDismissRequest = { confirmandoFim = false },
            title = { Text("Encerrar o jejum de ${duracao(agora - atual.inicio)}?") },
            text = { Text("A meta é de $metaHoras h.") },
            confirmButton = {
                TextButton(onClick = {
                    encerrar()
                    confirmandoFim = false
                }) { Text("Encerrar") }
            },
            dismissButton = { TextButton(onClick = { confirmandoFim = false }) { Text("Continuar o jejum") } },
        )
    }
    if (pedindoHora) {
        PedirHora(
            titulo = if (atual != null) "Que horas o jejum começou?" else "Que horas você parou de comer?",
            aoConfirmar = { inicio ->
                if (atual != null) banco.mudarInicioDoJejum(inicio) else comecar(inicio)
            },
            aoFechar = { pedindoHora = false },
        )
    }
    if (pedindoFim && atual != null) {
        PedirFimDoJejum(
            inicio = atual.inicio,
            aoConfirmar = { fim -> encerrar(fim) },
            aoFechar = { pedindoFim = false },
        )
    }
}

/** Dia e hora em que a pessoa voltou a comer, num jejum que ficou aberto. */
@Composable
private fun PedirFimDoJejum(inicio: Long, aoConfirmar: (Long) -> Unit, aoFechar: () -> Unit) {
    val zona = ZoneId.systemDefault()
    val primeiroDia = Instant.ofEpochMilli(inicio).atZone(zona).toLocalDate()
    val hoje = LocalDate.now()
    // O mais comum: parou de comer à noite e voltou no dia seguinte.
    var dia by remember { mutableStateOf(if (primeiroDia < hoje) primeiroDia.plusDays(1) else hoje) }
    var texto by remember { mutableStateOf("") }
    val hora = lerHora(texto)
    val fim = hora?.let { fimDoJejum(inicio, dia, it, System.currentTimeMillis(), zona) }
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("Quando você voltou a comer?") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { dia = dia.minusDays(1) }, enabled = dia > primeiroDia) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Dia anterior")
                    }
                    Text(tituloDoDia(dia.toString()), Modifier.weight(1f), textAlign = TextAlign.Center)
                    IconButton(onClick = { dia = dia.plusDays(1) }, enabled = dia < hoje) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Próximo dia")
                    }
                }
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    label = { Text("Horário (ex.: 1230)") },
                    isError = texto.isNotBlank() && fim == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        fim != null -> "Jejum de ${duracao(fim - inicio)}"
                        hora != null -> "Esse horário é antes do início do jejum ou ainda não chegou."
                        texto.isNotBlank() -> "Escreva o horário como 1230 ou 12:30."
                        else -> "Escolha o dia e escreva o horário."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = fim != null,
                onClick = {
                    fim?.let(aoConfirmar)
                    aoFechar()
                },
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

/** Pede um horário (ex.: 2030). Horário depois de agora vale como de ontem. */
@Composable
private fun PedirHora(titulo: String, aoConfirmar: (Long) -> Unit, aoFechar: () -> Unit) {
    var texto by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(titulo) },
        text = {
            OutlinedTextField(
                value = texto,
                onValueChange = {
                    texto = it
                    erro = false
                },
                label = { Text("Horário (ex.: 2030)") },
                supportingText = if (erro) {
                    { Text("Escreva como 2030 ou 20:30.") }
                } else {
                    null
                },
                isError = erro,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val hora = lerHora(texto)
                if (hora == null) {
                    erro = true
                } else {
                    var quando = LocalDateTime.of(LocalDate.now(), hora)
                    if (quando.isAfter(LocalDateTime.now())) quando = quando.minusDays(1)
                    aoConfirmar(quando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                    aoFechar()
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun RefeicaoCartao(
    refeicao: Refeicao,
    registros: List<Registro>,
    aoAdicionar: () -> Unit,
    aoTocar: (Registro) -> Unit,
    aviso: (Alimento) -> String?,
    anterior: List<Registro>,
    rotuloDeRepetir: String,
    aoRepetir: (List<Registro>) -> Unit,
    aoSalvar: () -> Unit,
) {
    val soma = registros.somar()
    Cartao {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(refeicao.emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(refeicao.titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                // Refeição vazia não mostra "0 kcal": o nome e o + já dizem.
                if (registros.isNotEmpty()) Text("${inteiro(soma.kcal)} kcal", style = MaterialTheme.typography.bodyMedium)
            }
            FilledIconButton(onClick = aoAdicionar) {
                Icon(Icons.Filled.Add, contentDescription = refeicao.adicionarAo)
            }
        }
        if (registros.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            registros.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { aoTocar(r) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.alimento.nome, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${paraCampo(r.gramas)} ${unidade(r.alimento)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        aviso(r.alimento)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = COR_AVISO)
                        }
                    }
                    Text("${inteiro(r.kcal)} kcal", style = MaterialTheme.typography.bodyMedium)
                }
            }
            TextButton(onClick = aoSalvar, modifier = Modifier.align(Alignment.End)) { Text("⭐ Salvar refeição") }
        } else if (anterior.isNotEmpty()) {
            TextButton(onClick = { aoRepetir(anterior) }) {
                Text("↺ $rotuloDeRepetir · ${resumoDosItens(anterior.size, anterior.somar().kcal)}")
            }
        }
    }
}

@Composable
private fun ExerciciosCartao(
    exercicios: List<Exercicio>,
    movimento: Movimento?,
    aoAdicionar: () -> Unit,
    aoTocar: (Exercicio) -> Unit,
) {
    Cartao {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🏋️", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Exercícios", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${exercicios.sumOf { it.kcal }} kcal gastas", style = MaterialTheme.typography.bodyMedium)
            }
            FilledIconButton(onClick = aoAdicionar) {
                Icon(Icons.Filled.Add, contentDescription = "Registrar exercício")
            }
        }
        movimento?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                textoDoMovimento(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        exercicios.forEach { e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { aoTocar(e) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(e.descricao, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${e.minutos} min",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("~${e.kcal} kcal", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun EditarRegistro(
    registro: Registro,
    aoSalvar: (Double, Refeicao) -> Unit,
    aoApagar: () -> Unit,
    aoFechar: () -> Unit,
) {
    val contexto = LocalContext.current
    val medidas = remember(registro.alimento.nome) { MedidasNoApp.de(contexto)[registro.alimento.nome].orEmpty() }
    var gramas by remember { mutableStateOf(paraCampo(registro.gramas)) }
    var marcada by remember { mutableStateOf(Medidas.marcada(registro.gramas, medidas)) }
    var refeicao by remember { mutableStateOf(registro.refeicao) }
    var escolhendoRefeicao by remember { mutableStateOf(false) }
    val valor = lerNumero(gramas)
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(registro.alimento.nome) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CampoQuantidade(
                    gramas,
                    {
                        if (it != gramas) marcada = null
                        gramas = it
                    },
                    sufixo = unidade(registro.alimento),
                )
                MedidasCaseiras(medidas, marcada, unidade(registro.alimento)) {
                    marcada = it
                    gramas = paraCampo(it.gramas)
                }
                if (valor != null) {
                    Text("${inteiro(registro.alimento.kcal(valor))} kcal")
                }
                Box {
                    TextButton(onClick = { escolhendoRefeicao = true }) { Text("Refeição: ${refeicao.titulo} ▾") }
                    DropdownMenu(expanded = escolhendoRefeicao, onDismissRequest = { escolhendoRefeicao = false }) {
                        Refeicao.entries.forEach { r ->
                            DropdownMenuItem(
                                text = { Text("${r.emoji} ${r.titulo}") },
                                onClick = {
                                    refeicao = r
                                    escolhendoRefeicao = false
                                },
                            )
                        }
                    }
                }
                // Fora do lugar do "Cancelar", para não apagar sem querer.
                TextButton(onClick = {
                    aoApagar()
                    aoFechar()
                }) { Text("🗑️ Apagar do diário", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (valor != null && valor > 0) aoSalvar(valor, refeicao)
                    aoFechar()
                },
                enabled = valor != null && valor > 0,
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

/** Diálogo com um campo de texto livre (treino, correção, item esquecido). */
@Composable
fun PedirTexto(titulo: String, exemplo: String, botao: String, aoEnviar: (String) -> Unit, aoFechar: () -> Unit) {
    var texto by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = aoFechar,
        // Um toque fora não joga fora o que foi digitado.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(titulo) },
        text = {
            // O campo é a única coisa do quadro: o teclado já vem aberto.
            val foco = rememberFocoAoAbrir()
            OutlinedTextField(
                value = texto,
                onValueChange = { texto = it },
                placeholder = { Text(exemplo) },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(foco),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    aoEnviar(texto.trim())
                    aoFechar()
                },
                enabled = texto.isNotBlank(),
            ) { Text(botao) }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}
