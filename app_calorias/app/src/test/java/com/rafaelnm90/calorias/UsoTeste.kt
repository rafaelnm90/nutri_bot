package com.rafaelnm90.calorias

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.net.SocketTimeoutException
import kotlin.coroutines.Continuation
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import java.time.LocalTime
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test

/** O uso de todo dia: refeição pela hora, receitas e valores digitados. */
class UsoTeste {

    @Test
    fun aRefeicaoDoBotaoSegueAHora() {
        assertEquals(Refeicao.CAFE, Refeicao.daHora(5))
        assertEquals(Refeicao.CAFE, Refeicao.daHora(10))
        assertEquals(Refeicao.ALMOCO, Refeicao.daHora(12))
        assertEquals(Refeicao.LANCHES, Refeicao.daHora(16))
        assertEquals(Refeicao.JANTAR, Refeicao.daHora(21))
        assertEquals(Refeicao.LANCHES, Refeicao.daHora(23))
        assertEquals(Refeicao.LANCHES, Refeicao.daHora(2))
    }

    private val banana = Alimento("Banana, nanica, crua", 92.0, 1.4, 23.8, 0.1)
    private val aveia = Alimento("Aveia, flocos, crua", 394.0, 13.9, 66.6, 8.5)

    @Test
    fun aReceitaViraUmAlimentoComPorcao() {
        val r = Receita.montar("Panqueca de banana", listOf(banana to 200.0, aveia to 100.0), 240.0, 2)
        assertEquals((184.0 + 394.0) / 2.4, r.kcal100, 0.001)
        assertEquals((2.8 + 13.9) / 2.4, r.prot100, 0.001)
        assertEquals(120.0, r.porcaoG!!, 0.001)
        assertEquals((184.0 + 394.0) / 2, r.kcal(r.porcaoG!!), 0.001)
        // Banana e aveia cruas não têm açúcar na conta do app: a receita sabe que é zero.
        assertEquals(ORIGEM_RECEITA, r.origem)
        assertEquals(0.0, Acucar.por100(r)!!, 0.001)
    }

    @Test
    fun semPesoProntoValeASomaDosIngredientes() {
        val r = Receita.montar("Vitamina", listOf(banana to 100.0, aveia to 50.0), null, 1)
        assertEquals(150.0, r.porcaoG!!, 0.001)
        assertEquals((92.0 + 197.0), r.kcal(150.0), 0.001)
    }

    @Test
    fun ingredienteDeAcucarDesconhecidoDeixaAReceitaIncompleta() {
        val leiteCondensado = Alimento("Leite, condensado", 313.0, 7.7, 57.0, 6.7)
        val acucar = Alimento("Açúcar, refinado", 387.0, 0.3, 99.5, 0.0)
        val r = Receita.montar("Pavê", listOf(leiteCondensado to 100.0, acucar to 100.0), 200.0, 4)
        assertEquals(ORIGEM_RECEITA_INCOMPLETA, r.origem)
        assertNull(Acucar.por100(r))
        // O açúcar sabido (o refinado) entra na soma, e o doce fica na lista do "não dá para saber".
        val dia = Acucar.doDia(listOf(Registro(1, "2026-12-25", Refeicao.LANCHES, r, 200.0)))
        assertEquals(99.5, dia.gramas, 0.001)
        assertEquals(listOf("Pavê"), dia.semDado)
    }

    @Test
    fun caloriasQueNaoBatemComOsMacrosPedemConferencia() {
        assertNull(avisoDasCalorias(aveia))
        val errado = Alimento("Biscoito", 45.0, 6.0, 70.0, 15.0)
        assertTrue(avisoDasCalorias(errado)!!.contains("439 kcal"))
        // Sem os macros não há o que comparar; bebida com álcool tem calorias próprias.
        assertNull(avisoDasCalorias(Alimento("Doce caseiro", 300.0, 0.0, 0.0, 0.0)))
        assertNull(avisoDasCalorias(Alimento("Vinho tinto", 85.0, 0.1, 2.6, 0.0, pedeAgua = true)))
    }

    private val barra = Alimento("Barra de cereal", 40.0, 2.0, 20.0, 3.0, origem = ORIGEM_MEU, porcaoG = 25.0)

    @Test
    fun oRecenteCorrigidoPassaAUsarOsValoresNovosNaQuantidadeDele() {
        val antigo = barra.copy(porcaoG = 50.0)
        val corrigida = corrigirAlimento(barra, "Barra de cereal", 380.0, 6.0, 70.0, 8.0, 25.0, null)
        val recentes = comCorrecoes(listOf(antigo, banana), listOf(MeuAlimento(7, corrigida), MeuAlimento(3, barra)))
        assertEquals(380.0, recentes[0].kcal100, 0.001)
        assertEquals(50.0, recentes[0].porcaoG!!, 0.001)
        // O da TACO segue a tabela de agora, na quantidade dele.
        assertEquals(92.0, recentes[1].kcal100, 0.001)
        val tabela = banana.copy(micros100 = Micros(vitaminaA = 4.0))
        val daTabela = comCorrecoes(listOf(banana.copy(porcaoG = 120.0)), emptyList(), listOf(tabela))
        assertEquals(4.0, daTabela[0].micros100.vitaminaA, 0.001)
        assertEquals(120.0, daTabela[0].porcaoG!!, 0.001)
    }

    @Test
    fun osRecentesNaoPulamDeLugarDepoisDeLancar() {
        fun nomes(lista: List<Alimento>) = lista.map { it.nome }
        val antes = listOf("Banana, nanica, crua", "Aveia, flocos, crua", "Barra de cereal")
        // A barra foi lançada pelo "+": no banco ela vira a mais recente, na tela fica onde estava.
        val depois = listOf(barra, banana, aveia)
        assertEquals(antes, nomes(naOrdemDeAntes(depois, antes)))
        // Um nome que entrou por outro caminho vem na frente; um que saiu deixa de aparecer.
        val pao = banana.copy(nome = "Pão, trigo, francês")
        val cafe = banana.copy(nome = "Café, infusão 10%")
        assertEquals(
            listOf(pao.nome, cafe.nome, banana.nome, barra.nome),
            nomes(naOrdemDeAntes(listOf(pao, cafe, barra, banana), antes)),
        )
        // Na primeira vez não há ordem de antes: fica a do banco.
        assertEquals(nomes(depois), nomes(naOrdemDeAntes(depois, emptyList())))
    }

