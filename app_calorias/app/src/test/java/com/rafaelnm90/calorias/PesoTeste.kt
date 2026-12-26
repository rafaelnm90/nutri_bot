package com.rafaelnm90.calorias

import java.util.Locale
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A aba Peso: as linhas de "Sua semana", a mudança do peso e os números ao lado do gráfico. */
class PesoTeste {

    private val pt = Locale.forLanguageTag("pt-BR")
    private val inteiro = { v: Double -> "%,d".format(pt, v.roundToInt()) }
    private val kg = { v: Double -> "%.1f".format(pt, v) }

    private fun dia(n: Int, kcal: Double, prot: Double) = DiaContado("2026-12-$n", kcal, prot, 1800)

    private val semanaComDias = Semana(
        listOf(dia(19, 1800.0, 90.0), dia(20, 2500.0, 80.0), dia(21, 1750.0, 100.0)),
        peso = 82.4,
        pesoAntes = 83.0,
    )

    @Test
    fun aSemanaSaiEmLinhasCurtas() {
        // Meta 1800: a faixa vai de 1.700 a 1.900 e a proteína, de 120 a 150 g.
        assertEquals(
            listOf(
                "Os 7 dias até ontem",
                "Dias anotados: 3 · na faixa: 2",
                "Média: 2.017 kcal (faixa de hoje: 1.700 a 1.900)",
                "Proteína: 90 g por dia (pelo menos 120 g)",
                "Peso pela média: 82,4 kg (−0,6 kg em uma semana)",
            ),
            linhasDaSemana(semanaComDias, 1800, false, inteiro, kg),
        )
        val seguro = linhasDaSemana(semanaComDias, 1800, true, inteiro, kg)
        assertEquals("Proteína: 90 g por dia (de 120 a 150 g)", seguro[3])
    }

    @Test
    fun semDiaAnotadoFicaUmaFraseEOPeso() {
        assertEquals(
            listOf(
                "Nenhum dia anotado nos 7 dias até ontem (vale o dia com 3 refeições ou mais).",
                "Peso pela média: 82,4 kg",
            ),
            linhasDaSemana(Semana(emptyList(), 82.4, null), 1800, false, inteiro, kg),
        )
    }

    @Test
    fun aMudancaDoPesoLevaOSinalMasOZeroNao() {
        assertEquals("+0,6 kg", variacaoDoPeso(0.6, kg))
        assertEquals("−1,2 kg", variacaoDoPeso(-1.2, kg))
        assertEquals("0,0 kg", variacaoDoPeso(-0.04, kg))
        assertEquals("0,0 kg", variacaoDoPeso(0.0, kg))
    }

    @Test
    fun oMaiorEOMenorPesoNaoSeAtropelam() {
        // Longe um do outro: cada um no meio da sua altura.
        assertEquals(10f to 130f, lugarDosPesos(20f, 140f, 20f, 180f))
        // Quase iguais: um logo acima e o outro logo abaixo do meio dos dois.
        assertEquals(72.5f to 92.5f, lugarDosPesos(90f, 95f, 20f, 180f))
        // Nas beiradas, os dois continuam dentro e sem se cobrir.
        for ((yMaior, yMenor) in listOf(1f to 2f, 178f to 179f, 0f to 180f)) {
            val (maior, menor) = lugarDosPesos(yMaior, yMenor, 20f, 180f)
            assertTrue("$yMaior $yMenor: $maior $menor", maior >= 0f && menor + 20f <= 180f && menor - maior >= 20f)
        }
    }
}
