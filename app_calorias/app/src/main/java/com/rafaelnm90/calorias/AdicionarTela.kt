package com.rafaelnm90.calorias

import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Tela de adicionar alimento a uma refeição (a do título, que dá para trocar). Os caminhos:
 *   - busca nos recentes, nos alimentos criados, nas receitas e na tabela TACO;
 *   - refeições salvas e receitas montadas no app;
 *   - foto do prato (câmera ou galeria), que o Gemini transforma em itens;
 *   - código de barras, procurado nos alimentos já lidos e no Open Food Facts;
 *   - descrição em texto ("2 ovos e 1 pão francês"), também pelo Gemini.
 * O que a IA estima passa por uma revisão antes de entrar no diário.
 * Um alimento salvo com valor errado é corrigido (ou apagado) no lápis dele.
 */

/** Um lançamento feito na tela de adicionar: os registros dele e o que o rodapé mostra. */
private data class Lancamento(val ids: List<Long>, val texto: String)

/**
 * [hojeAgora] é o dia de hoje que o app viu ao voltar para a frente: muda depois da
 * meia-noite e refaz o título, que passa a mostrar o dia da comida.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdicionarTela(
    dia: String,
    hojeAgora: String,
    refeicao: Refeicao,
    aoVoltar: () -> Unit,
    aoTrocarRefeicao: (Refeicao) -> Unit,
) {
    val contexto = LocalContext.current
    val banco = remember { Banco.de(contexto) }
    val ajustes = remember { Ajustes.de(contexto) }
    val perfil by ajustes.perfil.collectAsStateWithLifecycle()
    val versao by banco.versao.collectAsStateWithLifecycle()
    val taco = remember { TacoNoApp.de(contexto) }
    val categorias = remember { categoriaPorNome(taco) }

    var termo by rememberSaveable { mutableStateOf("") }
    val meus = remember(versao) { banco.meusAlimentos() }
    // Um alimento que mudou de nome não aparece duas vezes, com o nome antigo e o novo.
    val recentes = remember(versao) { comCorrecoes(banco.recentes(), meus, taco).distinctBy { it.nome } }
    // Na tela, a ordem é a de quando ela abriu: o lançado pelo "+" pularia para o alto, e o toque
    // seguinte cairia em outro alimento.
    val ordemAoAbrir = remember { recentes.map { it.nome } }
    val recentesNaTela = remember(recentes) { naOrdemDeAntes(recentes, ordemAoAbrir) }
    // Refeição salva também leva o que foi corrigido depois de guardada.
    val salvas = remember(versao) {
        banco.refeicoesSalvas().map { it.copy(itens = comValoresDeAgora(it.itens, meus, taco)) }
    }
    val resultados = remember(termo, versao) {
        val salvos = meus.map { it.alimento }
        if (termo.isBlank()) emptyList() else Busca.buscar(recentes + salvos + taco, termo, usados = recentes + salvos)
    }
    val dica = remember(termo) { Busca.dica(termo) }
    fun avisoDe(a: Alimento) = Preparo.aviso(a, a.categoria ?: categorias[a.nome])
    // O rodapé: o que já há no dia em que a comida entra e a meta dele, a mesma do Diário.
    val doDia = remember(versao, dia) { banco.registrosDoDia(dia) }
    val metaDeAgora = Calculos.metaKcal(perfil, LocalDate.now().year)
    val metaDoDia = remember(versao, dia, hojeAgora, metaDeAgora) {
        Calculos.metaKcalNoDia(dia, hoje(), metaDeAgora, banco.metasEntre(dia, dia))
    }

    var escolhido by remember { mutableStateOf<Alimento?>(null) }
    val revisados = remember { mutableStateListOf<ItemRevisado>() }
    var revisando by remember { mutableStateOf(false) }
    // O que a IA leu na balança da foto e a frase sobre o que usou da imagem.
    var balanca by remember { mutableStateOf<LeituraBalanca?>(null) }
    var observacao by remember { mutableStateOf("") }
    var corrigindo by remember { mutableStateOf<Int?>(null) }
    var acrescentando by remember { mutableStateOf(false) }
    val pedidos = rememberPedidos()
    var aviso by remember { mutableStateOf<String?>(null) }
    // A descrição fica guardada até virar itens: a IA que falha ou não entende não a apaga.
    var descricao by rememberSaveable { mutableStateOf("") }
    var criandoComCodigo by remember { mutableStateOf<String?>(null) }
    var criando by remember { mutableStateOf(false) }
    var descrevendo by remember { mutableStateOf(false) }
    var escolhendoFoto by remember { mutableStateOf(false) }
    var escolhendoGordura by remember { mutableStateOf(false) }
    var adicionados by remember { mutableIntStateOf(0) }
    var escolhendoRefeicao by remember { mutableStateOf(false) }
    var montandoReceita by rememberSaveable { mutableStateOf(false) }
    // O alimento salvo sendo corrigido; sem o número dele, o do mesmo código de barras.
    var editando by remember { mutableStateOf<Pair<Long?, Alimento>?>(null) }
    var apagandoSalva by remember { mutableStateOf<RefeicaoSalva?>(null) }
    // Os lançamentos feitos aqui, para desfazer um toque errado sem sair: um por vez, do último para trás.
    var lancamentos by remember { mutableStateOf(emptyList<Lancamento>()) }
    var nomeNovo by remember { mutableStateOf("") }
    // O último "+" dos recentes, para um toque repetido não lançar duas vezes.
    var ultimoRapido by remember { mutableStateOf<Pair<String, Long>?>(null) }

    fun lancou(ids: List<Long>, texto: String) {
        adicionados += ids.size
        lancamentos = lancamentos + Lancamento(ids, texto)
        termo = ""
    }

    fun adicionar(alimento: Alimento, gramas: Double) {
        // A quantidade vem antes do nome: um nome comprido é cortado no rodapé.
        val medidas = MedidasNoApp.de(contexto)[alimento.nome].orEmpty()
        val quanto = Medidas.marcada(gramas, medidas)?.let { Medidas.descrever(it) }
            ?: "${paraCampo(gramas)} ${unidade(alimento)}"
        lancou(listOf(banco.adicionar(dia, refeicao, alimento, gramas)), "$quanto · ${alimento.nome}")
    }

    /** O "+" dos recentes: lança na hora a quantidade que a linha mostra. */
    fun lancarDeNovo(alimento: Alimento, gramas: Double) {
        val agora = SystemClock.elapsedRealtime()
        ultimoRapido?.let { (nome, quando) -> if (nome == alimento.nome && agora - quando < 1000) return }
        ultimoRapido = alimento.nome to agora
        adicionar(alimento, gramas)
    }

    fun desfazer() {
        val ultimo = lancamentos.lastOrNull() ?: return
        ultimo.ids.forEach { banco.apagarRegistro(it) }
        adicionados -= ultimo.ids.size
        lancamentos = lancamentos.dropLast(1)
        // Desfeito, o mesmo "+" já pode lançar de novo.
        ultimoRapido = null
    }

    /** Chama a IA; com itens, entrega a aoReceber; sem itens, mostra o que ela respondeu. */
    fun pedirIa(mensagem: String, pedido: suspend () -> RespostaIa, aoReceber: (RespostaIa) -> Unit) {
        if (perfil.chaveGemini.isBlank()) {
            aviso = "Para usar a IA, cadastre a chave do Gemini em Ajustes (aba Ajustes, no fim da página)."
            return
        }
        pedidos.fazer(mensagem) {
            val resposta = pedido()
            if (resposta.itens.isEmpty()) {
                aviso = resposta.resposta.ifBlank {
                    "A IA não reconheceu nenhum alimento. Tente de novo ou busque pelo nome."
                }
            } else {
                aoReceber(resposta)
            }
        }
    }

    /** Abre a revisão com os itens novos da IA; com balança, já somando o peso que ela mostra. */
    fun revisar(resposta: RespostaIa) {
        revisados.clear()
        revisados.addAll(resposta.itens.map { ItemRevisado.de(it) })
        balanca = resposta.balanca
        observacao = resposta.observacao
        resposta.balanca?.let { pesar(revisados, it.comidaG(it.recipienteG)) }
        revisando = true
    }

    fun analisarFoto(uri: Uri) = pedirIa(
        "Analisando a sua imagem…",
        {
            // Maior que o padrão: os números do visor da balança são pequenos na foto.
            val jpeg = withContext(Dispatchers.IO) { Imagens.jpegReduzido(contexto, uri, ladoMax = 1600) }
            Gemini.estimarFoto(perfil.chaveGemini, jpeg)
        },
        ::revisar,
    )

    fun corrigir(indice: Int, correcao: String) {
        val item = revisados.getOrNull(indice) ?: return
        val enviado = item.comoEstimado()
        pedirIa(
            "Ajustando os valores conforme o seu pedido…",
            { Gemini.corrigirItem(perfil.chaveGemini, enviado, correcao) },
        ) { resposta ->
            val posicao = revisados.indexOf(item)
            if (posicao >= 0) {
                val quantias = Pesagem.corrigidos(
                    Quantia(item.estimada, fixa = item.fixa), enviado.gramas, resposta.itens.map { it.gramas },
                )
                revisados.removeAt(posicao)
                revisados.addAll(
                    posicao,
                    resposta.itens.zip(quantias) { novo, q ->
                        ItemRevisado.de(novo, item.naBalanca).apply {
                            estimada = q.base
                            fixa = q.fixa
                        }
                    },
                )
            }
        }
    }

    fun calcularComIa(texto: String) = pedirIa(
        "Lendo a sua mensagem…",
        { Gemini.estimarTexto(perfil.chaveGemini, texto) },
        ::revisar,
    )

    fun acrescentar(descricao: String) = pedirIa(
        "Incluindo no prato…",
        { Gemini.estimarTexto(perfil.chaveGemini, descricao) },
    ) { resposta ->
        resposta.itens.forEach {
            val novo = ItemRevisado.de(it)
            // A bebida esquecida costuma estar num copo ao lado, fora da balança.
            if (unidade(novo.alimento) == "ml") novo.naBalanca = false
            revisados.add(novo)
        }
    }

    val uriFoto = remember {
        val pasta = File(contexto.cacheDir, "fotos").apply { mkdirs() }
        FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", File(pasta, "prato.jpg"))
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) analisarFoto(uriFoto)
    }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) analisarFoto(uri)
    }

    fun buscarCodigo(codigo: String) {
        val salvo = banco.porCodigo(codigo)
        if (salvo != null) {
            escolhido = salvo
            return
        }
        if (codigoDeBalanca(codigo)) {
            aviso = "Esse código é da etiqueta da balança do mercado, que muda a cada pesagem. Busque o alimento pelo nome."
            return
        }
        pedidos.fazer("Buscando o produto…") {
            val produto = OpenFoodFacts.buscar(codigo)
            val alimento = produto?.alimento
            if (alimento != null) {
                // Guardado para a próxima leitura não depender da internet.
                banco.salvarMeuAlimento(alimento)
                escolhido = alimento
            } else {
                nomeNovo = produto?.nome.orEmpty()
                criandoComCodigo = codigo
            }
        }
    }

    fun lerCodigo() {
        val opcoes = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            // Código pequeno ou amassado: aproxima sozinho e deixa digitar o número.
            .enableAutoZoom()
            .allowManualInput()
            .build()
        GmsBarcodeScanning.getClient(contexto, opcoes).startScan()
            .addOnSuccessListener { lido -> lido.rawValue?.let { buscarCodigo(it) } }
            .addOnFailureListener { e -> aviso = "Não deu para abrir o leitor de código: ${e.message}" }
    }

    if (montandoReceita) {
        ReceitaTela(
            buscar = { t ->
                val salvos = meus.map { it.alimento }
                Busca.buscar(recentes + salvos + taco, t, usados = recentes + salvos)
            },
            avisoDe = ::avisoDe,
            aoSalvar = { receita ->
                banco.salvarMeuAlimento(receita)
                montandoReceita = false
                // Já pergunta quantas porções entram nesta refeição.
                escolhido = receita
            },
            aoVoltar = { montandoReceita = false },
        )
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    // Fora de hoje, o dia aparece embaixo: é nele que a comida entra.
                    Column(Modifier.clickable { escolhendoRefeicao = true }) {
                        Text("${refeicao.adicionarAo} ▾", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        DropdownMenu(expanded = escolhendoRefeicao, onDismissRequest = { escolhendoRefeicao = false }) {
                            Refeicao.entries.forEach { r ->
                                DropdownMenuItem(
                                    text = { Text("${r.emoji} ${r.titulo}") },
                                    onClick = {
                                        escolhendoRefeicao = false
                                        aoTrocarRefeicao(r)
                                    },
                                )
                            }
                        }
                        if (dia != hojeAgora || dia != hoje()) {
                            Text(
                                tituloDoDia(dia),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = aoVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
            )
        },
    ) { margens ->
        Column(
            Modifier
                .padding(margens)
                .fillMaxSize(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BotaoCaminho("📷", "Foto", Modifier.weight(1f)) { escolhendoFoto = true }
                BotaoCaminho("▦", "Código", Modifier.weight(1f)) { lerCodigo() }
                BotaoCaminho("✍️", "Descrever", Modifier.weight(1f)) { descrevendo = true }
            }
            OutlinedTextField(
                value = termo,
                onValueChange = { termo = it },
                placeholder = { Text(refeicao.oQueComeu, style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                // Sem nada digitado, o lugar do X não fica reservado: sobra largura para a pergunta.
                trailingIcon = if (termo.isNotEmpty()) {
                    {
                        IconButton(onClick = { termo = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Limpar")
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            )
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                if (termo.isBlank()) {
                    if (taco.isNotEmpty()) {
                        item {
                            // Os cozidos da tabela vêm sem óleo e sem sal: é o que mais fica de fora.
                            TextButton(onClick = { escolhendoGordura = true }) {
                                Text("🫒 Óleo, manteiga ou sal do preparo")
                            }
                        }
                    }
                    if (salvas.isNotEmpty()) {
                        item { Secao("Refeições salvas") }
                        items(salvas, key = { "salva-" + it.nome }) { s ->
                            LinhaSalva(
                                s,
                                aoUsar = { lancou(banco.adicionarVarios(dia, refeicao, s.itens), s.nome) },
                                aoApagar = { apagandoSalva = s },
                            )
                        }
                    }
                    if (recentesNaTela.isNotEmpty()) {
                        item {
                            Secao("Recentes")
                            Text(
                                "O + lança essa quantidade na hora. Toque no nome para mudar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(recentesNaTela) { a ->
                            LinhaAlimento(a, avisoDe(a), aoLancar = { gramas -> lancarDeNovo(a, gramas) }) {
                                escolhido = a
                            }
                        }
                    }
                    if (meus.isNotEmpty()) {
                        item { Secao("Meus alimentos") }
                        items(meus) { m ->
                            val a = m.alimento
                            LinhaAlimento(a, avisoDe(a), aoEditar = { editando = m.id to a }) { escolhido = a }
                        }
                    }
                    if (recentes.isEmpty() && meus.isEmpty()) {
                        item {
                            Text(
                                "Busque pelo nome, tire uma foto do prato, leia o código de barras " +
                                    "ou descreva o que comeu.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                } else {
                    dica?.let {
                        item {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = COR_AVISO,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                    items(resultados) { a -> LinhaAlimento(a, avisoDe(a)) { escolhido = a } }
                    if (resultados.isEmpty()) {
                        item {
                            Text(
                                if (taco.isEmpty()) {
                                    "A tabela TACO ainda não está neste app. Use foto, código ou descrição."
                                } else {
                                    "Nada encontrado. Tente outra palavra, ou peça a conta à IA."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                    item {
                        TextButton(onClick = { calcularComIa(termo.trim()) }) {
                            Text("✨ Calcular \"${termo.trim()}\" com a IA")
                        }
                    }
                }
                item {
                    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            nomeNovo = termo.trim().replaceFirstChar { it.uppercase() }
                            criando = true
                        }) { Text("+ Criar alimento") }
                        TextButton(onClick = { montandoReceita = true }) { Text("+ Criar receita") }
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                // Linha própria, na largura toda: ao lado dos botões ela quebraria em três.
                Text(
                    fraseAoAdicionar(refeicao, doDia, metaDoDia) { inteiro(it.toDouble()) },
                    style = MaterialTheme.typography.bodyMedium,
                )
                // Com o teclado aberto sobra pouca altura para a lista: só a contagem sai.
                val comTeclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (!comTeclado) {
                            Text(
                                when (adicionados) {
                                    0 -> "Nenhum item adicionado"
                                    1 -> "1 item adicionado"
                                    else -> "$adicionados itens adicionados"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // "Desfazer" ao lado do que ele desfaz; junto do "Pronto", a contagem quebraria em duas.
                        lancamentos.lastOrNull()?.let { ultimo ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Duas linhas cabem na altura do botão: o nome aparece sem crescer o rodapé.
                                Text(
                                    "✓ ${ultimo.texto}",
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = { desfazer() }) { Text("Desfazer") }
                            }
                        }
                    }
                    Button(onClick = aoVoltar) { Text("Pronto") }
                }
            }
        }
    }

    escolhido?.let { a ->
        Quantidade(
            alimento = a,
            aviso = avisoDe(a),
            aoAdicionar = { gramas -> adicionar(a, gramas) },
            aoFechar = { escolhido = null },
            // Produto do código de barras com valor errado: corrige antes de lançar.
            aoCorrigir = a.codigoBarras?.let { codigo ->
                {
                    escolhido = null
                    editando = null to (banco.porCodigo(codigo) ?: a)
                }
            },
        )
    }
    editando?.let { (id, antes) ->
        NovoAlimento(
            codigo = antes.codigoBarras,
            inicial = antes,
            aoSalvar = { novo ->
                banco.salvarMeuAlimento(novo, trocaId = id)
                // Vindo do produto lido, volta para a quantidade já com os valores certos.
                if (id == null) escolhido = novo
            },
            aoFechar = { editando = null },
            aoApagar = id?.let { numero -> { banco.apagarMeuAlimento(numero) } },
        )
    }
    apagandoSalva?.let { s ->
        AlertDialog(
            onDismissRequest = { apagandoSalva = null },
            title = { Text("Apagar \"${s.nome}\"?") },
            text = { Text("O que já está no diário continua lá.") },
            confirmButton = {
                TextButton(onClick = {
                    banco.apagarRefeicaoSalva(s.nome)
                    apagandoSalva = null
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { apagandoSalva = null }) { Text("Cancelar") } },
        )
    }
    if (revisando) {
        RevisaoIa(
            revisados = revisados,
            balanca = balanca,
            observacao = observacao,
            aoCorrigir = { corrigindo = it },
            aoAcrescentar = { acrescentando = true },
            aoAdicionar = { escolhas ->
                val nome = escolhas.singleOrNull()?.first?.nome ?: "${escolhas.size} itens"
                lancou(banco.adicionarVarios(dia, refeicao, escolhas), nome)
            },
            aoFechar = {
                revisando = false
                revisados.clear()
            },
        )
    }
    corrigindo?.let { i ->
        PedirTexto(
            titulo = "Corrigir: ${revisados.getOrNull(i)?.alimento?.nome.orEmpty()}",
            exemplo = "Ex.: eram 2 pedaços; foi frito e não assado; não foi pão de queijo, foi pão de leite",
            botao = "Corrigir",
            aoEnviar = { corrigir(i, it) },
            aoFechar = { corrigindo = null },
        )
    }
    if (acrescentando) {
        PedirTexto(
            titulo = "O que mais tinha no prato?",
            exemplo = "Ex.: esqueci 1 copo de suco natural de 200 ml",
            botao = "Incluir",
            aoEnviar = { acrescentar(it) },
            aoFechar = { acrescentando = false },
        )
    }
    if (escolhendoGordura) {
        AlertDialog(
            onDismissRequest = { escolhendoGordura = false },
            title = { Text("Do preparo") },
            text = {
                Column {
                    DO_PREPARO.forEach { (rotulo, nome, gramas) ->
                        val alimento = taco.firstOrNull { it.nome == nome } ?: return@forEach
                        Opcao(rotulo, marcada = false) {
                            escolhendoGordura = false
                            escolhido = alimento.copy(porcaoG = gramas)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { escolhendoGordura = false }) { Text("Cancelar") } },
        )
    }
    if (escolhendoFoto) {
        AlertDialog(
            onDismissRequest = { escolhendoFoto = false },
            title = { Text("Foto do prato") },
            text = { Text("A IA reconhece os alimentos e estima as quantidades. Você revisa antes de adicionar.") },
            confirmButton = {
                TextButton(onClick = {
                    escolhendoFoto = false
                    camera.launch(uriFoto)
                }) { Text("Tirar foto") }
            },
            dismissButton = {
                TextButton(onClick = {
                    escolhendoFoto = false
                    galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Escolher da galeria") }
            },
        )
    }
    if (descrevendo) {
        Descrever(
            inicial = descricao,
            aoEnviar = { texto ->
                descricao = texto
                pedirIa("Lendo a sua mensagem…", { Gemini.estimarTexto(perfil.chaveGemini, texto) }) { resposta ->
                    descricao = ""
                    revisar(resposta)
                }
            },
            aoFechar = { descrevendo = false },
        )
    }
    if (criando || criandoComCodigo != null) {
        NovoAlimento(
            codigo = criandoComCodigo,
            nomeInicial = nomeNovo,
            aoSalvar = { novo ->
                banco.salvarMeuAlimento(novo)
                escolhido = novo
            },
            aoFechar = {
                criando = false
                criandoComCodigo = null
                nomeNovo = ""
            },
        )
    }
    JanelasDosPedidos(pedidos)
    aviso?.let { Aviso(it) { aviso = null } }
}

@Composable
private fun BotaoCaminho(emoji: String, rotulo: String, modifier: Modifier, aoTocar: () -> Unit) {
    OutlinedButton(onClick = aoTocar, modifier = modifier.heightIn(min = 64.dp), contentPadding = PaddingValues(4.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, style = MaterialTheme.typography.titleLarge)
            Text(rotulo, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun Secao(titulo: String) {
    Text(
        titulo,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

/** O atalho do que vai no preparo: o nome na tela, o da tabela TACO e a quantidade comum. */
private val DO_PREPARO = listOf(
    Triple("Óleo de soja", "Óleo, de soja", 10.0),
    Triple("Azeite", "Azeite, de oliva, extra virgem", 10.0),
    Triple("Manteiga", "Manteiga, com sal", 10.0),
    // 1 g de sal tem uns 400 mg de sódio.
    Triple("Sal", "Sal, grosso", 1.0),
)

/** [aoLancar]: o "+" vira um botão que lança na hora a quantidade da linha, sem abrir nada. */
@Composable
internal fun LinhaAlimento(
    a: Alimento,
    aviso: String?,
    aoEditar: (() -> Unit)? = null,
    aoLancar: ((Double) -> Unit)? = null,
    aoTocar: () -> Unit,
) {
    val contexto = LocalContext.current
    val medidas = remember(a.nome) { MedidasNoApp.de(contexto)[a.nome].orEmpty() }
    // A linha mostra o que a quantidade abre: "1 unidade (50 g)" ou os gramas.
    val gramas = Medidas.inicial(a.porcaoG, medidas)
    val quanto = "${paraCampo(gramas)} ${unidade(a)}"
    val emMedidas = Medidas.marcada(gramas, medidas)?.let { "${Medidas.descrever(it)} ($quanto)" }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = aoTocar)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(a.nome, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(emMedidas ?: quanto, "${inteiro(a.kcal(gramas))} kcal", origemNaLinha(a.origem))
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (aviso != null) Text(aviso, style = MaterialTheme.typography.bodySmall, color = COR_AVISO)
            }
            if (aoEditar != null) {
                IconButton(onClick = aoEditar) { Icon(Icons.Filled.Edit, contentDescription = "Corrigir ${a.nome}") }
            }
            if (aoLancar != null) {
                FilledTonalIconButton(onClick = { aoLancar(gramas) }) {
                    Icon(Icons.Filled.Add, contentDescription = "Lançar ${a.nome}, ${emMedidas ?: quanto}")
                }
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Escolher a quantidade",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

@Composable
private fun LinhaSalva(s: RefeicaoSalva, aoUsar: () -> Unit, aoApagar: () -> Unit) {
    var ultimoToque by remember { mutableLongStateOf(0L) }
    // A linha e o "+" lançam direto: um toque duplo não pode gravar a refeição duas vezes.
    fun usar() {
        val agora = SystemClock.elapsedRealtime()
        if (agora - ultimoToque > 1000) {
            ultimoToque = agora
            aoUsar()
        }
    }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { usar() }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("⭐ ${s.nome}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${resumoDosItens(s.itens.size, s.kcal)}: ${s.itens.joinToString { it.first.nome }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = aoApagar) { Icon(Icons.Filled.Delete, contentDescription = "Apagar ${s.nome}") }
            FilledTonalIconButton(onClick = { usar() }) {
                Icon(Icons.Filled.Add, contentDescription = "Lançar ${s.nome}")
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

@Composable
internal fun LinhaValores(a: Alimento, gramas: Double) {
    Text(
        "${inteiro(a.kcal(gramas))} kcal · Carb ${umaCasa(a.carb(gramas))} g · " +
            "Prot ${umaCasa(a.prot(gramas))} g · Gord ${umaCasa(a.gord(gramas))} g",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
internal fun Quantidade(
    alimento: Alimento,
    aviso: String?,
    aoAdicionar: (Double) -> Unit,
    aoFechar: () -> Unit,
    aoCorrigir: (() -> Unit)? = null,
    botao: String = "Adicionar",
) {
    val contexto = LocalContext.current
    val medidas = remember(alimento.nome) { MedidasNoApp.de(contexto)[alimento.nome].orEmpty() }
    var texto by remember { mutableStateOf(paraCampo(Medidas.inicial(alimento.porcaoG, medidas))) }
    var marcada by remember { mutableStateOf(Medidas.marcada(Medidas.inicial(alimento.porcaoG, medidas), medidas)) }
    val gramas = lerNumero(texto)
    val valido = gramas != null && gramas > 0
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(alimento.nome) },
        text = {
            // Com o teclado aberto e letra grande, o nome e os avisos podem passar da tela.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CampoQuantidade(
                    texto,
                    {
                        // Número digitado à mão não é mais a medida marcada.
                        if (it != texto) marcada = null
                        texto = it
                    },
                    sufixo = unidade(alimento),
                    ajuda = alimento.porcaoNome?.let {
                        if (alimento.origem == ORIGEM_OFF) "Porção do rótulo: $it" else "Porção: $it"
                    },
                )
                MedidasCaseiras(medidas, marcada, unidade(alimento)) {
                    marcada = it
                    texto = paraCampo(it.gramas)
                }
                if (gramas != null && valido) LinhaValores(alimento, gramas)
                if (aviso != null) Text(aviso, style = MaterialTheme.typography.bodySmall, color = COR_AVISO)
                avisoDasCalorias(alimento)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = COR_AVISO)
                }
                if (aoCorrigir != null) TextButton(onClick = aoCorrigir) { Text("✏️ Corrigir os valores") }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (gramas != null && valido) aoAdicionar(gramas)
                    aoFechar()
                },
                enabled = valido,
            ) { Text(botao) }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

/** Uma linha da revisão: marcada ou não, e a quantidade que a pessoa ajustou. */
class ItemRevisado(val alimento: Alimento, marcado: Boolean, gramas: String, naBalanca: Boolean = true) {
    var marcado by mutableStateOf(marcado)
    var gramas by mutableStateOf(gramas)
    var naBalanca by mutableStateOf(naBalanca)

    /**
     * A quantidade do item sem a balança, de onde ela reparte o peso: a estimativa da IA ou a que a
     * pessoa digitou nele.
     */
    var estimada = lerNumero(gramas) ?: 0.0

    /** A pessoa digitou ou corrigiu a quantidade: a balança não a muda. */
    var fixa by mutableStateOf(false)

    /** Como a IA vê o item agora, com a quantidade ajustada, para pedir uma correção. */
    fun comoEstimado(): ItemEstimado {
        val g = lerNumero(gramas)?.takeIf { it > 0 } ?: alimento.porcaoG ?: 100.0
        return ItemEstimado(
            nome = alimento.nome,
            gramas = g,
            kcal = alimento.kcal(g),
            prot = alimento.prot(g),
            carb = alimento.carb(g),
            gord = alimento.gord(g),
            micros = alimento.micros(g),
            aguaExtraMl = if (alimento.pedeAgua) g else 0.0,
        )
    }

    companion object {
        fun de(item: ItemEstimado, naBalanca: Boolean = item.naBalanca) =
            ItemRevisado(item.comoAlimento(), true, paraCampo(item.gramas), naBalanca)
    }
}

/** Divide o peso da comida entre os itens marcados que estavam na balança (ver Pesagem.repartir). */
private fun pesar(revisados: List<ItemRevisado>, comidaG: Double) {
    val pesados = revisados.map { it.marcado && it.naBalanca }
    val novas = Pesagem.repartir(revisados.map { Quantia(it.estimada, fixa = it.fixa) }, pesados, comidaG)
    revisados.forEachIndexed { i, r -> if (pesados[i] && !r.fixa) r.gramas = paraCampo(novas[i].gramas) }
}

/**
 * O peso que manda na divisão: o que a foto mostrou ou o que a pessoa digita. Com o prato na conta,
 * desconta o prato vazio.
 */
@Composable
private fun QuadroDaBalanca(
    revisados: List<ItemRevisado>,
    balanca: LeituraBalanca?,
    aberto: Boolean,
    aoAbrir: () -> Unit,
) {
    // remember, como a revisão: um valor guardado pelo Android voltaria na análise seguinte.
    var visor by remember(balanca) { mutableStateOf(balanca?.let { paraCampo(it.visorG) }.orEmpty()) }
    var comPrato by remember(balanca) { mutableStateOf((balanca?.recipienteG ?: 0.0) > 0) }
    var prato by remember(balanca) {
        mutableStateOf(balanca?.recipienteG?.takeIf { it > 0 }?.let { paraCampo(it) }.orEmpty())
    }
    if (!aberto) {
        TextButton(onClick = aoAbrir) { Text("⚖️ Pesei na balança") }
        return
    }
    val lido = lerNumero(visor) ?: 0.0
    val recipiente = if (comPrato) lerNumero(prato) ?: 0.0 else 0.0
    val comida = LeituraBalanca(lido).comidaG(recipiente)
    val naBalanca = revisados.filter { it.marcado && it.naBalanca }
    val soma = naBalanca.sumOf { lerNumero(it.gramas) ?: 0.0 }
    // O que a pessoa digitou fica: sem outro item, ou sem peso que sobre, não há o que dividir.
    val daParaDividir = naBalanca.any { !it.fixa } && comida > naBalanca.filter { it.fixa }.sumOf { it.estimada }

    // Sem peso (campo apagado), as quantidades voltam à estimativa.
    fun aplicar(total: Double) = pesar(revisados, total)

    Column(Modifier.padding(bottom = 8.dp)) {
        CampoNumero(visor, { visor = it; aplicar(LeituraBalanca(lerNumero(it) ?: 0.0).comidaG(recipiente)) }, "Peso na balança", sufixo = "g")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = comPrato,
                onCheckedChange = {
                    comPrato = it
                    aplicar(LeituraBalanca(lido).comidaG(if (it) lerNumero(prato) ?: 0.0 else 0.0))
                },
            )
            Text("O peso inclui o prato", Modifier.weight(1f))
        }
        if (comPrato) {
            CampoNumero(prato, { prato = it; aplicar(LeituraBalanca(lido).comidaG(lerNumero(it) ?: 0.0)) }, "Prato vazio", sufixo = "g")
        }
        val problema = when {
            lido <= 0 -> null
            comida <= 0 -> "O prato pesa tanto quanto o visor ou mais: confira os dois pesos."
            naBalanca.isEmpty() -> "Nenhum item está na balança: toque em \"Fora da balança\" no que está nela."
            else -> null
        }
        if (problema != null) {
            Text(problema, style = MaterialTheme.typography.bodySmall, color = COR_AVISO)
        } else if (comida > 0) {
            Text(
                "A comida na balança pesa ${inteiro(comida)} g" +
                    if (abs(soma - comida) >= 1) ", e os itens somam ${inteiro(soma)} g." else ", já dividida nos itens.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (abs(soma - comida) >= 1 && daParaDividir) {
                TextButton(onClick = { aplicar(comida) }) { Text("Dividir os ${inteiro(comida)} g nos itens") }
            }
        }
    }
}

@Composable
private fun RevisaoIa(
    revisados: List<ItemRevisado>,
    balanca: LeituraBalanca?,
    observacao: String,
    aoCorrigir: (Int) -> Unit,
    aoAcrescentar: () -> Unit,
    aoAdicionar: (List<Pair<Alimento, Double>>) -> Unit,
    aoFechar: () -> Unit,
) {
    val escolhas = revisados.mapNotNull { r ->
        val g = lerNumero(r.gramas)
        if (r.marcado && g != null && g > 0) r.alimento to g else null
    }
    val totalKcal = escolhas.sumOf { (a, g) -> a.kcal(g) }
    // Com o quadro da balança aberto, cada item também diz se está nela.
    var balancaAberta by remember(balanca) { mutableStateOf(balanca != null) }
    // A análise custou um pedido à IA: um toque fora ou o voltar sem querer não a apagam.
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = false),
        title = { Text("A IA encontrou") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (observacao.isNotBlank()) {
                    Text("👀 $observacao", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                }
                QuadroDaBalanca(revisados, balanca, balancaAberta) { balancaAberta = true }
                revisados.forEachIndexed { i, r ->
                  // A chave leva o campo de gramas junto do item, mesmo com um corrigido no meio.
                  key(r) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = r.marcado, onCheckedChange = { r.marcado = it })
                        Column(Modifier.weight(1f)) {
                            Text(r.alimento.nome, fontWeight = FontWeight.Bold)
                            val g = lerNumero(r.gramas)
                            if (g != null) LinhaValores(r.alimento, g)
                            Text(
                                "✏️ Corrigir",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .clickable { aoCorrigir(i) }
                                    .padding(vertical = 4.dp),
                            )
                            if (balancaAberta) {
                                Text(
                                    if (r.naBalanca) "⚖️ Na balança ✓" else "⚖️ Fora da balança",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier
                                        .clickable {
                                            r.naBalanca = !r.naBalanca
                                            // Fora da balança, volta a valer a estimativa.
                                            if (!r.naBalanca) r.gramas = paraCampo(r.estimada)
                                        }
                                        .padding(vertical = 4.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        CampoGramas(
                            r.gramas,
                            { texto ->
                                // Só número novo refaz a base: mexer o cursor não conta.
                                if (texto != r.gramas) {
                                    r.gramas = texto
                                    r.estimada = lerNumero(texto) ?: 0.0
                                    r.fixa = true
                                }
                            },
                            unidade(r.alimento),
                            Modifier.width(96.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                  }
                }
                TextButton(onClick = aoAcrescentar) { Text("➕ Esqueci um item") }
                Text(
                    "Total: ${inteiro(totalKcal)} kcal. " + if (balanca != null) {
                        "Confira o peso lido e os itens."
                    } else {
                        "Confira as quantidades: a IA estima pelo tamanho na foto."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    aoAdicionar(escolhas)
                    aoFechar()
                },
                enabled = escolhas.isNotEmpty(),
            ) { Text("Adicionar (${escolhas.size})") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun Descrever(inicial: String, aoEnviar: (String) -> Unit, aoFechar: () -> Unit) {
    // O cursor começa no fim: a descrição que a IA não entendeu volta aqui para ser completada.
    var campo by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(inicial, TextRange(inicial.length)))
    }
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("O que você comeu?") },
        text = {
            val foco = rememberFocoAoAbrir()
            OutlinedTextField(
                value = campo,
                onValueChange = { campo = it },
                placeholder = { Text("Ex.: 4 colheres de arroz, 1 concha de feijão e 1 bife grelhado") },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(foco),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    aoEnviar(campo.text.trim())
                    aoFechar()
                },
                enabled = campo.text.isNotBlank(),
            ) { Text("Calcular") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun NovoAlimento(
    codigo: String?,
    aoSalvar: (Alimento) -> Unit,
    aoFechar: () -> Unit,
    inicial: Alimento? = null,
    aoApagar: (() -> Unit)? = null,
    nomeInicial: String = "",
) {
    var nome by remember { mutableStateOf(inicial?.nome ?: nomeInicial) }
    var kcal by remember { mutableStateOf(inicial?.let { paraCampo(it.kcal100) }.orEmpty()) }
    var prot by remember { mutableStateOf(inicial?.let { paraCampo(it.prot100) }.orEmpty()) }
    var carb by remember { mutableStateOf(inicial?.let { paraCampo(it.carb100) }.orEmpty()) }
    var gord by remember { mutableStateOf(inicial?.let { paraCampo(it.gord100) }.orEmpty()) }
    var acucar by remember { mutableStateOf(acucarNoCampo(inicial)?.let { paraCampo(it) }.orEmpty()) }
    var porcao by remember { mutableStateOf(inicial?.porcaoG?.let { paraCampo(it) }.orEmpty()) }
    var fibra by remember {
        mutableStateOf(inicial?.micros100?.fibra?.takeIf { it > 0 }?.let { paraCampo(it) }.orEmpty())
    }
    var sodio by remember {
        mutableStateOf(inicial?.micros100?.sodio?.takeIf { it > 0 }?.let { paraCampo(it) }.orEmpty())
    }
    var apagando by remember { mutableStateOf(false) }
    if (apagando && aoApagar != null) {
        AlertDialog(
            onDismissRequest = { apagando = false },
            title = { Text("Apagar \"${inicial?.nome}\"?") },
            text = { Text("O que já está no diário continua lá.") },
            confirmButton = {
                TextButton(onClick = {
                    aoApagar()
                    aoFechar()
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { apagando = false }) { Text("Cancelar") } },
        )
    }
    val kcalLida = lerNumero(kcal)
    val valido = nome.isNotBlank() && kcalLida != null
    val alimento = kcalLida?.let {
        val g = lerNumero(porcao)?.takeIf { p -> p > 0 }
        val protLida = lerNumero(prot) ?: 0.0
        val carbLido = lerNumero(carb) ?: 0.0
        val gordLida = lerNumero(gord) ?: 0.0
        if (inicial == null) {
            alimentoFeitoAMao(
                nome, it, protLida, carbLido, gordLida, g, codigo, lerNumero(acucar), lerNumero(fibra), lerNumero(sodio),
            )
        } else {
            corrigirAlimento(
                inicial, nome, it, protLida, carbLido, gordLida, g, lerNumero(acucar), lerNumero(fibra), lerNumero(sodio),
            )
        }
    }
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = {
            Text(
                when {
                    inicial != null -> "Corrigir alimento"
                    // O Open Food Facts conhece o produto, mas sem as calorias.
                    codigo != null && nomeInicial.isNotEmpty() -> "Produto sem calorias"
                    codigo != null -> "Produto não encontrado"
                    else -> "Criar alimento"
                }
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (inicial == null && codigo != null) {
                    Text(
                        if (nomeInicial.isEmpty()) {
                            "O código $codigo não está no Open Food Facts. Copie os valores do rótulo " +
                                "(por 100 g) e ele fica salvo para a próxima vez."
                        } else {
                            "O Open Food Facts conhece este produto, mas sem as calorias. Copie os valores do " +
                                "rótulo (por 100 g) e ele fica salvo para a próxima vez."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = nome,
                    onValueChange = { nome = it },
                    label = { Text("Nome") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                CampoNumero(kcal, { kcal = it }, "Calorias em 100 g", sufixo = "kcal")
                CampoNumero(carb, { carb = it }, "Carboidratos em 100 g", sufixo = "g")
                CampoNumero(acucar, { acucar = it }, "Açúcar em 100 g (opcional)", sufixo = "g")
                CampoNumero(prot, { prot = it }, "Proteínas em 100 g", sufixo = "g")
                CampoNumero(gord, { gord = it }, "Gorduras em 100 g", sufixo = "g")
                CampoNumero(fibra, { fibra = it }, "Fibra em 100 g (opcional)", sufixo = "g")
                CampoNumero(sodio, { sodio = it }, "Sódio em 100 g (opcional)", sufixo = "mg")
                CampoNumero(porcao, { porcao = it }, "Porção (opcional)", sufixo = "g")
                alimento?.let { a ->
                    avisoDasCalorias(a)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = COR_AVISO) }
                }
                if (aoApagar != null) {
                    TextButton(onClick = { apagando = true }) {
                        Text("Apagar este alimento", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    alimento?.let(aoSalvar)
                    aoFechar()
                },
                enabled = valido,
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}