    @Test
    fun corrigirMantemCodigoMicrosEOrigemEAceitaAcucarZero() {
        val lido = Alimento(
            "Refrigerante cola", 40.0, 0.0, 10.0, 0.0,
            micros100 = Micros(sodio = 12.0, acucar = 10.0), pedeAgua = true,
            origem = ORIGEM_OFF, codigoBarras = "789", porcaoNome = "lata", porcaoG = 350.0,
        )
        val novo = corrigirAlimento(lido, "Refrigerante cola", 1.0, 0.0, 0.0, 0.0, 350.0, 0.0)
        assertEquals(ORIGEM_OFF, novo.origem)
        assertEquals("789", novo.codigoBarras)
        assertEquals("lata", novo.porcaoNome)
        assertEquals(12.0, novo.micros100.sodio, 0.001)
        assertEquals(0.0, Acucar.por100(novo)!!, 0.01)
        // Campo do açúcar vazio não mexe no que já se sabia.
        assertEquals(10.0, corrigirAlimento(lido, "Cola", 40.0, 0.0, 10.0, 0.0, 200.0, null).micros100.acucar, 0.001)
        // Criado à mão com 0 g informado: açúcar sabido; vazio, desconhecido.
        val comZero = alimentoFeitoAMao("Biscoito sem recheio", 400.0, 8.0, 70.0, 10.0, null, null, 0.0)
        assertEquals(0.0, Acucar.por100(comZero)!!, 0.01)
        assertNull(Acucar.por100(alimentoFeitoAMao("Biscoito sem recheio", 400.0, 8.0, 70.0, 10.0, null, null)))
    }

    @Test
    fun oHorarioValeSemOsDoisPontos() {
        assertEquals(LocalTime.of(20, 30), lerHora("2030"))
        assertEquals(LocalTime.of(8, 30), lerHora("830"))
        assertEquals(LocalTime.of(20, 30), lerHora("20:30"))
        assertEquals(LocalTime.of(20, 30), lerHora(" 20h30 "))
        assertEquals(LocalTime.of(20, 0), lerHora("20h"))
        assertEquals(LocalTime.of(7, 0), lerHora("7"))
        assertNull(lerHora("2460"))
        assertNull(lerHora("20:ab"))
        assertNull(lerHora("20301"))
        assertNull(lerHora(""))
    }

    @Test
    fun oPontoDeMilharNaoViraDecimal() {
        assertEquals(1000.0, lerNumero("1.000")!!, 0.001)
        assertEquals(1250.5, lerNumero("1.250,5")!!, 0.001)
        assertEquals(1.5, lerNumero("1.5")!!, 0.001)
        assertEquals(82.5, lerNumero("82,5")!!, 0.001)
        // "0.500" é meio, e não quinhentos.
        assertEquals(0.5, lerNumero("0.500")!!, 0.001)
    }

    @Test
    fun noDiaEmCursoOMinimoQueFaltaNaoEFalha() {
        val minimo = MetaNutriente("Fibra", "🌾", "g", TipoMeta.MINIMO, 25.0) { it.fibra }
        val maximo = MetaNutriente("Sódio", "🧂", "mg", TipoMeta.MAXIMO, 2000.0) { it.sodio }
        assertTrue(aAlcancar(minimo, 10.0, diaEmCurso = true))
        fun situacao(m: MetaNutriente, v: Double, emCurso: Boolean = true, falta: Boolean = false) =
            m to situacaoDoNutriente(m, v, emCurso, falta)
        assertEquals(SituacaoNutriente.A_ALCANCAR, situacao(minimo, 10.0).second)
        assertEquals(SituacaoNutriente.FORA, situacao(minimo, 10.0, emCurso = false).second)
        fun resumo(vararg valores: Pair<MetaNutriente, Double>, semDado: MetaNutriente? = null): String {
            val porNome = valores.associate { it.first.nome to it.second }
            val situacoes = valores.map { (m, v) -> situacao(m, v, falta = m == semDado) }
            return resumoDosNutrientes(situacoes, { porNome.getValue(it.nome) }, diaEmCurso = true, lancou = true)
        }
        assertEquals("Sódio dentro do limite\nFalta mais: fibra", resumo(minimo to 0.0, maximo to 0.0))
        assertEquals("Sódio acima do limite\nFalta mais: fibra", resumo(minimo to 10.0, maximo to 2500.0))
        assertEquals("O resto está na meta.", resumo(minimo to 30.0))
        // Sem o dado, o mínimo abaixo do alvo não conta como falta, mas também não está na meta.
        assertEquals("O resto está na meta ou sem dado (❔).", resumo(minimo to 10.0, semDado = minimo))
        val acucar = MetaNutriente("Açúcar", "🍬", "g", TipoMeta.MAXIMO, 50.0) { it.acucar }
        assertEquals(
            "Açúcar acima do limite · Sódio incompleto\nO resto está na meta.",
            resumo(acucar to 60.0, maximo to 100.0, semDado = maximo),
        )
    }

