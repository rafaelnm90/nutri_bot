package com.rafaelnm90.calorias

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/*
 * O app atualiza a si mesmo: acha a versão nova nas Releases do GitHub, baixa, confere e abre o
 * instalador do Android, que pede a confirmação. Sem instalação escondida: no Xiaomi ela falha.
 * O instalador só aceita o APK com a mesma assinatura e número maior. As regras estão em
 * Atualizacao.kt.
 */

object Atualizador {
    private const val PASTA = "atualizacao"

    // Do processo, e não da tela: o download segue quando a Activity é recriada.
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val atual = MutableStateFlow<EstadoDaAtualizacao>(EstadoDaAtualizacao.Nada)
    val estado = atual.asStateFlow()
    private var busca: Job? = null

    /**
     * Procura a versão nova e já a baixa. A cada volta ao app, no máximo de 6 em 6 horas e sem
     * mostrar os erros; [aPedido], o botão dos Ajustes, procura na hora e diz o que deu.
     * Chamado só da tela (uma thread), então o [busca] não precisa de trava.
     */
    fun procurar(contexto: Context, aPedido: Boolean = false) {
        val app = contexto.applicationContext
        val anterior = busca?.takeIf { it.isActive }
        // O botão espera a busca automática acabar e procura em seguida; com o download ou a
        // procura a pedido já correndo, a tela já está respondendo.
        val respondendo = atual.value.let {
            it is EstadoDaAtualizacao.Baixando || it == EstadoDaAtualizacao.Procurando
        }
        if (anterior != null && (!aPedido || respondendo)) return
        val (releases, downloads) = fonte(app) ?: return
        if (aPedido) atual.value = EstadoDaAtualizacao.Procurando
        busca = escopo.launch {
            anterior?.join()
            val instalada = versaoInstalada(app)
            val pasta = File(app.cacheDir, PASTA).apply { mkdirs() }
            // O que já foi instalado, ou ficou pela metade, sai.
            pasta.listFiles().orEmpty()
                .filter { (Atualizacao.numeroDoArquivo(it.name) ?: 0) <= instalada }
                .forEach { it.delete() }
            val baixada = pasta.listFiles().orEmpty()
                .mapNotNull { f -> Atualizacao.numeroDoArquivo(f.name)?.let { EstadoDaAtualizacao.Pronta(it, f) } }
                .maxByOrNull { it.numero }
            val guardado = app.getSharedPreferences(PASTA, Context.MODE_PRIVATE)
            fun anotarBusca() = guardado.edit().putLong("procurou", System.currentTimeMillis()).apply()
            if (aPedido) {
                atual.value = EstadoDaAtualizacao.Procurando
            } else {
                atual.value = baixada ?: EstadoDaAtualizacao.Nada
                if (!Atualizacao.horaDeProcurar(System.currentTimeMillis(), guardado.getLong("procurou", 0L))) return@launch
            }
            try {
                val nova = Atualizacao.maisNova(baixarTexto(releases), downloads)
                if (nova == null || nova.numero <= instalada) {
                    atual.value = baixada ?: if (aPedido) EstadoDaAtualizacao.EmDia else EstadoDaAtualizacao.Nada
                } else {
                    val arquivo = File(pasta, Atualizacao.nomeDoArquivo(nova.numero))
                    if (!arquivo.exists()) baixar(nova, arquivo)
                    pasta.listFiles().orEmpty().filter { it != arquivo }.forEach { it.delete() }
                    atual.value = EstadoDaAtualizacao.Pronta(nova.numero, arquivo)
                }
                // Só depois do download: o que falhou pela rede tenta de novo na próxima abertura.
                anotarBusca()
            } catch (e: Exception) {
                if (Atualizacao.esperaAsSeisHoras(e)) anotarBusca()
                atual.value = Atualizacao.depoisDaFalha(baixada, aPedido, e)
            }
        }
    }

