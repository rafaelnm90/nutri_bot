package com.rafaelnm90.calorias

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/*
 * O quadro "Cópia de segurança" dos Ajustes: grava num arquivo o diário, o peso, os alimentos
 * salvos e os ajustes (sem a chave do Gemini) e traz de volta uma cópia dessas. O formato e a
 * conferência do arquivo ficam em Copia.kt.
 */

/** Uma cópia de anos de diário fica em poucos MB; acima disto, o arquivo não é uma cópia. */
private const val TAMANHO_MAXIMO = 30 * 1024 * 1024

/** [aoRestaurar] é chamado depois de restaurar, para a tela recomeçar do que voltou. */
@Composable
fun CopiaCartao(aoRestaurar: () -> Unit) {
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var aviso by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf<String?>(null) }
    var lida by remember { mutableStateOf<Copia?>(null) }

    fun fazer(mensagem: String, erro: String, acao: suspend () -> Unit) {
        escopo.launch {
            ocupado = mensagem
            try {
                acao()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ErroParaMostrar) {
                aviso = e.message
            } catch (e: Exception) {
                aviso = erro
            } finally {
                ocupado = null
            }
        }
    }

    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        fazer("Guardando a cópia…", "Não deu para salvar a cópia. Tente de novo.") {
            withContext(Dispatchers.IO) { gravarCopia(contexto, uri) }
            aviso = "Cópia salva. Guarde fora do celular (no Drive, por exemplo)."
        }
    }
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        fazer("Abrindo a cópia…", "Não deu para abrir o arquivo.") {
            lida = withContext(Dispatchers.IO) { Copia.ler(lerTexto(contexto, uri)) }
        }
    }

    Cartao {
        Text("Cópia de segurança", fontWeight = FontWeight.Bold)
        Text(
            "Guarda num arquivo o diário, o peso, os seus alimentos e os ajustes. A chave do Gemini não vai.",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = { salvar.launch("calorias-${hoje()}.json") }, modifier = Modifier.fillMaxWidth()) {
            Text("Salvar cópia")
        }
        // "*/*": o Drive nem sempre diz que o arquivo é JSON, e o filtro o esconderia.
        OutlinedButton(onClick = { abrir.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Restaurar uma cópia")
        }
    }

    lida?.let { copia ->
        AlertDialog(
            onDismissRequest = { lida = null },
            title = { Text("Restaurar a cópia de ${dataPorExtenso(copia.criadaEm)}?") },
            text = {
                Text("Ela tem ${copia.lancamentos} itens no diário. O que está no app agora é substituído pela cópia.")
            },
            confirmButton = {
                TextButton(onClick = {
                    lida = null
                    fazer("Restaurando…", "Não deu para restaurar: nada foi mudado.") {
                        withContext(Dispatchers.IO) { restaurar(contexto, copia) }
                        Lembrete.agendar(contexto, Ajustes.de(contexto).perfil.value.lembretes)
                        Toast.makeText(contexto, "Cópia restaurada", Toast.LENGTH_SHORT).show()
                        aoRestaurar()
                    }
                }) { Text("Restaurar") }
            },
            dismissButton = { TextButton(onClick = { lida = null }) { Text("Cancelar") } },
        )
    }
    ocupado?.let { Esperando(it) }
    aviso?.let { Aviso(it) { aviso = null } }
}

private fun gravarCopia(contexto: Context, uri: Uri) {
    val copia = Copia(
        criadaEm = hoje(),
        tabelas = Banco.de(contexto).exportar(),
        preferencias = mapOf(
            "ajustes" to Ajustes.de(contexto).exportar(),
            "jornada" to JornadaAjustes.de(contexto).exportar(),
        ),
    )
    val saida = contexto.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
    saida.use { it.write(copia.paraTexto().toByteArray(Charsets.UTF_8)) }
}

private fun lerTexto(contexto: Context, uri: Uri): String {
    val entrada = contexto.contentResolver.openInputStream(uri) ?: throw IOException()
    val bytes = entrada.use {
        val saida = ByteArrayOutputStream()
        val bloco = ByteArray(64 * 1024)
        while (true) {
            val n = it.read(bloco)
            if (n < 0) break
            saida.write(bloco, 0, n)
            if (saida.size() > TAMANHO_MAXIMO) throw ErroParaMostrar("Este arquivo não é uma cópia do app.")
        }
        saida.toByteArray()
    }
    // Um editor de texto do computador pode pôr a marca de UTF-8 no começo.
    return bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
}

/** As preferências antes do banco: se algo falhar, elas voltam e nada muda. */
private fun restaurar(contexto: Context, copia: Copia) {
    val ajustes = Ajustes.de(contexto)
    val jornada = JornadaAjustes.de(contexto)
    val ajustesDeAntes = ajustes.exportar()
    val jornadaDeAntes = jornada.exportar()
    try {
        ajustes.restaurar(copia.preferencias["ajustes"].orEmpty())
        jornada.restaurar(copia.preferencias["jornada"].orEmpty())
        Banco.de(contexto).restaurar(copia.tabelas)
    } catch (e: Exception) {
        ajustes.restaurar(ajustesDeAntes)
        jornada.restaurar(jornadaDeAntes)
        throw e
    }
}

private fun dataPorExtenso(dia: String): String =
    runCatching { LocalDate.parse(dia).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(dia)