    @Test
    fun oResumoDosNutrientesCitaOsTresMaisLongeDaMeta() {
        val metas = MetasNutrientes.de(Perfil(), 2026)
        // A parte do alvo já comida; o que não está aqui ficou com a meta inteira. A vitamina D (vem
        // do sol) e o magnésio (com dado faltando) não entram, mesmo zerados.
        val partes = mapOf(
            "Cálcio" to 0.1, "Vitamina E" to 0.2, "Potássio" to 0.3, "Fibras" to 0.9,
            "Vitamina D" to 0.0, "Magnésio" to 0.0,
        )
        fun valor(m: MetaNutriente) = when (m.nome) {
            "Açúcar" -> 10.0
            "Sódio" -> 500.0
            else -> m.valor * (partes[m.nome] ?: 1.0)
        }
        fun resumo(emCurso: Boolean, lancou: Boolean = true) = resumoDosNutrientes(
            metas.map { it to situacaoDoNutriente(it, valor(it), emCurso, faltaDado = it.nome == "Magnésio") },
            ::valor, emCurso, lancou,
        )
        assertEquals("Açúcar e sódio dentro do limite\nFalta mais: cálcio, vitamina E e potássio", resumo(true))
        assertEquals("Açúcar e sódio dentro do limite\nFicou mais longe: cálcio, vitamina E e potássio", resumo(false))
        assertEquals("Nada lançado ainda.", resumo(true, lancou = false))
        // Faixa acima do teto (selênio, vitamina A) entra na linha dos limites.
        fun m(nome: String) = metas.first { it.nome == nome }
        val acima = listOf(m("Sódio") to 2500.0, m("Selênio") to 500.0, m("Vitamina A") to 4000.0)
        assertEquals(
            "Sódio, selênio e vitamina A acima do limite\nO resto está na meta.",
            resumoDosNutrientes(
                acima.map { (meta, v) -> meta to situacaoDoNutriente(meta, v, true, faltaDado = false) },
                { meta -> acima.first { it.first == meta }.second }, diaEmCurso = true, lancou = true,
            ),
        )
    }

    @Test
    fun oQueFaltaDeDadoNaoContaComoFalha() {
        val metas = MetasNutrientes.de(Perfil(), 2026)
        val magnesio = metas.first { it.nome == "Magnésio" }
        val vitaminaD = metas.first { it.nome == "Vitamina D" }
        val selenio = metas.first { it.nome == "Selênio" }
        assertEquals(SituacaoNutriente.SEM_DADO, situacaoDoNutriente(magnesio, 100.0, false, faltaDado = true))
        assertEquals(SituacaoNutriente.OK, situacaoDoNutriente(magnesio, 500.0, false, faltaDado = true))
        assertEquals(SituacaoNutriente.SO_INFORMA, situacaoDoNutriente(vitaminaD, 1.0, false, faltaDado = false))
        assertEquals(SituacaoNutriente.FORA, situacaoDoNutriente(selenio, 500.0, true, faltaDado = false))

        fun registro(kcal: Double, magnesio100: Double) =
            Registro(1, "2026-12-26", Refeicao.ALMOCO, Alimento("x", kcal, 0.0, 0.0, 0.0, Micros(magnesio = magnesio100)), 100.0)
        assertFalse(faltaDadoNoDia(magnesio, listOf(registro(800.0, 30.0), registro(200.0, 0.0))))
        assertTrue(faltaDadoNoDia(magnesio, listOf(registro(600.0, ZERO_INFORMADO), registro(400.0, 0.0))))
        assertFalse(faltaDadoNoDia(metas.first { it.nome == "Cálcio" }, listOf(registro(400.0, 0.0))))
    }

    @Test
    fun osRegistrosDaTacoValemComOsNutrientesDaTabelaDeAgora() {
        val tabela = listOf(
            Alimento("Frango", 159.0, 32.0, 0.0, 2.5, Micros(magnesio = 28.0, vitaminaB6 = 0.6, ferro = 0.1)),
        )
        fun registro(origem: String, micros: Micros, nome: String = "Frango") =
            Registro(1, "2026-12-25", Refeicao.ALMOCO, Alimento(nome, 159.0, 32.0, 0.0, 2.5, micros, origem = origem), 100.0)
        val antigo = registro(ORIGEM_TACO, Micros(ferro = 0.2))
        // Gravado quando a tabela dizia que o frango não tinha B6.
        val comOValorVelho = registro(ORIGEM_TACO, Micros(magnesio = 28.0, vitaminaB6 = ZERO_INFORMADO))
        // Uma vitamina A que a tabela de agora tirou, como a da manga Palmer.
        val comVitaminaA = registro(ORIGEM_TACO, Micros(vitaminaA = 393.5))
        val daIa = registro(ORIGEM_IA, Micros.ZERO)
        val foraDaTabela = registro(ORIGEM_TACO, Micros(cobre = 0.1), "Sumido")
        val resultado = comNutrientesDaTabela(listOf(antigo, comOValorVelho, comVitaminaA, daIa, foraDaTabela), tabela)
        // Os valores são os da tabela de agora, também o que ela corrigiu ou tirou.
        assertEquals(tabela[0].micros100, resultado[0].alimento.micros100)
        assertEquals(0.6, resultado[1].alimento.micros100.vitaminaB6, 0.0)
        assertEquals(0.0, resultado[2].alimento.micros100.vitaminaA, 0.0)
        assertEquals(daIa, resultado[3])
        assertEquals(foraDaTabela, resultado[4])
    }

    @Test
    fun codigoDaBalancaDoMercado() {
        assertTrue(codigoDeBalanca("2001234005678"))
        assertFalse(codigoDeBalanca("7891000100103"))
        assertFalse(codigoDeBalanca("20012345"))
    }

    @Test
    fun produtoSemCaloriasAindaDaONome() {
        val json = """{"status":1,"product":{"product_name":"Granola","brands":"Mãe Terra,Outra"}}"""
        assertNull(OpenFoodFacts.lerProduto("789", json))
        assertEquals("Granola (Mãe Terra)", OpenFoodFacts.lerNome(json))
        assertNull(OpenFoodFacts.lerNome("""{"status":0}"""))
    }

    @Test
    fun miojoETorresmoAchamOQueATacoChamaDeOutroJeito() {
        val taco = Taco.ler(java.io.File("src/main/assets/taco.json").readText())
        assertEquals("Macarrão, instantâneo", Busca.buscar(taco, "miojo").first().nome)
        assertTrue(Busca.buscar(taco, "torresmo").first().nome.startsWith("Toucinho"))
    }

