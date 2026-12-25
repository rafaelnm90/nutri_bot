package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CopiaTeste {

    private val copia = Copia(
        criadaEm = "2026-12-25",
        tabelas = TABELAS_DA_COPIA.associateWith { emptyList<Map<String, Any?>>() } + mapOf(
            "registros" to listOf(
                mapOf<String, Any?>("id" to 1L, "dia" to "2026-12-25", "refeicao" to "ALMOCO", "gramas" to 150.5, "porcao" to null),
            ),
        ),
        preferencias = mapOf(
            "jornada" to emptyMap<String, Any>(),
            "ajustes" to mapOf<String, Any>(
                "peso_kg" to 80.0f, "ano_nascimento" to 1990, "lembretes" to true, "sexo" to "MASCULINO",
                "visto" to 1_700_000_000_000L, "chave_gemini" to "segredo de teste",
            ),
        ),
    )

    @Test
    fun aCopiaVaiEVoltaSemAChave() {
        val texto = copia.paraTexto()
        assertFalse(texto.contains("segredo de teste"))
        val lida = Copia.ler(texto)
        assertEquals("2026-12-25", lida.criadaEm)
        assertEquals(1, lida.lancamentos)
        val linha = lida.tabelas.getValue("registros").single()
        assertEquals(1L, linha["id"])
        assertEquals(150.5, linha["gramas"])
        assertTrue(linha.containsKey("porcao"))
        assertEquals(null, linha["porcao"])
        val ajustes = lida.preferencias.getValue("ajustes")
        assertEquals(80.0f, ajustes["peso_kg"])
        assertEquals(1990, ajustes["ano_nascimento"])
        assertEquals(1_700_000_000_000L, ajustes["visto"])
        assertEquals(true, ajustes["lembretes"])
        assertFalse(ajustes.containsKey("chave_gemini"))
    }

    @Test
    fun arquivoQueNaoECopiaOuMaisNovoERecusado() {
        fun recusa(texto: String) = assertThrows(ErroParaMostrar::class.java) { Copia.ler(texto) }.message!!
        assertTrue(recusa("não é json").contains("não é uma cópia"))
        assertTrue(recusa("""{"app":"outro","versao":1,"tabelas":{},"preferencias":{}}""").contains("não é uma cópia"))
        assertTrue(recusa("""{"app":"calorias","versao":2,"tabelas":{},"preferencias":{}}""").contains("mais nova"))
        recusa("""{"app":"calorias","versao":1,"tabelas":{"peso":[1,2]},"preferencias":{}}""")
        fun comLinha(tabela: String, linha: String): String {
            val tabelas = TABELAS_DA_COPIA.joinToString(",") { "\"$it\":[${if (it == tabela) linha else ""}]" }
            return """{"app":"calorias","versao":1,"tabelas":{$tabelas},"preferencias":{"ajustes":{},"jornada":{}}}"""
        }
        assertTrue(recusa(comLinha("peso", """{"dia":"ontem","kg":80}""")).contains("defeito"))
        assertTrue(recusa(comLinha("registros", """{"dia":"2026-12-25","refeicao":"CEIA"}""")).contains("defeito"))
    }

    @Test
    fun copiaIncompletaNaoRestaura() {
        // Restaurar troca tudo: uma tabela ou as preferências faltando apagariam o que há no app.
        fun recusa(texto: String) = assertThrows(ErroParaMostrar::class.java) { Copia.ler(texto) }.message!!
        assertTrue(recusa("""{"app":"calorias","versao":1,"tabelas":{},"preferencias":{}}""").contains("incompleta"))
        assertTrue(recusa(copia.copy(tabelas = copia.tabelas - "peso").paraTexto()).contains("incompleta"))
        assertTrue(recusa(copia.copy(preferencias = copia.preferencias - "jornada").paraTexto()).contains("incompleta"))
    }
}
