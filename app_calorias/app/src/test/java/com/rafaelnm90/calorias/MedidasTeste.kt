package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MedidasTeste {
    private val unidade = Medida("unidade", "unidades", 50.0, padrao = true)
    private val fatia = Medida("fatia", "fatias", 25.0)
    private val rodela = Medida("rodela", "rodelas", 16.7, padrao = true)

    private val arquivo by lazy { Medidas.ler(File("src/main/assets/medidas.json").readText()) }
    private val taco by lazy { Taco.ler(File("src/main/assets/taco.json").readText()) }

    @Test
    fun leAsMedidasNaOrdem() {
        val json = """{"fonte":"IBGE","alimentos":{"Pão":[
            {"nome":"unidade","plural":"unidades","g":50,"padrao":true},
            {"nome":"fatia","plural":"fatias","g":25}]}}"""
        assertEquals(mapOf("Pão" to listOf(unidade, fatia)), Medidas.ler(json))
    }

    @Test
    fun aQuantidadeAbreNaPorcaoNaMedidaPadraoOuEmCemGramas() {
        assertEquals(30.0, Medidas.inicial(30.0, listOf(unidade)), 0.0)
        assertEquals(50.0, Medidas.inicial(null, listOf(fatia, unidade)), 0.0)
        assertEquals(100.0, Medidas.inicial(null, listOf(fatia)), 0.0)
        assertEquals(100.0, Medidas.inicial(null, emptyList()), 0.0)
    }

    @Test
    fun marcaSoAPadraoQuandoDaMeiasCertas() {
        assertEquals(Porcoes(unidade, 1.0), Medidas.marcada(50.0, listOf(unidade, fatia)))
        assertEquals(Porcoes(unidade, 2.0), Medidas.marcada(100.0, listOf(unidade, fatia)))
        assertEquals(Porcoes(unidade, 0.5), Medidas.marcada(25.0, listOf(unidade)))
        // O que se guarda tem uma casa: 3 rodelas de 16,7 são 50,1 g.
        assertEquals(Porcoes(rodela, 3.0), Medidas.marcada(50.1, listOf(rodela)))
        assertNull(Medidas.marcada(70.0, listOf(unidade)))
        assertNull(Medidas.marcada(100.0, listOf(fatia)))
        assertNull(Medidas.marcada(0.0, listOf(unidade)))
        assertNull(Medidas.marcada(50.0 * 40, listOf(unidade)))
    }

    @Test
    fun oMaisEOMenosVaoDeMeiaEmMeia() {
        val uma = Porcoes(unidade, 1.0)
        assertEquals(Porcoes(unidade, 1.5), Medidas.mais(uma))
        assertEquals(75.0, Medidas.mais(uma).gramas, 0.0)
        assertEquals(Porcoes(unidade, 0.5), Medidas.menos(uma))
        assertEquals(Porcoes(unidade, 0.5), Medidas.menos(Porcoes(unidade, 0.5)))
        assertEquals(50.1, Porcoes(rodela, 3.0).gramas, 0.0)
    }

    @Test
    fun descreveNoSingularAbaixoDeDuas() {
        val colher = Medida("colher de sopa", "colheres de sopa", 25.0)
        assertEquals("½ colher de sopa", Medidas.descrever(Porcoes(colher, 0.5)))
        assertEquals("1 colher de sopa", Medidas.descrever(Porcoes(colher, 1.0)))
        assertEquals("1½ colher de sopa", Medidas.descrever(Porcoes(colher, 1.5)))
        assertEquals("2 colheres de sopa", Medidas.descrever(Porcoes(colher, 2.0)))
        assertEquals("2½ colheres de sopa", Medidas.descrever(Porcoes(colher, 2.5)))
    }

    @Test
    fun oArquivoSoTemAlimentosDaTacoComGramasPlausiveis() {
        val nomes = taco.map { it.nome }.toSet()
        assertTrue(arquivo.size > 150)
        for ((nome, medidas) in arquivo) {
            assertTrue("fora da TACO: $nome", nome in nomes)
            assertTrue("sem medida ou com demais: $nome", medidas.size in 1..4)
            assertEquals("medida repetida: $nome", medidas.size, medidas.map { it.nome }.toSet().size)
            assertTrue("duas padrão: $nome", medidas.count { it.padrao } <= 1)
            for (m in medidas) {
                assertTrue("gramas de $nome, ${m.nome}: ${m.gramas}", m.gramas > 0 && m.gramas <= 1500)
                assertTrue("nome vazio: $nome", m.nome.isNotBlank() && m.plural.isNotBlank())
                if (m.nome.startsWith("colher")) assertTrue("colher grande demais: $nome", m.gramas <= 90)
                if (m.nome == "colher de chá" || m.nome == "colher de café") {
                    assertTrue("colher pequena grande demais: $nome", m.gramas <= 20)
                }
            }
        }
    }

    @Test
    fun paoEOvoAbremNaUnidadeEACarneEOCruNao() {
        val pao = arquivo.getValue("Pão, trigo, francês")
        assertEquals(50.0, Medidas.inicial(null, pao), 0.0)
        assertEquals("1 unidade", Medidas.descrever(Medidas.marcada(50.0, pao)!!))
        assertEquals(45.0, Medidas.inicial(null, arquivo.getValue("Ovo, de galinha, inteiro, cozido/10minutos")), 0.0)
        val arroz = arquivo.getValue("Arroz, tipo 1, cozido")
        assertTrue(arroz.any { it.nome == "colher de sopa" && it.gramas == 25.0 })
        assertEquals(100.0, Medidas.inicial(null, arroz), 0.0)
        assertNull(arquivo["Arroz, tipo 1, cru"])
        assertNull(arquivo["Frango, peito, sem pele, cru"])
    }

    @Test
    fun salgadoNaoAbreNaUnidadePequenaDoIbge() {
        // A unidade do IBGE tem 50 a 55 g; a de lanchonete costuma pesar mais, e abrir nela
        // registraria a menos.
        for (nome in listOf("Coxinha de frango, frita", "Quibe, frito", "Empada de frango, pré-cozida, assada")) {
            val medidas = arquivo.getValue(nome)
            assertTrue(medidas.any { it.nome == "unidade" && it.gramas <= 55.0 })
            assertEquals(nome, 100.0, Medidas.inicial(null, medidas), 0.0)
        }
    }

    @Test
    fun medidaQueEnganaFicaDeFora() {
        // 6 g de shoyu por colher é um terço do real; a escumadeira do carreteiro é a colher repetida.
        assertNull(arquivo["Shoyu"])
        assertTrue(arquivo.getValue("Arroz carreteiro").none { it.nome == "escumadeira" })
    }
}