    @Test
    fun ajustesRecusamValorForaDaFaixa() {
        assertNull(Conferir.altura("175", 175.0))
        assertNull(Conferir.altura("", null))
        assertNotNull(Conferir.altura("1,75", 1.75))
        assertNull(Conferir.peso("80,5", 80.5))
        assertNotNull(Conferir.peso("900", 900.0))
        assertNotNull(Conferir.peso(",", null))
        assertNull(Conferir.ano("1990", 2026))
        assertNotNull(Conferir.ano("90", 2026))
        assertNotNull(Conferir.ano("1.990", 2026))
        assertNotNull(Conferir.agua("2,5", 2))
        assertNull(Conferir.agua("2.000", 2000))
        assertNotNull(Conferir.copo("5000", 5000))
        assertNotNull(Conferir.jejum("0,5", 0.5))
        assertNotNull(Conferir.calorias("18", 18))
        assertNull(Conferir.calorias("1.800", 1800))
    }

    private fun rotulado(nome: String, acucar: Double) =
        Alimento(nome, 60.0, 3.0, 5.0, 3.0, Micros(acucar = acucar), origem = ORIGEM_OFF)

    @Test
    fun acucarDoLeiteEDaFrutaNaoContaNemNoRotulo() {
        fun por100(nome: String, acucar: Double) = Acucar.por100(rotulado(nome, acucar))!!
        for (nome in listOf(
            "Leite integral", "Iogurte natural desnatado", "Queijo mussarela", "Creme de leite",
            "Leite sem açúcar", "Banana prata", "Morango",
        )) {
            assertEquals(nome, 0.0, por100(nome, 4.8), 0.0)
        }
        for (nome in listOf(
            "Leite fermentado", "Leite condensado", "Iogurte natural com mel", "Iogurte de morango",
            "Queijo com goiabada", "Leite de soja", "Pêssego em calda",
        )) {
            assertEquals(nome, 9.0, por100(nome, 9.0), 0.0)
        }
        // Seca, a fruta continua fruta; o leite em pó concentra a lactose.
        for (nome in listOf("Uva passa", "Banana passa", "Maçã fuji", "Mamão papaia", "Uva sem semente")) {
            assertEquals(nome, 0.0, por100(nome, 40.0), 0.0)
        }
        assertEquals(0.0, por100("Leite em pó integral", 38.0), 0.0)
        // Doce e marca que começam com nome de leite ou de fruta contam o rótulo.
        for ((nome, rotulo) in listOf(
            "Leite Moça" to 55.0, "Leite com Nescau" to 12.0, "Morango do amor" to 30.0, "Maçã do amor" to 40.0,
            "Laranja Caseira (Del Valle)" to 10.0, "Queijo petit suisse (Chambinho)" to 9.0,
            "Iogurte natural (marca X)" to 14.0,
        )) {
            assertEquals(nome, rotulo, por100(nome, rotulo), 0.0)
        }
        // Sem o rótulo, o doce fica como "não dá para saber".
        fun semRotulo(nome: String) =
            Acucar.por100(Alimento(nome, 300.0, 5.0, 60.0, 5.0, origem = ORIGEM_MEU))
        assertNull(semRotulo("Leite Moça"))
        assertNull(semRotulo("Maçã do amor"))
    }

    @Test
    fun sodioDaComidaPreparadaDaTacoFicaIncompleto() {
        fun item(nome: String, sodio: Double, origem: String = ORIGEM_TACO) =
            Alimento(nome, 100.0, 1.0, 1.0, 1.0, Micros(sodio = sodio), origem = origem)
        assertTrue(Sodio.semSal(item("Arroz, tipo 1, cozido", 1.0)))
        assertTrue(Sodio.semSal(item("Carne, bovina, patinho, sem gordura, grelhado", 58.0)))
        assertFalse(Sodio.semSal(item("Linguiça, porco, frita", 1432.0)))
        assertFalse(Sodio.semSal(item("Banana, prata, crua", 0.0)))
        assertFalse(Sodio.semSal(item("Arroz cozido", 5.0, ORIGEM_IA)))
        // A receita só entra quando ficou sem o sal (Sodio.receitaSemSal), por menos sódio que tenha.
        assertFalse(Sodio.semSal(item("Arroz de panela", 20.0, ORIGEM_RECEITA)))
        assertTrue(Sodio.semSal(item("Arroz de panela", 20.0, ORIGEM_RECEITA).copy(faltaSal = true)))
    }

    @Test
    fun receitaSoPedeOSalQuandoLevaComidaQueSeCozinhaSemSal() {
        fun taco(nome: String, categoria: String, sodio: Double = 1.0) =
            Alimento(nome, 100.0, 5.0, 10.0, 1.0, Micros(sodio = sodio), categoria = categoria)
        val arroz = taco("Arroz, tipo 1, cru", "Cereais e derivados")
        val banana = taco("Banana, nanica, crua", "Frutas e derivados", 0.0)
        val leite = Alimento("Leite de vaca", 60.0, 3.0, 5.0, 3.0, Micros(sodio = 50.0), origem = ORIGEM_MEU)
        val sal = taco("Sal, grosso", "Miscelâneas", 39943.0)
        // Vitamina e salada de frutas não pedem sal; o arroz cru cozido sem sal pede.
        assertFalse(Sodio.receitaSemSal(listOf(leite to 200.0, banana to 100.0)))
        assertFalse(Receita.montar("Vitamina de banana", listOf(leite to 200.0, banana to 100.0), null, 1).faltaSal)
        assertTrue(Receita.montar("Arroz de panela", listOf(arroz to 100.0), 250.0, 2).faltaSal)
        // Com sal entre os ingredientes, mesmo diluído, nunca.
        assertFalse(Sodio.receitaSemSal(listOf(arroz to 200.0, sal to 10.0)))
        // Uma receita dessas dentro de outra continua pedindo o sal.
        val panela = Receita.montar("Arroz de panela", listOf(arroz to 100.0), 250.0, 2)
        assertTrue(Sodio.receitaSemSal(listOf(panela to 100.0, banana to 50.0)))
        assertTrue(Rascunho.deJson(Rascunho.paraJson(panela)).faltaSal)
    }

