package com.rafaelnm90.calorias

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate

/*
 * A aba Ajustes: o perfil que calcula a meta de calorias, a fase da dieta, as
 * metas de água e de jejum, os lembretes, a chave do Gemini, a jornada de
 * hábitos e a cópia de segurança. O perfil, a atividade, o objetivo, a água e
 * o jejum e os lembretes ficam fechados, com os valores numa linha, e abrem no
 * toque. Nada é gravado até tocar em Salvar (a barra que aparece embaixo quando
 * há mudança), menos o interruptor da jornada, que vale na hora, e a
 * restauração de uma cópia.
 */

/**
 * [aoMontarJornada] abre a tela Montar a jornada, em tela cheia; [aoPendencia] diz se há algo não
 * salvo; com [abrirPerfil], o Perfil já vem aberto (o "Definir" do peso meta, na aba Peso).
 */
@Composable
fun AjustesTela(aoMontarJornada: () -> Unit, aoPendencia: (Boolean) -> Unit, abrirPerfil: Boolean = false) {
    // Depois de restaurar uma cópia, os campos recomeçam do que voltou: senão o Salvar
    // gravaria por cima o que estava digitado antes.
    var restauracoes by rememberSaveable { mutableIntStateOf(0) }
    key(restauracoes) {
        FormularioDeAjustes(aoMontarJornada, aoPendencia, aoRestaurar = { restauracoes++ }, abrirPerfil = abrirPerfil)
    }
}

