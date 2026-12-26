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
    fun semVisorAMarcaDaIaNaoValeESobraABebidaFora() {
        // Sem balança na foto, a IA costuma dizer que tudo está fora dela: digitar o peso não mudaria nada.
        val semVisor = LeitorIa.ler(
            """{"balanca_g":0,"itens":[{"nome":"Arroz","gramas":150,"kcal":192,"na_balanca":false},
               {"nome":"Feijão","gramas":100,"kcal":76,"na_balanca":false}]}""",
        )
        assertEquals(listOf(true, true), semVisor.itens.map { it.naBalanca })
        // Na descrição, a IA não diz: o copo ao lado não divide o peso do prato.
        val descrito = LeitorIa.ler(
            """{"itens":[{"nome":"Arroz","gramas":150,"kcal":192},
               {"nome":"Suco de laranja","gramas":200,"kcal":90},
               {"nome":"Cerveja","gramas":350,"kcal":150,"agua_extra_ml":350}]}""",
        )
        assertEquals(listOf(true, false, false), descrito.itens.map { it.naBalanca })
        // Só bebida: é ela que está sendo pesada.
        val soSuco = LeitorIa.ler("""{"itens":[{"nome":"Suco de laranja","gramas":200,"kcal":90}]}""")
        assertEquals(listOf(true), soSuco.itens.map { it.naBalanca })
        // Com visor, a bebida que a IA não marcou também fica fora; a marcada nele, dentro.
        val comVisor = LeitorIa.ler(
            """{"balanca_g":532,"itens":[{"nome":"Arroz","gramas":150,"kcal":192,"na_balanca":true},
               {"nome":"Suco","gramas":200,"kcal":90},{"nome":"Leite","gramas":100,"kcal":60,"na_balanca":true}]}""",
        )
        assertEquals(listOf(true, false, true), comVisor.itens.map { it.naBalanca })
    }

    @Test
    fun aMedidaEmTextoOuEmQuilosEEntendida() {
        fun itens(balanca: String, prato: String = "0") = LeitorIa.ler(
            """{"balanca_g":$balanca,"recipiente_g":$prato,"itens":[{"nome":"Arroz","gramas":200,"kcal":256},
               {"nome":"Feijão","gramas":180,"kcal":140},{"nome":"Frango","gramas":152,"kcal":240}]}""",
        ).balanca
        assertEquals(LeituraBalanca(532.0), itens("0.532"))
        assertEquals(LeituraBalanca(532.0), itens("\"532 g\""))
        assertEquals(LeituraBalanca(532.0), itens("\"532,0\""))
        assertEquals(LeituraBalanca(532.0), itens("\"0,532 kg\""))
        assertEquals(LeituraBalanca(1250.0, 380.0), itens("\"1.250 kg\"", "\"380 g\""))
        assertEquals(LeituraBalanca(532.0, 380.0), itens("532", "0.38"))
        assertEquals(LeituraBalanca(532.0, 380.0), itens("532", "\"0,38 kg\""))
        // Um dígito a menos não é quilo: 8 kg não cabem no prato.
        assertEquals(LeituraBalanca(8.0), itens("8"))
        // O copo grande ao lado não impede a salada de 100 g de ser lida em quilos.
        val salada = LeitorIa.ler(
            """{"balanca_g":0.1,"itens":[{"nome":"Salada","gramas":90,"kcal":20},
               {"nome":"Suco","gramas":1000,"kcal":450}]}""",
        )
        assertEquals(LeituraBalanca(100.0), salada.balanca)
        val r = LeitorIa.ler(
            """{"itens":[{"nome":"Arroz","gramas":"150 g","kcal":"192 kcal","proteina":"3,8 g"},
               {"nome":"Ovo","gramas":"2 unidades","kcal":140}]}""",
        )
        assertEquals(listOf("Arroz"), r.itens.map { it.nome })
        assertEquals(150.0, r.itens[0].gramas, 0.0)
        assertEquals(192.0, r.itens[0].kcal, 0.0)
        assertEquals(3.8, r.itens[0].prot, 1e-9)
    }

    @Test
    fun oCampoNuloNaoViraAPalavraNull() {
        val r = LeitorIa.ler(
            """{"resposta":null,"observacao":null,"itens":[{"nome":null,"gramas":10,"kcal":1},
               {"nome":"Arroz","gramas":100,"kcal":128,"na_balanca":null}]}""",
        )
        assertEquals("", r.resposta)
        assertEquals("", r.observacao)
        assertEquals(listOf("Arroz"), r.itens.map { it.nome })
        assertEquals("", LeitorIa.lerExercicio("""{"e_exercicio":false,"resposta":null}""").second)
    }

    @Test
    fun oQueAPessoaDigitouFicaEORestoDividePelasEstimativas() {
        // Visor 532 e prato 380: 152 g de comida. Digitado o arroz e consertado o prato para 180, o
        // arroz fica nos 150 g e o feijão e o frango dividem os 202 g que sobram.
        val todos = List(3) { true }
        var lista = Pesagem.repartir(listOf(150.0, 120.0, 130.0).map { Quantia(it) }, todos, 152.0)
        assertEquals(listOf(57.0, 46.0, 49.0), lista.map { it.gramas })
        lista = listOf(Quantia(150.0, fixa = true), lista[1], lista[2])
        assertEquals(listOf(150.0, 97.0, 105.0), Pesagem.repartir(lista, todos, 352.0).map { it.gramas })
        // Sem peso, ou com o digitado já somando mais que ele, os outros voltam à estimativa.
        assertEquals(listOf(150.0, 120.0, 130.0), Pesagem.repartir(lista, todos, 0.0).map { it.gramas })
        assertEquals(listOf(150.0, 120.0, 130.0), Pesagem.repartir(lista, todos, 100.0).map { it.gramas })
        // Visor lido 8 em vez de 532, o arroz digitado e o visor consertado.
        lista = Pesagem.repartir(listOf(300.0, 200.0, 5.0).map { Quantia(it) }, todos, 8.0)
        lista = listOf(Quantia(300.0, fixa = true), lista[1], lista[2])
        assertEquals(listOf(300.0, 226.0, 6.0), Pesagem.repartir(lista, todos, 532.0).map { it.gramas })
    }

    @Test
    fun oItemPequenoNaoSomeNaDivisao() {
        val novas = Pesagem.dividir(listOf(300.0, 250.0, 0.5), List(3) { true }, 532.0)
        assertTrue("$novas", novas[2] >= 1.0)
        assertEquals(532.0, novas.sum(), 0.0)
    }

    @Test
    fun corrigirSemMudarAQuantidadeDeixaABalancaMandando() {
        // Arroz, feijão e frango estimados em 300 g, divididos num prato de 150 g.
        val todos = List(3) { true }
        var lista = Pesagem.repartir(listOf(120.0, 80.0, 100.0).map { Quantia(it) }, todos, 150.0)
        assertEquals(listOf(60.0, 40.0, 50.0), lista.map { it.gramas })
        // "Foi frito e não assado": o frango volta com os mesmos 50 g e não fica preso.
        lista = lista.dropLast(1) + Pesagem.corrigidos(lista.last(), 50.0, listOf(50.0))
        assertEquals(listOf(120.0, 80.0, 100.0), Pesagem.repartir(lista, todos, 300.0).map { it.gramas })
        // Virando dois itens com a mesma soma, a estimativa se divide entre eles.
        val dois = Pesagem.corrigidos(Quantia(100.0, 50.0), 50.0, listOf(30.0, 20.0))
        assertEquals(listOf(60.0, 40.0), dois.map { it.base })
        assertEquals(listOf(false, false), dois.map { it.fixa })
    }

    @Test
    fun corrigirMudandoAQuantidadeOuUmItemDigitadoFicaComoAPessoaDisse() {
        assertEquals(listOf(Quantia(100.0, fixa = true)), Pesagem.corrigidos(Quantia(100.0, 50.0), 50.0, listOf(100.0)))
        assertEquals(listOf(Quantia(50.0, fixa = true)), Pesagem.corrigidos(Quantia(50.0, fixa = true), 50.0, listOf(50.0)))
    }

    @Test
    fun aAguaDaBebidaEmTextoConta() {
        val item = LeitorIa.ler(
            """{"itens":[{"nome":"Cerveja","gramas":"330 ml","kcal":"140 kcal","agua_extra_ml":"330 ml"}]}""",
        ).itens.single()
        assertEquals(330.0, item.aguaExtraMl, 0.0)
    }

    @Test
    fun oPedidoDaCorrecaoMandaManterAQuantidade() {
        val item = ItemEstimado("Frango assado", 49.0, 80.0, 15.0, 0.0, 2.0)
        val pedido = Gemini.textoCorrecao(item, "foi frito e não assado")
        assertTrue(pedido.contains("mantenha os 49 g"))
    }

    @Test
    fun oPedidoDaFotoMandaOlharABalancaEATextualNao() {
        val original = Gemini.enviar
        var corpo = ""
        Gemini.enviar = { _, c, _ -> corpo = c; Resposta(200, "{}") }
        try {
            runCatching { runBlocking { Gemini.estimarFoto("chave-do-teste", byteArrayOf(1, 2, 3)) } }
            // Também no exemplo do formato, que a IA segue de perto.
            assertTrue(corpo, "\\\"balanca_g\\\": 0" in corpo && "\\\"na_balanca\\\": true}" in corpo)
            runCatching { runBlocking { Gemini.estimarTexto("chave-do-teste", "arroz") } }
            assertTrue(corpo, "balanca_g" !in corpo && "vitamina_b12_mcg" in corpo)
        } finally {
            Gemini.enviar = original
        }
    }
}