    @Test
    fun sodioDigitadoNaCorrecaoTiraOPedidoDoSal() {
        val panela = Alimento("Arroz", 130.0, 3.0, 28.0, 0.3, Micros(sodio = 1.0), origem = ORIGEM_RECEITA, faltaSal = true)
        fun corrigir(sodio: Double?) =
            corrigirAlimento(panela, "Arroz", 130.0, 3.0, 28.0, 0.3, null, null, sodio100 = sodio).faltaSal
        assertTrue(corrigir(null))
        assertTrue(corrigir(1.0))
        assertFalse(corrigir(300.0))
    }

    @Test
    fun salLancadoNoDiaDeixaDeSerPedidoDeNovo() {
        fun reg(nome: String) = Registro(1, "2026-12-25", Refeicao.ALMOCO, Alimento(nome, 1.0, 0.0, 0.0, 0.0), 1.0)
        assertTrue(Sodio.salLancado(listOf(reg("Arroz, tipo 1, cozido"), reg("Sal, grosso"))))
        assertTrue(Sodio.salLancado(listOf(reg("Sal"))))
        assertFalse(Sodio.salLancado(listOf(reg("Salada de alface"), reg("Salsicha"), reg("Salame"))))
    }

    @Test
    fun metaNoPisoDizQueFoiLimitada() {
        val baixa = Perfil(
            sexo = Sexo.FEMININO, anoNascimento = 1960, alturaCm = 150.0, pesoKg = 50.0,
            atividade = Atividade.SEDENTARIO, fase = Fase.DRASTICA,
        )
        assertEquals(1200, Calculos.metaKcal(baixa, 2026))
        assertTrue(Calculos.metaNoMinimoSeguro(baixa, 2026))
        assertFalse(Calculos.metaNoMinimoSeguro(baixa.copy(metaManualKcal = 1000), 2026))
        assertFalse(Calculos.metaNoMinimoSeguro(baixa.copy(objetivo = Objetivo.MANTER, pesoKg = 80.0), 2026))
    }

    @Test
    fun mudancaDesdeOComecoPelaMediaESoCom14Dias() {
        val pesos = listOf("2026-11-01" to 100.0, "2026-11-03" to 98.0, "2026-11-20" to 95.0, "2026-11-22" to 96.0)
        assertEquals(-3.5, Balanca.desdeOComeco(pesos)!!, 1e-9)
        assertNull(Balanca.desdeOComeco(pesos.take(2)))
        assertNull(Balanca.desdeOComeco(emptyList()))
    }

    @Test
    fun sugestaoRecebeOQueFaltaDeProteinaEFibra() {
        val faixa = Faixa(135.0, 165.0)
        val situacao = situacaoDaSugestao(90.0, faixa, comTeto = true, fibra = 10.0, minimoFibra = 25.0)
        assertTrue(situacao, situacao.contains("faltam 45 g"))
        assertTrue(situacao, situacao.contains("Não passe de 165 g"))
        assertTrue(situacao, situacao.contains("10 g de 25 g"))
        assertTrue(situacaoDaSugestao(140.0, faixa, false, 30.0, 25.0).contains("já foi atingido"))
        val comMacros = situacaoDaSugestao(
            90.0, faixa, false, 10.0, 25.0, Macros(1200.0, 90.0, 120.0, 40.0), Calculos.metaMacros(2000),
        )
        assertTrue(comMacros.contains("Gorduras: 40 g de uma meta de 67 g. Carboidratos: 120 g de 200 g."))
        val alvo = AlvoRefeicao("jantar", 600)
        assertTrue(Gemini.textoSugestao(alvo, Objetivo.PERDER, "x", situacao = situacao).contains(situacao))
    }

    @Test
    fun aFraseDaFaixaNaoRepeteONumeroDaBola() {
        val kcal = { v: Int -> v.toString() }
        assertEquals(294, passouDaMeta(2172.0, 1878))
        assertEquals("Acima da faixa.", fraseDaFaixa(2172.0, 1878, true, kcal))
        assertEquals("Abaixo da faixa: ainda dá tempo.", fraseDaFaixa(1000.0, 1878, true, kcal))
        assertEquals("Ficou abaixo da faixa.", fraseDaFaixa(1000.0, 1878, false, kcal))
        assertEquals("Na faixa ideal! Excelente controle.", fraseDaFaixa(1900.0, 1878, true, kcal))
        // Meta digitada abaixo do piso: já passou dela e ainda está abaixo da faixa.
        assertEquals("Abaixo do mínimo de 1200 kcal.", fraseDaFaixa(1100.0, 1000, true, kcal))
    }

    @Test
    fun oRecadoDeUmDiaForaSoApareceForaDaFaixa() {
        val recado = "Um dia fora não estraga nada: o que muda o peso é a média das semanas."
        assertEquals(recado, lembreteDaFaixa(2172.0, 1878, true))
        assertEquals(recado, lembreteDaFaixa(1000.0, 1878, false))
        // Abaixo, hoje, ainda dá tempo; dentro da faixa, não há o que dizer.
        assertNull(lembreteDaFaixa(1000.0, 1878, true))
        assertNull(lembreteDaFaixa(1900.0, 1878, false))
    }

    @Test
    fun aAguaDoResumoDizAMetaEOAumento() {
        val ml = { v: Int -> v.toString() }
        assertEquals("💧 1250 / 2450 ml", textoDaAgua(1250, 2450, ml))
        assertEquals("💧 2500 / 2450 ml ✅", textoDaAgua(2500, 2450, ml))
        val motivo = "por causa de bebida alcoólica ou refrigerante."
        assertEquals("+300 ml na meta de hoje $motivo", textoDaAguaExtra(300, true, ml))
        assertEquals("+300 ml na meta do dia $motivo", textoDaAguaExtra(300, false, ml))
    }