@Composable
private fun FormularioDeAjustes(
    aoMontarJornada: () -> Unit,
    aoPendencia: (Boolean) -> Unit,
    aoRestaurar: () -> Unit,
    abrirPerfil: Boolean,
) {
    val contexto = LocalContext.current
    val ajustes = remember { Ajustes.de(contexto) }
    val salvo by ajustes.perfil.collectAsStateWithLifecycle()
    val jornadaAjustes = remember { JornadaAjustes.de(contexto) }
    val jornada by jornadaAjustes.salva.collectAsStateWithLifecycle()
    val versao = remember {
        runCatching { contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName }.getOrNull()
    }

    var sexo by rememberSaveable { mutableStateOf(salvo.sexo) }
    var ano by rememberSaveable { mutableStateOf(salvo.anoNascimento.toString()) }
    var altura by rememberSaveable { mutableStateOf(if (salvo.alturaCm > 0) paraCampo(salvo.alturaCm) else "") }
    var peso by rememberSaveable { mutableStateOf(if (salvo.pesoKg > 0) paraCampo(salvo.pesoKg) else "") }
    var pesoMeta by rememberSaveable { mutableStateOf(if (salvo.pesoMetaKg > 0) paraCampo(salvo.pesoMetaKg) else "") }
    var atividade by rememberSaveable { mutableStateOf(salvo.atividade) }
    var objetivo by rememberSaveable { mutableStateOf(salvo.objetivo) }
    var fase by rememberSaveable { mutableStateOf(salvo.fase) }
    var metaManual by rememberSaveable { mutableStateOf(salvo.metaManualKcal?.toString() ?: "") }
    var metaAgua by rememberSaveable { mutableStateOf(salvo.metaAguaManualMl?.toString() ?: "") }
    var copo by rememberSaveable { mutableStateOf(salvo.copoMl.toString()) }
    var metaJejum by rememberSaveable { mutableStateOf(salvo.metaJejumHoras.toString()) }
    var lembretes by rememberSaveable { mutableStateOf(salvo.lembretes) }
    // A chave fica fora do estado guardado pelo Android: ela só mora nas preferências.
    var chave by remember { mutableStateOf(salvo.chaveGemini) }
    // Com a chave já salva, o passo a passo e o campo só aparecem no Trocar.
    var trocandoChave by rememberSaveable { mutableStateOf(false) }

    // Os quadros abertos no toque. O que se digita mora aqui, e não neles: fechar um quadro, girar
    // a tela ou ir ao navegador e voltar não perde nada. Sem altura ou peso, o perfil já vem aberto.
    var perfilAberto by rememberSaveable { mutableStateOf(!salvo.preenchido || abrirPerfil) }
    var atividadeAberta by rememberSaveable { mutableStateOf(false) }
    var objetivoAberto by rememberSaveable { mutableStateOf(false) }
    var aguaAberta by rememberSaveable { mutableStateOf(false) }
    var lembretesAbertos by rememberSaveable { mutableStateOf(false) }

    // O celular pode bloquear os avisos (permissão negada ou desligados no Android): a chave
    // ligada aqui não avisa sozinha. Confere de novo ao voltar das configurações.
    var avisosBloqueados by remember { mutableStateOf(false) }
    fun conferirAvisos() {
        avisosBloqueados = !NotificationManagerCompat.from(contexto).areNotificationsEnabled()
    }
    LifecycleResumeEffect(Unit) {
        conferirAvisos()
        onPauseOrDispose { }
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        conferirAvisos()
    }

    val novo = salvo.copy(
        sexo = sexo,
        anoNascimento = ano.toIntOrNull() ?: salvo.anoNascimento,
        alturaCm = lerNumero(altura) ?: 0.0,
        pesoKg = lerNumero(peso) ?: 0.0,
        pesoMetaKg = lerNumero(pesoMeta) ?: 0.0,
        atividade = atividade,
        objetivo = objetivo,
        fase = fase,
        metaManualKcal = lerInteiro(metaManual)?.takeIf { it > 0 },
        metaAguaManualMl = lerInteiro(metaAgua)?.takeIf { it > 0 },
        copoMl = lerInteiro(copo)?.takeIf { it > 0 } ?: salvo.copoMl,
        metaJejumHoras = lerNumero(metaJejum)?.toInt()?.takeIf { it in 1..72 } ?: salvo.metaJejumHoras,
        lembretes = lembretes,
        chaveGemini = chave,
        // Trocar o objetivo zera o ajuste da balança: a prévia já mostra a meta que será salva.
        ajusteKcal = if (objetivo == salvo.objetivo) salvo.ajusteKcal else 0,
    )
    // A montagem é outra tela e trocar de tela perde o que foi digitado: ela só abre com tudo
    // salvo. Os dois lados com uma casa, como os campos mostram: senão um peso salvo com duas
    // casas (80,35) contaria como mudança mesmo depois do Salvar.
    val temMudanca = novo.comoNosCampos() != salvo.comoNosCampos()
    SideEffect { aoPendencia(temMudanca) }
    DisposableEffect(Unit) { onDispose { aoPendencia(false) } }
    val anoAtual = LocalDate.now().year
    val metaKcal = Calculos.metaKcal(novo, anoAtual)
    val faixa = Calculos.faixaKcal(metaKcal)

    val erroAno = Conferir.ano(ano, anoAtual)
    val erroAltura = Conferir.altura(altura, lerNumero(altura))
    val erroPeso = Conferir.peso(peso, lerNumero(peso))
    val erroPesoMeta = Conferir.peso(pesoMeta, lerNumero(pesoMeta))
    val erroMeta = Conferir.calorias(metaManual, lerInteiro(metaManual))
    val erroAgua = Conferir.agua(metaAgua, lerInteiro(metaAgua))
    val erroCopo = Conferir.copo(copo, lerInteiro(copo))
    val erroJejum = Conferir.jejum(metaJejum, lerNumero(metaJejum))
    // O campo com erro fica longe do botão: o Salvar diz qual é.
    val comErro = listOfNotNull(
        "ano de nascimento".takeIf { erroAno != null },
        "altura".takeIf { erroAltura != null },
        "peso atual".takeIf { erroPeso != null },
        "peso meta".takeIf { erroPesoMeta != null },
        "meta de calorias".takeIf { erroMeta != null },
        "meta de água".takeIf { erroAgua != null },
        "tamanho do copo".takeIf { erroCopo != null },
        "meta de jejum".takeIf { erroJejum != null },
    )

    fun salvar() {
        if (comErro.isNotEmpty()) {
            Toast.makeText(contexto, "Confira: ${comErro.joinToString(", ")}", Toast.LENGTH_LONG).show()
            return
        }
        ajustes.salvar(novo)
        trocandoChave = false
        Lembrete.agendar(contexto, novo.lembretes)
        Toast.makeText(contexto, "Ajustes salvos", Toast.LENGTH_SHORT).show()
    }

    // O imePadding fora da rolagem: com o teclado aberto, a tela encolhe, os campos do fim
    // (a chave do Gemini) continuam alcançáveis e o Salvar fica acima do teclado.
    Column(Modifier.fillMaxSize().imePadding()) {
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Cartao {
            // A meta mostrada já é a do que está nos campos: diz que só vale depois de salvar.
            // Sem mudança não há o que salvar; o peso salvo (Float) é arredondado como nos campos.
            val aindaNaoVale = temMudanca && metaKcal != Calculos.metaKcal(salvo.comoNosCampos(), anoAtual)
            Text(
                "Sua meta: ${inteiro(metaKcal.toDouble())} kcal por dia" + if (aindaNaoVale) " (depois de salvar)" else "",
                fontWeight = FontWeight.Bold,
            )
            Text("Faixa do dia: ${inteiro(faixa.min)} a ${inteiro(faixa.max)} kcal", style = MaterialTheme.typography.bodyMedium)
            Text(
                explicacaoDaMeta(novo, anoAtual) { inteiro(it.toDouble()) },
                style = MaterialTheme.typography.bodySmall,
            )
            if (salvo.ajusteKcal != 0 && salvo.metaManualKcal == null && salvo.objetivo != Objetivo.MANTER) {
                TextButton(onClick = { ajustes.salvar(salvo.copy(ajusteKcal = 0)) }) {
                    Text("Tirar o ajuste da balança")
                }
            }
        }

        QuadroQueAbre(
            titulo = "Perfil",
            resumo = resumoDoPerfil(novo, anoAtual, ::paraCampo),
            aberto = perfilAberto,
            aoMudar = { perfilAberto = it },
            precisaAbrir = listOf(erroAno, erroAltura, erroPeso, erroPesoMeta).any { it != null },
        ) {
            Sexo.entries.forEach { s -> Opcao(s.titulo, sexo == s) { sexo = s } }
            Spacer(Modifier.height(4.dp))
            CampoNumero(ano, { ano = it }, "Ano de nascimento", erro = erroAno)
            CampoNumero(altura, { altura = it }, "Altura", sufixo = "cm", erro = erroAltura)
            CampoNumero(
                peso,
                { peso = it },
                "Peso atual",
                sufixo = "kg",
                ajuda = "Só para a conta da meta. A pesagem se anota na aba Peso.",
                erro = erroPeso,
            )
            CampoNumero(pesoMeta, { pesoMeta = it }, "Peso meta", sufixo = "kg", erro = erroPesoMeta)
        }

        QuadroQueAbre(
            titulo = "Atividade física",
            resumo = atividade.titulo,
            aberto = atividadeAberta,
            aoMudar = { atividadeAberta = it },
        ) {
            Atividade.entries.forEach { a -> Opcao(a.titulo, atividade == a) { atividade = a } }
        }

        QuadroQueAbre(
            titulo = "Objetivo e fase",
            resumo = resumoDoObjetivo(novo) { inteiro(it.toDouble()) },
            aberto = objetivoAberto,
            aoMudar = { objetivoAberto = it },
            aviso = avisoDaMetaManual(lerInteiro(metaManual), sexo),
            precisaAbrir = erroMeta != null,
        ) {
            Objetivo.entries.forEach { o -> Opcao(o.titulo, objetivo == o) { objetivo = o } }
            if (objetivo != Objetivo.MANTER) {
                Spacer(Modifier.height(8.dp))
                Text("Fase da dieta", fontWeight = FontWeight.Bold)
                Text(
                    "Começando agora? Fase 1. Já tem experiência? Fase 2. A cada 7 dias o app pergunta como " +
                        "estão a fome e a energia e sugere a fase.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Fase.entries.forEach { f ->
                    val sinal = if (objetivo == Objetivo.PERDER) "−" else "+"
                    Opcao(
                        // O espaço que não quebra deixa o número e o "kcal" na mesma linha.
                        "Fase ${f.numero}, ${f.nome} ($sinal${f.ajusteKcal}\u00A0kcal)",
                        fase == f,
                        detalhe = f.explicacao,
                    ) { fase = f }
                }
            }
            Spacer(Modifier.height(8.dp))
            CampoNumero(
                metaManual,
                { metaManual = it },
                "Meta de calorias à mão (opcional)",
                sufixo = "kcal",
                ajuda = avisoDaMetaManual(lerInteiro(metaManual), sexo) ?: "Vazio = calcular pelo perfil e pela fase.",
                erro = erroMeta,
            )
        }

        QuadroQueAbre(
            titulo = "Água e jejum",
            resumo = resumoDaAguaEJejum(novo) { inteiro(it.toDouble()) },
            aberto = aguaAberta,
            aoMudar = { aguaAberta = it },
            aviso = avisoDoJejum(lerNumero(metaJejum)),
            precisaAbrir = listOf(erroAgua, erroCopo, erroJejum).any { it != null },
        ) {
            CampoNumero(
                metaAgua,
                { metaAgua = it },
                "Meta de água à mão (opcional)",
                sufixo = "ml",
                ajuda = "Vazio = 35 ml por kg (${inteiro(Calculos.metaAguaMl(novo.copy(metaAguaManualMl = null)).toDouble())} ml). " +
                    "Bebida alcoólica e refrigerante somam o volume na meta do dia.",
                erro = erroAgua,
            )
            CampoNumero(copo, { copo = it }, "Tamanho do copo", sufixo = "ml", erro = erroCopo)
            // O máximo é 72 h; acima de 24 h, só o aviso.
            CampoNumero(
                metaJejum,
                { metaJejum = it },
                "Meta de jejum",
                sufixo = "horas",
                ajuda = avisoDoJejum(lerNumero(metaJejum)),
                erro = erroJejum,
            )
        }

        QuadroQueAbre(
            titulo = "Lembretes",
            resumo = if (lembretes) "Ligados, das 8h às 22h" else "Desligados",
            aberto = lembretesAbertos,
            aoMudar = { lembretesAbertos = it },
            // Ligados com os avisos bloqueados, nada avisa: é erro a resolver.
            precisaAbrir = lembretes && avisosBloqueados,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Avisa da água e da comida atrasadas para a hora, do jejum cumprido, do check-in " +
                        "semanal e do relatório do dia, das 8h às 22h. Nada de comida durante o jejum.",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = lembretes,
                    onCheckedChange = { ligado ->
                        lembretes = ligado
                        if (ligado && avisosBloqueados && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
            }
            if (lembretes && avisosBloqueados) {
                Text(
                    "⚠️ O celular está bloqueando os avisos deste app: nenhum lembrete vai aparecer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = {
                    contexto.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName),
                    )
                }) { Text("Abrir os avisos do app") }
            }
        }

        Cartao {
            val temChave = salvo.chaveGemini.isNotBlank()
            if (temChave && !trocandoChave && chave == salvo.chaveGemini) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Chave do Gemini (IA)", fontWeight = FontWeight.Bold)
                        Text(
                            "Chave cadastrada",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { trocandoChave = true }) { Text("Trocar") }
                }
            } else {
                Text("Chave do Gemini (IA)", fontWeight = FontWeight.Bold)
                Text(
                    "1. Entre em aistudio.google.com com a sua conta do Google.\n" +
                        "2. Toque em Get API key e depois em Create API key.\n" +
                        "3. Copie o código e cole aqui. Ele fica só neste celular.",
                    style = MaterialTheme.typography.bodySmall,
                )
                CampoDaChave(chave) { chave = it }
                if (temChave) {
                    TextButton(onClick = {
                        chave = salvo.chaveGemini
                        trocandoChave = false
                    }) { Text("Cancelar a troca") }
                }
            }
        }

        Cartao {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Jornada de hábitos", fontWeight = FontWeight.Bold)
                    Text(
                        "Um hábito por vez, começando pela bebida com açúcar, conferido pelo seu diário. " +
                            "Desligada, o app fica como sempre foi. Liga e desliga na hora, sem o Salvar.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.width(8.dp))
                // Desligar não apaga nada: ligar de novo volta de onde parou.
                Switch(checked = jornada.ligada, onCheckedChange = { jornadaAjustes.ligar(it) })
            }
            if (jornada.ligada) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = aoMontarJornada, enabled = !temMudanca, modifier = Modifier.fillMaxWidth()) {
                    Text("Montar a jornada")
                }
                if (temMudanca) {
                    Text(
                        "Salve os ajustes antes de montar a jornada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        CopiaCartao(aoRestaurar)

        Text(
            "Alimentos: Tabela Brasileira de Composição de Alimentos (TACO, NEPA/UNICAMP) e " +
                "Open Food Facts (licença ODbL). Gasto do corpo: fórmula de Mifflin-St Jeor. IA: Google Gemini.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        versao?.let {
            Text(
                "Versão $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AtualizacaoNosAjustes(temMudanca)
    }
    if (temMudanca) {
        Surface(shadowElevation = 8.dp) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Há mudanças não salvas",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { salvar() }) { Text("Salvar") }
            }
        }
    }
    }
}