    fun versaoInstalada(contexto: Context): Int =
        PackageInfoCompat.getLongVersionCode(contexto.packageManager.getPackageInfo(contexto.packageName, 0)).toInt()

    /** "Depois" no Diário: o quadro volta amanhã. */
    fun adiar(contexto: Context) =
        contexto.getSharedPreferences(PASTA, Context.MODE_PRIVATE).edit().putString("depois", hoje()).apply()

    fun adiada(contexto: Context): Boolean =
        contexto.getSharedPreferences(PASTA, Context.MODE_PRIVATE).getString("depois", null) == hoje()

    fun podeInstalar(contexto: Context): Boolean = contexto.packageManager.canRequestPackageInstalls()

    /** A tela do Android que permite o Calorias instalar apps. */
    fun telaDaPermissao(contexto: Context) =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${contexto.packageName}"))

    /** Abre o instalador do Android, que pede a confirmação e instala por cima: o diário continua. */
    @Suppress("DEPRECATION")
    fun instalar(contexto: Context, arquivo: File) {
        val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", arquivo)
        val bandeiras = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        try {
            // Vai direto ao instalador do sistema; o ACTION_VIEW pode abrir outro app que leia APK.
            contexto.startActivity(Intent(Intent.ACTION_INSTALL_PACKAGE).setData(uri).addFlags(bandeiras))
        } catch (e: ActivityNotFoundException) {
            contexto.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(bandeiras),
            )
        }
    }

    /**
     * As releases e o começo aceito dos downloads. No app de teste (debug), só com o arquivo
     * url_de_versoes, que o teste das telas escreve: a versão de teste é a 1.1, e as Releases de
     * verdade teriam sempre uma mais nova, com outra assinatura.
     */
    private fun fonte(app: Context): Pair<String, String>? {
        if ((app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            return Atualizacao.RELEASES to Atualizacao.DOWNLOADS
        }
        val teste = File(app.filesDir, "url_de_versoes").takeIf { it.isFile }?.readText()?.trim() ?: return null
        return teste to teste.substringBeforeLast('/') + "/"
    }

    private fun conexao(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 60_000
        setRequestProperty("User-Agent", "Calorias-app/1.0 (app pessoal)")
    }

    private fun baixarTexto(url: String): String {
        val c = conexao(url).apply { setRequestProperty("Accept", "application/vnd.github+json") }
        try {
            check(c.responseCode == 200) { "o GitHub respondeu ${c.responseCode}" }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Baixa para um arquivo à parte e só dá o nome certo ao que confere com o anunciado. */
    private fun baixar(versao: VersaoPublicada, destino: File) {
        val parcial = File(destino.path + ".parcial")
        val c = conexao(versao.url)
        try {
            check(c.responseCode == 200) { "o download respondeu ${c.responseCode}" }
            val soma = MessageDigest.getInstance("SHA-256")
            var lidos = 0L
            c.inputStream.use { entrada ->
                parcial.outputStream().use { saida ->
                    val pedaco = ByteArray(64 * 1024)
                    while (true) {
                        val n = entrada.read(pedaco)
                        if (n < 0) break
                        lidos += n
                        check(lidos <= versao.bytes) { "o arquivo veio maior que o anunciado" }
                        soma.update(pedaco, 0, n)
                        saida.write(pedaco, 0, n)
                        atual.value = EstadoDaAtualizacao.Baixando(versao.numero, lidos.toFloat() / versao.bytes)
                    }
                }
            }
            // Cortado no meio é falha de rede, para tentar de novo logo.
            if (lidos < versao.bytes) throw IOException("download incompleto")
            val sha = soma.digest().joinToString("") { "%02x".format(it) }
            check(Atualizacao.confere(versao, lidos, sha)) { "o arquivo baixado não confere" }
            check(parcial.renameTo(destino)) { "não deu para guardar o arquivo" }
        } finally {
            c.disconnect()
            parcial.delete()
        }
    }
}
