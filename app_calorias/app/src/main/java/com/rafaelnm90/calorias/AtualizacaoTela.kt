package com.rafaelnm90.calorias

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/*
 * Os avisos da atualização: o quadro no alto do Diário e a parte no fim dos Ajustes. Sem a
 * permissão de instalar apps, o botão explica e leva à tela do Android.
 */

/** Onde o workflow do APK publica cada versão, para baixar pelo navegador se o app não conseguir. */
private const val PAGINA_DAS_VERSOES = "https://github.com/rafaelnm90/nutri_bot/releases/latest"

@Composable
fun CartaoDaAtualizacao(pronta: EstadoDaAtualizacao.Pronta, aoAdiar: () -> Unit) {
    Cartao {
        Text("📦 Versão 1.${pronta.numero} do app", fontWeight = FontWeight.Bold)
        Text("Já está baixada. Confirme no Android; o seu diário continua.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotaoDeAtualizar(pronta, "Atualizar")
            TextButton(onClick = aoAdiar) { Text("Depois") }
        }
    }
}

@Composable
private fun BotaoDeAtualizar(pronta: EstadoDaAtualizacao.Pronta, texto: String) {
    val contexto = LocalContext.current
    var explicando by rememberSaveable { mutableStateOf(false) }
    // Voltou da tela do Android já com a permissão: segue para o instalador.
    val permissao = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Atualizador.podeInstalar(contexto)) Atualizador.instalar(contexto, pronta.arquivo)
    }
    Button(
        onClick = {
            if (Atualizador.podeInstalar(contexto)) Atualizador.instalar(contexto, pronta.arquivo) else explicando = true
        },
    ) { Text(texto) }
    if (explicando) {
        AlertDialog(
            onDismissRequest = { explicando = false },
            title = { Text("Permitir a atualização") },
            text = {
                Text(
                    "Na próxima tela, ligue \"Permitir desta fonte\" para o Calorias e volte. É uma vez só: " +
                        "serve para ele instalar as próprias versões novas."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    explicando = false
                    permissao.launch(Atualizador.telaDaPermissao(contexto))
                }) { Text("Abrir") }
            },
            dismissButton = { TextButton(onClick = { explicando = false }) { Text("Cancelar") } },
        )
    }
}

/**
 * No fim dos Ajustes: o que a busca achou, o "Procurar atualização" e o caminho pelo navegador.
 * Atualizar fecha o app, então com mudança não salva o botão de instalar espera o Salvar.
 */
@Composable
fun AtualizacaoNosAjustes(temMudanca: Boolean) {
    val contexto = LocalContext.current
    val navegador = LocalUriHandler.current
    val estado by Atualizador.estado.collectAsStateWithLifecycle()
    val cinza = MaterialTheme.colorScheme.onSurfaceVariant
    when (val atual = estado) {
        EstadoDaAtualizacao.Nada -> {}
        EstadoDaAtualizacao.Procurando -> Text("Procurando…", color = cinza)
        EstadoDaAtualizacao.EmDia -> Text("Você já está na versão mais nova.", color = cinza)
        is EstadoDaAtualizacao.Baixando -> {
            Text("Baixando a versão 1.${atual.numero}…", color = cinza)
            LinearProgressIndicator(progress = { atual.parte }, modifier = Modifier.fillMaxWidth())
        }
        is EstadoDaAtualizacao.Pronta ->
            if (temMudanca) {
                Text("Salve os ajustes antes de atualizar para a 1.${atual.numero}.", color = cinza)
            } else {
                BotaoDeAtualizar(atual, "Atualizar para a 1.${atual.numero}")
            }
        is EstadoDaAtualizacao.Falhou -> Text(atual.mensagem, color = MaterialTheme.colorScheme.error)
    }
    OutlinedButton(onClick = { Atualizador.procurar(contexto, aPedido = true) }) { Text("Procurar atualização") }
    TextButton(onClick = { runCatching { navegador.openUri(PAGINA_DAS_VERSOES) } }) {
        Text("Baixar pelo navegador")
    }
}