/**
 * Um quadro de Ajustes que abre no toque: fechado, mostra os valores numa linha e, embaixo, o
 * [aviso] (atenção sem ser erro). Com [precisaAbrir] (um erro), abre sozinho e não fecha;
 * resolvido, continua aberto, para não sumir no meio da digitação.
 */
@Composable
private fun QuadroQueAbre(
    titulo: String,
    resumo: String,
    aberto: Boolean,
    aoMudar: (Boolean) -> Unit,
    aviso: String? = null,
    precisaAbrir: Boolean = false,
    conteudo: @Composable ColumnScope.() -> Unit,
) {
    SideEffect { if (precisaAbrir && !aberto) aoMudar(true) }
    val mostrando = aberto || precisaAbrir
    Cartao {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = !precisaAbrir,
                    onClickLabel = if (mostrando) "Fechar" else "Abrir",
                    role = Role.Button,
                ) { aoMudar(!aberto) }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(titulo, fontWeight = FontWeight.Bold)
                if (!mostrando) {
                    Text(
                        resumo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    aviso?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = COR_AVISO) }
                }
            }
            if (!precisaAbrir) {
                Spacer(Modifier.width(8.dp))
                Text(if (mostrando) "Fechar ▴" else "Ver ▾", color = MaterialTheme.colorScheme.primary)
            }
        }
        if (mostrando) {
            Spacer(Modifier.height(8.dp))
            conteudo()
        }
    }
}

