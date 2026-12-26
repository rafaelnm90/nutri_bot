package com.rafaelnm90.calorias

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A tela de adicionar: o rodapé com a refeição e o dia, e de onde vem cada alimento. */
class AdicionarTeste {

    private val escrever = { v: Int -> "%,d".format(Locale.forLanguageTag("pt-BR"), v) }
    // 100 kcal em 100 g: os gramas do registro são as calorias dele.
    private val alimento = Alimento("Arroz", 100.0, 2.0, 22.0, 0.2)

    private fun registro(refeicao: Refeicao, kcal: Double) = Registro(0, "2026-12-26", refeicao, alimento, kcal)

    private fun rodape(refeicao: Refeicao, registros: List<Registro>, meta: Int) =
        fraseAoAdicionar(refeicao, registros, meta, escrever).replace('\u00A0', ' ')

    @Test
    fun oRodapeDizARefeicaoEQuantoFaltaNoDia() {
        val soAlmoco = listOf(registro(Refeicao.ALMOCO, 692.0))
        assertEquals("Almoço: 692 kcal · faltam 1.493 kcal no dia", rodape(Refeicao.ALMOCO, soAlmoco, 2185))
        // As outras refeições não entram na da tela, só no que falta no dia.
        val comCafe = soAlmoco + registro(Refeicao.CAFE, 500.0)
        assertEquals("Almoço: 692 kcal · faltam 993 kcal no dia", rodape(Refeicao.ALMOCO, comCafe, 2185))
        assertEquals("Jantar: 0 kcal · faltam 993 kcal no dia", rodape(Refeicao.JANTAR, comCafe, 2185))
        assertEquals("Café da manhã: 0 kcal · faltam 2.000 kcal no dia", rodape(Refeicao.CAFE, emptyList(), 2000))
    }

    @Test
    fun passadaAMetaORodapeDizQuanto() {
        val dia = listOf(registro(Refeicao.ALMOCO, 1800.0), registro(Refeicao.LANCHES, 120.0))
        assertEquals("Lanches: 120 kcal · 120 kcal acima da meta no dia", rodape(Refeicao.LANCHES, dia, 1800))
        // Bem na meta, o mesmo zero que o anel do Diário mostra em "Restantes".
        assertEquals("Lanches: 120 kcal · faltam 0 kcal no dia", rodape(Refeicao.LANCHES, dia, 1920))
    }

    @Test
    fun aLinhaCompridaSoQuebraDepoisDoPonto() {
        val dia = listOf(registro(Refeicao.ALMOCO, 692.0))
        val frase = fraseAoAdicionar(Refeicao.ALMOCO, dia, 2185, escrever)
        assertEquals("faltam\u00A01.493\u00A0kcal\u00A0no\u00A0dia", frase.substringAfter("· "))
    }

    @Test
    fun aMetaDoDiaEADoDiario() {
        val anotadas = mapOf("2026-12-24" to 1900, "2026-12-26" to 1900)
        // Hoje vale a de agora, mesmo com outra já anotada mais cedo.
        assertEquals(2100, Calculos.metaKcalNoDia("2026-12-26", "2026-12-26", 2100, anotadas))
        assertEquals(1900, Calculos.metaKcalNoDia("2026-12-24", "2026-12-26", 2100, anotadas))
        assertEquals(2100, Calculos.metaKcalNoDia("2026-12-23", "2026-12-26", 2100, anotadas))
    }

    @Test
    fun soOQueNaoEDaTacoDizDeOndeVem() {
        assertNull(origemNaLinha(ORIGEM_TACO))
        assertEquals("código de barras", origemNaLinha(ORIGEM_OFF))
        assertEquals("estimado pela IA", origemNaLinha(ORIGEM_IA))
        assertEquals("meu alimento", origemNaLinha(ORIGEM_MEU))
        assertEquals("receita", origemNaLinha(ORIGEM_RECEITA))
        assertEquals("receita", origemNaLinha(ORIGEM_RECEITA_INCOMPLETA))
    }
}
