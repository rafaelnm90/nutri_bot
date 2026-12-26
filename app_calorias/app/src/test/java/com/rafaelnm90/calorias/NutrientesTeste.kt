package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Os minerais e vitaminas além dos primeiros do app. */
class NutrientesTeste {

    private val todos = Nutriente.entries.foldIndexed(Micros.ZERO) { i, m, n -> n.com(m, i + 1.0) }

    @Test
    fun aQuantidadeEASomaLevamTodosOsNutrientes() {
        val dobro = todos.vezes(2.0)
        val soma = todos + todos
        Nutriente.entries.forEachIndexed { i, n ->
            assertEquals(n.name, (i + 1) * 2.0, n.ler(dobro), 1e-9)
            assertEquals(n.name, (i + 1) * 2.0, n.ler(soma), 1e-9)
        }
    }

    @Test
    fun aRespostaDaIaSeparaZeroDeSemDado() {
        val item = LeitorIa.ler(
            """{"itens":[{"nome":"Arroz","gramas":100,"kcal":128,"magnesio_mg":6,"vitamina_b12_mcg":0}]}""",
        ).itens.single()
        assertEquals(6.0, item.micros.magnesio, 0.0)
        assertEquals(ZERO_INFORMADO, item.micros.vitaminaB12, 0.0)
        assertEquals(0.0, item.micros.vitaminaE, 0.0)
    }

    @Test
    fun oOpenFoodFactsVemEmGramas() {
        val a = OpenFoodFacts.lerProduto(
            "789",
            """{"status":1,"product":{"product_name":"Cereal","nutriments":{"energy-kcal_100g":370,
               "magnesium_100g":0.1,"vitamin-b9_100g":0.0002,"vitamin-pp_100g":0.016,"vitamin-b12_100g":0}}}""",
        )!!
        assertEquals(100.0, a.micros100.magnesio, 1e-9)
        assertEquals(200.0, a.micros100.folato, 1e-9)
        assertEquals(16.0, a.micros100.vitaminaB3, 1e-9)
        assertEquals(ZERO_INFORMADO, a.micros100.vitaminaB12, 0.0)
        assertEquals(0.0, a.micros100.vitaminaD, 0.0)
    }

    @Test
    fun aReceitaGuardadaNoRascunhoLevaTodosOsNutrientes() {
        val bolo = Alimento("Bolo", 300.0, 5.0, 40.0, 12.0, todos)
        val volta = Rascunho.itensDeTexto(Rascunho.itensParaTexto(listOf(bolo to 150.0))).single().first
        Nutriente.entries.forEach { assertEquals(it.name, it.ler(todos), it.ler(volta.micros100), 1e-9) }
    }

    // O óleo não tem o selênio na tabela, e a castanha-do-brasil tem de sobra.
    private val castanha = Alimento("Castanha", 643.0, 14.5, 15.1, 63.5, Micros(selenio = 1917.0))
    private val oleo = Alimento("Óleo", 884.0, 0.0, 0.0, 100.0)
    private val mix = Receita.montar("Mix", listOf(castanha to 30.0, oleo to 40.0), null, 1)

    @Test
    fun aReceitaSemODadoNumIngredienteQuePesaGuardaOMinimoEMarca() {
        assertEquals(1917.0 * 30 / 70, mix.micros100.selenio, 1e-6)
        assertTrue(Nutriente.SELENIO in mix.incompletos)
        // Um ingrediente sem o dado que quase não pesa nas calorias não marca a receita.
        val arroz = Alimento("Arroz cru", 358.0, 7.2, 78.8, 0.3, Micros(vitaminaB12 = ZERO_INFORMADO))
        val tempero = Alimento("Tempero", 20.0, 0.0, 4.0, 0.0)
        val receita = Receita.montar("Arroz", listOf(arroz to 100.0, tempero to 10.0), 250.0, 2)
        assertFalse(Nutriente.VITAMINA_B12 in receita.incompletos)
        // Numa receita dentro de outra, a marca vai junto.
        assertTrue(Nutriente.SELENIO in Receita.montar("Outra", listOf(mix to 100.0), null, 1).incompletos)
    }

    @Test
    fun noDiaAReceitaIncompletaContaComoSemODadoSemPerderOQueSeSabe() {
        val selenio = MetasNutrientes.de(Perfil(sexo = Sexo.MASCULINO, anoNascimento = 1990, alturaCm = 175.0, pesoKg = 80.0), 2026)
            .first { it.nutriente == Nutriente.SELENIO }
        fun comeu(a: Alimento, gramas: Double) = Registro(0, "2026-12-26", Refeicao.LANCHES, a, gramas)
        // Só a receita no dia: o total é o mínimo, e o dia não pode dizer que faltou.
        assertTrue(faltaDadoNoDia(selenio, listOf(comeu(mix, 10.0))))
        // Uma porção pequena num dia com o dado: o selênio dela conta, sem ❔.
        val arroz = Alimento("Arroz cozido", 128.0, 2.5, 28.0, 0.2, Micros(selenio = 0.4))
        val dia = listOf(comeu(arroz, 600.0), comeu(mix, 10.0))
        assertFalse(faltaDadoNoDia(selenio, dia))
        assertTrue(selenio.ok(selenio.ler(dia.somarMicros())))
    }

    @Test
    fun aReceitaIncompletaVoltaDoRascunhoMarcada() {
        val volta = Rascunho.itensDeTexto(Rascunho.itensParaTexto(listOf(mix to 100.0))).single().first
        assertEquals(mix.incompletos, volta.incompletos)
        assertEquals(mix.incompletos, incompletosDeTexto(incompletosEmTexto(mix.incompletos)))
    }
}
