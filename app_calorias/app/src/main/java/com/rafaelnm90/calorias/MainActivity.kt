package com.rafaelnm90.calorias

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as CorAndroid
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import java.time.LocalTime

/*
 * A única Activity do app: o tema, a troca entre as abas (Diário, Peso, Ajustes),
 * a tela de adicionar alimento a uma refeição e a de montar a jornada de hábitos.
 * Ao abrir, liga os lembretes e pede a permissão de notificação.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Fundo claro sempre: ícones escuros na barra de status, mesmo com o celular no modo escuro.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(CorAndroid.TRANSPARENT, CorAndroid.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(CorAndroid.TRANSPARENT, CorAndroid.TRANSPARENT),
        )
        Lembrete.agendar(this, Ajustes.de(this).perfil.value.lembretes)
        setContent {
            TemaCalorias {
                App()
            }
        }
    }
}

private val Cores = lightColorScheme(
    primary = Color(0xFF1B7F5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F0D5),
    onPrimaryContainer = Color(0xFF002115),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCEE9DA),
    tertiary = Color(0xFF3D6373),
    tertiaryContainer = Color(0xFFC1E8FB),
    background = Color(0xFFF6F8F5),
    surface = Color(0xFFF6F8F5),
    surfaceVariant = Color(0xFFDCE5DD),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEFF3EF),
    surfaceContainerHigh = Color(0xFFF2F6F2),
    surfaceContainerHighest = Color(0xFFE3EAE4),
    error = Color(0xFFBA1A1A),
)

@Composable
fun TemaCalorias(conteudo: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Cores, content = conteudo)
}

private enum class Aba(val titulo: String) { DIARIO("Diário"), PESO("Peso"), AJUSTES("Ajustes") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun App() {
    var aba by rememberSaveable { mutableStateOf(Aba.DIARIO) }
    var dia by rememberSaveable { mutableStateOf(hoje()) }
    // Saveable: girar o celular ou o Android fechar o app com a câmera aberta não
    // pode tirar a pessoa da tela de adicionar (a foto chega nela).
    var adicionandoEm by rememberSaveable { mutableStateOf<Refeicao?>(null) }
    // O dia da adição fica preso ao abrir a tela: a volta da câmera depois da meia-noite
    // pode trocar o dia do Diário, mas a comida vai para o dia em que a pessoa tocou em +.
    var diaDaAdicao by rememberSaveable { mutableStateOf(dia) }
    // A tela Montar a jornada, aberta pelo Diário ou por Ajustes; saveable, como a de adicionar.
    var montandoJornada by rememberSaveable { mutableStateOf(false) }
    // Guardada aqui para o Diário não voltar ao topo depois de adicionar.
    val listaDoDiario = rememberLazyListState()
    // E os quadros abertos nele, que continuam abertos depois de outra tela. Nos Ajustes, não:
    // "Sair sem salvar" tem de descartar o digitado.
    val guardadas = rememberSaveableStateHolder()
    // Ajustes com algo não salvo: trocar de aba pergunta antes de jogar fora.
    var ajustesPendentes by remember { mutableStateOf(false) }
    var saindoPara by remember { mutableStateOf<Aba?>(null) }
    // O "Definir" do Peso abre os Ajustes já no Perfil, onde fica o peso meta; vale só nessa ida.
    var abrirPerfil by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(aba) { if (aba != Aba.AJUSTES) abrirPerfil = false }

    // Voltou ao app num dia novo: quem estava vendo "hoje" passa para o dia novo,
    // senão a comida seria gravada no dia de ontem.
    var ultimoHoje by rememberSaveable { mutableStateOf(hoje()) }
    // A hora, para o botão de adicionar do Diário mostrar e abrir a refeição da hora.
    var hora by remember { mutableIntStateOf(LocalTime.now().hour) }
    fun conferirODia() {
        val agora = hoje()
        dia = diaAoVoltar(dia, ultimoHoje, agora)
        ultimoHoje = agora
        hora = LocalTime.now().hour
    }
    LifecycleResumeEffect(Unit) {
        conferirODia()
        onPauseOrDispose { }
    }
    // Com o app aberto na virada da meia-noite também: o basal do resumo muda com a hora, e a
    // tela ficaria com o título "Hoje" e o conteúdo de um dia passado.
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            conferirODia()
        }
    }

    // Android 13 em diante: os lembretes só aparecem com a permissão de notificação.
    val contexto = LocalContext.current
    // A cada volta ao app, no máximo de 6 em 6 horas, procura versão nova e já a baixa.
    LifecycleResumeEffect(Unit) {
        Atualizador.procurar(contexto)
        onPauseOrDispose { }
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            Ajustes.de(contexto).perfil.value.lembretes &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val refeicao = adicionandoEm
    if (refeicao != null) {
        BackHandler { adicionandoEm = null }
        AdicionarTela(
            dia = diaDaAdicao,
            hojeAgora = ultimoHoje,
            refeicao = refeicao,
            aoVoltar = { adicionandoEm = null },
            aoTrocarRefeicao = { adicionandoEm = it },
        )
        return
    }

    if (montandoJornada) {
        BackHandler { montandoJornada = false }
        JornadaTela(
            aoVoltar = { montandoJornada = false },
            // Depois de montar, o Diário de hoje já mostra a etapa.
            aoComecar = {
                montandoJornada = false
                dia = hoje()
                aba = Aba.DIARIO
            },
        )
        return
    }

    // O voltar do sistema nos Ajustes também pergunta antes de perder o que não foi salvo.
    BackHandler(enabled = aba == Aba.AJUSTES && ajustesPendentes) { saindoPara = Aba.DIARIO }

    val refeicaoDaHora = Refeicao.daHora(hora)
    Scaffold(
        bottomBar = {
            Column {
                // Um toque lança na refeição da hora; dá para trocar no alto da tela seguinte.
                if (aba == Aba.DIARIO) {
                    BarraDeAdicionar(refeicaoDaHora) {
                        diaDaAdicao = dia
                        adicionandoEm = refeicaoDaHora
                    }
                }
                NavigationBar {
                    Aba.entries.forEach { a ->
                        NavigationBarItem(
                            selected = aba == a,
                            onClick = {
                                if (aba == Aba.AJUSTES && a != aba && ajustesPendentes) saindoPara = a else aba = a
                            },
                            icon = {
                                when (a) {
                                    Aba.DIARIO -> Icon(Icons.Filled.DateRange, contentDescription = null)
                                    Aba.PESO -> Icon(painterResource(R.drawable.ic_balanca), contentDescription = null)
                                    Aba.AJUSTES -> Icon(Icons.Filled.Settings, contentDescription = null)
                                }
                            },
                            label = { Text(a.titulo) },
                        )
                    }
                }
            }
        },
    ) { margens ->
        // Consumir as margens faz o imePadding das telas descontar a barra de baixo, sem vão
        // entre o teclado e o que fica acima dele.
        Box(Modifier.padding(margens).consumeWindowInsets(margens)) {
            when (aba) {
                Aba.DIARIO -> guardadas.SaveableStateProvider("diario") {
                    DiarioTela(
                        dia = dia,
                        aoMudarDia = { dia = it },
                        aoAdicionar = {
                            diaDaAdicao = dia
                            adicionandoEm = it
                        },
                        aoAbrirAjustes = { aba = Aba.AJUSTES },
                        aoMontarJornada = { montandoJornada = true },
                        lista = listaDoDiario,
                    )
                }
                Aba.PESO -> PesoTela(
                    aoAbrirAjustes = {
                        abrirPerfil = true
                        aba = Aba.AJUSTES
                    },
                    hojeTexto = ultimoHoje,
                )
                Aba.AJUSTES -> AjustesTela(
                    // O "Definir" já foi usado: voltar da jornada não abre o Perfil de novo.
                    aoMontarJornada = {
                        abrirPerfil = false
                        montandoJornada = true
                    },
                    aoPendencia = { ajustesPendentes = it },
                    abrirPerfil = abrirPerfil,
                )
            }
        }
    }

    saindoPara?.let { destino ->
        AlertDialog(
            onDismissRequest = { saindoPara = null },
            title = { Text("Sair sem salvar?") },
            text = { Text("As mudanças nos Ajustes ainda não foram salvas.") },
            confirmButton = {
                TextButton(onClick = {
                    saindoPara = null
                    aba = destino
                }) { Text("Sair sem salvar") }
            },
            dismissButton = { TextButton(onClick = { saindoPara = null }) { Text("Ficar") } },
        )
    }
}

/** O botão de adicionar do Diário, fixo acima das abas, com fundo próprio e o nome da refeição da hora. */
@Composable
private fun BarraDeAdicionar(refeicao: Refeicao, aoTocar: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Button(
            onClick = aoTocar,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(refeicao.adicionarAo)
        }
    }
}
