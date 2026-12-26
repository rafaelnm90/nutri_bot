package com.rafaelnm90.calorias

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

/*
 * A tela Montar a jornada, em tela cheia como a de adicionar comida: onde quer chegar
 * (peso, peso meta e objetivo do perfil), a pergunta de saúde, o que sai da rotina (com
 * cadeado), o cigarro, o que construir (água e proteína), o que reduzir e outro hábito. As regras ficam em Nutricao.kt
 * (Jornada) e o que é gravado, em Ajustes.kt (JornadaAjustes). Nada é gravado até o
 * botão, fixo embaixo.
 */

/**
 * [aoComecar] vem depois de gravar a montagem (e o perfil, se o peso, a meta ou o
 * objetivo mudaram): o app volta ao Diário de hoje, que já mostra a etapa.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JornadaTela(aoVoltar: () -> Unit, aoComecar: () -> Unit) {
    val contexto = LocalContext.current
    val ajustes = remember { Ajustes.de(contexto) }
    val jornada = remember { JornadaAjustes.de(contexto) }
    val perfil by ajustes.perfil.collectAsStateWithLifecycle()
    // Como estava ao abrir: é daí que saem as marcações e o texto do botão do fim.
    val salva = remember { jornada.salva.value }
    val pesoInicial = remember { if (perfil.pesoKg > 0) paraCampo(perfil.pesoKg) else "" }
    val metaInicial = remember { if (perfil.pesoMetaKg > 0) paraCampo(perfil.pesoMetaKg) else "" }

    // Tudo em rememberSaveable, em texto e valores simples: girar o celular no meio da
    // montagem não pode apagar as escolhas.
    var peso by rememberSaveable { mutableStateOf(pesoInicial) }
    var pesoMeta by rememberSaveable { mutableStateOf(metaInicial) }
    // Como a montagem abriu: sair com algo diferente disso pede confirmação.
    val objetivoAoAbrir = remember { perfil.objetivo }
    val saudeAoAbrir = remember { if (salva.montada) salva.seguro else null }
    val escolhasAoAbrir = remember {
        Jornada.escolhasParaTexto(
            if (salva.montada) Jornada.escolhasValidas(salva.escolhas, salva.seguro) else Jornada.escolhasIniciais(false)
        )
    }
    val outrosAoAbrir = remember { Jornada.outrosParaTexto(salva.outros) }
    var objetivo by rememberSaveable { mutableStateOf(objetivoAoAbrir) }
    // null: a pergunta de saúde ainda sem resposta; true: modo seguro.
    var saude by rememberSaveable { mutableStateOf<Boolean?>(saudeAoAbrir) }
    // As escolhas e os outros hábitos no mesmo texto das preferências da jornada.
    var escolhasTexto by rememberSaveable { mutableStateOf(escolhasAoAbrir) }
    var outrosTexto by rememberSaveable { mutableStateOf(outrosAoAbrir) }
    var outroNome by rememberSaveable { mutableStateOf("") }
    var perguntandoSair by rememberSaveable { mutableStateOf(false) }
    var bloqueio by remember { mutableStateOf<Bloqueio?>(null) }

    val escolhas = remember(escolhasTexto) { Jornada.escolhasDeTexto(escolhasTexto) }
    val outros = remember(outrosTexto) { Jornada.outrosDeTexto(outrosTexto) }
    val seguro = saude == true
    // A montagem como ficaria: o texto do fim diz qual etapa começa e a ordem delas.
    val previsao = Jornada.montar(salva.copy(ligada = true), seguro, escolhas, outros, LocalDate.now().toString())
    val falta = Jornada.faltaResponder(saude, escolhas)
    val pesoKg = lerNumero(peso) ?: 0.0
    val metaKg = lerNumero(pesoMeta) ?: 0.0
    // Só o impossível trava (um zero a mais, outra unidade); o IMC baixo é aviso, não trava.
    val erroPeso = Conferir.peso(peso, lerNumero(peso))
    val erroPesoMeta = Conferir.peso(pesoMeta, lerNumero(pesoMeta))
    val pesoComErro = erroPeso != null || erroPesoMeta != null
    val mudou = peso != pesoInicial || pesoMeta != metaInicial || objetivo != objetivoAoAbrir ||
        saude != saudeAoAbrir || escolhasTexto != escolhasAoAbrir || outrosTexto != outrosAoAbrir ||
        outroNome.isNotBlank()
    BackHandler(enabled = mudou) { perguntandoSair = true }
    if (perguntandoSair) {
        AlertDialog(
            onDismissRequest = { perguntandoSair = false },
            title = { Text("Sair sem salvar?") },
            text = { Text("O que você escolheu nesta montagem se perde.") },
            confirmButton = { TextButton(onClick = aoVoltar) { Text("Sair sem salvar") } },
            dismissButton = { TextButton(onClick = { perguntandoSair = false }) { Text("Ficar") } },
        )
    }

    fun escolher(h: Habito, e: Escolha) {
        escolhasTexto = Jornada.escolhasParaTexto(escolhas + (h to e))
    }

    fun mudarSaude(sim: Boolean) {
        if (saude == sim) return
        saude = sim
        escolhasTexto = Jornada.escolhasParaTexto(Jornada.aoMudarSaude(escolhas, sim))
    }

    fun adicionarOutro(e: Escolha) {
        val nome = outroNome.trim()
        if (nome.isEmpty()) return
        if (e == Escolha.ELIMINAR) {
            val b = Jornada.bloqueioDeEliminar(nome)
            if (b != null) {
                bloqueio = b
                return
            }
        }
        val igual = outros.indexOfFirst { Busca.normalizar(it.nome) == Busca.normalizar(nome) }
        val novos = when {
            // O mesmo hábito escrito de novo só troca a escolha dele, sem repetir a linha.
            igual >= 0 -> outros.mapIndexed { i, o -> if (i == igual) o.copy(escolha = e) else o }
            outros.size < Jornada.MAX_OUTROS -> outros + OutroHabito(nome, e)
            else -> return
        }
        outrosTexto = Jornada.outrosParaTexto(novos)
        outroNome = ""
        bloqueio = null
    }

    fun comecar() {
        // Campo sem mudança fica com o valor exato do perfil (o texto arredonda a 1 casa), e
        // campo vazio não apaga o peso do perfil: isso se faz em Ajustes.
        val novoPerfil = perfil.copy(
            pesoKg = if (peso == pesoInicial || pesoKg <= 0) perfil.pesoKg else pesoKg,
            pesoMetaKg = if (pesoMeta == metaInicial || metaKg <= 0) perfil.pesoMetaKg else metaKg,
            objetivo = objetivo,
        )
        if (novoPerfil != perfil) ajustes.salvar(novoPerfil)
        jornada.montar(seguro, escolhas, outros)
        aoComecar()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Montar a jornada") },
                navigationIcon = {
                    IconButton(onClick = { if (mudou) perguntandoSair = true else aoVoltar() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
            )
        },
        // Fixo embaixo, à vista em qualquer ponto da tela, com o que falta em cima do botão.
        bottomBar = {
            // O Scaffold não dá margem à barra: o safeDrawing a tira de baixo da navegação e do teclado.
            Column(
                Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    falta?.let { TextoApagado(it) }
                    if (pesoComErro) TextoApagado("Confira o peso no alto da tela.")
                    Button(
                        onClick = { comecar() },
                        enabled = falta == null && !pesoComErro,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (salva.montada) "Salvar as escolhas" else "Começar a jornada")
                    }
                }
            }
        },
    ) { margens ->
        // Sem imePadding: a barra de baixo sobe com o teclado, e o conteúdo fica acima dela.
        Column(
            Modifier
                .padding(margens)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Um hábito por vez. O app confere pelo seu diário, e um toque corrige o que ele não vê.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Cartao {
                TituloDoCartao("🎯 Onde quer chegar")
                TextoApagado(
                    "Os mesmos dados do seu perfil em Ajustes: o que mudar aqui muda lá também, e a meta de " +
                        "calorias calculada acompanha."
                )
                // O mesmo rótulo de Ajustes: aqui o peso só muda o perfil, sem ir para o histórico da aba Peso.
                CampoNumero(peso, { peso = it }, "Peso atual", sufixo = "kg", erro = erroPeso)
                CampoNumero(pesoMeta, { pesoMeta = it }, "Peso meta", sufixo = "kg", erro = erroPesoMeta)
                Spacer(Modifier.height(8.dp))
                Text("Objetivo", fontWeight = FontWeight.Bold)
                Objetivo.entries.forEach { o -> Opcao(o.titulo, objetivo == o) { objetivo = o } }
                if (pesoKg > 0 && metaKg > 0) {
                    val diferenca = kotlin.math.abs(pesoKg - metaKg)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (diferenca < 0.05) {
                            "Você já está no peso meta."
                        } else {
                            "Hoje ${umaCasa(pesoKg)} kg, meta ${umaCasa(metaKg)} kg: faltam " +
                                "${if (pesoKg > metaKg) "perder" else "ganhar"} ${umaCasa(diferenca)} kg."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                // Com o sim na saúde (logo abaixo), a linha troca na hora pela do médico.
                Jornada.textoPrimeiraParada(pesoKg, metaKg, objetivo, seguro, ::umaCasa)?.let { texto ->
                    Spacer(Modifier.height(4.dp))
                    Text(texto, style = MaterialTheme.typography.bodyMedium)
                }
                // Aviso leve: nunca trava o botão do fim.
                Jornada.avisoImc(metaKg, perfil.alturaCm, perfil.idade(LocalDate.now().year))?.let { a ->
                    Spacer(Modifier.height(4.dp))
                    TextoApagado(
                        "ℹ️ Com ${umaCasa(metaKg)} kg, o IMC fica em ${umaCasa(a.imc)}, abaixo de " +
                            (if (a.minimo > 18.5) "22, o mínimo saudável a partir dos 60 anos" else "18,5, o mínimo saudável") +
                            ". Para a sua altura, o mínimo é ${umaCasa(a.pesoMinimoKg)} kg. " +
                            "Vale conversar com um médico ou nutricionista."
                    )
                }
            }

            Cartao {
                TituloDoCartao("🩺 Sua saúde")
                Text(Jornada.PERGUNTA_SAUDE, style = MaterialTheme.typography.bodyMedium)
                Opcao("Não, nenhum desses", saude == false) { mudarSaude(false) }
                Opcao("Sim, um ou mais desses", saude == true) { mudarSaude(true) }
                if (saude == true) {
                    Text(
                        Jornada.TEXTO_MODO_SEGURO,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                TextoApagado(Jornada.TEXTO_RESPOSTA_SAUDE)
            }

            Cartao {
                // No modo seguro a bebida com açúcar e os embutidos começam em Reduzir (o álcool, em
                // Eliminar): o título diz que eles também podem só diminuir.
                TituloDoCartao(if (seguro) "O que sai ou diminui na rotina" else "🔒 O que sai da rotina")
                Text(
                    if (seguro) {
                        "No modo seguro não há cadeado: escolha Eliminar, Reduzir com o teto sugerido ou Já não faço."
                    } else {
                        "O app toma a frente nestes três: são hábitos que não dá para manter de forma alguma. " +
                            "Meta zero, e um deslize não apaga o que você já conquistou. Se já não faz, marque " +
                            "Já não faço: o hábito começa como mantido."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                Habito.entries.filter { it.grupo == GrupoHabito.OBRIGATORIO }.forEachIndexed { i, h ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    BlocoHabito(h, seguro, escolhas[h]) { escolher(h, it) }
                }
                // Só um aviso, sem botões e sem etapa: a principal fonte já saiu dos alimentos.
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(Modifier.height(8.dp))
                TextoApagado(Jornada.TEXTO_GORDURA_TRANS)
            }

            Cartao {
                TituloDoCartao("🚭 Cigarro")
                // O título do cartão já é o nome do hábito.
                BlocoHabito(Habito.CIGARRO, seguro, escolhas[Habito.CIGARRO], comTitulo = false) {
                    escolher(Habito.CIGARRO, it)
                }
            }

            // No modo seguro não há etapa de água nem de proteína.
            if (!seguro) {
                Cartao {
                    TituloDoCartao("💪 O que você vai construir")
                    Text(
                        "Água e proteína na meta do app. Cada uma vira uma etapa, depois das de cima.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Habito.entries.filter { it.grupo == GrupoHabito.CONSTRUIR }.forEachIndexed { i, h ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        BlocoHabito(h, seguro, escolhas[h]) { escolher(h, it) }
                    }
                }
            }

            Cartao {
                TituloDoCartao("📉 O que você quer reduzir")
                Text(
                    "Escolha o que quer mudar; nada aqui é obrigatório. O teto é uma sugestão. Cada hábito vira " +
                        "uma etapa, uma por vez, depois das de cima.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Habito.entries.filter { it.grupo == GrupoHabito.REDUZIR }.forEachIndexed { i, h ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    BlocoHabito(h, seguro, escolhas[h]) { escolher(h, it) }
                }
            }

            Cartao {
                TituloDoCartao("✍️ Outro hábito")
                Text(
                    "Algo seu que não está na lista, como pão de queijo ou pipoca. Até ${Jornada.MAX_OUTROS}. " +
                        "Ele fica anotado, mas ainda não vira etapa.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = outroNome,
                    onValueChange = {
                        outroNome = it.take(Jornada.MAX_NOME_OUTRO)
                        bloqueio = null
                    },
                    label = { Text("Outro hábito") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                val podeAdicionar = outroNome.isNotBlank() && outros.size < Jornada.MAX_OUTROS
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { adicionarOutro(Escolha.ELIMINAR) },
                        enabled = podeAdicionar,
                        modifier = Modifier.weight(1f),
                    ) { Text("Eliminar") }
                    OutlinedButton(
                        onClick = { adicionarOutro(Escolha.REDUZIR) },
                        enabled = podeAdicionar,
                        modifier = Modifier.weight(1f),
                    ) { Text("Reduzir") }
                }
                // O porquê em cinza, nunca em vermelho: é uma explicação, não um erro.
                bloqueio?.let {
                    Spacer(Modifier.height(4.dp))
                    TextoApagado(it.explicacao)
                }
                outros.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${o.nome}: ${if (o.escolha == Escolha.ELIMINAR) "Eliminar" else "Reduzir"}",
                            Modifier.weight(1f),
                        )
                        TextButton(onClick = { outrosTexto = Jornada.outrosParaTexto(outros - o) }) { Text("Tirar") }
                    }
                }
            }

            Cartao {
                TituloDoCartao("🚀 Começar")
                Text(
                    Jornada.textoDaEtapaNaMontagem(salva, previsao),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun TituloDoCartao(texto: String) {
    Text(texto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

/** Texto de apoio em cinza: avisos leves, que nunca travam nada. */
@Composable
private fun TextoApagado(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Um hábito: o nome, o que conta, o teto ou a meta e os botões de escolha. O porquê, a troca e as
 * fontes abrem no toque, para a montagem não virar um texto sem fim. [comTitulo] falso quando o
 * cartão já tem o nome do hábito no título.
 */
@Composable
private fun BlocoHabito(
    h: Habito,
    seguro: Boolean,
    marcada: Escolha?,
    comTitulo: Boolean = true,
    aoEscolher: (Escolha) -> Unit,
) {
    // Chave própria de cada hábito: os blocos de um cartão vêm do mesmo ponto do código.
    var porQue by rememberSaveable(key = "porque_${h.id}") { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (comTitulo) {
            // O cadeado: o app toma a frente nos obrigatórios, menos no modo seguro.
            val cadeado = h.grupo == GrupoHabito.OBRIGATORIO && !seguro
            Text((if (cadeado) "🔒 " else "") + h.titulo, fontWeight = FontWeight.Bold)
        }
        Text(h.oQueConta, style = MaterialTheme.typography.bodySmall)
        // O tratamento de graça e o peso ficam à vista: pesam na decisão de parar.
        if (h == Habito.CIGARRO) {
            Text(Jornada.TEXTO_SUS, style = MaterialTheme.typography.bodyMedium)
            Text(Jornada.TEXTO_PESO_CIGARRO, style = MaterialTheme.typography.bodyMedium)
        }
        // Na água e na proteína o texto é a meta. O teto aparece nos de reduzir e, no modo seguro,
        // no obrigatório marcado em Reduzir. "Sugestão" serve a todos: no beliscar e no depois do
        // jantar, o texto não é um número.
        val construir = h.grupo == GrupoHabito.CONSTRUIR
        if (h.teto.isNotEmpty() && (construir || h.grupo == GrupoHabito.REDUZIR || marcada == Escolha.REDUZIR)) {
            Text("${if (construir) "Meta" else "Sugestão"}: ${Jornada.tetoDe(h, seguro)}", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(2.dp))
        // Os botões com a mesma altura; o rótulo de duas linhas fica no meio, sem pílula que o aperte.
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val forma = RoundedCornerShape(16.dp)
            val tamanho = Modifier.weight(1f).fillMaxHeight()
            Jornada.opcoes(h, seguro).forEach { e ->
                val texto = Jornada.rotulo(h, e, seguro)
                val rotulo: @Composable RowScope.() -> Unit = {
                    Text(texto, style = MaterialTheme.typography.labelMedium, maxLines = 2, textAlign = TextAlign.Center)
                }
                // O marcado é o botão cheio; os outros, contornados.
                if (e == marcada) {
                    Button({ aoEscolher(e) }, tamanho, shape = forma, contentPadding = PaddingValues(4.dp), content = rotulo)
                } else {
                    OutlinedButton({ aoEscolher(e) }, tamanho, shape = forma, contentPadding = PaddingValues(4.dp), content = rotulo)
                }
            }
        }
        TextButton(onClick = { porQue = !porQue }, contentPadding = PaddingValues(0.dp)) {
            Text(if (porQue) "Fechar ▴" else "Por quê e fontes ▾")
        }
        if (porQue) {
            if (h.motivo.isNotEmpty()) Text(h.motivo, style = MaterialTheme.typography.bodyMedium)
            if (h.troca.isNotEmpty()) {
                Text("${if (construir) "Dica" else "Troca"}: ${h.troca}", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "Fontes: ${h.fonte}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
