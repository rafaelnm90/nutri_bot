package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/* As regras do app que se atualiza sozinho e o que o manifesto precisa para instalar. */
class AtualizacaoTeste {
    private val sha = "0123456789abcdef".repeat(4)

    private fun arquivo(
        n: Int,
        nome: String = "Calorias-1.$n.apk",
        url: String = "${Atualizacao.DOWNLOADS}calorias-v1.$n/$nome",
        estado: String = "uploaded",
        digest: String = "\"sha256:$sha\"",
    ) = """{"name":"$nome","state":"$estado","size":8000000,"digest":$digest,"browser_download_url":"$url"}"""

    private fun release(tag: String, vararg arquivos: String, extra: String = "") =
        """{"tag_name":"$tag"$extra,"assets":[${arquivos.joinToString(",")}]}"""

    private fun lista(vararg releases: String) = "[${releases.joinToString(",")}]"

    @Test
    fun aMaiorVersaoDoAppPeloNumero() {
        val json = lista(
            release("calorias-v1.99", arquivo(99)),
            release("calorias-v1.100", arquivo(100)),
            release("calorias-v1.64", arquivo(64)),
            release("v9.9", arquivo(999)),
        )
        val nova = Atualizacao.maisNova(json)!!
        assertEquals(100, nova.numero)
        assertEquals(8_000_000L, nova.bytes)
        assertEquals(sha, nova.sha256)
    }

    @Test
    fun oQueNaoEDoAppFicaDeFora() {
        val json = lista(
            release("calorias-v2.200", arquivo(200)),
            release("calorias-v1.201", arquivo(201), extra = ",\"draft\":true"),
            release("calorias-v1.202", arquivo(202), extra = ",\"prerelease\":true"),
            release("calorias-v1.203"),
            release("calorias-v1.204", arquivo(204, nome = "outro.apk")),
            release("calorias-v1.205", arquivo(205, estado = "starter")),
            release("calorias-v1.206", arquivo(206, url = "https://exemplo.invalid/Calorias-1.206.apk")),
            release("calorias-v1.7", arquivo(7)),
        )
        assertEquals(7, Atualizacao.maisNova(json)!!.numero)
    }

    @Test
    fun respostaQueNaoEAListaNaoQuebra() {
        assertNull(Atualizacao.maisNova("""{"message":"API rate limit exceeded"}"""))
        assertNull(Atualizacao.maisNova("<html>"))
        assertNull(Atualizacao.maisNova("[]"))
    }

    @Test
    fun semDigestOArquivoVaiSoPeloTamanho() {
        val nova = Atualizacao.maisNova(lista(release("calorias-v1.8", arquivo(8, digest = "null"))))!!
        assertNull(nova.sha256)
        assertTrue(Atualizacao.confere(nova, 8_000_000L, sha))
        val comDigest = nova.copy(sha256 = sha)
        assertFalse(Atualizacao.confere(comDigest, 8_000_000L, sha.reversed()))
        assertFalse(Atualizacao.confere(comDigest, 7_999_999L, sha))
    }

    @Test
    fun procuraDeSeisEmSeisHoras() {
        val hora = 60 * 60 * 1000L
        val ultima = 1_000 * hora
        assertFalse(Atualizacao.horaDeProcurar(ultima + 5 * hora, ultima))
        assertTrue(Atualizacao.horaDeProcurar(ultima + 6 * hora, ultima))
        assertTrue(Atualizacao.horaDeProcurar(ultima - hora, ultima))
        assertTrue(Atualizacao.horaDeProcurar(ultima, 0))
    }

    @Test
    fun falhaDeRedeTentaDeNovoNaProximaAbertura() {
        assertFalse(Atualizacao.esperaAsSeisHoras(IOException("sem rede")))
        assertTrue(Atualizacao.esperaAsSeisHoras(IllegalStateException("o GitHub respondeu 403")))
    }

    @Test
    fun aFalhaNaoEscondeAVersaoJaBaixada() {
        val baixada = EstadoDaAtualizacao.Pronta(8, File("Calorias-1.8.apk"))
        val rede = IOException("sem rede")
        assertEquals(baixada, Atualizacao.depoisDaFalha(baixada, aPedido = true, rede))
        assertEquals(EstadoDaAtualizacao.Nada, Atualizacao.depoisDaFalha(null, aPedido = false, rede))
        val pedida = Atualizacao.depoisDaFalha(null, aPedido = true, rede) as EstadoDaAtualizacao.Falhou
        assertTrue(pedida.mensagem.contains("sem internet"))
        val recusa = Atualizacao.depoisDaFalha(null, true, IllegalStateException("o GitHub respondeu 403"))
        assertTrue((recusa as EstadoDaAtualizacao.Falhou).mensagem.contains("403"))
    }

    @Test
    fun oNomeDoArquivoDizONumero() {
        assertEquals(64, Atualizacao.numeroDoArquivo(Atualizacao.nomeDoArquivo(64)))
        assertNull(Atualizacao.numeroDoArquivo("Calorias-1.64.apk.parcial"))
        assertNull(Atualizacao.numeroDoArquivo("foto.jpg"))
    }

    @Test
    fun oManifestoDeixaInstalarSemInstalarEscondido() {
        val manifesto = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifesto.contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        // A instalação sem confirmação falha em celulares Xiaomi e não é usada.
        assertFalse(manifesto.contains("UPDATE_PACKAGES_WITHOUT_USER_ACTION"))
        // O instalador só recebe o arquivo se a pasta do download estiver nos caminhos do FileProvider.
        assertTrue(File("src/main/res/xml/arquivos.xml").readText().contains("path=\"atualizacao/\""))
    }
}
