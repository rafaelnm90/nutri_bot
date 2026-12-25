package com.rafaelnm90.calorias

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
    }

    @Test
    fun noDiaEmCursoOMinimoQueFaltaNaoEFalha() {
        val minimo = MetaNutriente("Fibra", "🌾", "g", TipoMeta.MINIMO, 25.0) { it.fibra }
        val maximo = MetaNutriente("Sódio", "🧂", "mg", TipoMeta.MAXIMO, 2000.0) { it.sodio }
        assertTrue(aAlcancar(minimo, 10.0, diaEmCurso = true))
        assertEquals(
            "Nada passou do limite · 1 a alcançar",
            resumoDosNutrientes(listOf(minimo to 0.0, maximo to 0.0), diaEmCurso = true),
        )
        assertEquals(
            "1 fora da meta · 1 a alcançar",
            resumoDosNutrientes(listOf(minimo to 10.0, maximo to 2500.0), diaEmCurso = true),
        )
        assertEquals("1 fora da meta", resumoDosNutrientes(listOf(minimo to 10.0), diaEmCurso = false))
        assertEquals("Todos dentro da meta", resumoDosNutrientes(listOf(minimo to 30.0), diaEmCurso = true))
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
}
