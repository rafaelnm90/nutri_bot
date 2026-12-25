package com.rafaelnm90.calorias

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

/*
 * A aba Ajustes: o perfil que calcula a meta de calorias, a fase da dieta, as
 * metas de água e de jejum, os lembretes, a chave do Gemini, a jornada de
 * hábitos e a cópia de segurança. Nada é gravado até tocar em Salvar (a barra
 * que aparece embaixo quando há mudança), menos o interruptor da jornada, que
 * vale na hora, e a restauração de uma cópia.
 */

/** Onde o workflow do APK publica cada versão. */
private const val VERSAO_MAIS_NOVA = "https://github.com/rafaelnm90/nutri_bot/releases/latest"

/** [aoMontarJornada] abre a tela Montar a jornada, em tela cheia; [aoPendencia] diz se há algo não salvo. */
@Composable
fun AjustesTela(aoMontarJornada: () -> Unit, aoPendencia: (Boolean) -> Unit) {
    // Depois de restaurar uma cópia, os campos recomeçam do que voltou: senão o Salvar
    // gravaria por cima o que estava digitado antes.
    var restauracoes by rememberSaveable { mutableIntStateOf(0) }
    key(restauracoes) { FormularioDeAjustes(aoMontarJornada, aoPendencia, aoRestaurar = { restauracoes++ }) }
}

@Composable
private fun FormularioDeAjustes(
    aoMontarJornada: () -> Unit,
    aoPendencia: (Boolean) -> Unit,
    aoRestaurar: () -> Unit,
) {
    val contexto = LocalContext.current
    val ajustes = remember { Ajustes.de(contexto) }
    val salvo by ajustes.perfil.collectAsStateWithLifecycle()
    val jornadaAjustes = remember { JornadaAjustes.de(contexto) }
    val jornada by jornadaAjustes.salva.collectAsStateWithLifecycle()
    val versao = remember {
        runCatching { contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName }.getOrNull()
    }
    val navegador = LocalUriHandler.current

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
    var mostrarChave by remember { mutableStateOf(false) }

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
            Text("Faixa aceita: ${inteiro(faixa.min)} a ${inteiro(faixa.max)} kcal", style = MaterialTheme.typography.bodyMedium)
            Text(
                when {
                    novo.metaManualKcal != null -> "Meta digitada por você."
                    novo.preenchido -> "Gasto do dia ${inteiro(Calculos.gastoDiario(novo, anoAtual))} kcal " +
                        "(fórmula de Mifflin-St Jeor) " + when (novo.objetivo) {
                            Objetivo.PERDER -> "menos ${novo.fase.ajusteKcal} kcal da fase ${novo.fase.numero}"
                            Objetivo.GANHAR -> "mais ${novo.fase.ajusteKcal} kcal da fase ${novo.fase.numero}"
                            Objetivo.MANTER -> "para manter o peso"
                        } + when {
                            novo.objetivo == Objetivo.MANTER || novo.ajusteKcal == 0 -> ""
                            novo.ajusteKcal > 0 -> ", e mais ${novo.ajusteKcal} kcal pela balança"
                            else -> ", e menos ${-novo.ajusteKcal} kcal pela balança"
                        } + if (Calculos.metaNoMinimoSeguro(novo, anoAtual)) {
                            ", limitada ao mínimo seguro de ${inteiro(minimoSeguro(novo.sexo).toDouble())} kcal."
                        } else {
                            "."
                        }
                    else -> "Preencha altura e peso para calcular."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (salvo.ajusteKcal != 0 && salvo.metaManualKcal == null && salvo.objetivo != Objetivo.MANTER) {
                TextButton(onClick = { ajustes.salvar(salvo.copy(ajusteKcal = 0)) }) {
                    Text("Tirar o ajuste da balança")
                }
            }
        }

        Cartao {
            Text("Perfil", fontWeight = FontWeight.Bold)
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

        Cartao {
            Text("Atividade física", fontWeight = FontWeight.Bold)
            Atividade.entries.forEach { a -> Opcao(a.titulo, atividade == a) { atividade = a } }
        }

        Cartao {
            Text("Objetivo", fontWeight = FontWeight.Bold)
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

        Cartao {
            Text("Água e jejum", fontWeight = FontWeight.Bold)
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

        Cartao {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Lembretes", fontWeight = FontWeight.Bold)
                    Text(
                        "Avisa da água e da comida atrasadas para a hora, do jejum cumprido, do check-in " +
                            "semanal e do relatório do dia, das 8h às 22h. Nada de comida durante o jejum.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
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
            Text("Chave do Gemini (IA)", fontWeight = FontWeight.Bold)
            Text(
                "1. Entre em aistudio.google.com com a sua conta do Google.\n" +
                    "2. Toque em Get API key e depois em Create API key.\n" +
                    "3. Copie o código e cole aqui. Ele fica só neste celular.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(
                value = chave,
                onValueChange = { chave = it.trim() },
                label = { Text("Chave") },
                singleLine = true,
                visualTransformation = if (mostrarChave) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { mostrarChave = !mostrarChave }) {
                        Text(if (mostrarChave) "Ocultar" else "Ver")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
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
                "Open Food Facts (licença ODbL). IA: Google Gemini.",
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
        // O app não se atualiza sozinho: o botão leva à página da versão mais nova.
        TextButton(onClick = { runCatching { navegador.openUri(VERSAO_MAIS_NOVA) } }) {
            Text("Baixar a versão mais nova")
        }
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
 * O perfil como os campos mostram, com uma casa: o peso volta das preferências como float
 * (80,3 vira 80,30000305) e o campo arredonda a 1 casa; nada disso é mudança não salva.
 */
private fun Perfil.comoNosCampos() = copy(
    alturaCm = lerNumero(paraCampo(alturaCm)) ?: 0.0,
    pesoKg = lerNumero(paraCampo(pesoKg)) ?: 0.0,
    pesoMetaKg = lerNumero(paraCampo(pesoMetaKg)) ?: 0.0,
)