    @Test
    fun aSemanaPassadaFicaAVistaSoNoComecoDaSemanaNova() {
        fun aVista(hoje: String) = Jornada.semanaPassadaAVista(
            Jornada.progresso(Habito.BEBIDA_ACUCAR, "2026-12-01", hoje, emptyList(), emptyMap(), seguro = false),
        )
        // Na 1ª semana não há passada; depois, só nos 2 primeiros dias de cada semana.
        assertFalse(aVista("2026-12-07"))
        assertTrue(aVista("2026-12-08"))
        assertTrue(aVista("2026-12-09"))
        assertFalse(aVista("2026-12-10"))
        assertTrue(aVista("2026-12-15"))
    }

    @Test
    fun asGastasContamOBasal() {
        val p = Perfil(sexo = Sexo.MASCULINO, anoNascimento = 1990, alturaCm = 175.0, pesoKg = 80.0)
        // Mifflin-St Jeor: 10 x 80 + 6,25 x 175 - 5 x 36 + 5 = 1.718,75.
        val doDia = Calculos.basalDoDia(p, emptyList(), "2026-12-25", "2026-12-25", 2026)
        assertEquals(1718.75, doDia, 0.001)
        assertEquals(859.375, Calculos.basalAteAgora(doDia, 12 * 60), 0.001)
        // Num dia passado vale o peso daquele dia: 90 kg são 100 kcal a mais.
        // A última pesagem difere do perfil: hoje vale o peso do perfil.
        val pesos = listOf("2026-12-01" to 90.0, "2026-12-20" to 85.0)
        assertEquals(1818.75, Calculos.basalDoDia(p, pesos, "2026-12-10", "2026-12-25", 2026), 0.001)
        assertEquals(1718.75, Calculos.basalDoDia(p, pesos, "2026-12-25", "2026-12-25", 2026), 0.001)
        val kcal = { v: Int -> v.toString() }
        assertEquals(
            "🔥 Gastas: 859 kcal do basal até agora (1719 no dia) + 200 de exercício. Não muda a meta.",
            textoDoGasto(859, 1719, 200, true, kcal),
        )
        assertEquals(
            "🔥 Gastas: 1719 kcal do basal + 0 de exercício. Não muda a meta.",
            textoDoGasto(1719, 1719, 0, false, kcal),
        )
    }

    @Test
    fun relatorioCedoEParcial() {
        fun pedido(hora: Int) = Gemini.textoRelatorio(
            Objetivo.PERDER, 2000, Macros(900.0, 40.0, 90.0, 30.0), 800, 2800, 0, hora = hora,
        )
        assertTrue(pedido(12).contains("balanço parcial"))
        assertFalse(pedido(21).contains("balanço parcial"))
        assertTrue(pedido(21).contains("cumprimento de fim de dia"))
        // No meio do dia, sem julgar o déficit nem falar de amanhã; o dia fechado continua igual.
        assertFalse(pedido(12).contains("cumpriu o déficit"))
        assertFalse(pedido(12).contains("amanhã"))
        assertTrue(pedido(12).contains("resto do dia"))
        assertTrue(pedido(21).contains("cumpriu o déficit"))
        assertTrue(pedido(21).contains("motivação para amanhã"))
    }

    @Test
    fun oAvisoDeJejumCumpridoSaiUmaVezSo() {
        val hora = 3_600_000L
        val inicio = 1_700_000_000_000L
        val avisadoEm = inicio + 16 * hora
        assertFalse(avisarJejumCumprido(7, inicio, 16, inicio + 16 * hora - 1, 0L, 0L))
        assertTrue(avisarJejumCumprido(7, inicio, 16, avisadoEm, 0L, 0L))
        assertFalse(avisarJejumCumprido(7, inicio, 16, inicio + 17 * hora, 7, avisadoEm))
        // Pôr o início mais cedo não repete o aviso; pôr mais tarde, só quando a meta nova chegar.
        assertFalse(avisarJejumCumprido(7, inicio - hora, 16, inicio + 17 * hora, 7, avisadoEm))
        assertFalse(avisarJejumCumprido(7, inicio + 2 * hora, 16, inicio + 17 * hora, 7, avisadoEm))
        assertTrue(avisarJejumCumprido(7, inicio + 2 * hora, 16, inicio + 18 * hora, 7, avisadoEm))
        // Outro jejum avisa de novo.
        assertTrue(avisarJejumCumprido(8, inicio + 24 * hora, 16, inicio + 40 * hora, 7, avisadoEm))
        // Bem depois da meta é jejum esquecido: o cartão pergunta quando voltou a comer.
        assertFalse(avisarJejumCumprido(7, inicio, 16, inicio + 21 * hora, 0L, 0L))
    }

    @Test
    fun pedidoCanceladoNaoMostraOErroQueVemDepois() = runBlocking {
        var rede: Continuation<Unit>? = null
        var aviso: String? = "nenhum"
        // Como um pedido preso na rede: cancelar não o interrompe, e o erro chega depois.
        val pedido = launch(start = CoroutineStart.UNDISPATCHED) {
            aviso = falhaDoPedido { suspendCoroutine { rede = it } }
        }
        pedido.cancel()
        rede!!.resumeWithException(ErroParaMostrar("Sem internet"))
        pedido.join()
        assertEquals("nenhum", aviso)
        assertEquals("Sem internet", falhaDoPedido { throw ErroParaMostrar("Sem internet") })
        assertNull(falhaDoPedido { })
    }

    @Test
    fun marcaNaFrenteNaoEscondeOLeite() {
        fun produto(nome: String, marca: String, acucar: Double) = OpenFoodFacts.lerProduto(
            "789",
            """{"status":1,"product":{"product_name":"$nome","brands":"$marca",
               "nutriments":{"energy-kcal_100g":61,"sugars_100g":$acucar}}}""",
        )!!
        val leite = produto("Italac Leite Integral", "Italac", 4.8)
        assertEquals("Leite Integral (Italac)", leite.nome)
        assertEquals(0.0, Acucar.por100(leite)!!, 0.001)
        // Na frente de outra coisa, o nome fica como veio.
        assertEquals("Coca-Cola Original", produto("Coca-Cola Original", "Coca-Cola", 10.6).nome)
        // Marca que só começa parecida não é cortada no meio da palavra.
        assertEquals("Italqueijo Minas", produto("Italqueijo Minas", "Ital", 1.0).nome)
        // Fruta na frente não: o iogurte de morango passaria na frente da fruta na busca.
        assertEquals("Activia Morango", produto("Activia Morango", "Activia", 11.0).nome)
        // A Danone faz iogurte natural: a marca no fim não o torna doce.
        assertEquals(0.0, Acucar.por100(produto("Danone Iogurte Natural", "Danone", 5.5))!!, 0.001)
        assertEquals(12.0, Acucar.por100(produto("Danone Iogurte Sabor Morango", "Danone", 12.0))!!, 0.001)
    }