/**
 * O campo da chave do Gemini, escondida até o "Ver". No toque, a chave que está nele vem toda
 * selecionada: colar a nova troca em vez de emendar na antiga.
 */
@Composable
private fun CampoDaChave(chave: String, aoMudar: (String) -> Unit) {
    var mostrar by remember { mutableStateOf(false) }
    var campo by remember { mutableStateOf(TextFieldValue(chave)) }
    var focado by remember { mutableStateOf(false) }
    LaunchedEffect(focado) {
        if (focado) {
            // O toque põe o cursor depois de focar: a seleção vem logo em seguida.
            delay(50)
            campo = campo.copy(selection = TextRange(0, campo.text.length))
        }
    }
    OutlinedTextField(
        value = campo,
        onValueChange = { novo ->
            campo = novo.copy(text = novo.text.trim())
            aoMudar(campo.text)
        },
        label = { Text("Chave") },
        singleLine = true,
        visualTransformation = if (mostrar) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { mostrar = !mostrar }) {
                Text(if (mostrar) "Ocultar" else "Ver")
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focado = it.isFocused },
    )
}

/**
 * O perfil como os campos mostram, com uma casa: o peso volta das preferências como float
 * (80,3 vira 80,30000305) e o campo arredonda a 1 casa; nada disso é mudança não salva.
 */
private fun Perfil.comoNosCampos() = copy(
    alturaCm = lerNumero(paraCampo(alturaCm)) ?: 0.0,
    pesoKg = lerNumero(paraCampo(pesoKg)) ?: 0.0,
    pesoMetaKg = lerNumero(paraCampo(pesoMetaKg)) ?: 0.0,
)
