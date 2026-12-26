package com.rafaelnm90.calorias

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A foto com uma balança: o peso do visor manda nas quantidades. */
class BalancaTeste {

    @Test
    fun aBalancaDaFotoELidaComOPrato() {
        val r = LeitorIa.ler(
            """{"e_comida":true,"balanca_g":532,"recipiente_g":380,"observacao":"Balança marca 532 g.",
               "itens":[{"nome":"Arroz","gramas":100,"kcal":128},
                        {"nome":"Suco","gramas":200,"kcal":90,"na_balanca":false}]}""",
        )
        assertEquals(LeituraBalanca(532.0, 380.0), r.balanca)
        assertEquals(152.0, r.balanca!!.comidaG(r.balanca!!.recipienteG), 0.0)
        assertEquals("Balança marca 532 g.", r.observacao)
        assertEquals(listOf(true, false), r.itens.map { it.naBalanca })
    }

    @Test
    fun semBalancaOuComRecipienteImpossivelNaoSeDesconta() {
        assertNull(LeitorIa.ler("""{"balanca_g":0,"itens":[{"nome":"Arroz","gramas":100,"kcal":128}]}""").balanca)
        val zerada = LeitorIa.ler("""{"balanca_g":200,"recipiente_g":380,"itens":[{"nome":"A","gramas":1,"kcal":1}]}""")
        assertEquals(LeituraBalanca(200.0), zerada.balanca)
    }

    @Test
    fun oPesoDaBalancaDivideOsItensNaMesmaProporcao() {
        val novas = Pesagem.dividir(listOf(100.0, 50.0, 200.0), listOf(true, true, false), 225.0)
        assertEquals(listOf(150.0, 75.0, 200.0), novas)
    }

    @Test
    fun aDivisaoFechaExatamenteNoPesoDaBalanca() {
        val novas = Pesagem.dividir(listOf(1.0, 1.0, 1.0), listOf(true, true, true), 100.0)
        assertEquals(100.0, novas.sum(), 0.0)
        assertTrue(novas.all { it == 33.0 || it == 34.0 })
    }

    @Test
    fun semPesoOuSemItensADivisaoNaoMudaNada() {
        val gramas = listOf(100.0, 50.0)
        assertEquals(gramas, Pesagem.dividir(gramas, listOf(true, true), 0.0))
        assertEquals(gramas, Pesagem.dividir(gramas, listOf(false, false), 300.0))
    }

    @Test
    fun oPesoDigitadoTeclaATeclaReparteComoDeUmaVez() {
        // Cada tecla reparte de novo: partindo do resultado anterior, o óleo de 12 g sumiria.
        val estimativas = listOf(200.0, 150.0, 170.0, 12.0)
        val todos = List(4) { true }
        var lista = estimativas.map { Quantia(it) }
        for (peso in listOf(5.0, 53.0, 532.0)) lista = Pesagem.repartir(lista, todos, peso)
        assertEquals(estimativas, lista.map { it.gramas })
        // Com o peso apagado, voltam as estimativas.
        assertEquals(estimativas, Pesagem.repartir(lista, todos, 0.0).map { it.gramas })
    }

    @Test
    fun oPedidoDaFotoMandaOlharABalancaEATextualNao() {
        val original = Gemini.enviar
        var corpo = ""
        Gemini.enviar = { _, c, _ -> corpo = c; Resposta(200, "{}") }
        try {
            runCatching { runBlocking { Gemini.estimarFoto("chave-do-teste", byteArrayOf(1, 2, 3)) } }
            assertTrue(corpo, "balanca_g" in corpo)
            runCatching { runBlocking { Gemini.estimarTexto("chave-do-teste", "arroz") } }
            assertTrue(corpo, "balanca_g" !in corpo && "vitamina_b12_mcg" in corpo)
        } finally {
            Gemini.enviar = original
        }
    }
}