    @Test
    fun receitaComIngredienteSemSodioAvisa() {
        val caldo = alimentoFeitoAMao("Caldo em cubo", 250.0, 10.0, 20.0, 12.0, null, null)
        val batata = Alimento("Batata", 80.0, 2.0, 18.0, 0.0, Micros(sodio = 1.0), origem = ORIGEM_MEU)
        val sopa = Receita.montar("Sopa", listOf(caldo to 10.0, batata to 300.0), null, 2)
        assertTrue(sopa.faltaSal)
        val registros = listOf(Registro(1, "2026-12-25", Refeicao.JANTAR, sopa, 150.0))
        assertEquals(listOf("Sopa"), Sodio.receitasSemSodioNoDia(registros))
        assertTrue(Sodio.semSalNoDia(registros).isEmpty())
    }

    @Test
    fun sodioQueFaltaNaoContaComoZero() {
        val bolo = alimentoFeitoAMao("Bolo da casa", 300.0, 5.0, 40.0, 12.0, null, null)
        val azeite = alimentoFeitoAMao("Azeite da casa", 884.0, 0.0, 0.0, 100.0, null, null, sodio100 = 0.0)
        val registros = listOf(bolo, azeite).map { Registro(1, "2026-12-25", Refeicao.ALMOCO, it, 100.0) }
        assertEquals(listOf("Bolo da casa"), Sodio.semDadoNoDia(registros))
        fun produto(nutrientes: String) = OpenFoodFacts.lerProduto(
            "789", """{"status":1,"product":{"product_name":"Produto","nutriments":{$nutrientes}}}""",
        )!!
        assertFalse(Sodio.semDado(produto(""" "energy-kcal_100g":884,"sodium_100g":0 """)))
        assertTrue(Sodio.semDado(produto(""" "energy-kcal_100g":300 """)))
        // Corrigir o alimento digitando 0 também informa.
        val corrigido = corrigirAlimento(bolo, "Bolo da casa", 300.0, 5.0, 40.0, 12.0, null, null, sodio100 = 0.0)
        assertFalse(Sodio.semDado(corrigido))
    }

    @Test
    fun alimentoAMaoGuardaFibraESodio() {
        val pao = alimentoFeitoAMao("Pão caseiro", 250.0, 8.0, 50.0, 2.0, null, null, fibra100 = 3.0, sodio100 = 400.0)
        assertEquals(400.0, pao.micros100.sodio, 0.0)
        val corrigido = corrigirAlimento(pao, "Pão", 250.0, 8.0, 50.0, 2.0, null, null, sodio100 = 350.0)
        assertEquals(3.0, corrigido.micros100.fibra, 0.0)
        assertEquals(350.0, corrigido.micros100.sodio, 0.0)
    }

    @Test
    fun iaContaOSalDoPreparoESoOAcucarLivre() {
        var corpo = ""
        val original = Gemini.enviar
        Gemini.enviar = { _, c, _ -> corpo = c; Resposta(200, "{}") }
        try {
            runCatching { runBlocking { Gemini.estimarTexto("chave-do-teste", "arroz") } }
        } finally {
            Gemini.enviar = original
        }
        assertTrue(corpo, corpo.contains("sal do preparo (a TACO"))
        assertTrue(corpo, corpo.contains("livre: o adicionado"))
    }

    private fun sugestaoCom(envio: (String) -> Resposta): Pair<String, List<String>> {
        val modelos = mutableListOf<String>()
        val original = Gemini.enviar
        Gemini.enviar = { url, _, _ ->
            val modelo = url.substringAfter("models/").substringBefore(':')
            modelos += modelo
            envio(modelo)
        }
        val texto = try {
            runBlocking { Gemini.sugerirRefeicao("chave-do-teste", AlvoRefeicao("almoço", 700), Objetivo.PERDER, "nada") }
        } catch (e: ErroParaMostrar) {
            "erro: ${e.message}"
        } finally {
            Gemini.enviar = original
        }
        return texto to modelos
    }

    @Test
    fun depoisDeUmaDemoraTentaOLeve() {
        val (_, modelos) = sugestaoCom { throw SocketTimeoutException("timeout") }
        assertEquals(listOf("gemini-3.8-flash", "gemini-3.5-flash-lite"), modelos)
    }

    @Test
    fun chaveNaoAceitaParaNaHoraEMandaConferir() {
        val (texto, modelos) = sugestaoCom { Resposta(401, "{}") }
        assertTrue(texto, texto.contains("Confira a chave em Ajustes"))
        assertEquals(1, modelos.size)
    }

    @Test
    fun cotaDoDiaNaoPrometeSegundos() {
        val doDia = """{"error":{"details":[{"violations":[{"quotaId":"GenerateRequestsPerDayPerProjectPerModel-FreeTier"}]},{"retryDelay":"31s"}]}}"""
        val (texto, modelos) = sugestaoCom { Resposta(429, doDia) }
        assertTrue(texto, texto.contains("de hoje") && !texto.contains("segundos"))
        assertTrue(modelos.size > 1)
        // Se um modelo só bateu o limite por minuto, é esse que volta primeiro.
        val (misto, _) = sugestaoCom { modelo ->
            Resposta(429, if (modelo == "gemini-3.8-flash") """{"error":{"details":[{"retryDelay":"7s"}]}}""" else doDia)
        }
        assertTrue(misto, misto.contains("7 segundos"))
        // Um modelo sem cota do dia e os outros fora do ar por um momento: é caso de tentar daqui a pouco.
        val (passageiro, _) = sugestaoCom { modelo ->
            if (modelo == "gemini-3.8-flash") Resposta(429, doDia) else Resposta(503, "")
        }
        assertTrue(passageiro, passageiro.contains("daqui a pouco") && !passageiro.contains("de hoje"))
    }

