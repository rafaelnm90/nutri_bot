package com.rafaelnm90.calorias

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/*
 * As regras do app que se atualiza sozinho: qual é a versão mais nova publicada nas Releases do
 * GitHub, quando procurar e se o arquivo baixado é o anunciado. Sem Android: o Atualizador usa.
 */

/** Uma versão publicada: o número, o endereço do APK, o tamanho e o SHA-256 que o GitHub informa. */
data class VersaoPublicada(val numero: Int, val url: String, val bytes: Long, val sha256: String?)

/** Em que pé está a atualização, para o Diário e os Ajustes mostrarem. */
sealed class EstadoDaAtualizacao {
    object Nada : EstadoDaAtualizacao()
    object Procurando : EstadoDaAtualizacao()
    object EmDia : EstadoDaAtualizacao()
    data class Baixando(val numero: Int, val parte: Float) : EstadoDaAtualizacao()
    data class Pronta(val numero: Int, val arquivo: File) : EstadoDaAtualizacao()
    data class Falhou(val mensagem: String) : EstadoDaAtualizacao()
}

object Atualizacao {
    const val RELEASES = "https://api.github.com/repos/rafaelnm90/nutri_bot/releases?per_page=30"
    const val DOWNLOADS = "https://github.com/rafaelnm90/nutri_bot/releases/download/"

    private const val ENTRE_BUSCAS_MS = 6 * 60 * 60 * 1000L
    private val TAG = Regex("""calorias-v1\.(\d{1,9})""")
    private val SHA256 = Regex("[0-9a-f]{64}")
    private val BAIXADO = Regex("""Calorias-1\.(\d{1,9})\.apk""")

    fun nomeDoArquivo(numero: Int) = "Calorias-1.$numero.apk"

    /** O número de um APK já baixado, pelo nome do arquivo; null para o resto. */
    fun numeroDoArquivo(nome: String): Int? = BAIXADO.matchEntire(nome)?.groupValues?.get(1)?.toInt()

    /**
     * A maior versão do app nas Releases; null quando não há. O repositório também é o do bot,
     * então a tag e o nome do arquivo têm de ser os do app. Resposta que não é a lista (o limite
     * de pedidos do GitHub, por exemplo) também dá null.
     */
    fun maisNova(json: String, downloads: String = DOWNLOADS): VersaoPublicada? {
        val lista = runCatching { JSONArray(json) }.getOrNull() ?: return null
        return (0 until lista.length())
            .mapNotNull { versaoDe(lista.optJSONObject(it), downloads) }
            .maxByOrNull { it.numero }
    }

    private fun versaoDe(release: JSONObject?, downloads: String): VersaoPublicada? {
        if (release == null || release.optBoolean("draft") || release.optBoolean("prerelease")) return null
        val numero = TAG.matchEntire(release.optString("tag_name"))?.groupValues?.get(1)?.toInt() ?: return null
        val arquivos = release.optJSONArray("assets") ?: return null
        val apk = (0 until arquivos.length())
            .mapNotNull { arquivos.optJSONObject(it) }
            .firstOrNull { it.optString("name") == nomeDoArquivo(numero) && it.optString("state") == "uploaded" }
            ?: return null
        val url = apk.optString("browser_download_url")
        val bytes = apk.optDouble("size", 0.0).toLong()
        if (!url.startsWith(downloads) || bytes <= 0) return null
        val sha = apk.optString("digest").removePrefix("sha256:").takeIf { SHA256.matches(it) }
        return VersaoPublicada(numero, url, bytes, sha)
    }

    /** De 6 em 6 horas; o relógio que voltou para trás não prende a busca. */
    fun horaDeProcurar(agora: Long, ultima: Long): Boolean = agora - ultima !in 0 until ENTRE_BUSCAS_MS

    /**
     * A falha que conta como busca feita: o GitHub recusou ou o arquivo não confere (os check),
     * e tentar de novo a cada abertura não adianta. Falha de rede tenta de novo na próxima volta.
     */
    fun esperaAsSeisHoras(e: Exception): Boolean = e is IllegalStateException

    /**
     * Depois de uma busca que falhou: a versão já baixada continua à mão (instala sem internet);
     * sem ela, o erro só aparece a quem pediu.
     */
    fun depoisDaFalha(baixada: EstadoDaAtualizacao.Pronta?, aPedido: Boolean, e: Exception): EstadoDaAtualizacao {
        if (baixada != null) return baixada
        if (!aPedido) return EstadoDaAtualizacao.Nada
        // Os motivos dos check já vêm em português; o resto é a rede.
        val motivo = if (e is IllegalStateException) e.message else "sem internet ou o GitHub não respondeu"
        return EstadoDaAtualizacao.Falhou("Não deu para atualizar agora: $motivo. Tente mais tarde.")
    }

    /** O arquivo baixado é o anunciado: o tamanho e, quando o GitHub informa, o SHA-256. */
    fun confere(versao: VersaoPublicada, bytes: Long, sha256: String): Boolean =
        bytes == versao.bytes && (versao.sha256 == null || versao.sha256 == sha256)
}
