package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private val homem = MetasNutrientes.de(
        Perfil(sexo = Sexo.MASCULINO, anoNascimento = 1990, alturaCm = 175.0, pesoKg = 80.0), 2026,
    )

    @Test
    fun asComidasDoDiaADiaExistemNaTabelaETemMedida() {
        // Um nome que a TACO ou as medidas mudassem sumiria das boas fontes sem avisar.
        val nomes = taco.mapTo(HashSet()) { it.nome }
        PORCOES_DO_DIA_A_DIA.forEach { (nome, vezes) ->
            assertTrue(nome, nome in nomes)
            assertTrue(nome, arquivo[nome].orEmpty().isNotEmpty())
            assertTrue(nome, vezes >= 0.5)
        }
    }

    private fun meta(nome: String) = homem.first { it.nome == nome }

    private fun fontes(
        nome: String,
        jaComeu: (MetaNutriente) -> Double = { 0.0 },
        fora: (Alimento) -> Boolean = { false },
    ) = ondeTemBastante(meta(nome), homem, taco, arquivo, jaComeu, fora)

    @Test
    fun asBoasFontesVemDaTabelaSemPassarDosLimitesEUmaPorFamilia() {
        homem.forEach { m ->
            val fontes = fontes(m.nome)
            if (m.tipo == TipoMeta.MAXIMO) {
                assertTrue(m.nome, fontes.isEmpty())
                return@forEach
            }
            assertTrue(m.nome, fontes.isNotEmpty() && fontes.size <= 6)
            val familias = fontes.map { it.alimento.nome.substringBefore(",") }
            assertEquals(m.nome, familias, familias.distinct())
            fontes.zipWithNext().forEach { (a, b) -> assertTrue(m.nome, a.valor >= b.valor) }
            fontes.forEach { f ->
                val micros = f.alimento.micros(f.porcoes.gramas)
                homem.forEach { meta -> meta.teto?.let { assertTrue(f.alimento.nome, meta.ler(micros) <= it) } }
                assertEquals(f.valor, m.ler(micros), 1e-9)
                assertTrue(f.alimento.nome, f.valor >= m.valor * 0.10)
                // Nenhuma porção sugerida leva mais de um quinto do limite de sódio do dia.
                assertTrue(f.alimento.nome, micros.sodio <= meta("Sódio").valor / 5)
            }
        }
    }

    @Test
    fun aB6TemAsCarnesComoFonte() {
        // A TACO marca a B6 das carnes como traço; o app usa o total do IBGE.
        assertTrue(fontes("Vitamina B6").any { it.alimento.nome.startsWith("Frango") })
        val frango = taco.first { it.nome == "Frango, peito, sem pele, grelhado" }
        assertEquals(0.6, frango.micros100.vitaminaB6, 0.0)
    }

    @Test
    fun asBoasFontesContamOQueJaFoiComidoContraOLimite() {
        val selenio = meta("Selênio")
        fun comidoDeSelenio(v: Double): (MetaNutriente) -> Double = { if (it.nome == selenio.nome) v else 0.0 }
        assertTrue(fontes(selenio.nome, comidoDeSelenio(460.0)).isEmpty())
        val perto = fontes(selenio.nome, comidoDeSelenio(350.0))
        assertTrue(perto.isNotEmpty())
        perto.forEach { assertTrue(it.alimento.nome, 350.0 + it.valor <= selenio.teto!!) }
        // Passado o limite do selênio, as fontes dos outros também não podem pesar nele.
        fontes("Fósforo", comidoDeSelenio(460.0)).forEach {
            assertTrue(it.alimento.nome, selenio.ler(it.alimento.micros(it.porcoes.gramas)) < 20.0)
        }
        // Hoje já com 5 castanhas e a média dos outros dias sem nada: a castanha não é sugerida.
        val castanha = taco.first { it.nome == "Castanha-do-Brasil, crua" }
        val hoje = NutrientesVistos(listOf(Registro(0, "2026-12-27", Refeicao.LANCHES, castanha, 20.0)))
        val media = NutrientesVistos(emptyList())
        assertTrue(fontes(selenio.nome, media::valor).any { it.alimento == castanha })
        assertTrue(fontes(selenio.nome, comidoParaSugerir(media, hoje)).none { it.alimento == castanha })
        // A vitamina D do leite em pó é a do enriquecido: não vira sugestão.
        assertTrue(fontes("Vitamina D").none { it.alimento.nome.startsWith("Leite") })
    }

    @Test
    fun oQueSaiuDaRotinaNaoESugerido() {
        val jornada = JornadaSalva(
            ligada = true,
            montada = true,
            escolhas = mapOf(Habito.CARNE_VERMELHA to Escolha.ELIMINAR),
            outros = listOf(OutroHabito("comer pão de forma", Escolha.ELIMINAR)),
        )
        fun vermelhas(fontes: List<BoaFonte>) =
            fontes.map { it.alimento.nome }.filter { it.startsWith("Carne") || it.startsWith("Porco") }
        assertEquals(2, vermelhas(fontes("Zinco")).size)
        assertTrue(vermelhas(fontes("Zinco", fora = { Jornada.saiuDaRotina(jornada, it) })).isEmpty())
        assertTrue(Jornada.saiuDaRotina(jornada, taco.first { it.nome == "Pão, trigo, forma, integral" }))
        val desligada = jornada.copy(ligada = false)
        assertFalse(Jornada.saiuDaRotina(desligada, taco.first { it.nome.startsWith("Carne, bovina, patinho") }))
    }

    @Test
    fun oOutroHabitoValeNoPluralEPeloNomeDoDiaADia() {
        fun sai(habito: String, alimento: String): Boolean {
            val jornada = JornadaSalva(
                ligada = true, montada = true, outros = listOf(OutroHabito(habito, Escolha.ELIMINAR)),
            )
            return Jornada.saiuDaRotina(jornada, taco.first { it.nome == alimento })
        }
        assertTrue(sai("comer ovos", "Ovo, de galinha, inteiro, cozido/10minutos"))
        assertTrue(sai("queijos", "Queijo, mozarela"))
        assertTrue(sai("castanhas", "Castanha-do-Brasil, crua"))
        assertTrue(sai("amendoins", "Amendoim, torrado, salgado"))
        assertTrue(sai("peixe", "Sardinha, conserva em óleo"))
        assertTrue(sai("um peixe", "Salmão, sem pele, fresco, grelhado"))
        assertTrue(sai("carne de porco", "Porco, pernil, assado"))
        assertFalse(sai("carne de porco", "Carne, bovina, patinho, sem gordura, grelhado"))
        assertFalse(sai("pão de queijo", "Pão, trigo, forma, integral"))
        // A palavra inteira: cortar o sal não tira o salmão.
        assertFalse(sai("sal", "Salmão, sem pele, fresco, grelhado"))
    }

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