    @Test
    fun fotoGiraPelaOrientacaoDaCamera() {
        assertEquals(0 to false, Gemini.orientacaoExif(1))
        assertEquals(90 to false, Gemini.orientacaoExif(6))
        assertEquals(180 to false, Gemini.orientacaoExif(3))
        assertEquals(270 to false, Gemini.orientacaoExif(8))
        assertEquals(90 to true, Gemini.orientacaoExif(5))
        assertEquals(0 to false, Gemini.orientacaoExif(0))
    }

    @Test
    fun aCorrecaoQueTrocaONomeChegaAoQueJaFoiLancado() {
        val errada = Alimento("Barra de cerial", 40.0, 2.0, 20.0, 3.0, origem = ORIGEM_MEU)
        val certa = corrigirAlimento(errada, "Barra de cereal", 380.0, 6.0, 70.0, 8.0, null, null)
        val salvos = listOf(MeuAlimento(9, certa, listOf("Barra de cerial")))
        val corrigido = comCorrecoes(listOf(errada.copy(porcaoG = 25.0)), salvos).single()
        assertEquals("Barra de cereal", corrigido.nome)
        assertEquals(380.0, corrigido.kcal100, 0.001)
        assertEquals(25.0, corrigido.porcaoG!!, 0.001)
    }

    @Test
    fun refeicaoSalvaERepetidaUsamOsValoresCorrigidosNaMesmaQuantidade() {
        val corrigida = barra.copy(kcal100 = 380.0)
        val itens = comValoresDeAgora(listOf(barra to 50.0, banana to 80.0), listOf(MeuAlimento(7, corrigida)))
        assertEquals(380.0, itens[0].first.kcal100, 0.001)
        assertEquals(50.0, itens[0].second, 0.001)
        assertEquals(banana to 80.0, itens[1])
        // Dois alimentos com o mesmo nome: fica o que foi lançado.
        val doisIogurtes = listOf(
            MeuAlimento(1, Alimento("Iogurte natural", 50.0, 4.0, 5.0, 2.0, origem = ORIGEM_MEU)),
            MeuAlimento(2, Alimento("Iogurte natural", 90.0, 5.0, 8.0, 4.0, origem = ORIGEM_MEU)),
        )
        val lancado = doisIogurtes[0].alimento to 100.0
        assertEquals(50.0, comValoresDeAgora(listOf(lancado), doisIogurtes).single().first.kcal100, 0.001)
    }

    @Test
    fun nomeAntigoQueServiuADoisAlimentosNaoTrocaNada() {
        fun iogurte(nome: String, kcal: Double) = Alimento(nome, kcal, 4.0, 5.0, 2.0, origem = ORIGEM_OFF)
        // Dois produtos lidos com o mesmo nome, renomeados depois para se distinguirem.
        val salvos = listOf(
            MeuAlimento(1, iogurte("Iogurte natural", 50.0), listOf("Iogurte (Nestlé)")),
            MeuAlimento(2, iogurte("Iogurte de morango", 110.0), listOf("Iogurte (Nestlé)")),
        )
        val lancado = iogurte("Iogurte (Nestlé)", 50.0) to 170.0
        val repetido = comValoresDeAgora(listOf(lancado), salvos).single().first
        assertEquals("Iogurte (Nestlé)", repetido.nome)
        assertEquals(50.0, repetido.kcal100, 0.001)
        assertEquals("Iogurte (Nestlé)", comCorrecoes(listOf(lancado.first), salvos).single().nome)
        // O nome antigo que virou o nome de agora de outro produto também é ambíguo ao repetir.
        val outro = listOf(
            MeuAlimento(1, iogurte("Iogurte natural", 50.0), listOf("Iogurte (Nestlé)")),
            MeuAlimento(3, iogurte("Iogurte (Nestlé)", 90.0)),
        )
        assertEquals(50.0, comValoresDeAgora(listOf(lancado), outro).single().first.kcal100, 0.001)
    }

    @Test
    fun aPorcaoQueVoltaPeloCampoContinuaAMesma() {
        val receita = Alimento(
            "Sopa", 50.0, 2.0, 8.0, 1.0, porcaoG = 800.0 / 3, porcaoNome = "1 porção de 3", origem = ORIGEM_RECEITA,
        )
        val corrigida = corrigirAlimento(receita, "Sopa", 55.0, 2.0, 8.0, 1.0, 266.7, null)
        assertEquals(800.0 / 3, corrigida.porcaoG!!, 0.000001)
        assertEquals("1 porção de 3", corrigida.porcaoNome)
    }

    @Test
    fun oAcucarParcialDaReceitaNaoVaiParaOCampo() {
        val incompleta = Alimento("Pavê", 300.0, 4.0, 40.0, 12.0, micros100 = Micros(acucar = 49.8), origem = ORIGEM_RECEITA_INCOMPLETA)
        assertNull(acucarNoCampo(incompleta))
        assertEquals(49.8, acucarNoCampo(incompleta.copy(origem = ORIGEM_RECEITA))!!, 0.001)
        assertNull(acucarNoCampo(null))
    }

    @Test
    fun oRascunhoDaReceitaVoltaComoEstava() {
        val alimento = Alimento(
            "Iogurte", 60.0, 4.0, 5.0, 2.0,
            micros100 = Micros(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0), pedeAgua = true,
            porcaoG = 170.0, porcaoNome = "1 pote", origem = ORIGEM_OFF, codigoBarras = "789",
            categoria = "Leite e derivados", adocado = true,
        )
        val itens = listOf(alimento to 170.0, banana to 80.0)
        assertEquals(itens, Rascunho.itensDeTexto(Rascunho.itensParaTexto(itens)))
    }
}
