package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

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

    private val metas = MetasNutrientes.de(
        Perfil(sexo = Sexo.MASCULINO, anoNascimento = 1990, alturaCm = 175.0, pesoKg = 80.0), 2026,
    )

    private fun meta(nome: String) = metas.first { it.nome == nome }

    @Test
    fun aMediaSaoOsSeteDiasCompletosAteODiaQueSeVe() {
        val hoje = LocalDate.parse("2026-12-27")
        // Vendo hoje: os 7 dias até ontem, os mesmos da "Sua semana".
        assertEquals(LocalDate.parse("2026-12-20") to LocalDate.parse("2026-12-26"), periodoDaMedia(hoje, hoje))
        // Vendo um dia passado: ele e os 6 antes dele.
        val dez = LocalDate.parse("2026-12-10")
        assertEquals(LocalDate.parse("2026-12-04") to dez, periodoDaMedia(dez, hoje))

        val arroz = Alimento("Arroz", 130.0, 2.0, 28.0, 0.0, Micros(calcio = 100.0))
        fun reg(dia: String, refeicao: Refeicao, gramas: Double) = Registro(0, dia, refeicao, arroz, gramas)
        val registros = listOf(
            // Dia 20: 3 refeições. Dia 21: só o café, de pouca caloria: fica fora.
            reg("2026-12-20", Refeicao.CAFE, 100.0),
            reg("2026-12-20", Refeicao.ALMOCO, 100.0),
            reg("2026-12-20", Refeicao.JANTAR, 100.0),
            reg("2026-12-21", Refeicao.CAFE, 100.0),
            // Dia 22: uma refeição só, mas com 60% da meta.
            reg("2026-12-22", Refeicao.ALMOCO, 1000.0),
            // Hoje não entra.
            reg("2026-12-27", Refeicao.ALMOCO, 2000.0),
        )
        val (contados, dias) = registrosDaMedia(
            registros, emptyMap(), 2000,
            LocalDate.parse("2026-12-20"), LocalDate.parse("2026-12-26"),
        )
        assertEquals(2, dias)
        assertEquals(setOf("2026-12-20", "2026-12-22"), contados.map { it.dia }.toSet())
        val vistos = NutrientesVistos(contados, dias)
        // (300 mg + 1000 mg) / 2 dias.
        assertEquals(650.0, vistos.valor(meta("Cálcio")), 1e-9)
    }

    @Test
    fun naMediaOQueFaltaDeDadoContinuaMarcado() {
        // Um doce sem saber o açúcar: o açúcar do período fica como o mínimo, em qualquer média.
        val doce = Alimento("Bolo de chocolate", 400.0, 5.0, 50.0, 20.0, origem = ORIGEM_MEU)
        val mel = Alimento("Mel, de abelha", 309.0, 0.0, 84.0, 0.0, origem = ORIGEM_TACO)
        val registros = listOf(
            Registro(0, "2026-12-20", Refeicao.LANCHES, doce, 100.0),
            Registro(0, "2026-12-21", Refeicao.LANCHES, mel, 25.0),
        )
        val vistos = NutrientesVistos(registros, 2)
        assertEquals(84.0 * 0.25 / 2, vistos.valor(meta("Açúcar")), 1e-9)
        assertTrue(vistos.faltaDado(meta("Açúcar")))
        // Sem o sódio no feito à mão, o sódio também.
        assertTrue(vistos.faltaDado(meta("Sódio")))
    }

    @Test
    fun deOndeVeioJuntaOMesmoAlimentoEMostraQuemNaoTemODado() {
        val leite = Alimento("Leite", 60.0, 3.0, 5.0, 3.0, Micros(calcio = 110.0, vitaminaB12 = 0.4))
        val queijo = Alimento("Queijo", 300.0, 20.0, 3.0, 23.0, Micros(calcio = 600.0))
        val agua = Alimento("Água", 0.0, 0.0, 0.0, 0.0, Micros(calcio = ZERO_INFORMADO, vitaminaB12 = ZERO_INFORMADO))
        fun reg(a: Alimento, gramas: Double, dia: String = "2026-12-20") = Registro(0, dia, Refeicao.CAFE, a, gramas)
        val registros = listOf(reg(leite, 200.0), reg(queijo, 30.0), reg(leite, 200.0, "2026-12-21"), reg(agua, 500.0))
        val calcio = deOndeVem(meta("Cálcio"), NutrientesVistos(registros, 2))
        // 2 x 220 mg de leite e 180 mg de queijo, por dia; o zero informado da água não aparece.
        assertEquals(listOf("Leite" to 220.0, "Queijo" to 90.0), calcio.partes.map { it.nome to it.valor })
        assertEquals(emptyList<String>(), calcio.semDado)
        // A vitamina B12 do queijo a tabela não tem: ele aparece como sem o dado.
        val b12 = deOndeVem(meta("Vitamina B12"), NutrientesVistos(registros, 2))
        assertEquals(listOf("Leite"), b12.partes.map { it.nome })
        assertEquals(listOf("Queijo"), b12.semDado)
    }

    @Test
    fun oZeroInformadoNaoViraFonteEmMuitaQuantidade() {
        val cola = Alimento("Refrigerante", 42.0, 0.0, 11.0, 0.0, Micros(vitaminaB2 = ZERO_INFORMADO))
        val leite = Alimento("Leite", 60.0, 3.0, 5.0, 3.0, Micros(vitaminaB2 = 0.02))
        fun reg(a: Alimento, gramas: Double) = Registro(0, "2026-12-20", Refeicao.ALMOCO, a, gramas)
        val b2 = deOndeVem(meta("Vitamina B2"), NutrientesVistos(listOf(reg(cola, 700.0), reg(leite, 140.0))))
        assertEquals(listOf("Leite"), b2.partes.map { it.nome })
        assertEquals(0.028, b2.total, 1e-9)
        assertEquals(listOf("Leite"), b2.linhas(6).map { it.nome })
    }

    @Test
    fun asLinhasDaJanelaSomamOTotalDoCartao() {
        fun comida(nome: String, calcio100: Double) =
            Alimento(nome, 60.0, 3.0, 5.0, 3.0, Micros(calcio = calcio100))
        fun reg(a: Alimento) = Registro(0, "2026-12-20", Refeicao.CAFE, a, 100.0)
        val grandes = (1..8).map { reg(comida("Alimento $it", 100.0 + it)) }
        // A pitada (0,4% da meta de 1.000 mg) não aparece pelo nome, mas está no total.
        val vistos = NutrientesVistos(grandes + reg(comida("Pitada", 4.0)))
        val calcio = deOndeVem(meta("Cálcio"), vistos)
        assertEquals(8, calcio.partes.size)
        assertEquals(vistos.valor(meta("Cálcio")), calcio.total, 1e-9)
        val linhas = calcio.linhas(6)
        assertEquals(7, linhas.size)
        assertEquals("Outros alimentos", linhas.last().nome)
        assertEquals(calcio.total, linhas.sumOf { it.valor }, 1e-9)
        // Um alimento a mais que o limite não vira "Outros": juntá-lo não encurtaria a lista.
        val sete = deOndeVem(meta("Cálcio"), NutrientesVistos(grandes.take(7))).linhas(6)
        assertEquals(7, sete.size)
        assertTrue(sete.none { it.nome == "Outros alimentos" })
    }

    @Test
    fun aReceitaIncompletaMostraOQueSeSabeEFicaNaListaDeSemDado() {
        val vistos = NutrientesVistos(listOf(Registro(0, "2026-12-20", Refeicao.LANCHES, mix, 70.0)))
        val selenio = deOndeVem(meta("Selênio"), vistos)
        assertEquals(1917.0 * 30 / 100, selenio.partes.single().valor, 1e-6)
        assertEquals(listOf("Mix"), selenio.semDado)
    }

    @Test
    fun aReceitaIncompletaVoltaDoRascunhoMarcada() {
        val volta = Rascunho.itensDeTexto(Rascunho.itensParaTexto(listOf(mix to 100.0))).single().first
        assertEquals(mix.incompletos, volta.incompletos)
        assertEquals(mix.incompletos, incompletosDeTexto(incompletosEmTexto(mix.incompletos)))
    }
}
