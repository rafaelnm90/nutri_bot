package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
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

    @Test
    fun aReceitaSemODadoNumIngredienteQuePesaFicaSemEle() {
        // O frango cru não tem B12 na tabela; o arroz traz o zero informado.
        val frango = Alimento("Frango cru", 119.0, 21.5, 0.0, 3.0, Micros(magnesio = 27.0))
        val arroz = Alimento("Arroz cru", 358.0, 7.2, 78.8, 0.3, Micros(magnesio = 30.0, vitaminaB12 = ZERO_INFORMADO))
        val receita = Receita.montar("Frango com arroz", listOf(frango to 500.0, arroz to 150.0), 900.0, 3)
        assertEquals(0.0, receita.micros100.vitaminaB12, 0.0)
        assertTrue(receita.micros100.magnesio > 0)
        // Um ingrediente sem o dado que quase não pesa nas calorias não apaga o da receita.
        val tempero = Alimento("Tempero", 20.0, 0.0, 4.0, 0.0)
        val arrozTemperado = Receita.montar("Arroz", listOf(arroz to 100.0, tempero to 10.0), 250.0, 2)
        assertTrue(arrozTemperado.micros100.vitaminaB12 > 0)
    }
}
