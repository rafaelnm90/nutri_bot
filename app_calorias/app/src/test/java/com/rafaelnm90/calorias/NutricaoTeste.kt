package com.rafaelnm90.calorias

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.net.ssl.SSLException

class NutricaoTeste {

    private val homem = Perfil(
        sexo = Sexo.MASCULINO,
        anoNascimento = 1990,
        alturaCm = 175.0,
        pesoKg = 80.0,
        pesoMetaKg = 72.0,
        atividade = Atividade.LEVE,
        objetivo = Objetivo.PERDER,
        fase = Fase.ADAPTACAO,
    )

    // --- Metas ---

    @Test
    fun metaPeloGastoMenosAFase() {
        // Basal: 10*80 + 6,25*175 - 5*36 + 5 = 1718,75; com atividade leve: 2363,3.
        assertEquals(2163, Calculos.metaKcal(homem, 2026))
        assertEquals(1963, Calculos.metaKcal(homem.copy(fase = Fase.IDEAL), 2026))
        assertEquals(1763, Calculos.metaKcal(homem.copy(fase = Fase.DRASTICA), 2026))
        assertEquals(2363, Calculos.metaKcal(homem.copy(objetivo = Objetivo.MANTER), 2026))
        assertEquals(2563, Calculos.metaKcal(homem.copy(objetivo = Objetivo.GANHAR), 2026))
    }

    @Test
    fun metaDigitadaValeNoLugarDaCalculada() {
        assertEquals(1753, Calculos.metaKcal(homem.copy(metaManualKcal = 1753), 2026))
    }

    @Test
    fun metaNaoDesceDoMinimoSeguro() {
        val pequeno = homem.copy(pesoKg = 50.0, alturaCm = 150.0, atividade = Atividade.SEDENTARIO, fase = Fase.DRASTICA)
        assertEquals(1500, Calculos.metaKcal(pequeno, 2026))
        assertEquals(1200, Calculos.metaKcal(pequeno.copy(sexo = Sexo.FEMININO), 2026))
    }

    @Test
    fun semPerfilAMetaE2000() {
        assertEquals(2000, Calculos.metaKcal(Perfil(), 2026))
    }

    @Test
    fun faixaDeCemKcalNuncaAbaixoDe1200() {
        assertEquals(Faixa(1900.0, 2100.0), Calculos.faixaKcal(2000))
        assertEquals(Faixa(1200.0, 1400.0), Calculos.faixaKcal(1250))
        assertTrue(1950.0 in Calculos.faixaKcal(2000))
        assertFalse(2101.0 in Calculos.faixaKcal(2000))
    }

    @Test
    fun faixaComMetaBaixaFicaCom200KcalAPartirDoPiso() {
        // Escolha do Rafael: meta à mão abaixo do piso dá 1.200 a 1.400.
        assertEquals(Faixa(1200.0, 1400.0), Calculos.faixaKcal(1000))
        assertEquals(Faixa(1200.0, 1400.0), Calculos.faixaKcal(1100))
        assertEquals(Faixa(1200.0, 1400.0), Calculos.faixaKcal(1200))
        assertEquals(Faixa(1200.0, 1400.0), Calculos.faixaKcal(1300))
        assertEquals(Faixa(1300.0, 1500.0), Calculos.faixaKcal(1400))
        assertTrue(1300.0 in Calculos.faixaKcal(1000))
    }

    @Test
    fun abaixoDaFaixaHojeEsperaENosOutrosDiasErra() {
        val f = Faixa(1900.0, 2100.0)
        assertEquals("⏳", sinalDaFaixa(1500.0, f, diaEmCurso = true))
        assertEquals("❌", sinalDaFaixa(1500.0, f, diaEmCurso = false))
        assertEquals("✅", sinalDaFaixa(2000.0, f, diaEmCurso = true))
        assertEquals("✅", sinalDaFaixa(2000.0, f, diaEmCurso = false))
        assertEquals("❌", sinalDaFaixa(2200.0, f, diaEmCurso = true))
        assertEquals("❌", sinalDaFaixa(2200.0, f, diaEmCurso = false))
    }

    @Test
    fun macrosDivididos30_40_30ComFaixa() {
        val m = Calculos.metaMacros(2000)
        assertEquals(150.0, m.prot, 0.01)
        assertEquals(200.0, m.carb, 0.01)
        assertEquals(66.67, m.gord, 0.01)
        assertEquals(Faixa(135.0, 165.0), Calculos.faixaProt(m))
        assertEquals(Faixa(180.0, 220.0), Calculos.faixaCarb(m))
        assertEquals(56.67, Calculos.faixaGord(m).min, 0.01)
    }

    @Test
    fun aguaDe35MlPorKgOuAManual() {
        assertEquals(2800, Calculos.metaAguaMl(homem))
        assertEquals(2500, Calculos.metaAguaMl(homem.copy(metaAguaManualMl = 2500)))
        assertEquals(2000, Calculos.metaAguaMl(Perfil()))
    }

    @Test
    fun metasDeNutrientesPorIdadeESexo() {
        fun valor(p: Perfil, nome: String) = MetasNutrientes.de(p, 2026).first { it.nome == nome }.valor
        val mulher = homem.copy(sexo = Sexo.FEMININO, anoNascimento = 1996)
        assertEquals(1000.0, valor(homem, "Cálcio"), 0.0)
        assertEquals(8.0, valor(homem, "Ferro"), 0.0)
        assertEquals(11.0, valor(homem, "Zinco"), 0.0)
        assertEquals(90.0, valor(homem, "Vitamina C"), 0.0)
        assertEquals(18.0, valor(mulher, "Ferro"), 0.0)
        assertEquals(75.0, valor(mulher, "Vitamina C"), 0.0)
        assertEquals(700.0, valor(mulher, "Vitamina A"), 0.0)
        assertEquals(1200.0, valor(mulher.copy(anoNascimento = 1970), "Cálcio"), 0.0)
        assertEquals(8.0, valor(mulher.copy(anoNascimento = 1970), "Ferro"), 0.0)
        assertEquals(1200.0, valor(homem.copy(anoNascimento = 1950), "Cálcio"), 0.0)
    }

    @Test
    fun metaDeNutrienteMinimoMaximoEFaixa() {
        val metas = MetasNutrientes.de(homem, 2026)
        val fibra = metas.first { it.nome == "Fibras" }
        val sodio = metas.first { it.nome == "Sódio" }
        val vitA = metas.first { it.nome == "Vitamina A" }
        assertTrue(fibra.ok(25.0))
        assertFalse(fibra.ok(10.0))
        assertTrue(sodio.ok(1500.0))
        assertFalse(sodio.ok(2500.0))
        assertTrue(vitA.ok(1000.0))
        assertFalse(vitA.ok(500.0))
        assertFalse(vitA.ok(3500.0))
    }

    // --- Fases e check-in ---

    @Test
    fun checkInDepoisDeSeteDias() {
        val hoje = LocalDate.of(2026, 10, 11)
        assertTrue(CheckIn.pendente(homem.copy(inicioFase = "2026-10-04"), hoje))
        assertFalse(CheckIn.pendente(homem.copy(inicioFase = "2026-10-05"), hoje))
        assertFalse(CheckIn.pendente(homem.copy(inicioFase = null), hoje))
        assertFalse(CheckIn.pendente(homem.copy(inicioFase = "2026-10-01", objetivo = Objetivo.MANTER), hoje))
        assertFalse(CheckIn.pendente(homem.copy(inicioFase = "2026-10-01", metaManualKcal = 1800), hoje))
    }

    @Test
    fun conselhoDoCheckInSugereAsFasesCertas() {
        assertEquals(listOf(Fase.ADAPTACAO, Fase.IDEAL), CheckIn.conselho(Sensacao.FOME_FRAQUEZA, Fase.IDEAL).fases)
        assertEquals(listOf(Fase.ADAPTACAO), CheckIn.conselho(Sensacao.FOME_FRAQUEZA, Fase.ADAPTACAO).fases)
        assertEquals(listOf(Fase.ADAPTACAO, Fase.IDEAL), CheckIn.conselho(Sensacao.EQUILIBRIO, Fase.ADAPTACAO).fases)
        assertEquals(listOf(Fase.DRASTICA, Fase.IDEAL), CheckIn.conselho(Sensacao.ENERGIA_ALTA, Fase.IDEAL).fases)
        assertEquals(listOf(Fase.DRASTICA), CheckIn.conselho(Sensacao.ENERGIA_ALTA, Fase.DRASTICA).fases)
    }

    // --- Sugestão de refeição ---

    @Test
    fun alvoDaSugestaoPeloHorario() {
        assertEquals(AlvoRefeicao("café da manhã", 500), Sugestao.alvo(2000, 0.0, 9))
        assertEquals(AlvoRefeicao("almoço", 700), Sugestao.alvo(2000, 900.0, 13))
        assertEquals(AlvoRefeicao("lanche da tarde", 300), Sugestao.alvo(2000, 1000.0, 16))
        assertEquals(AlvoRefeicao("jantar ou ceia", 500), Sugestao.alvo(2000, 500.0, 20))
        // Depois das 19 h, com até 600 kcal faltando, o alvo fecha o dia.
        assertEquals(AlvoRefeicao("jantar ou ceia", 550), Sugestao.alvo(2000, 1450.0, 20))
        // O alvo nunca passa do que falta.
        assertEquals(AlvoRefeicao("almoço", 200), Sugestao.alvo(2000, 1800.0, 12))
        assertNull(Sugestao.alvo(2000, 1960.0, 12))
    }

    // --- Lembretes ---

    @Test
    fun fracaoDoDiaSoDas8As22() {
        assertNull(Lembretes.fracaoDoDia(7, 59))
        assertEquals(0.0, Lembretes.fracaoDoDia(8, 0)!!, 0.0)
        assertEquals(0.5, Lembretes.fracaoDoDia(15, 0)!!, 0.0)
        assertNull(Lembretes.fracaoDoDia(22, 0))
    }

    @Test
    fun lembreteDeAguaPeloAtrasoEIntervalo() {
        // Às 15 h deveria ter bebido 1.400 ml de 2.800.
        assertTrue(Lembretes.aguaAtrasada(2800, 0, 0.5, Double.MAX_VALUE))
        assertFalse(Lembretes.aguaAtrasada(2800, 0, 0.5, 2.0))
        assertTrue(Lembretes.aguaAtrasada(2800, 0, 0.5, 2.5))
        assertFalse(Lembretes.aguaAtrasada(2800, 1000, 0.5, 9.0))
        // Atraso de 800 ml: espera 4 h.
        assertFalse(Lembretes.aguaAtrasada(2800, 600, 0.5, 3.0))
        assertTrue(Lembretes.aguaAtrasada(2800, 600, 0.5, 4.5))
    }

    @Test
    fun lembreteDeComidaPeloAtrasoSemJejum() {
        assertTrue(Lembretes.comidaAtrasada(2000, 0.0, 0.5, Double.MAX_VALUE, emJejum = false))
        assertFalse(Lembretes.comidaAtrasada(2000, 0.0, 0.5, 4.0, emJejum = false))
        assertTrue(Lembretes.comidaAtrasada(2000, 0.0, 0.6, 3.5, emJejum = false))
        assertFalse(Lembretes.comidaAtrasada(2000, 0.0, 0.6, Double.MAX_VALUE, emJejum = true))
        assertFalse(Lembretes.comidaAtrasada(2000, 600.0, 0.5, Double.MAX_VALUE, emJejum = false))
    }

    // --- Bebidas ---

    @Test
    fun bebidaAlcoolicaERefrigerantePedemAgua() {
        assertTrue(Bebidas.pedeAgua("Cerveja, pilsen"))
        assertTrue(Bebidas.pedeAgua("Refrigerante, tipo cola"))
        assertTrue(Bebidas.pedeAgua("Coca-Cola Zero"))
        assertTrue(Bebidas.pedeAgua("Água tônica"))
        assertTrue(Bebidas.pedeAgua("Vinho tinto"))
        assertFalse(Bebidas.pedeAgua("Guaraná em pó"))
        assertFalse(Bebidas.pedeAgua("Cocada branca"))
        assertFalse(Bebidas.pedeAgua("Suco de laranja"))
        assertFalse(Bebidas.pedeAgua("Arroz, tipo 1, cozido"))
        assertTrue(Bebidas.pedeAgua("Guaraná Antarctica"))
        assertTrue(Bebidas.pedeAgua("Refri zero"))
        assertTrue(Bebidas.pedeAgua("Lata de guaraná"))
        assertTrue(Bebidas.pedeAgua("Kuat guaraná"))
        assertTrue(Bebidas.pedeAgua("Taça de vinho"))
        assertTrue(Bebidas.pedeAgua("Gin com tônica"))
        assertTrue(Bebidas.pedeAgua("Suco com vodka"))
        assertTrue(Bebidas.pedeAgua("Batida de coco com cachaça"))
        // Drinks com o nome próprio na frente e a cachaça da TACO.
        assertTrue(Bebidas.pedeAgua("Mojito com rum"))
        assertTrue(Bebidas.pedeAgua("Moscow mule com vodka"))
        assertTrue(Bebidas.pedeAgua("Cuba libre"))
        assertTrue(Bebidas.pedeAgua("Cana, aguardente 1"))
        assertFalse(Bebidas.pedeAgua("Sanduíche cubano"))
        // Drink escrito com "com": a bebida depois dele conta.
        assertTrue(Bebidas.pedeAgua("Limonada com vodka"))
        assertTrue(Bebidas.pedeAgua("Caipifruta de morango com vodka"))
        assertTrue(Bebidas.pedeAgua("Coquetel de frutas com vodka"))
        assertTrue(Bebidas.pedeAgua("Red Bull com vodka"))
        assertTrue(Bebidas.pedeAgua("Batida de maracujá"))
    }

    @Test
    fun comidaComBebidaNoNomeNaoPedeAgua() {
        assertFalse(Bebidas.pedeAgua("Açaí, polpa, com xarope de guaraná e glucose"))
        assertFalse(Bebidas.pedeAgua("Feijão refrito"))
        assertFalse(Bebidas.pedeAgua("Frango ao molho de vinho"))
        assertFalse(Bebidas.pedeAgua("Bolo de cerveja preta"))
        assertFalse(Bebidas.pedeAgua("Costela na cerveja"))
        assertFalse(Bebidas.pedeAgua("Peixe ao vinho branco"))
        assertFalse(Bebidas.pedeAgua("Camarão na cachaça"))
        assertFalse(Bebidas.pedeAgua("Frango à cerveja"))
        assertFalse(Bebidas.pedeAgua("Pão de cerveja"))
        assertFalse(Bebidas.pedeAgua("Bala de guaraná"))
        // "Batida" fora do começo é a vitamina, sem álcool.
        assertFalse(Bebidas.pedeAgua("Banana batida com leite"))
        assertFalse(Bebidas.pedeAgua("Vitamina de banana batida"))
        assertFalse(Bebidas.pedeAgua("Clara batida em neve"))
    }

    @Test
    fun naIaValeAAguaQueElaInformou() {
        // Sem agua_extra_ml, o nome não passa por cima da IA.
        assertFalse(ItemEstimado("Frango ao vinho", 200.0, 300.0, 30.0, 5.0, 15.0).comoAlimento().pedeAgua)
        assertTrue(ItemEstimado("Long neck", 355.0, 150.0, 1.0, 12.0, 0.0, aguaExtraMl = 355.0).comoAlimento().pedeAgua)
    }

    @Test
    fun alimentoFeitoAMaoSegueARegraDaAgua() {
        val ipa = alimentoFeitoAMao("Cerveja artesanal IPA ", 60.0, 0.5, 5.0, 0.0, 350.0, "789")
        assertTrue(ipa.pedeAgua)
        assertEquals("Cerveja artesanal IPA", ipa.nome)
        assertEquals(ORIGEM_MEU, ipa.origem)
        assertEquals("789", ipa.codigoBarras)
        assertFalse(alimentoFeitoAMao("Granola", 400.0, 10.0, 60.0, 12.0, null, null).pedeAgua)
        // Prato com bebida no nome não soma na água.
        assertFalse(alimentoFeitoAMao("Frango ao vinho", 180.0, 20.0, 2.0, 9.0, null, null).pedeAgua)
        assertFalse(alimentoFeitoAMao("Costela na cerveja", 300.0, 25.0, 3.0, 20.0, null, null).pedeAgua)
        assertFalse(alimentoFeitoAMao("Vitamina de banana batida", 90.0, 3.0, 15.0, 2.0, null, null).pedeAgua)
        assertTrue(alimentoFeitoAMao("Caipifruta com vodka", 150.0, 0.0, 20.0, 0.0, null, null).pedeAgua)
    }

    @Test
    fun bebidaApareceEmMl() {
        assertTrue(Bebidas.ehBebida("Suco de laranja"))
        assertTrue(Bebidas.ehBebida("Café com leite"))
        assertTrue(Bebidas.ehBebida("Cerveja, pilsen"))
        assertFalse(Bebidas.ehBebida("Leite condensado"))
        assertFalse(Bebidas.ehBebida("Arroz com leite"))
    }

    @Test
    fun aguaExtraDoDiaPelasBebidas() {
        val cerveja = Alimento("Cerveja", 41.0, 0.3, 3.3, 0.0, pedeAgua = true)
        val arroz = Alimento("Arroz", 128.0, 2.5, 28.1, 0.2)
        val dia = listOf(
            Registro(1, "2026-10-11", Refeicao.JANTAR, cerveja, 350.0),
            Registro(2, "2026-10-11", Refeicao.JANTAR, arroz, 100.0),
        )
        assertEquals(350, dia.aguaExtraMl())
    }

    @Test
    fun textoDaRefeicaoNoPluralUsaAosENos() {
        assertEquals("Adicionar ao Jantar", Refeicao.JANTAR.adicionarAo)
        assertEquals("Adicionar ao Café da manhã", Refeicao.CAFE.adicionarAo)
        assertEquals("Adicionar aos Lanches", Refeicao.LANCHES.adicionarAo)
        assertEquals("O que você comeu no almoço?", Refeicao.ALMOCO.oQueComeu)
        assertEquals("O que você comeu nos lanches?", Refeicao.LANCHES.oQueComeu)
    }

    // --- Dia mostrado, peso e números digitados ---

    @Test
    fun diaVoltaParaHojeNumDiaNovo() {
        // Estava vendo hoje (10/10) e voltou no dia 11: passa para o 11.
        assertEquals("2026-10-11", diaAoVoltar("2026-10-10", "2026-10-10", "2026-10-11"))
        // Tinha escolhido um dia antigo de propósito: fica nele.
        assertEquals("2026-10-05", diaAoVoltar("2026-10-05", "2026-10-10", "2026-10-11"))
        // Mesmo dia: nada muda.
        assertEquals("2026-10-11", diaAoVoltar("2026-10-11", "2026-10-11", "2026-10-11"))
    }

    @Test
    fun apagarOPesoMaisRecenteVoltaOPerfilAoAnterior() {
        val pesos = listOf("2026-10-01" to 82.0, "2026-10-05" to 81.2, "2026-10-11" to 80.4)
        assertEquals(81.2, pesoDepoisDeApagar(pesos, "2026-10-11")!!, 0.0)
        assertNull(pesoDepoisDeApagar(pesos, "2026-10-05"))
        assertNull(pesoDepoisDeApagar(listOf("2026-10-11" to 80.4), "2026-10-11"))
    }

    @Test
    fun inteiroDigitadoAceitaPontoDeMilhar() {
        assertEquals(1800, lerInteiro("1.800"))
        assertEquals(1800, lerInteiro("1800"))
        assertEquals(2500, lerInteiro(" 2.500 "))
        assertEquals(250, lerInteiro("250,5"))
        assertNull(lerInteiro(""))
    }

    // --- Busca ---

    private val tabela = listOf(
        Alimento("Arroz, tipo 1, cozido", 128.0, 2.5, 28.1, 0.2),
        Alimento("Feijão, carioca, cozido", 76.0, 4.8, 13.6, 0.5),
        Alimento("Pão, trigo, francês", 300.0, 8.0, 58.6, 3.1),
        Alimento("Biscoito, doce, recheado com chocolate", 472.0, 6.4, 70.5, 19.6),
        Alimento("Arroz, integral, cozido", 124.0, 2.6, 25.8, 1.0),
    )

    @Test
    fun buscaSemAcentoEPeloComecoDasPalavras() {
        assertEquals(listOf("Feijão, carioca, cozido"), Busca.buscar(tabela, "feijao").map { it.nome })
        assertEquals(listOf("Pão, trigo, francês"), Busca.buscar(tabela, "PAO FRANC").map { it.nome })
        assertTrue(Busca.buscar(tabela, "ozido").isEmpty())
    }

    @Test
    fun buscaPoeOMaisSimplesPrimeiro() {
        val nomes = Busca.buscar(tabela, "arroz").map { it.nome }
        assertEquals(listOf("Arroz, tipo 1, cozido", "Arroz, integral, cozido"), nomes)
        assertEquals("Arroz, tipo 1, cozido", Busca.buscar(tabela, "cozido").first().nome)
    }

    @Test
    fun buscaNaoRepeteOMesmoNome() {
        val repetida = tabela + Alimento("Feijao, Carioca, cozido", 80.0, 5.0, 14.0, 0.5, origem = ORIGEM_MEU)
        assertEquals(1, Busca.buscar(repetida, "feijão").size)
    }

    // A tabela de verdade, a mesma que o app carrega (o teste roda na pasta do módulo).
    private val taco by lazy { Taco.ler(File("src/main/assets/taco.json").readText()) }

    private fun daTaco(nome: String) = taco.first { it.nome == nome }

    @Test
    fun buscaNaTacoPoeOCozidoEOComumPrimeiro() {
        fun primeiro(termo: String) = Busca.buscar(taco, termo).first().nome
        assertEquals("Arroz, tipo 1, cozido", primeiro("arroz"))
        assertEquals(
            listOf("Feijão, carioca, cozido", "Feijão, preto, cozido"),
            Busca.buscar(taco, "feijao").take(2).map { it.nome },
        )
        assertEquals("Frango, peito, sem pele, grelhado", primeiro("frango"))
        assertEquals("Ovo, de galinha, inteiro, cozido/10minutos", primeiro("ovos"))
        assertEquals("Queijo, mozarela", primeiro("mussarela"))
        assertEquals("Café, infusão 10%", primeiro("cafe"))
        assertEquals("Banana, prata, crua", primeiro("banana"))
        assertEquals("Pão, trigo, francês", primeiro("pão francês"))
        assertEquals("Pão, trigo, forma, integral", primeiro("pao de forma"))
        assertEquals("Mandioca, cozida", primeiro("aipim"))
        assertTrue(primeiro("carne moída"), primeiro("carne moída").endsWith("cozido"))
        // "maca" é o começo de "macarrao", mas a palavra inteira vem antes.
        val maca = Busca.buscar(taco, "maçã").map { it.nome }
        assertTrue(maca.toString(), maca.take(2).all { it.startsWith("Maçã") })
        assertTrue(Busca.buscar(taco, "peixe").isNotEmpty())
        assertTrue(Busca.buscar(taco, "peixe").none { it.categoria != "Pescados e frutos do mar" })
        // A planilha oficial traz a feijoada com o nome "L"; o gerador pega o da outra aba.
        assertEquals("Feijoada", primeiro("feijoada"))
        assertTrue(taco.none { it.nome.length <= 2 })
    }

    @Test
    fun cruJaUsadoNaoPassaNaFrenteDoCozido() {
        // O recente volta do banco sem a categoria: a busca a acha na TACO pelo nome.
        val cru = daTaco("Arroz, tipo 1, cru").copy(categoria = null, porcaoG = 150.0)
        val nomes = Busca.buscar(listOf(cru) + taco, "arroz", usados = listOf(cru)).map { it.nome }
        assertEquals("Arroz, tipo 1, cozido", nomes.first())
        assertEquals("Arroz, tipo 1, cru", nomes.first { it.endsWith("cru") })
        val integral = daTaco("Arroz, integral, cozido")
        assertEquals(
            "Arroz, integral, cozido",
            Busca.buscar(listOf(integral) + taco, "arroz", usados = listOf(integral)).first().nome,
        )
    }

    @Test
    fun avisoDoPesoCruEDoPo() {
        fun aviso(nome: String) = Preparo.aviso(daTaco(nome))
        assertEquals(Preparo.AVISO_CRU, aviso("Arroz, tipo 1, cru"))
        assertEquals(Preparo.AVISO_CRU, aviso("Carne, bovina, patinho, sem gordura, cru"))
        assertEquals(Preparo.AVISO_PO, aviso("Leite, de vaca, integral, pó"))
        assertEquals(Preparo.AVISO_PO, aviso("Café, pó, torrado"))
        assertEquals(Preparo.AVISO_PO, aviso("Farinha, láctea, de cereais"))
        assertEquals(Preparo.AVISO_PO, aviso("Cereais, mingau, milho, infantil"))
        assertEquals(Preparo.AVISO_MISTURA, aviso("Bolo, mistura para"))
        assertEquals(Preparo.AVISO_CRU, aviso("Macarrão, instantâneo"))
        assertEquals(Preparo.AVISO_CRU, aviso("Batata, doce, crua"))
        assertEquals(Preparo.AVISO_CRU, aviso("Mandioca, crua"))
        assertEquals(Preparo.AVISO_CRU, aviso("Pão, de queijo, cru"))
        assertNull(aviso("Farinha, de mandioca, crua"))
        assertNull(aviso("Cenoura, crua"))
        assertNull(aviso("Arroz, tipo 1, cozido"))
        assertNull(aviso("Banana, prata, crua"))
        assertNull(aviso("Aveia, flocos, crua"))
        assertNull(aviso("Tomate, com semente, cru"))
        // Nos alimentos da pessoa, o nome é o que ela escreveu.
        assertNull(Preparo.aviso(Alimento("Arroz cru", 358.0, 7.0, 79.0, 0.3, origem = ORIGEM_MEU)))
    }

    @Test
    fun dicaQuandoATabelaNaoTemOQueSeCome() {
        assertTrue(Busca.dica("leite integral")!!.contains("leite de caixinha"))
        assertTrue(Busca.dica("macarrão")!!.contains("macarrão cru"))
        assertNull(Busca.dica("leite condensado"))
        assertNull(Busca.dica("leite de soja"))
        assertNull(Busca.dica("leite de amêndoas"))
        assertNull(Busca.dica("arroz"))
        // As dicas valem enquanto a tabela não tiver o leite líquido e o macarrão cozido.
        assertTrue(taco.none { it.nome.startsWith("Leite, de vaca") && !it.nome.endsWith("pó") && "achocolatado" !in it.nome })
        assertTrue(taco.none { it.nome.startsWith("Macarrão") && "cozido" in it.nome })
    }

    // --- Proteína, açúcar e jejum ---

    @Test
    fun proteinaEMinimoETetoSoNoModoSeguro() {
        val faixa = Faixa(135.0, 165.0)
        assertEquals("⏳", sinalDaProteina(80.0, faixa, comTeto = false, diaEmCurso = true))
        assertEquals("❌", sinalDaProteina(80.0, faixa, comTeto = false, diaEmCurso = false))
        assertEquals("✅", sinalDaProteina(200.0, faixa, comTeto = false, diaEmCurso = false))
        assertEquals("❌", sinalDaProteina(200.0, faixa, comTeto = true, diaEmCurso = false))
        assertEquals("✅", sinalDaProteina(150.0, faixa, comTeto = true, diaEmCurso = false))
    }

    @Test
    fun acucarDaTacoPeloCarboidratoEDocesSemDado() {
        fun por100(nome: String) = Acucar.por100(daTaco(nome))
        assertEquals(8.66, por100("Refrigerante, tipo cola")!!, 0.01)
        assertTrue(por100("Açúcar, refinado")!! > 99)
        assertTrue(por100("Laranja, pêra, suco")!! > 5)
        assertEquals(0.0, por100("Arroz, tipo 1, cozido")!!, 0.0)
        assertEquals(0.0, por100("Batata, doce, cozida")!!, 0.0)
        assertEquals(0.0, por100("Biscoito, polvilho doce")!!, 0.0)
        assertEquals(0.0, por100("Chá, erva-doce, infusão 5%")!!, 0.0)
        assertEquals(0.0, por100("Corvina de água doce, crua")!!, 0.0)
        assertNull(por100("Bolo, pronto, chocolate"))
        assertNull(por100("Biscoito, doce, maisena"))
        assertNull(por100("Goiaba, doce em pasta"))
        assertNull(por100("Leite, condensado"))
        assertNull(por100("Chocolate, ao leite"))
        for (adocado in listOf(
            "Paçoca, amendoim", "Pé-de-moleque, amendoim", "Açaí, polpa, com xarope de guaraná e glucose",
            "Farinha, láctea, de cereais", "Bebida láctea, pêssego", "Leite, fermentado",
            "Queijo, petit suisse, morango", "Curau, milho verde", "Curau, milho verde, mistura para",
            "Canjica, com leite integral", "Cereal matinal, milho", "Cereais, mingau, milho, infantil",
            "Cereais, mistura para vitamina, trigo, cevada e aveia", "Chantilly, spray, com gordura vegetal",
            "Pamonha, barra para cozimento, pré-cozida",
        )) {
            assertNull(adocado, por100(adocado))
        }
        // A IA estima o açúcar; no código de barras e nos alimentos da pessoa, zero pode ser falta de dado.
        val bolo = Alimento("Bolo de banana", 300.0, 5.0, 50.0, 9.0, origem = ORIGEM_IA)
        assertEquals(0.0, Acucar.por100(bolo)!!, 0.0)
        assertNull(Acucar.por100(bolo.copy(origem = ORIGEM_MEU)))
        assertNull(Acucar.por100(Alimento("Refrigerante de uva", 45.0, 0.0, 11.0, 0.0, pedeAgua = true, origem = ORIGEM_OFF)))
        assertEquals(0.0, Acucar.por100(Alimento("Chocolate zero", 400.0, 8.0, 40.0, 30.0, origem = ORIGEM_OFF))!!, 0.0)
        assertEquals(0.0, Acucar.por100(Alimento("Peito de frango", 110.0, 23.0, 0.0, 2.0, origem = ORIGEM_MEU))!!, 0.0)
        assertEquals(0.0, Acucar.por100(Alimento("Purê de batata doce", 90.0, 1.0, 20.0, 0.5, origem = ORIGEM_MEU))!!, 0.0)
        assertEquals(0.0, Acucar.por100(Alimento("Frango recheado", 180.0, 20.0, 8.0, 8.0, origem = ORIGEM_MEU))!!, 0.0)
        assertNull(Acucar.por100(Alimento("Biscoito recheado", 470.0, 6.0, 70.0, 20.0, origem = ORIGEM_OFF)))
        for (doce in listOf(
            "Mel", "Açúcar mascavo", "Rapadura", "Paçoca", "Pé de moleque", "Bombom", "Wafer de morango",
            "Creme de avelã", "Leite fermentado", "Bebida láctea", "Granola",
        )) {
            assertNull(doce, Acucar.por100(Alimento(doce, 300.0, 5.0, 70.0, 5.0, origem = ORIGEM_OFF)))
        }
        assertEquals(0.0, Acucar.por100(Alimento("Granola sem açúcar", 400.0, 10.0, 60.0, 12.0, origem = ORIGEM_OFF))!!, 0.0)
    }

    @Test
    fun acucarDoDiaSomaOQueSeSabeEDizOQueFalta() {
        fun comeu(nome: String, gramas: Double) = Registro(0, "2026-12-25", Refeicao.LANCHES, daTaco(nome), gramas)
        val dia = Acucar.doDia(
            listOf(
                comeu("Refrigerante, tipo cola", 200.0),
                comeu("Bolo, pronto, chocolate", 60.0),
                comeu("Bolo, pronto, chocolate", 60.0),
            )
        )
        assertEquals(17.32, dia.gramas, 0.01)
        assertEquals(listOf("Bolo, pronto, chocolate"), dia.semDado)
    }

    @Test
    fun jejumMuitoAlemDaMetaEEsquecido() {
        val hora = 3_600_000L
        assertFalse(jejumEsquecido(0, 16, 20 * hora))
        assertTrue(jejumEsquecido(0, 16, 20 * hora + 1))
    }

    @Test
    fun lembreteDeComidaSemNadaLancadoPedeParaRegistrar() {
        val vazio = Lembretes.textoComida(Objetivo.PERDER, algoLancado = false, falta = "2.000")
        assertTrue(vazio, vazio.contains("Se já comeu, registre"))
        assertFalse(vazio, vazio.contains("comendo menos"))
        assertTrue(Lembretes.textoComida(Objetivo.PERDER, algoLancado = true, falta = "800").contains("comendo menos"))
    }

    @Test
    fun relatorioDoDiaDaAMetaDeProteinaENaoDescontaExercicio() {
        val pedido = Gemini.textoRelatorio(Objetivo.PERDER, 2000, Macros(1800.0, 90.0, 200.0, 60.0), 1500, 2800, 300)
        assertTrue(pedido, pedido.contains("meta: pelo menos 135 g"))
        assertTrue(pedido, pedido.contains("não desconte o exercício"))
    }

    @Test
    fun pedidoDosItensPedeOOleoAParte() {
        var corpo = ""
        val original = Gemini.enviar
        Gemini.enviar = { _, c, _ -> corpo = c; Resposta(200, "{}") }
        try {
            runCatching { runBlocking { Gemini.estimarTexto("chave-do-teste", "arroz e feijão") } }
        } finally {
            Gemini.enviar = original
        }
        assertTrue(corpo, corpo.contains("para a pessoa tirar o que"))
    }

    @Test
    fun correcaoDeUmItemNaoPedeOOleoDeNovo() {
        var corpo = ""
        val original = Gemini.enviar
        Gemini.enviar = { _, c, _ -> corpo = c; Resposta(200, "{}") }
        try {
            val arroz = ItemEstimado("Arroz", 150.0, 192.0, 3.8, 42.0, 0.3, Micros.ZERO, 0.0)
            runCatching { runBlocking { Gemini.corrigirItem("chave-do-teste", arroz, "foram 200 g") } }
        } finally {
            Gemini.enviar = original
        }
        assertFalse(corpo, corpo.contains("para a pessoa tirar o que"))
        assertTrue(corpo, corpo.contains("já estão na lista"))
    }

    @Test
    fun fimDoJejumNoDiaEscolhidoEDentroDoJejum() {
        val zona = ZoneId.of("America/Sao_Paulo")
        fun instante(texto: String) = LocalDateTime.parse(texto).atZone(zona).toInstant().toEpochMilli()
        val inicio = instante("2026-12-21T20:00")
        val agora = instante("2026-12-23T09:00")
        fun fim(dia: String, hora: String) =
            fimDoJejum(inicio, LocalDate.parse(dia), LocalTime.parse(hora), agora, zona)
        // Voltou a comer na manhã seguinte, mesmo abrindo o app só dois dias depois.
        assertEquals(instante("2026-12-22T08:00"), fim("2026-12-22", "08:00"))
        assertNull(fim("2026-12-21", "19:00"))
        assertNull(fim("2026-12-23", "10:00"))
    }

    // --- Respostas da IA ---

    @Test
    fun leitorIaLeItensComNutrientesEAguaExtra() {
        val r = LeitorIa.ler(
            """{"e_comida": true, "resposta": "", "itens": [
                {"nome": "arroz branco cozido", "gramas": 150, "kcal": 192, "proteina": 3.8, "carboidrato": 42.1,
                 "gordura": 0.3, "fibra": 2.4, "sodio_mg": 2, "vitamina_c_mg": 0},
                {"nome": "Cerveja", "gramas": 330, "kcal": 140, "agua_extra_ml": 330}]}"""
        )
        assertEquals(2, r.itens.size)
        assertEquals("Arroz branco cozido", r.itens[0].nome)
        assertEquals(2.4, r.itens[0].micros.fibra, 0.0)
        assertEquals(330.0, r.itens[1].aguaExtraMl, 0.0)
        assertTrue(r.itens[1].comoAlimento().pedeAgua)
    }

    @Test
    fun leitorIaDevolveARespostaQuandoNaoEComida() {
        val r = LeitorIa.ler("""{"e_comida": false, "resposta": "Isso é um gato, não um prato 😺", "itens": []}""")
        assertTrue(r.itens.isEmpty())
        assertEquals("Isso é um gato, não um prato 😺", r.resposta)
    }

    @Test
    fun leitorIaAceitaBlocoDeCodigoEListaSolta() {
        val emBloco = LeitorIa.ler("```json\n{\"itens\":[{\"nome\":\"Ovo\",\"gramas\":50,\"kcal\":72}]}\n```")
        assertEquals(1, emBloco.itens.size)
        assertEquals(0.0, emBloco.itens[0].prot, 0.0)
        val solta = LeitorIa.ler("""[{"nome":"Banana","gramas":"80","kcal":70}]""")
        assertEquals(80.0, solta.itens[0].gramas, 0.0)
    }

    @Test
    fun leitorIaIgnoraItensSemNomeOuSemGramasEOTextoIlegivel() {
        val r = LeitorIa.ler("""{"itens":[{"nome":"","gramas":10},{"nome":"Suco","gramas":0},{"nome":"Pão","gramas":50,"kcal":150}]}""")
        assertEquals(listOf("Pão"), r.itens.map { it.nome })
        assertTrue(LeitorIa.ler("não sei").itens.isEmpty())
        assertTrue(LeitorIa.ler("{quebrado").itens.isEmpty())
    }

    @Test
    fun itemDaIaViraValoresDe100g() {
        val a = ItemEstimado("Arroz", 150.0, 192.0, 3.75, 42.0, 0.3, Micros(fibra = 3.0)).comoAlimento()
        assertEquals(128.0, a.kcal100, 0.001)
        assertEquals(2.5, a.prot100, 0.001)
        assertEquals(2.0, a.micros100.fibra, 0.001)
        assertEquals(150.0, a.porcaoG!!, 0.0)
        assertEquals(192.0, a.kcal(150.0), 0.001)
        assertEquals(ORIGEM_IA, a.origem)
        assertFalse(a.pedeAgua)
    }

    @Test
    fun leitorDeExercicio() {
        val (treino, _) = LeitorIa.lerExercicio(
            """{"e_exercicio": true, "descricao": "corrida na esteira", "minutos": 40, "kcal": 420, "resposta": ""}"""
        )
        assertEquals("Corrida na esteira", treino!!.descricao)
        assertEquals(40, treino.minutos)
        assertEquals(420, treino.kcal)
        val (semDuracao, _) = LeitorIa.lerExercicio("""{"e_exercicio": true, "descricao": "Musculação", "kcal": 180}""")
        assertEquals(30, semDuracao!!.minutos)
        val (nada, resposta) = LeitorIa.lerExercicio("""{"e_exercicio": false, "resposta": "Isso não é treino"}""")
        assertNull(nada)
        assertEquals("Isso não é treino", resposta)
    }

    // --- Soma do dia ---

    @Test
    fun somaDosRegistrosDoDia() {
        val arroz = tabela[0].copy(micros100 = Micros(fibra = 1.6, sodio = 1.0))
        val feijao = tabela[1].copy(micros100 = Micros(fibra = 8.5, ferro = 1.3))
        val dia = listOf(
            Registro(1, "2026-10-11", Refeicao.ALMOCO, arroz, 200.0),
            Registro(2, "2026-10-11", Refeicao.ALMOCO, feijao, 100.0),
        )
        val soma = dia.somar()
        assertEquals(332.0, soma.kcal, 0.001)
        assertEquals(9.8, soma.prot, 0.001)
        val micros = dia.somarMicros()
        assertEquals(11.7, micros.fibra, 0.001)
        assertEquals(1.3, micros.ferro, 0.001)
        assertEquals(2.0, micros.sodio, 0.001)
    }

    // --- Fontes de alimentos ---

    @Test
    fun tacoLeOArquivoGeradoComNutrientes() {
        val lista = Taco.ler(
            """[{"nome":"Arroz, tipo 1, cozido","categoria":"Cereais e derivados","kcal":128,"proteina":2.5,
                 "carboidrato":28.1,"gordura":0.2,"fibra":1.6,"sodio":1,"ferro":0.1,"vitamina_c":null},
                {"nome":"Cerveja, pilsen","kcal":41},
                {"nome":"","kcal":1}]"""
        )
        assertEquals(2, lista.size)
        assertEquals("Cereais e derivados", lista[0].categoria)
        assertEquals(28.1, lista[0].carb100, 0.0)
        assertEquals(1.6, lista[0].micros100.fibra, 0.0)
        assertEquals(0.0, lista[0].micros100.vitaminaC, 0.0)
        assertTrue(lista[1].pedeAgua)
        assertTrue(Taco.ler("isso não é json").isEmpty())
    }

    @Test
    fun openFoodFactsLeProdutoComMarcaPorcaoENutrientes() {
        val a = OpenFoodFacts.lerProduto(
            "7891000100103",
            """{"status":1,"product":{"product_name":"Leite condensado","brands":"Moça,Nestlé",
               "serving_size":"20 g","serving_quantity":20,
               "nutriments":{"energy-kcal_100g":325,"proteins_100g":7.5,"carbohydrates_100g":55,"fat_100g":8,
                             "sugars_100g":55,"sodium_100g":0.12,"calcium_100g":0.25}}}"""
        )!!
        assertEquals("Leite condensado (Moça)", a.nome)
        assertEquals(325.0, a.kcal100, 0.0)
        assertEquals(20.0, a.porcaoG!!, 0.0)
        assertEquals(55.0, a.micros100.acucar, 0.0)
        assertEquals(120.0, a.micros100.sodio, 0.001)
        assertEquals(250.0, a.micros100.calcio, 0.001)
        assertEquals("7891000100103", a.codigoBarras)
        assertEquals(ORIGEM_OFF, a.origem)
        assertFalse(a.pedeAgua)
    }

    @Test
    fun openFoodFactsMarcaRefrigerantePelaCategoria() {
        val a = OpenFoodFacts.lerProduto(
            "1",
            """{"status":1,"product":{"product_name":"Guaraná Antarctica","categories_tags":["en:beverages","en:sodas"],
               "nutriments":{"energy-kcal_100g":41}}}"""
        )!!
        assertTrue(a.pedeAgua)
    }

    @Test
    fun aguaComGasNaoContaComoRefrigerante() {
        val a = OpenFoodFacts.lerProduto(
            "2",
            """{"status":1,"product":{"product_name":"Água mineral com gás",
               "categories_tags":["en:beverages","en:carbonated-drinks","en:waters","en:carbonated-waters"],
               "nutriments":{"energy-kcal_100g":0}}}"""
        )!!
        assertFalse(a.pedeAgua)
    }

    @Test
    fun openFoodFactsConverteKjESemProdutoDevolveNulo() {
        val a = OpenFoodFacts.lerProduto(
            "1",
            """{"status":1,"product":{"product_name":"Biscoito","nutriments":{"energy_100g":418.4}}}"""
        )!!
        assertEquals(100.0, a.kcal100, 0.001)
        assertNull(a.porcaoG)
        assertNull(OpenFoodFacts.lerProduto("2", """{"status":0,"status_verbose":"product not found"}"""))
        assertNull(OpenFoodFacts.lerProduto("3", """{"status":1,"product":{"product_name":"Sem tabela"}}"""))
    }

    // --- Jornada de hábitos ---

    private fun item(
        nome: String,
        kcal: Double,
        carb: Double,
        acucar: Double = 0.0,
        prot: Double = 0.0,
        gord: Double = 0.0,
        pedeAgua: Boolean = false,
        origem: String = ORIGEM_IA,
    ) = Alimento(nome, kcal, prot, carb, gord, Micros(acucar = acucar), pedeAgua = pedeAgua, origem = origem)

    @Test
    fun bebidaComAcucarContaAsDaListaDoEliminar() {
        val contam = listOf(
            item("Coca-Cola", 42.0, 10.6, acucar = 10.6, pedeAgua = true, origem = ORIGEM_OFF),
            item("Refrigerante, tipo cola", 34.0, 8.7, pedeAgua = true, origem = ORIGEM_TACO),
            item("Guaraná Antarctica", 41.0, 10.0, acucar = 10.0, pedeAgua = true),
            item("Refri", 42.0, 10.6, acucar = 10.6, pedeAgua = true),
            item("Sukita", 45.0, 11.0, origem = ORIGEM_MEU),
            item("Água tônica", 37.0, 9.0, acucar = 9.0, pedeAgua = true),
            item("Néctar de pêssego", 50.0, 12.0, acucar = 11.0, origem = ORIGEM_OFF),
            item("Suco de caixinha de uva", 55.0, 13.0, acucar = 12.0),
            item("Suco Del Valle uva", 52.0, 12.5, acucar = 12.0, origem = ORIGEM_OFF),
            item("Suco de maracujá com açúcar", 50.0, 12.0, acucar = 10.0),
            item("Refresco em pó", 380.0, 95.0, origem = ORIGEM_MEU),
            item("Tang laranja", 380.0, 95.0, acucar = 90.0, origem = ORIGEM_OFF),
            item("Chá pronto de pêssego", 28.0, 7.0, acucar = 6.5, origem = ORIGEM_OFF),
            item("Chá gelado de pêssego (Leão)", 28.0, 7.0, acucar = 6.0, origem = ORIGEM_OFF),
            item("Ice tea limão", 30.0, 7.5, acucar = 7.0),
            item("Achocolatado pronto", 75.0, 12.0, acucar = 10.0, prot = 2.4, gord = 2.0, origem = ORIGEM_OFF),
            item("Toddynho", 80.0, 13.0, acucar = 11.0, origem = ORIGEM_OFF),
            item("Bebida láctea, pêssego", 55.0, 9.0, prot = 2.0, gord = 1.3, origem = ORIGEM_TACO),
            item("Cana, caldo de", 65.0, 18.0, origem = ORIGEM_TACO),
            item("Caldo de cana", 70.0, 18.0, acucar = 17.0),
            item("Garapa", 70.0, 18.0, acucar = 17.0),
            item("Red Bull", 46.0, 11.0, acucar = 11.0, origem = ORIGEM_OFF),
            item("Energético", 45.0, 11.0, acucar = 11.0),
            item("Gatorade limão", 24.0, 6.0, acucar = 6.0, origem = ORIGEM_OFF),
            item("Bebida isotônica, sabores variados", 26.0, 6.4, origem = ORIGEM_TACO),
            item("Limonada suíça", 45.0, 11.0, acucar = 10.0),
            item("Leite com achocolatado", 85.0, 12.0, acucar = 10.0, prot = 3.0, gord = 3.0),
            item("Leite fermentado", 70.0, 15.0, acucar = 13.0, origem = ORIGEM_OFF),
            item("Iogurte de beber de morango", 75.0, 12.0, acucar = 11.0, origem = ORIGEM_OFF),
            item("Achocolatado em pó", 380.0, 90.0, acucar = 75.0, origem = ORIGEM_OFF),
            item("Chocolate quente", 90.0, 13.0, acucar = 11.0, prot = 3.0, gord = 3.0),
            item("Red Bull Energy Drink", 46.0, 11.0, acucar = 11.0, pedeAgua = true, origem = ORIGEM_OFF),
            item("Suco natural de laranja com açúcar", 55.0, 13.0, acucar = 12.0),
            item("Suco de uva", 55.0, 13.0, origem = ORIGEM_MEU),
            item("Yakult", 70.0, 15.0, acucar = 13.0, origem = ORIGEM_OFF),
            // "Zero lactose" e "zero gordura" não falam do açúcar.
            item("Bebida láctea zero lactose sabor morango", 70.0, 11.0, acucar = 10.0, prot = 2.0, gord = 1.5, origem = ORIGEM_OFF),
            item("Achocolatado pronto zero lactose", 75.0, 12.0, acucar = 10.0, prot = 2.4, gord = 2.0, origem = ORIGEM_OFF),
            item("Iogurte de beber zero gordura morango", 45.0, 8.0, acucar = 7.5, prot = 3.0, origem = ORIGEM_OFF),
            // Néctar é adoçado mesmo com "natural" no nome.
            item("Néctar de uva Natural One", 55.0, 13.0, acucar = 12.0, origem = ORIGEM_OFF),
            item("Néctar natural de pêssego", 50.0, 12.0, acucar = 11.0),
            // Chá das marcas de chá pronto.
            item("Chá Fuze pêssego", 28.0, 7.0, acucar = 7.0),
            item("Chá Lipton limão", 28.0, 7.0, acucar = 7.0),
            // Sem álcool, mas doce: só a cerveja sem álcool fica de fora.
            item("Espumante sem álcool", 45.0, 11.0, acucar = 10.0, pedeAgua = true, origem = ORIGEM_OFF),
            item("Drink sem álcool de morango", 45.0, 11.0, acucar = 10.0),
            item("Espumante zero álcool", 45.0, 11.0, acucar = 10.0, pedeAgua = true, origem = ORIGEM_OFF),
            // Os limites contam (a partir de 2,5 g de açúcar ou, sem ele, de 5 g de carboidrato).
            item("Refri no limite", 10.0, 2.5, acucar = 2.5, pedeAgua = true),
            item("Refri só com carboidrato", 20.0, 5.0, pedeAgua = true, origem = ORIGEM_OFF),
            // Marca que o nome não diz: é bebida pela marca "pede água" do código de barras.
            item("Pureza", 40.0, 10.0, acucar = 10.0, pedeAgua = true, origem = ORIGEM_OFF),
        )
        contam.forEach { assertTrue(it.nome, Jornada.bebidaComAcucar(it)) }
    }

    @Test
    fun bebidaComAcucarDeixaDeForaOZeroOAlcoolOCafeEOSuco100() {
        val ficamDeFora = listOf(
            item("Coca-Cola Zero", 0.3, 0.0, pedeAgua = true, origem = ORIGEM_OFF),
            item("Refri zero", 1.0, 0.1, pedeAgua = true),
            item("Guaraná Antarctica Zero Açúcar", 1.0, 0.0, pedeAgua = true),
            item("Pepsi Black", 0.4, 0.0, pedeAgua = true, origem = ORIGEM_OFF),
            item("Red Bull Sugarfree", 3.0, 0.0, origem = ORIGEM_OFF),
            item("Monster Ultra", 2.0, 1.0, origem = ORIGEM_OFF),
            item("Limonada sem açúcar", 8.0, 2.0),
            item("Água", 0.0, 0.0),
            item("Água com gás", 0.0, 0.0),
            item("Água de coco", 22.0, 5.0, acucar = 5.0),
            item("Coco, água de", 22.0, 5.3, origem = ORIGEM_TACO),
            item("Café com açúcar", 30.0, 7.0, acucar = 7.0),
            item("Cappuccino", 60.0, 10.0, acucar = 8.0),
            item("Chá mate com açúcar", 20.0, 5.0, acucar = 5.0),
            item("Chá verde", 1.0, 0.2),
            item("Chá, mate, infusão 5%", 0.0, 0.0, origem = ORIGEM_TACO),
            item("Leite, de vaca, integral", 61.0, 4.7, origem = ORIGEM_TACO),
            item("Leite integral (Italac)", 60.0, 4.5, acucar = 4.5, origem = ORIGEM_OFF),
            item("Suco de laranja", 45.0, 10.4, acucar = 8.4),
            item("Laranja, pêra, suco", 33.0, 7.6, origem = ORIGEM_TACO),
            item("Suco de uva integral", 64.0, 16.0, acucar = 16.0, origem = ORIGEM_OFF),
            item("Suco 100% maçã", 46.0, 11.0, acucar = 10.0, origem = ORIGEM_OFF),
            item("Suco de laranja natural", 45.0, 10.4, acucar = 8.4),
            item("Iogurte natural de beber", 60.0, 5.0, acucar = 5.0, origem = ORIGEM_OFF),
            item("Vitamina de banana", 90.0, 15.0, acucar = 12.0, prot = 3.0, gord = 2.0),
            item("Bebida de soja original", 40.0, 2.5, acucar = 1.5, origem = ORIGEM_OFF),
            item("Cerveja, pilsen", 41.0, 3.3, pedeAgua = true, origem = ORIGEM_TACO),
            item("Cerveja sem álcool", 21.0, 4.8, acucar = 2.9, pedeAgua = true, origem = ORIGEM_OFF),
            item("Heineken long neck", 42.0, 3.2, pedeAgua = true),
            item("Catuaba Selvagem", 150.0, 15.0, acucar = 14.0, pedeAgua = true),
            item("Smirnoff Ice", 70.0, 12.0, acucar = 12.0, pedeAgua = true),
            item("Caipirinha", 120.0, 15.0, acucar = 14.0, pedeAgua = true),
            item("Vinho suave", 90.0, 8.0, acucar = 7.0, pedeAgua = true),
            item("Suco de laranja com vodka", 90.0, 9.0, acucar = 8.0, pedeAgua = true),
            item("Bolo de laranja", 330.0, 50.0, acucar = 30.0),
            item("Bala de refresco", 390.0, 95.0, acucar = 70.0),
            item("Açaí, polpa, com xarope de guaraná e glucose", 110.0, 21.0, origem = ORIGEM_TACO),
            item("Guaraná em pó", 300.0, 60.0, origem = ORIGEM_MEU),
            item("Mingau de achocolatado", 120.0, 20.0, acucar = 12.0),
            item("Açúcar", 387.0, 99.5, acucar = 99.5),
            item("Arroz, tipo 1, cozido", 128.0, 28.1, origem = ORIGEM_TACO),
            // O açúcar maior que zero vale mais que o carboidrato.
            item("Suco de caixinha de goiaba", 50.0, 12.0, acucar = 1.0, origem = ORIGEM_OFF),
            // Abaixo dos limites.
            item("Refri abaixo do limite", 10.0, 2.4, acucar = 2.4, pedeAgua = true),
            item("Refri com pouco carboidrato", 20.0, 4.9, pedeAgua = true),
            item("Refrigerante diet", 1.0, 0.0, pedeAgua = true),
            item("Suco de uva sem adição de açúcar", 60.0, 15.0, acucar = 14.0, origem = ORIGEM_OFF),
            item("Chá pronto 0% açúcar", 1.0, 0.2, origem = ORIGEM_OFF),
            item("Energético sugar free", 3.0, 0.0),
            item("Chimarrão", 2.0, 0.4),
            item("Cerveja zero álcool", 21.0, 4.8, acucar = 2.9, pedeAgua = true, origem = ORIGEM_OFF),
            item("Chopp sem álcool", 21.0, 4.8, acucar = 2.9, pedeAgua = true),
        )
        ficamDeFora.forEach { assertFalse(it.nome, Jornada.bebidaComAcucar(it)) }
    }

    @Test
    fun receitaAdocadaContaMesmoSendoSucoVitaminaOuLeite() {
        val acucar = Alimento("Açúcar, refinado", 387.0, 0.3, 99.5, 0.0)
        val maracuja = Alimento("Maracujá, cru", 68.0, 2.0, 12.3, 2.1)
        val banana = Alimento("Banana, nanica, crua", 92.0, 1.4, 23.8, 0.1)
        val leite = Alimento("Leite, de vaca, integral", 61.0, 3.0, 4.5, 3.2)
        val suco = Receita.montar("Suco de maracujá", listOf(maracuja to 100.0, acucar to 20.0), 300.0, 1)
        val vitamina = Receita.montar("Vitamina de banana", listOf(banana to 100.0, leite to 200.0, acucar to 20.0), 320.0, 1)
        val batido = Receita.montar("Leite batido com banana", listOf(leite to 200.0, banana to 100.0, acucar to 20.0), 320.0, 1)
        listOf(suco, vitamina, batido).forEach {
            assertTrue(it.nome, it.adocado)
            assertTrue(it.nome, Jornada.bebidaComAcucar(it))
        }
        // Sem açúcar entre os ingredientes, continua sendo suco e vitamina.
        val semAcucar = Receita.montar("Vitamina de banana", listOf(banana to 100.0, leite to 200.0), 300.0, 1)
        assertFalse(semAcucar.adocado)
        assertFalse(Jornada.bebidaComAcucar(semAcucar))
    }

    @Test
    fun oAcucarParcialDaReceitaNaoEscondeOCarboidrato() {
        val acucar = Alimento("Açúcar, refinado", 387.0, 0.3, 99.5, 0.0)
        val leite = alimentoFeitoAMao("Leite integral", 60.0, 3.0, 4.7, 3.3, null, null)
        val achocolatado = Alimento("Achocolatado, pó", 401.0, 4.2, 91.2, 2.2)
        val r = Receita.montar("Leite com achocolatado", listOf(leite to 200.0, achocolatado to 20.0, acucar to 5.0), null, 1)
        assertEquals(ORIGEM_RECEITA_INCOMPLETA, r.origem)
        assertTrue(Jornada.bebidaComAcucar(r))
    }

    @Test
    fun ingredientesQueAdocam() {
        fun alimento(nome: String) = Alimento(nome, 300.0, 1.0, 70.0, 1.0)
        listOf("Açúcar, refinado", "Mel, de abelha", "Leite, condensado", "Achocolatado, pó", "Rapadura", "Melado")
            .forEach { assertTrue(it, Jornada.adoca(alimento(it))) }
        listOf("Banana, nanica, crua", "Melão, cru", "Leite, de vaca, integral", "Achocolatado zero açúcar", "Adoçante")
            .forEach { assertFalse(it, Jornada.adoca(alimento(it))) }
        // "Zero lactose", "zero gordura" e light não tiram o açúcar de quem adoça.
        listOf("Leite condensado zero lactose", "Leite condensado light", "Achocolatado em pó light")
            .forEach { assertTrue(it, Jornada.adoca(alimento(it))) }
        listOf("Achocolatado zero", "Calda diet", "Suco de uva light")
            .forEach { assertFalse(it, Jornada.adoca(alimento(it))) }
    }

    @Test
    fun alcoolSeparadoDoRefriSemMudarAAgua() {
        assertTrue(Bebidas.temAlcool("Cerveja sem álcool"))
        assertTrue(Bebidas.temAlcool("Vinho tinto"))
        assertTrue(Bebidas.temAlcool("Batida de coco com cachaça"))
        assertTrue(Bebidas.temAlcool("Moscow mule com vodka"))
        assertFalse(Bebidas.temAlcool("Coca-Cola"))
        assertFalse(Bebidas.temAlcool("Guaraná Antarctica"))
        assertFalse(Bebidas.temAlcool("Banana batida com leite"))
        assertFalse(Bebidas.temAlcool("Sanduíche cubano"))
        assertFalse(Bebidas.temAlcool("Red Bull Energy Drink"))
        assertTrue(Bebidas.temAlcool("Drink de maracujá"))
    }

    private val coca = item("Coca-Cola", 42.0, 10.6, acucar = 10.6, pedeAgua = true, origem = ORIGEM_OFF)

    /** Um dia lançado: arroz no almoço e, se pedir, uma lata de Coca. */
    private fun lancado(dia: String, comCoca: Boolean = false) = buildList {
        add(Registro(0, dia, Refeicao.ALMOCO, tabela[0], 150.0))
        if (comCoca) add(Registro(0, dia, Refeicao.ALMOCO, coca, 350.0))
    }

    /** Dias de [de] a [ate] (inclusive), lançados; os de [comCoca] com Coca. */
    private fun periodo(de: String, ate: String, comCoca: Set<String> = emptySet()): List<Registro> {
        val fim = LocalDate.parse(ate)
        return generateSequence(LocalDate.parse(de)) { it.plusDays(1) }.takeWhile { !it.isAfter(fim) }
            .flatMap { lancado(it.toString(), it.toString() in comCoca) }.toList()
    }

    private fun progresso(
        registros: List<Registro>,
        hoje: String,
        toques: Map<String, EstadoDia> = emptyMap(),
        seguro: Boolean = false,
        inicio: String = "2026-11-02",
        reduzir: Boolean = false,
    ) = Jornada.progresso(Habito.BEBIDA_ACUCAR, inicio, hoje, registros, toques, seguro, reduzir)

    @Test
    fun diaSemRegistroFicaSemDado() {
        assertEquals(EstadoDia.SEM_DADO, Jornada.estadoPeloDiario(Habito.BEBIDA_ACUCAR, emptyList()))
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(Habito.BEBIDA_ACUCAR, lancado("2026-11-02")))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.BEBIDA_ACUCAR, lancado("2026-11-02", comCoca = true)))
    }

    /** Arroz no almoço e [ml] de suco de caixinha (bebida com açúcar), em um ou mais copos. */
    private fun comSuco(dia: String, vararg ml: Double) = lancado(dia) + ml.map {
        Registro(0, dia, Refeicao.ALMOCO, item("Suco de caixinha de uva", 55.0, 13.0, acucar = 12.0), it)
    }

    @Test
    fun emReduzirODiaContaOTetoDe200Ml() {
        val b = Habito.BEBIDA_ACUCAR
        // Em Reduzir (modo seguro), até 200 ml no dia ficam dentro do teto, somando os copos.
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(b, comSuco("2026-11-02", 150.0), reduzir = true))
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(b, comSuco("2026-11-02", 200.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(b, comSuco("2026-11-02", 250.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(b, comSuco("2026-11-02", 150.0, 100.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(b, lancado("2026-11-02", comCoca = true), reduzir = true))
        assertEquals(EstadoDia.SEM_DADO, Jornada.estadoPeloDiario(b, emptyList(), reduzir = true))
        // Em Eliminar, qualquer gole é deslize.
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(b, comSuco("2026-11-02", 150.0)))
        // O progresso repassa o Reduzir para os dias e para os textos.
        val r = comSuco("2026-11-02", 200.0) + comSuco("2026-11-03", 350.0) + comSuco("2026-11-04", 150.0)
        val p = progresso(r, hoje = "2026-11-04", seguro = true, reduzir = true)
        assertEquals(listOf(EstadoDia.NA_META, EstadoDia.DESLIZE, EstadoDia.NA_META), p.atual.dias.take(3).map { it.estado })
        assertEquals("Hoje, até agora: dentro do teto ✅", Jornada.textoHoje(p, seguro = true))
        assertEquals("Hoje: passou do teto 🔸", Jornada.textoHoje(progresso(r, hoje = "2026-11-03", seguro = true, reduzir = true), seguro = true))
        assertEquals("passou do teto", Jornada.rotuloDoDia(b, EstadoDia.DESLIZE, reduzir = true))
        assertTrue(Jornada.legendaDaSemana(b, reduzir = true).startsWith("✅ dentro do teto, 🔸 passou do teto, "))
        // Só a etapa marcada em Reduzir usa o teto.
        val seguro = Jornada.montar(JornadaSalva(ligada = true), true, Jornada.escolhasIniciais(true), emptyList(), "2026-11-02")
        assertTrue(Jornada.emReduzir(seguro))
        assertFalse(Jornada.emReduzir(montada()))
    }

    @Test
    fun semanaBoaCom5DiasLancadosE1DeslizePerdoado() {
        // Etapa começou numa segunda, 02/11; a semana 1 vai até domingo, 08/11.
        val p = progresso(periodo("2026-11-02", "2026-11-06", comCoca = setOf("2026-11-04")), hoje = "2026-11-09")
        val semana1 = p.ultimaCompleta!!
        assertEquals(1, semana1.numero)
        assertEquals(EstadoSemana.BOA, semana1.estado)
        assertEquals(5, semana1.diasComDado)
        assertEquals(1, semana1.deslizes)
        assertEquals(1, p.seguidas)
        assertNull(p.vencidaEm)
        assertEquals(2, p.atual.numero)
    }

    @Test
    fun doisDeslizesNaSemanaZeramAsSeguidas() {
        val r = periodo("2026-11-02", "2026-11-15", comCoca = setOf("2026-11-09", "2026-11-10"))
        val p = progresso(r, hoje = "2026-11-16")
        assertEquals(EstadoSemana.RUIM, p.ultimaCompleta!!.estado)
        assertEquals(0, p.seguidas)
        assertNull(p.vencidaEm)
    }

    @Test
    fun semanaComMenosDe5DiasLancadosSoEspera() {
        // Semana 1 boa, semana 2 com 4 dias lançados (sem dado), semana 3 boa: vence no fim da 3.
        val r = periodo("2026-11-02", "2026-11-06") + periodo("2026-11-09", "2026-11-12") + periodo("2026-11-16", "2026-11-20")
        val p = progresso(r, hoje = "2026-11-23")
        assertEquals(EstadoSemana.SEM_DADO, progresso(r, hoje = "2026-11-16").ultimaCompleta!!.estado)
        assertEquals(2, p.seguidas)
        // Na segunda, ainda dá para corrigir o domingo; a vitória vem na terça.
        assertNull(p.vencidaEm)
        assertEquals("2026-11-22", progresso(r, hoje = "2026-11-24").vencidaEm)
    }

    @Test
    fun duasSemanasBoasSeguidasVencemAEtapa() {
        val p = progresso(periodo("2026-11-02", "2026-11-15"), hoje = "2026-11-17")
        assertEquals(2, p.seguidas)
        assertEquals("2026-11-15", p.vencidaEm)
        assertFalse(p.venceAmanha)
    }

    @Test
    fun aVitoriaEsperaUmDiaParaCorrigirOUltimoDia() {
        // Na segunda, a semana que fechou ainda aceita correção: nada de vitória ainda.
        val r = periodo("2026-11-02", "2026-11-15")
        val segunda = progresso(r, hoje = "2026-11-16")
        assertEquals(2, segunda.seguidas)
        assertTrue(segunda.venceAmanha)
        assertNull(segunda.vencidaEm)
        // Corrigir o domingo nesse dia ainda desfaz a semana boa.
        val corrigido = progresso(
            r, hoje = "2026-11-16",
            toques = mapOf("2026-11-14" to EstadoDia.DESLIZE, "2026-11-15" to EstadoDia.DESLIZE),
        )
        assertEquals(0, corrigido.seguidas)
        assertFalse(corrigido.venceAmanha)
        // Vale também para o hábito que só o toque vê.
        val cigarro = (2..15).associate { "2026-11-%02d".format(it) to EstadoDia.NA_META }
        fun p(hoje: String) =
            Jornada.progresso(Habito.CIGARRO, "2026-11-02", hoje, emptyList(), cigarro, seguro = false)
        assertNull(p("2026-11-16").vencidaEm)
        assertEquals("2026-11-15", p("2026-11-17").vencidaEm)
    }

    @Test
    fun soSemanaCompletaConta() {
        // No último dia da semana 2 ela ainda está em curso: a vitória só aparece no dia seguinte.
        val r = periodo("2026-11-02", "2026-11-15")
        val noDomingo = progresso(r, hoje = "2026-11-15")
        assertEquals(EstadoSemana.EM_CURSO, noDomingo.atual.estado)
        assertEquals(1, noDomingo.seguidas)
        assertNull(noDomingo.vencidaEm)
        assertEquals(2, progresso(r, hoje = "2026-11-16").seguidas)
        assertEquals("2026-11-15", progresso(r, hoje = "2026-11-17").vencidaEm)
    }

    @Test
    fun semanaRuimNoMeioRecomecaAContagem() {
        val r = periodo("2026-11-02", "2026-11-22", comCoca = setOf("2026-11-10", "2026-11-12"))
        val p = progresso(r, hoje = "2026-11-23")
        assertEquals(1, p.seguidas)
        assertNull(p.vencidaEm)
    }

    @Test
    fun toqueValeMaisQueODiario() {
        // 02 e 03 com Coca pelo diário: 2 deslizes. O toque no dia 02 diz que foi isotônico no treino.
        val r = periodo("2026-11-02", "2026-11-06", comCoca = setOf("2026-11-02", "2026-11-03"))
        assertEquals(EstadoSemana.RUIM, progresso(r, hoje = "2026-11-09").ultimaCompleta!!.estado)
        val corrigido = progresso(r, hoje = "2026-11-09", toques = mapOf("2026-11-02" to EstadoDia.NA_META))
        assertEquals(EstadoSemana.BOA, corrigido.ultimaCompleta!!.estado)
        val dia2 = corrigido.ultimaCompleta!!.dias[0]
        assertEquals(EstadoDia.NA_META, dia2.estado)
        assertEquals(EstadoDia.DESLIZE, dia2.peloDiario)
        assertTrue(dia2.tocado)
        // Toque num dia sem nada lançado faz o dia contar: 4 dias lançados + 1 tocado = semana boa.
        val quatro = periodo("2026-11-02", "2026-11-05")
        assertEquals(EstadoSemana.SEM_DADO, progresso(quatro, hoje = "2026-11-09").ultimaCompleta!!.estado)
        val comToque = progresso(quatro, hoje = "2026-11-09", toques = mapOf("2026-11-07" to EstadoDia.NA_META))
        assertEquals(EstadoSemana.BOA, comToque.ultimaCompleta!!.estado)
    }

    @Test
    fun lancarEmDiaPassadoMudaAConta() {
        // Nada é contador gravado: a semana 2 tinha 4 dias; lançar o dia 13 depois faz ela boa.
        val antes = periodo("2026-11-02", "2026-11-12")
        assertNull(progresso(antes, hoje = "2026-11-17").vencidaEm)
        assertEquals("2026-11-15", progresso(antes + lancado("2026-11-13"), hoje = "2026-11-17").vencidaEm)
    }

    @Test
    fun modoSeguroNaoContaSemanas() {
        val p = progresso(periodo("2026-11-02", "2026-11-15"), hoje = "2026-11-16", seguro = true)
        assertEquals(0, p.seguidas)
        assertNull(p.vencidaEm)
        assertEquals(EstadoSemana.BOA, p.ultimaCompleta!!.estado)
    }

    @Test
    fun semanaAtualTemSeteDiasEOsFuturosNaoContam() {
        val p = progresso(
            periodo("2026-11-02", "2026-11-04"),
            hoje = "2026-11-04",
            toques = mapOf("2026-11-06" to EstadoDia.DESLIZE),
        )
        assertEquals(7, p.atual.dias.size)
        assertEquals("2026-11-02", p.atual.dias.first().dia)
        assertEquals("2026-11-08", p.atual.dias.last().dia)
        assertEquals(listOf(false, false, false, true, true, true, true), p.atual.dias.map { it.futuro })
        assertEquals(EstadoDia.SEM_DADO, p.atual.dias[4].estado)
        assertEquals("2026-11-04", p.hoje.dia)
        assertEquals(EstadoDia.NA_META, p.hoje.estado)
        assertNull(p.ultimaCompleta)
        assertEquals(0, p.seguidas)
    }

    @Test
    fun relogioAntesDoInicioFicaNoPrimeiroDia() {
        val p = progresso(emptyList(), hoje = "2026-11-01")
        assertEquals(1, p.atual.numero)
        assertEquals("2026-11-02", p.hoje.dia)
    }

    @Test
    fun semanaComPoucosDiasEDoisDeslizesEhRuim() {
        // Semana 2 com 4 dias lançados e 2 com Coca: 2 deslizes já passam do perdão, então ela é
        // ruim mesmo sem os 5 dias e zera a semana 1. A semana 3, boa, conta 1 de novo.
        val r = periodo("2026-11-02", "2026-11-06") +
            periodo("2026-11-09", "2026-11-12", comCoca = setOf("2026-11-09", "2026-11-10")) +
            periodo("2026-11-16", "2026-11-20")
        val naSemana3 = progresso(r, hoje = "2026-11-16")
        assertEquals(EstadoSemana.RUIM, naSemana3.ultimaCompleta!!.estado)
        assertEquals(4, naSemana3.ultimaCompleta!!.diasComDado)
        assertEquals(0, naSemana3.seguidas)
        assertEquals(
            "Semana passada: 2 dias com bebida com açúcar; a contagem recomeça.",
            Jornada.textoSemanaPassada(naSemana3.ultimaCompleta!!, Habito.BEBIDA_ACUCAR),
        )
        val p = progresso(r, hoje = "2026-11-23")
        assertEquals(1, p.seguidas)
        assertNull(p.vencidaEm)
        // Só 2 dias lançados, os 2 com Coca: ruim também.
        val doisDias = periodo("2026-11-02", "2026-11-03", comCoca = setOf("2026-11-02", "2026-11-03"))
        assertEquals(EstadoSemana.RUIM, progresso(doisDias, hoje = "2026-11-09").ultimaCompleta!!.estado)
        // 2 deslizes tocados em dias sem nada lançado contam do mesmo jeito.
        val tocados = mapOf("2026-11-07" to EstadoDia.DESLIZE, "2026-11-08" to EstadoDia.DESLIZE)
        assertEquals(EstadoSemana.RUIM, progresso(emptyList(), hoje = "2026-11-09", toques = tocados).ultimaCompleta!!.estado)
        // Com 1 deslize só, a semana de 4 dias continua sem dado: só espera.
        val umDeslize = periodo("2026-11-02", "2026-11-05", comCoca = setOf("2026-11-02"))
        assertEquals(EstadoSemana.SEM_DADO, progresso(umDeslize, hoje = "2026-11-09").ultimaCompleta!!.estado)
    }

    @Test
    fun naSegundaOToqueCorrigeODomingoDaSemanaPassada() {
        // Semana 1 com Coca na quinta e no domingo: ruim. Na segunda, 09/11, o toque no domingo
        // (foi isotônico no treino) faz a semana que fechou ficar boa, e a contagem anda.
        val r = periodo("2026-11-02", "2026-11-08", comCoca = setOf("2026-11-05", "2026-11-08"))
        assertEquals(EstadoSemana.RUIM, progresso(r, hoje = "2026-11-09").ultimaCompleta!!.estado)
        val salva = Jornada.comToque(montada(), "2026-11-08", Habito.BEBIDA_ACUCAR, EstadoDia.NA_META)
        val p = progresso(r, hoje = "2026-11-09", toques = Jornada.toquesDo(salva, Habito.BEBIDA_ACUCAR))
        assertEquals(EstadoSemana.BOA, p.ultimaCompleta!!.estado)
        assertTrue(p.ultimaCompleta!!.dias.last().tocado)
        assertEquals(1, p.seguidas)
        // A semana que fechou não tem dia futuro: os 7 aceitam o toque.
        assertTrue(p.ultimaCompleta!!.dias.none { it.futuro })
    }

    @Test
    fun semanaRuimDepoisDaVitoriaNaoApagaAVitoria() {
        val p = progresso(periodo("2026-11-02", "2026-11-22", comCoca = setOf("2026-11-16", "2026-11-17")), hoje = "2026-11-23")
        assertEquals(2, p.seguidas)
        assertEquals("2026-11-15", p.vencidaEm)
    }

    @Test
    fun toqueSemDadoOuForaDaEtapaNaoMudaNada() {
        val r = periodo("2026-11-02", "2026-11-05")
        assertEquals(4, progresso(r, hoje = "2026-11-09", toques = mapOf("2026-11-03" to EstadoDia.SEM_DADO)).ultimaCompleta!!.diasComDado)
        assertEquals(
            EstadoSemana.SEM_DADO,
            progresso(r, hoje = "2026-11-09", toques = mapOf("2026-11-01" to EstadoDia.NA_META)).ultimaCompleta!!.estado,
        )
        // O toque de deslize num dia que o diário diz limpo também vale mais.
        val comUmaCoca = periodo("2026-11-02", "2026-11-06", comCoca = setOf("2026-11-02"))
        assertEquals(
            EstadoSemana.RUIM,
            progresso(comUmaCoca, hoje = "2026-11-09", toques = mapOf("2026-11-03" to EstadoDia.DESLIZE)).ultimaCompleta!!.estado,
        )
    }

    private fun montada(escolhas: Map<Habito, Escolha> = Jornada.escolhasIniciais(false) + (Habito.CIGARRO to Escolha.NAO_E_MEU_CASO)) =
        Jornada.montar(JornadaSalva(ligada = true), seguro = false, escolhas = escolhas, outros = emptyList(), hoje = "2026-11-02")

    @Test
    fun montarComecaAEtapaDaBebidaHoje() {
        val j = montada()
        assertTrue(j.montada)
        assertEquals(Habito.BEBIDA_ACUCAR, j.etapa)
        assertEquals("2026-11-02", j.inicioEtapa)
        assertFalse(j.aguardando)
        assertEquals(MomentoDaJornada.EM_CURSO, Jornada.momento(j))
        assertEquals(Escolha.ELIMINAR, j.escolhas[Habito.EMBUTIDOS])
        assertEquals(Escolha.NAO_E_MEU_CASO, j.escolhas[Habito.DOCES])
        assertEquals(MomentoDaJornada.MONTAR, Jornada.momento(JornadaSalva(ligada = true)))
    }

    @Test
    fun jaNaoFacoComecaComoMantidoSemEtapa() {
        val e = Jornada.escolhasIniciais(false) + mapOf(
            Habito.BEBIDA_ACUCAR to Escolha.JA_NAO_FACO,
            Habito.ALCOOL to Escolha.JA_NAO_FACO,
            Habito.CIGARRO to Escolha.NAO_E_MEU_CASO,
        )
        val j = montada(e)
        // Os mantidos saem das etapas: começa a primeira pendente, os embutidos.
        assertEquals(Habito.EMBUTIDOS, j.etapa)
        assertEquals("2026-11-02", j.inicioEtapa)
        assertEquals(listOf(Habito.BEBIDA_ACUCAR, Habito.ALCOOL), Jornada.mantidos(j))
        // Sem nada pendente, fica sem etapa.
        val nada = montada(
            e + mapOf(
                Habito.EMBUTIDOS to Escolha.JA_NAO_FACO,
                Habito.AGUA to Escolha.NAO_E_MEU_CASO,
                Habito.PROTEINA to Escolha.NAO_E_MEU_CASO,
            )
        )
        assertNull(nada.etapa)
        assertNull(nada.inicioEtapa)
        assertEquals(MomentoDaJornada.SEM_ETAPA, Jornada.momento(nada))
        assertEquals(0, Jornada.totalDeEtapas(nada))
    }

    @Test
    fun montarDeNovoGuardaAEtapaEOsToques() {
        val j = Jornada.comToque(montada(), "2026-11-03", Habito.BEBIDA_ACUCAR, EstadoDia.NA_META)
        val de = Jornada.montar(j, false, j.escolhas + (Habito.DOCES to Escolha.REDUZIR), emptyList(), "2026-11-10")
        assertEquals("2026-11-02", de.inicioEtapa)
        assertEquals(j.toques, de.toques)
        assertEquals(Escolha.REDUZIR, de.escolhas[Habito.DOCES])
        // A bebida em curso vira "Já não faço": começa a próxima hoje, e os toques ficam para os mantidos.
        val semBebida = Jornada.montar(j, false, j.escolhas + (Habito.BEBIDA_ACUCAR to Escolha.JA_NAO_FACO), emptyList(), "2026-11-20")
        assertEquals(Habito.EMBUTIDOS, semBebida.etapa)
        assertEquals("2026-11-20", semBebida.inicioEtapa)
        assertEquals(j.toques, semBebida.toques)
        assertEquals(listOf(Habito.BEBIDA_ACUCAR), Jornada.mantidos(semBebida))
        // Depois da vitória, montar de novo não pula a espera de "Começar a próxima".
        val vencida = Jornada.comVitoria(j, Habito.BEBIDA_ACUCAR, "2026-11-15")
        listOf(Escolha.JA_NAO_FACO, Escolha.ELIMINAR).forEach { e ->
            val de2 = Jornada.montar(vencida, false, vencida.escolhas + (Habito.BEBIDA_ACUCAR to e), emptyList(), "2026-11-21")
            assertEquals(MomentoDaJornada.VENCIDA, Jornada.momento(de2))
            assertEquals(Habito.BEBIDA_ACUCAR, de2.etapa)
            assertEquals(listOf(Vencida(Habito.BEBIDA_ACUCAR, "2026-11-15", Escolha.ELIMINAR)), de2.vencidas)
        }
    }

    @Test
    fun comecarAProximaSegueAOrdemDoPlano() {
        val cigarro = Jornada.escolhasIniciais(false) + mapOf(
            Habito.CIGARRO to Escolha.ELIMINAR, Habito.FRITURA to Escolha.REDUZIR, Habito.DOCES to Escolha.ELIMINAR,
        )
        var j = montada(cigarro)
        assertEquals(
            listOf(
                Habito.BEBIDA_ACUCAR, Habito.EMBUTIDOS, Habito.ALCOOL, Habito.CIGARRO, Habito.AGUA, Habito.PROTEINA,
                Habito.DOCES, Habito.FRITURA,
            ),
            Jornada.plano(j),
        )
        assertEquals(8, Jornada.totalDeEtapas(j))
        // Antes da vitória, o botão não muda nada.
        assertEquals(j, Jornada.comProximaEtapa(j, "2026-11-10"))
        val ordem = mutableListOf<Habito>()
        var dia = LocalDate.parse("2026-11-02")
        while (j.etapa != null) {
            ordem += j.etapa!!
            assertEquals(ordem.size, Jornada.numeroDaEtapa(j))
            dia = dia.plusDays(14)
            j = Jornada.comVitoria(j, j.etapa!!, dia.toString())
            assertEquals(MomentoDaJornada.VENCIDA, Jornada.momento(j))
            val proxima = Jornada.proximaEtapa(j)
            j = Jornada.comProximaEtapa(j, dia.toString())
            assertEquals(proxima, j.etapa)
        }
        assertEquals(Jornada.plano(j), ordem)
        assertEquals(MomentoDaJornada.SEM_ETAPA, Jornada.momento(j))
        assertNull(j.inicioEtapa)
        assertTrue(Jornada.pendentes(j).isEmpty())
        assertEquals(8, Jornada.totalDeEtapas(j))
        assertEquals(Jornada.TEXTO_TUDO_VENCIDO, Jornada.textoDaEtapaNaMontagem(j, Jornada.montar(j, false, j.escolhas, j.outros, "2027-03-01")).substringBefore("\n"))
    }

    @Test
    fun aguaEProteinaSoForaDoModoSeguroEDeQuemNaoRecusou() {
        // Quem montou antes de elas existirem não respondeu: entram no plano.
        val antiga = montada().copy(escolhas = montada().escolhas - Habito.AGUA - Habito.PROTEINA)
        assertTrue(Habito.AGUA in Jornada.plano(antiga))
        assertTrue(Habito.PROTEINA in Jornada.plano(antiga))
        val recusou = montada(montada().escolhas + (Habito.PROTEINA to Escolha.NAO_E_MEU_CASO))
        assertFalse(Habito.PROTEINA in Jornada.plano(recusou))
        assertTrue(Habito.AGUA in Jornada.plano(recusou))
        assertEquals(listOf(Escolha.INCLUIR, Escolha.NAO_E_MEU_CASO), Jornada.opcoes(Habito.AGUA, seguro = false))
        assertEquals(Escolha.INCLUIR, Jornada.escolhaInicial(Habito.PROTEINA, seguro = false))
        assertEquals("Incluir", Jornada.rotulo(Habito.AGUA, Escolha.INCLUIR, seguro = false))
        // No modo seguro a proteína e a água dependem do médico (rins, coração): ficam de fora.
        assertTrue(Jornada.opcoes(Habito.AGUA, seguro = true).isEmpty())
        val seguro = Jornada.montar(JornadaSalva(ligada = true), true, Jornada.escolhasIniciais(false), emptyList(), "2026-11-02")
        assertFalse(Habito.AGUA in Jornada.plano(seguro))
        assertNull(seguro.escolhas[Habito.PROTEINA])
        // Voltar a responder "não" marca as duas de novo, sem apagar a recusa já feita.
        val de = Jornada.aoMudarSaude(Jornada.escolhasIniciais(true) + (Habito.AGUA to Escolha.NAO_E_MEU_CASO), seguro = false)
        assertEquals(Escolha.NAO_E_MEU_CASO, de[Habito.AGUA])
        assertEquals(Escolha.INCLUIR, de[Habito.PROTEINA])
    }

    @Test
    fun mudarARespostaDeSaudeRecomecaAEtapa() {
        // As semanas do modo seguro não foram contadas e tinham outra meta: trocar a resposta recomeça a etapa.
        val e = Jornada.escolhasIniciais(true) + (Habito.CIGARRO to Escolha.NAO_E_MEU_CASO)
        val seguro = Jornada.comToque(
            Jornada.montar(JornadaSalva(ligada = true), true, e, emptyList(), "2026-11-02"),
            "2026-11-03", Habito.BEBIDA_ACUCAR, EstadoDia.NA_META,
        )
        val semModoSeguro = Jornada.montar(seguro, false, e, emptyList(), "2026-11-16")
        assertEquals("2026-11-16", semModoSeguro.inicioEtapa)
        assertTrue(semModoSeguro.toques.isEmpty())
        assertFalse(Jornada.continuaAEtapa(seguro, Habito.BEBIDA_ACUCAR, seguro = false))
        // Com a mesma resposta, a etapa continua de onde estava.
        val deNovo = Jornada.montar(seguro, true, e, emptyList(), "2026-11-16")
        assertEquals("2026-11-02", deNovo.inicioEtapa)
        assertEquals(seguro.toques, deNovo.toques)
        assertTrue(Jornada.continuaAEtapa(seguro, Habito.BEBIDA_ACUCAR, seguro = true))
    }

    @Test
    fun montarNaoGuardaOutroHabitoQueNaoPodeSerEliminado() {
        val outros = listOf(
            OutroHabito("Arroz", Escolha.ELIMINAR),
            OutroHabito("Pipoca", Escolha.ELIMINAR),
            OutroHabito("Pão", Escolha.REDUZIR),
        )
        val j = Jornada.montar(JornadaSalva(ligada = true), false, montada().escolhas, outros, "2026-11-02")
        assertEquals(listOf(OutroHabito("Pipoca", Escolha.ELIMINAR), OutroHabito("Pão", Escolha.REDUZIR)), j.outros)
        assertFalse("Arroz" in Jornada.evitarNaSugestao(j))
        assertTrue("Pipoca" in Jornada.evitarNaSugestao(j))
    }

    @Test
    fun obrigatorioSemCadeadoSoNoModoSeguro() {
        assertEquals(listOf(Escolha.ELIMINAR, Escolha.JA_NAO_FACO), Jornada.opcoes(Habito.BEBIDA_ACUCAR, seguro = false))
        assertEquals(listOf(Escolha.ELIMINAR, Escolha.REDUZIR, Escolha.JA_NAO_FACO), Jornada.opcoes(Habito.BEBIDA_ACUCAR, seguro = true))
        assertEquals(listOf(Escolha.ELIMINAR, Escolha.NAO_E_MEU_CASO), Jornada.opcoes(Habito.CIGARRO, seguro = true))
        assertEquals(Escolha.ELIMINAR, Jornada.escolhaInicial(Habito.ALCOOL, seguro = false))
        // No modo seguro o álcool continua em Eliminar (álcool zero na gravidez e no fígado; com
        // insulina ou remédio que baixa o açúcar, risco de hipoglicemia), mas sem cadeado: dá para
        // trocar para Reduzir.
        assertEquals(Escolha.ELIMINAR, Jornada.escolhaInicial(Habito.ALCOOL, seguro = true))
        assertTrue(Escolha.REDUZIR in Jornada.opcoes(Habito.ALCOOL, seguro = true))
        assertEquals(Escolha.REDUZIR, Jornada.escolhaInicial(Habito.BEBIDA_ACUCAR, seguro = true))
        assertEquals(Escolha.REDUZIR, Jornada.escolhaInicial(Habito.EMBUTIDOS, seguro = true))
        assertNull(Jornada.escolhaInicial(Habito.CIGARRO, seguro = false))
        // Reduzir num obrigatório fora do modo seguro vira Eliminar.
        val v = Jornada.escolhasValidas(mapOf(Habito.BEBIDA_ACUCAR to Escolha.REDUZIR), seguro = false)
        assertEquals(Escolha.ELIMINAR, v[Habito.BEBIDA_ACUCAR])
        assertNull(v[Habito.CIGARRO])
        // Mudar a resposta de saúde: os obrigatórios voltam à marcação do modo; "Já não faço" fica.
        val s = Jornada.aoMudarSaude(
            mapOf(Habito.BEBIDA_ACUCAR to Escolha.ELIMINAR, Habito.ALCOOL to Escolha.JA_NAO_FACO, Habito.DOCES to Escolha.ELIMINAR),
            seguro = true,
        )
        assertEquals(Escolha.REDUZIR, s[Habito.BEBIDA_ACUCAR])
        assertEquals(Escolha.JA_NAO_FACO, s[Habito.ALCOOL])
        assertEquals(Escolha.REDUZIR, s[Habito.EMBUTIDOS])
        assertEquals(Escolha.ELIMINAR, s[Habito.DOCES])
        // O sim na saúde leva o álcool para Eliminar, e o não volta tudo ao cadeado.
        val sim = Jornada.aoMudarSaude(Jornada.escolhasIniciais(false) + (Habito.ALCOOL to Escolha.ELIMINAR), seguro = true)
        assertEquals(Escolha.ELIMINAR, sim[Habito.ALCOOL])
        val nao = Jornada.aoMudarSaude(sim + (Habito.ALCOOL to Escolha.REDUZIR), seguro = false)
        assertEquals(listOf(Escolha.ELIMINAR, Escolha.ELIMINAR, Escolha.ELIMINAR),
            listOf(nao[Habito.BEBIDA_ACUCAR], nao[Habito.EMBUTIDOS], nao[Habito.ALCOOL]))
        val seguro = Jornada.montar(JornadaSalva(ligada = true), true, Jornada.escolhasIniciais(true), emptyList(), "2026-11-02")
        assertEquals(Escolha.REDUZIR, seguro.escolhas[Habito.BEBIDA_ACUCAR])
        assertEquals(Habito.BEBIDA_ACUCAR, seguro.etapa)
        assertTrue(seguro.seguro)
    }

    @Test
    fun rotulosDosBotoes() {
        assertEquals("Vou eliminar", Jornada.rotulo(Habito.BEBIDA_ACUCAR, Escolha.ELIMINAR, seguro = false))
        assertEquals("Eliminar", Jornada.rotulo(Habito.BEBIDA_ACUCAR, Escolha.ELIMINAR, seguro = true))
        assertEquals("Já não faço", Jornada.rotulo(Habito.ALCOOL, Escolha.JA_NAO_FACO, seguro = false))
        assertEquals("Vou parar", Jornada.rotulo(Habito.CIGARRO, Escolha.ELIMINAR, seguro = false))
        assertEquals("Não é meu caso", Jornada.rotulo(Habito.CIGARRO, Escolha.NAO_E_MEU_CASO, seguro = false))
        assertEquals("Reduzir", Jornada.rotulo(Habito.DOCES, Escolha.REDUZIR, seguro = false))
    }

    @Test
    fun faltaResponderSaudeECigarro() {
        val semCigarro = Jornada.escolhasIniciais(false)
        val comCigarro = semCigarro + (Habito.CIGARRO to Escolha.ELIMINAR)
        assertEquals("Responda à pergunta de saúde e à do cigarro para começar.", Jornada.faltaResponder(null, semCigarro))
        assertEquals("Responda à pergunta de saúde para começar.", Jornada.faltaResponder(null, comCigarro))
        assertEquals("Responda à pergunta do cigarro para começar.", Jornada.faltaResponder(false, semCigarro))
        assertNull(Jornada.faltaResponder(true, comCigarro))
    }

    @Test
    fun toqueTrocaEApagaACorrecaoDoDia() {
        var j = montada()
        j = Jornada.comToque(j, "2026-11-03", Habito.BEBIDA_ACUCAR, EstadoDia.DESLIZE)
        j = Jornada.comToque(j, "2026-11-03", Habito.BEBIDA_ACUCAR, EstadoDia.NA_META)
        assertEquals(mapOf("2026-11-03" to EstadoDia.NA_META), Jornada.toquesDo(j, Habito.BEBIDA_ACUCAR))
        j = Jornada.comToque(j, "2026-11-03", Habito.BEBIDA_ACUCAR, null)
        assertTrue(j.toques.isEmpty())
        j = Jornada.comToque(j, "2026-11-04", Habito.BEBIDA_ACUCAR, EstadoDia.SEM_DADO)
        assertTrue(j.toques.isEmpty())
    }

    @Test
    fun vitoriaGravadaUmaVezSoEEsperaComecarAProxima() {
        val j = Jornada.comVitoria(montada(), Habito.BEBIDA_ACUCAR, "2026-11-15")
        assertTrue(j.aguardando)
        assertEquals(MomentoDaJornada.VENCIDA, Jornada.momento(j))
        assertEquals(j, Jornada.comVitoria(j, Habito.BEBIDA_ACUCAR, "2026-11-20"))
        assertEquals(listOf(Habito.BEBIDA_ACUCAR), Jornada.mantidos(j))
        // Só a etapa em curso vence.
        assertEquals(montada(), Jornada.comVitoria(montada(), Habito.ALCOOL, "2026-11-15"))
    }

    @Test
    fun sugerirRefeicaoEvitaOEliminado() {
        val e = Jornada.escolhasIniciais(false) + mapOf(
            Habito.ALCOOL to Escolha.JA_NAO_FACO,
            Habito.CIGARRO to Escolha.ELIMINAR,
            Habito.DOCES to Escolha.ELIMINAR,
            Habito.FRITURA to Escolha.REDUZIR,
            Habito.BELISCAR to Escolha.ELIMINAR,
        )
        val outros = listOf(OutroHabito("Pão de queijo", Escolha.ELIMINAR), OutroHabito("Pipoca", Escolha.REDUZIR))
        val j = Jornada.montar(JornadaSalva(ligada = true), false, e, outros, "2026-11-02")
        assertEquals(
            listOf(Habito.BEBIDA_ACUCAR.paraIa, Habito.EMBUTIDOS.paraIa, Habito.ALCOOL.paraIa, Habito.DOCES.paraIa, "Pão de queijo"),
            Jornada.evitarNaSugestao(j),
        )
        assertTrue(Jornada.evitarNaSugestao(j.copy(ligada = false)).isEmpty())
        assertTrue(Jornada.evitarNaSugestao(JornadaSalva(ligada = true)).isEmpty())
        // No modo seguro, a bebida com açúcar e os embutidos em Reduzir não vão para o pedido; o
        // álcool, que começa em Eliminar, vai.
        val seguro = Jornada.montar(JornadaSalva(ligada = true), true, Jornada.escolhasIniciais(true), emptyList(), "2026-11-02")
        assertEquals(listOf(Habito.ALCOOL.paraIa), Jornada.evitarNaSugestao(seguro))
        val tudoReduzir = Jornada.montar(
            JornadaSalva(ligada = true), true, Jornada.escolhasIniciais(true) + (Habito.ALCOOL to Escolha.REDUZIR),
            emptyList(), "2026-11-02",
        )
        assertTrue(Jornada.evitarNaSugestao(tudoReduzir).isEmpty())
    }

    @Test
    fun pedidoDaSugestaoSemEliminadosNaoTemALinhaDoEvitar() {
        val alvo = AlvoRefeicao("almoço", 700)
        val semEvitar = """Você é um nutricionista experiente.
A pessoa tem cerca de 700 kcal para o almoço, com o objetivo de garantir o déficit calórico para emagrecer.
Até agora, hoje, ela consumiu: proteínas 30 g.
Atue de forma compensatória: se notar excesso de gordura, sugira opções magras; se faltar proteína,
fibras ou vitamina C, priorize alimentos ricos nelas.

Sugira 3 opções de refeição saudáveis, práticas e do dia a dia no Brasil, cuja soma fique perto de 700 kcal.
Para cada uma, dê as porções em gramas ou medidas caseiras, o total de calorias e uma frase de por que ela
equilibra o dia. Seja encorajador.
Responda em texto simples, sem markdown e sem asteriscos, com linhas curtas e alguns emojis."""
        assertEquals(semEvitar, Gemini.textoSugestao(alvo, Objetivo.PERDER, "proteínas 30 g"))
        val novo = Gemini.textoSugestao(alvo, Objetivo.PERDER, "proteínas 30 g", listOf("bebida alcoólica", "Pão \"de\" queijo"))
        assertTrue(novo.contains("A pessoa tirou da alimentação: bebida alcoólica; Pão 'de' queijo. Não sugira nada disso"))
        assertTrue(novo.contains("nelas.\nA pessoa tirou"))
    }

    @Test
    fun outroHabitoNuncaEliminaRefeicaoGrupoSalOuAgua() {
        assertEquals(Bloqueio.REFEICAO, Jornada.bloqueioDeEliminar("jantar"))
        assertEquals(Bloqueio.REFEICAO, Jornada.bloqueioDeEliminar("Pular o café da manhã"))
        assertEquals(Bloqueio.REFEICAO, Jornada.bloqueioDeEliminar("lanche da tarde"))
        assertNull(Jornada.bloqueioDeEliminar("comer depois do jantar"))
        assertNull(Jornada.bloqueioDeEliminar("lanche de rua"))
        assertEquals(Bloqueio.GRUPO, Jornada.bloqueioDeEliminar("Pão"))
        assertEquals(Bloqueio.GRUPO, Jornada.bloqueioDeEliminar("sem arroz"))
        assertEquals(Bloqueio.GRUPO, Jornada.bloqueioDeEliminar("Frutas"))
        assertEquals(Bloqueio.GRUPO, Jornada.bloqueioDeEliminar("glúten"))
        assertEquals(Bloqueio.GRUPO, Jornada.bloqueioDeEliminar("leite"))
        assertNull(Jornada.bloqueioDeEliminar("pão de queijo"))
        assertEquals(Bloqueio.SAL, Jornada.bloqueioDeEliminar("sal"))
        assertEquals(Bloqueio.SAL, Jornada.bloqueioDeEliminar("Sal grosso"))
        assertNull(Jornada.bloqueioDeEliminar("Bolacha água e sal"))
        assertNull(Jornada.bloqueioDeEliminar("salgadinho"))
        assertEquals(Bloqueio.AGUA, Jornada.bloqueioDeEliminar("água"))
        assertEquals(Bloqueio.AGUA, Jornada.bloqueioDeEliminar("Água com gás"))
        assertNull(Jornada.bloqueioDeEliminar("água de coco"))
        assertNull(Jornada.bloqueioDeEliminar("Água tônica"))
        assertNull(Jornada.bloqueioDeEliminar("chocolate"))
        assertNull(Jornada.bloqueioDeEliminar(""))
    }

    @Test
    fun outroHabitoBarraOCorteEscritoDoJeitoComum() {
        listOf(
            "arroz e feijão", "cortar o pão", "tirar o arroz", "parar de comer pão", "evitar arroz", "nada de pão",
            "não comer arroz", "todo tipo de pão", "qualquer fruta", "carboidratos em geral", "leite e derivados",
        ).forEach { assertEquals(it, Bloqueio.GRUPO, Jornada.bloqueioDeEliminar(it)) }
        listOf("cortar o sal", "tirar o sal", "usar sal").forEach { assertEquals(it, Bloqueio.SAL, Jornada.bloqueioDeEliminar(it)) }
        assertEquals(Bloqueio.AGUA, Jornada.bloqueioDeEliminar("cortar a água"))
        listOf("deixar de jantar", "ficar sem jantar", "o jantar todo dia", "lanche da manhã").forEach {
            assertEquals(it, Bloqueio.REFEICAO, Jornada.bloqueioDeEliminar(it))
        }
        listOf(
            "pão de queijo", "comer depois do jantar", "lanche de rua", "Bolacha água e sal", "água de coco",
            "zero açúcar", "chocolate", "parar de tomar refri", "nada de doce",
        ).forEach { assertNull(it, Jornada.bloqueioDeEliminar(it)) }
    }

    @Test
    fun primeiraParadaNoModoSeguroFicaComOMedico() {
        val kg = { v: Double -> "%.1f".format(java.util.Locale.forLanguageTag("pt-BR"), v) }
        assertEquals(
            "📍 Primeira parada: perder de 5% a 10% do peso de hoje, chegando entre 90,0 e 95,0 kg. Ela já traz " +
                "boa parte do benefício para a saúde (diretriz AHA/ACC/TOS, 2013).",
            Jornada.textoPrimeiraParada(100.0, 85.0, Objetivo.PERDER, seguro = false, kg = kg),
        )
        // Com o sim na saúde (na gravidez, por exemplo), no lugar da parada, a meta fica com o médico.
        assertEquals(
            "Com a sua resposta de saúde, combine a meta de peso com o seu médico.",
            Jornada.textoPrimeiraParada(100.0, 85.0, Objetivo.PERDER, seguro = true, kg = kg),
        )
        // Onde a parada não aparece, a linha do médico também não.
        assertNull(Jornada.textoPrimeiraParada(100.0, 92.0, Objetivo.PERDER, seguro = true, kg = kg))
        assertNull(Jornada.textoPrimeiraParada(100.0, 85.0, Objetivo.MANTER, seguro = true, kg = kg))
    }

    @Test
    fun primeiraParadaQuandoAMetaEstaLonge() {
        val p = Jornada.primeiraParada(100.0, 85.0, Objetivo.PERDER)!!
        assertEquals(95.0, p.first, 0.001)
        assertEquals(90.0, p.second, 0.001)
        assertNull(Jornada.primeiraParada(100.0, 90.0, Objetivo.PERDER))
        assertNull(Jornada.primeiraParada(100.0, 92.0, Objetivo.PERDER))
        assertNull(Jornada.primeiraParada(100.0, 85.0, Objetivo.MANTER))
        assertNull(Jornada.primeiraParada(0.0, 85.0, Objetivo.PERDER))
        assertNull(Jornada.primeiraParada(100.0, 0.0, Objetivo.PERDER))
    }

    @Test
    fun avisoDeImcBaixoNaMetaSemTravar() {
        // Com uma casa, para o lado do aviso: o IMC para baixo e o peso mínimo para cima.
        val a = Jornada.avisoImc(55.0, 175.0, idade = 36)!!
        assertEquals(17.9, a.imc, 0.001)
        assertEquals(18.5, a.minimo, 0.0)
        assertEquals(56.7, a.pesoMinimoKg, 0.001)
        assertNull(Jornada.avisoImc(60.0, 175.0, idade = 36))
        val idoso = Jornada.avisoImc(65.0, 175.0, idade = 60)!!
        assertEquals(22.0, idoso.minimo, 0.0)
        assertEquals(67.4, idoso.pesoMinimoKg, 0.001)
        // 54,7 kg em 1,72 m dá IMC 18,49: a tela não pode mostrar "18,5, abaixo de 18,5" nem um mínimo que ainda avisa.
        val quase = Jornada.avisoImc(54.7, 172.0, idade = 36)!!
        assertEquals(18.4, quase.imc, 0.001)
        assertEquals(54.8, quase.pesoMinimoKg, 0.001)
        assertNull(Jornada.avisoImc(54.8, 172.0, idade = 36))
        assertNull(Jornada.avisoImc(65.0, 175.0, idade = 59))
        assertNull(Jornada.avisoImc(60.0, 0.0, idade = 30))
        assertNull(Jornada.avisoImc(0.0, 175.0, idade = 30))
    }

    @Test
    fun avisoDoJejumAcimaDe24Horas() {
        assertNull(avisoDoJejum(16.0))
        assertNull(avisoDoJejum(24.0))
        assertEquals("Jejum acima de 24 h, só com acompanhamento médico.", avisoDoJejum(25.0))
        assertEquals("Jejum acima de 24 h, só com acompanhamento médico.", avisoDoJejum(72.0))
        // Acima de 72 h o Salvar não aceita: o aviso diz o máximo.
        assertEquals("O máximo é 72 h. Jejum acima de 24 h, só com acompanhamento médico.", avisoDoJejum(73.0))
        assertNull(avisoDoJejum(null))
    }

    @Test
    fun cartaoSemVermelhoESemFalhou() {
        val dias = progresso(periodo("2026-11-02", "2026-11-04", comCoca = setOf("2026-11-03")), hoje = "2026-11-05").atual.dias
        val simbolos = dias.map { Jornada.simboloDoDia(it) }
        assertEquals(listOf("✅", "🔸", "✅", "⚪", "·", "·", "·"), simbolos)
        assertEquals("teve bebida com açúcar", Jornada.rotuloDoDia(Habito.BEBIDA_ACUCAR, EstadoDia.DESLIZE))
        // A água do copo e os exercícios não contam: o texto diz "nas refeições".
        assertEquals("nada lançado nas refeições", Jornada.rotuloDoDia(Habito.BEBIDA_ACUCAR, EstadoDia.SEM_DADO))
        // O "·" é o dia que ainda não chegou: a legenda separa por vírgula e explica o ponto.
        assertEquals(
            "✅ sem bebida com açúcar, 🔸 teve, ⚪ nada lançado nas refeições, · ainda não chegou. Toque num dia para corrigir.",
            Jornada.legendaDaSemana(Habito.BEBIDA_ACUCAR),
        )
        assertEquals(listOf("S", "Q", "D"), listOf("2026-11-02", "2026-11-04", "2026-11-08").map { Jornada.letraDoDia(it) })

        // Todos os textos do cartão e da montagem, em todos os momentos: nada de "falhou" nem de ❌.
        val j = montada()
        val seguroReduzir = j.copy(seguro = true, escolhas = j.escolhas + (Habito.BEBIDA_ACUCAR to Escolha.REDUZIR))
        val semCoca = periodo("2026-11-02", "2026-11-15")
        val progressos = listOf(
            progresso(semCoca, hoje = "2026-11-16"),
            progresso(periodo("2026-11-02", "2026-11-16", comCoca = setOf("2026-11-09", "2026-11-10", "2026-11-16")), hoje = "2026-11-16"),
            progresso(periodo("2026-11-02", "2026-11-03", comCoca = setOf("2026-11-02", "2026-11-03")), hoje = "2026-11-03"),
            progresso(periodo("2026-11-02", "2026-11-02"), hoje = "2026-11-09"),
            progresso(emptyList(), hoje = "2026-11-02", toques = mapOf("2026-11-02" to EstadoDia.DESLIZE)),
            progresso(comSuco("2026-11-02", 300.0), hoje = "2026-11-02", seguro = true, reduzir = true),
        )
        val dosProgressos = progressos.flatMap { p ->
            listOf(Jornada.textoHoje(p, seguro = false), Jornada.textoHoje(p, seguro = true)) +
                listOfNotNull(p.ultimaCompleta?.let { Jornada.textoSemanaPassada(it, Habito.BEBIDA_ACUCAR) })
        }
        val vencida = Jornada.comVitoria(j, Habito.BEBIDA_ACUCAR, "2026-11-15")
        val daMontagem = listOf(JornadaSalva(), j, vencida, j.copy(seguro = true)).flatMap { antes ->
            listOf(false, true).map { seguro ->
                Jornada.textoDaEtapaNaMontagem(antes, Jornada.montar(antes, seguro, antes.escolhas, emptyList(), "2026-11-20"))
            }
        }
        val dosHabitos = Habito.entries.flatMap { h ->
            listOf(false, true).flatMap { reduzir ->
                val p = Jornada.progresso(
                    h, "2026-11-02", "2026-11-16", periodo("2026-11-02", "2026-11-16"),
                    mapOf("2026-11-03" to EstadoDia.DESLIZE, "2026-11-16" to EstadoDia.DESLIZE), seguro = false, reduzir = reduzir,
                )
                listOfNotNull(
                    Jornada.textoHoje(p, seguro = false), Jornada.textoDaSemana(p),
                    p.ultimaCompleta?.let { Jornada.textoSemanaPassada(it, h, reduzir) },
                )
            }
        } + Habito.entries.mapNotNull { Jornada.botoesDeHoje(it) }.flatMap { listOf(it.first, it.second) }
        val semCigarro = Jornada.escolhasIniciais(false)
        val falta = listOfNotNull(
            Jornada.faltaResponder(null, semCigarro),
            Jornada.faltaResponder(null, semCigarro + (Habito.CIGARRO to Escolha.ELIMINAR)),
            Jornada.faltaResponder(false, semCigarro),
        )
        val dosDias = EstadoDia.entries.flatMap { e ->
            Habito.entries.flatMap { h -> listOf(Jornada.rotuloDoDia(h, e), Jornada.rotuloDoDia(h, e, reduzir = true)) }
        }
        val legendas = Habito.entries.flatMap { h -> listOf(Jornada.legendaDaSemana(h), Jornada.legendaDaSemana(h, reduzir = true)) }
        val textos = Habito.entries.flatMap { listOf(it.titulo, it.oQueConta, it.motivo, it.teto, it.fonte, it.troca) } +
            Bloqueio.entries.map { it.explicacao } +
            listOf(
                Jornada.PERGUNTA_SAUDE, Jornada.TEXTO_MODO_SEGURO, Jornada.TEXTO_MODO_SEGURO_CARTAO,
                Jornada.TEXTO_RESPOSTA_SAUDE, Jornada.TEXTO_SUS, Jornada.TEXTO_PESO_CIGARRO, Jornada.TEXTO_LALLY,
                Jornada.TEXTO_TUDO_VENCIDO, Jornada.TEXTO_VER_SEMANA_PASSADA, Jornada.TEXTO_PRIMEIRA_PARADA_SEGURO,
                Jornada.TEXTO_GORDURA_TRANS, Jornada.textoMeta(j),
                Jornada.textoMeta(j.copy(seguro = true)),
                Jornada.textoMeta(seguroReduzir),
            ) +
            Jornada.conferirMantidos(
                vencida.copy(escolhas = vencida.escolhas + Habito.entries.associateWith { Escolha.JA_NAO_FACO }),
                "2026-11-16", periodo("2026-11-02", "2026-11-16"),
            ).map { Jornada.textoConferencia(it) } +
            dosProgressos + dosHabitos + daMontagem + falta + dosDias + legendas
        textos.forEach { t -> assertFalse(t, t.contains("falh", ignoreCase = true) || t.contains("❌")) }
    }

    @Test
    fun preferenciasDaJornadaIdaEVolta() {
        val e = Jornada.escolhasIniciais(false) + (Habito.CIGARRO to Escolha.NAO_E_MEU_CASO)
        assertEquals(e, Jornada.escolhasDeTexto(Jornada.escolhasParaTexto(e)))
        val o = listOf(OutroHabito("Pão \"francês\"", Escolha.REDUZIR), OutroHabito("Pipoca", Escolha.ELIMINAR))
        assertEquals(o, Jornada.outrosDeTexto(Jornada.outrosParaTexto(o)))
        val v = listOf(Vencida(Habito.BEBIDA_ACUCAR, "2026-11-15"))
        assertEquals(v, Jornada.vencidasDeTexto(Jornada.vencidasParaTexto(v)))
        val t = listOf(Toque("2026-11-03", Habito.BEBIDA_ACUCAR, EstadoDia.NA_META), Toque("2026-11-04", Habito.BEBIDA_ACUCAR, EstadoDia.DESLIZE))
        assertEquals(t, Jornada.toquesDeTexto(Jornada.toquesParaTexto(t)))
        // Texto vazio, quebrado ou com id que o app não conhece não derruba nada.
        assertTrue(Jornada.escolhasDeTexto(null).isEmpty())
        assertTrue(Jornada.toquesDeTexto("{quebrado").isEmpty())
        assertEquals(
            mapOf(Habito.DOCES to Escolha.REDUZIR),
            Jornada.escolhasDeTexto("""{"doces":"reduzir","habito_novo":"eliminar","alcool":"talvez"}"""),
        )
        assertEquals(
            listOf(Toque("2026-11-03", Habito.BEBIDA_ACUCAR, EstadoDia.DESLIZE)),
            Jornada.toquesDeTexto(
                """[{"dia":"2026-11-03","habito":"bebida_acucar","estado":"deslize"},
                    {"dia":"2026-11-04","habito":"bebida_acucar","estado":"sem_dado"},
                    {"dia":"2026-11-05","habito":"xyz","estado":"na_meta"}]"""
            ),
        )
    }

    @Test
    fun textosDoCartao() {
        val j = montada()
        assertEquals("Meta: nenhum dia com bebida com açúcar. Um deslize por semana é perdoado.", Jornada.textoMeta(j))
        assertEquals("Meta: nenhum dia com bebida com açúcar.", Jornada.textoMeta(j.copy(seguro = true)))
        val reduzir = j.copy(seguro = true, escolhas = j.escolhas + (Habito.BEBIDA_ACUCAR to Escolha.REDUZIR))
        assertEquals("Meta: reduzir. ${Habito.BEBIDA_ACUCAR.teto}", Jornada.textoMeta(reduzir))
        assertEquals(1, Jornada.numeroDaEtapa(j))
        assertEquals(1, Jornada.numeroDaEtapa(Jornada.comVitoria(j, Habito.BEBIDA_ACUCAR, "2026-11-15")))

        val r = periodo("2026-11-02", "2026-11-15", comCoca = setOf("2026-11-09", "2026-11-10", "2026-11-16"))
        val p = progresso(r + lancado("2026-11-16", comCoca = true), hoje = "2026-11-16")
        assertEquals("Semana passada: 2 dias com bebida com açúcar; a contagem recomeça.", Jornada.textoSemanaPassada(p.ultimaCompleta!!, Habito.BEBIDA_ACUCAR))
        assertEquals("Hoje: teve bebida com açúcar 🔸. Um deslize por semana é perdoado.", Jornada.textoHoje(p, seguro = false))
        assertEquals("Hoje: teve bebida com açúcar 🔸", Jornada.textoHoje(p, seguro = true))
        val boa = progresso(periodo("2026-11-02", "2026-11-09"), hoje = "2026-11-09")
        assertEquals("Semana passada: boa.", Jornada.textoSemanaPassada(boa.ultimaCompleta!!, Habito.BEBIDA_ACUCAR))
        assertEquals("Hoje, até agora: sem bebida com açúcar ✅", Jornada.textoHoje(boa, seguro = false))
        val vazia = progresso(periodo("2026-11-02", "2026-11-02"), hoje = "2026-11-09")
        assertEquals("Semana passada: 1 dia lançado; ela não conta nem atrapalha.", Jornada.textoSemanaPassada(vazia.ultimaCompleta!!, Habito.BEBIDA_ACUCAR))
        assertEquals("Hoje: ainda nada lançado nas refeições ⚪", Jornada.textoHoje(vazia, seguro = false))
        val tocado = progresso(emptyList(), hoje = "2026-11-02", toques = mapOf("2026-11-02" to EstadoDia.NA_META))
        assertEquals("Hoje: sem bebida com açúcar ✅ (corrigido por você)", Jornada.textoHoje(tocado, seguro = false))
        val doisHoje = progresso(periodo("2026-11-02", "2026-11-03", comCoca = setOf("2026-11-02", "2026-11-03")), hoje = "2026-11-03")
        assertEquals("Hoje: teve bebida com açúcar 🔸. A próxima semana é uma nova chance.", Jornada.textoHoje(doisHoje, seguro = false))

    }

    @Test
    fun textoDoFimDaMontagem() {
        val nova = montada()
        val texto = Jornada.textoDaEtapaNaMontagem(JornadaSalva(), nova)
        assertTrue(texto, texto.startsWith("Hoje começa a etapa \"Bebida com açúcar\". Você vence cada etapa com 2 semanas boas seguidas"))
        assertTrue(texto, texto.endsWith("A ordem das etapas: 1. Bebida com açúcar; 2. Embutidos e carne processada; 3. Bebida alcoólica; 4. Água; 5. Proteína."))
        val seguro = Jornada.montar(JornadaSalva(ligada = true), true, Jornada.escolhasIniciais(true), emptyList(), "2026-11-02")
        assertTrue(Jornada.textoDaEtapaNaMontagem(JornadaSalva(), seguro).startsWith("Hoje começa a etapa \"Bebida com açúcar\". No modo seguro, você passa de etapa quando quiser."))
        val mesma = Jornada.montar(nova, false, nova.escolhas, emptyList(), "2026-11-10")
        assertTrue(Jornada.textoDaEtapaNaMontagem(nova, mesma).startsWith("A etapa em curso, \"Bebida com açúcar\", continua de onde está."))
        val vencida = Jornada.comVitoria(nova, Habito.BEBIDA_ACUCAR, "2026-11-15")
        val espera = Jornada.textoDaEtapaNaMontagem(vencida, Jornada.montar(vencida, false, vencida.escolhas, emptyList(), "2026-11-20"))
        assertTrue(espera, espera.startsWith("A etapa \"Bebida com açúcar\" já foi vencida: no Diário, toque em \"Começar a próxima\"."))
        assertTrue(espera, "1. Bebida com açúcar (vencida);" in espera)
        val tudoFeito = Habito.entries.filter { it.grupo != GrupoHabito.REDUZIR }.associateWith { h ->
            if (h.grupo == GrupoHabito.OBRIGATORIO) Escolha.JA_NAO_FACO else Escolha.NAO_E_MEU_CASO
        }
        val nada = Jornada.montar(JornadaSalva(ligada = true), false, tudoFeito, emptyList(), "2026-11-02")
        assertEquals("Nada a trabalhar: o que você escolheu já está nos mantidos.", Jornada.textoDaEtapaNaMontagem(JornadaSalva(), nada))
        assertTrue(Jornada.continuaAEtapa(montada(), Habito.BEBIDA_ACUCAR))
        assertFalse(Jornada.continuaAEtapa(JornadaSalva(), Habito.BEBIDA_ACUCAR))
        assertFalse(Jornada.continuaAEtapa(montada(), null))
        assertTrue(Jornada.jaVencida(vencida, Habito.BEBIDA_ACUCAR))
        assertFalse(Jornada.jaVencida(montada(), Habito.BEBIDA_ACUCAR))
        assertFalse(Jornada.jaVencida(vencida, null))
    }

    @Test
    fun perguntaDeSaudeTemOsCasosEMandaSeguirOMedico() {
        val p = Busca.normalizar(Jornada.PERGUNTA_SAUDE)
        listOf(
            "rins", "coracao", "figado", "insulina", "gravidez", "transtorno alimentar",
            // O remédio que pode baixar demais o açúcar também pode dar hipoglicemia, como a insulina;
            // a amamentação vai com a gravidez.
            "remedio para diabetes que pode baixar demais o acucar", "glibenclamida", "gliclazida", "amamentacao",
        ).forEach { assertTrue(it, it in p) }
        // Uma pergunta só, com os casos em lista.
        assertEquals(1, Jornada.PERGUNTA_SAUDE.count { it == '?' })
        // Quem usa esse remédio também trata a hipoglicemia com açúcar, sem contar como deslize.
        assertTrue(Habito.BEBIDA_ACUCAR.motivo.contains("insulina ou remédio que pode baixar demais o açúcar"))
        // O teto do álcool (só no modo seguro, em Reduzir) diz nada para os casos de álcool zero.
        val teto = Busca.normalizar(Habito.ALCOOL.teto)
        listOf("gravidez", "amamentacao", "figado", "insulina", "remedio que pode baixar demais o acucar", "nada")
            .forEach { assertTrue(it, it in teto) }
        // Na gravidez, nem com o médico: não há quantidade segura. E nada de "nunca 5 numa ocasião"
        // junto de "2 por semana", que não fecha.
        assertTrue(teto.contains("na gravidez: nada, porque nao ha quantidade segura"))
        assertFalse(teto.contains("5 ou mais"))
        // A cerveja sem álcool pode ter até 0,5% de álcool: na gravidez, nem ela.
        assertTrue(Busca.normalizar(Habito.ALCOOL.troca).contains("fora da gravidez, cerveja sem alcool"))
        assertTrue(Jornada.TEXTO_MODO_SEGURO.contains("Siga o seu médico"))
        assertTrue(Jornada.TEXTO_MODO_SEGURO_CARTAO.contains("Siga o seu médico"))
    }

    @Test
    fun gorduraTransSoComoAvisoComANormaEmVigor() {
        // Só um aviso, sem botões e sem etapa: o proibido é o óleo parcialmente hidrogenado, a
        // principal fonte dela. A RDC 632/2022 substituiu a RDC 332/2019.
        val t = Busca.normalizar(Jornada.TEXTO_GORDURA_TRANS)
        listOf(
            "gordura trans", "oleo parcialmente hidrogenado", "principal fonte",
            "proibido nos alimentos no brasil desde 2023", "anvisa, rdc 632/2022",
        ).forEach { assertTrue(it, it in t) }
        assertFalse(t.contains("332/2019"))
    }

    @Test
    fun idsDosHabitosNuncaMudam() {
        assertEquals(
            listOf(
                "bebida_acucar", "embutidos", "alcool", "cigarro", "agua", "proteina", "cafe_cha_adocado", "suco_100", "doces",
                "ultraprocessados", "delivery", "fritura", "carne_vermelha", "beliscar", "depois_jantar", "refri_zero",
                "energetico_cafeina",
            ),
            Habito.entries.map { it.id },
        )
        assertEquals(listOf("eliminar", "reduzir", "ja_nao_faco", "incluir", "nao_e_meu_caso"), Escolha.entries.map { it.id })
        assertEquals(listOf("na_meta", "deslize", "sem_dado"), EstadoDia.entries.map { it.id })
    }

    private fun sugerirCom(envio: (String, String, Map<String, String>) -> Resposta): String {
        val original = Gemini.enviar
        Gemini.enviar = envio
        return try {
            runBlocking { Gemini.sugerirRefeicao("chave-do-teste", AlvoRefeicao("almoço", 700), Objetivo.PERDER, "nada") }
        } catch (e: ErroParaMostrar) {
            "erro: ${e.message}"
        } finally {
            Gemini.enviar = original
        }
    }

    @Test
    fun falhaDeConexaoSempreMostraOMotivo() {
        val semEndereco = sugerirCom { _, _, _ -> throw UnknownHostException("generativelanguage.googleapis.com") }
        assertTrue(semEndereco, semEndereco.startsWith("erro: Não consegui conectar para falar com o Gemini."))
        assertTrue(semEndereco, semEndereco.endsWith("(UnknownHostException: generativelanguage.googleapis.com)"))
        val falha = sugerirCom { _, _, _ -> throw SSLException("certificado recusado") }
        assertTrue(falha, falha.contains("A conexão falhou") && falha.contains("SSLException: certificado recusado"))
    }

    @Test
    fun cancelarNaoGastaOsModelosSeguintes() {
        val original = Gemini.enviar
        var pedidos = 0
        try {
            runBlocking {
                lateinit var pedido: Job
                Gemini.enviar = { _, _, _ ->
                    pedidos++
                    pedido.cancel()
                    Resposta(429, "{}")
                }
                pedido = launch(start = CoroutineStart.LAZY) {
                    Gemini.sugerirRefeicao("chave-do-teste", AlvoRefeicao("almoço", 700), Objetivo.PERDER, "nada")
                }
                pedido.join()
            }
        } finally {
            Gemini.enviar = original
        }
        assertEquals(1, pedidos)
    }

    @Test
    fun modeloQueDemoraDaLugarAoProximo() {
        var pedidos = 0
        val resposta = sugerirCom { _, _, _ ->
            if (++pedidos == 1) throw SocketTimeoutException("timeout")
            Resposta(200, """{"candidates":[{"content":{"parts":[{"text":"Arroz e feijão"}]}}]}""")
        }
        assertEquals("Arroz e feijão", resposta)
        assertEquals(2, pedidos)

        pedidos = 0
        val semResposta = sugerirCom { _, _, _ -> pedidos++; throw SocketTimeoutException("timeout") }
        assertTrue(semResposta, semResposta.startsWith("erro: O Gemini não respondeu agora (demora no "))
        assertEquals(2, pedidos)

        // Um modelo sem cota e os seguintes lentos: a resposta é a da cota.
        pedidos = 0
        val semCota = sugerirCom { _, _, _ ->
            if (++pedidos == 1) Resposta(429, """{"error":{"details":[{"retryDelay":"31s"}]}}""")
            else throw SocketTimeoutException("timeout")
        }
        assertTrue(semCota, semCota.contains("cota") && semCota.contains("31 segundos"))
        assertEquals(3, pedidos)
    }

    @Test
    fun tempoEstouradoAoConectarNaoContaComoModeloLento() {
        val conexao = object : HttpURLConnection(URL("https://exemplo.invalid")) {
            override fun connect(): Unit = throw SocketTimeoutException("failed to connect after 15000ms")
            override fun disconnect() {}
            override fun usingProxy() = false
        }
        val erro = assertThrows(ConnectException::class.java) { conectar(conexao) }
        assertTrue(erro.message.orEmpty().contains("failed to connect after 15000ms"))
    }

    @Test
    fun buscasDoDiaADiaAchamOAlimentoCerto() {
        fun primeiro(termo: String) = Busca.buscar(taco, termo).firstOrNull()?.nome
        listOf(
            "arroz branco" to "Arroz, tipo 1, cozido",
            "açúcar branco" to "Açúcar, refinado",
            "queijo branco" to "Queijo, minas, frescal",
            "café preto" to "Café, infusão 10%",
            "cafezinho" to "Café, infusão 10%",
            "café sem açúcar" to "Café, infusão 10%",
            "coca" to "Refrigerante, tipo cola",
            "coca cola" to "Refrigerante, tipo cola",
            "goiaba" to "Goiaba, vermelha, com casca, crua",
            "castanha do pará" to "Castanha-do-Brasil, crua",
            "bife" to "Carne, bovina, patinho, sem gordura, grelhado",
            "bife de fígado" to "Carne, bovina, fígado, grelhado",
            "bife de frango" to "Frango, peito, sem pele, grelhado",
            "filé de frango" to "Frango, peito, sem pele, grelhado",
            "filé mignon" to "Carne, bovina, filé mingnon, sem gordura, grelhado",
            "leite de soja" to "Soja, extrato solúvel, natural, fluido",
            "mandioquinha" to "Batata, baroa, cozida",
            "nozes" to "Noz, crua",
            "suco de laranja" to "Laranja, pêra, suco",
        ).forEach { (termo, nome) -> assertEquals(termo, nome, primeiro(termo)) }
        listOf("strogonoff", "kibe", "contrafilé", "carne de porco", "bolacha recheada", "vagens", "amendoins",
            "hambúrgueres", "quindins", "papaya", "maizena", "molho de soja", "ervilha em lata", "isotônico")
            .forEach { assertNotNull(it, primeiro(it)) }
        assertTrue(primeiro("bolacha recheada")!!.contains("recheado"))
        // A TACO não tem refrigerante zero: melhor não achar do que mostrar o com açúcar.
        assertNull(primeiro("coca zero"))
    }

    @Test
    fun doceNoPluralOuZeroLactoseNaoViraZeroDeAcucar() {
        fun meu(nome: String, carb: Double) = Alimento(nome, 300.0, 5.0, carb, 10.0, origem = ORIGEM_MEU)
        listOf("Doce de leite zero lactose", "Cookies de baunilha", "Bombons sortidos", "Iogurte sabor morango")
            .forEach { assertNull(it, Acucar.por100(meu(it, 50.0))) }
        assertEquals(0.0, Acucar.por100(meu("Refrigerante zero", 0.0))!!, 0.001)
        assertEquals(0.0, Acucar.por100(meu("Bolo diet", 30.0))!!, 0.001)
    }

    // --- A balança, a semana e os exercícios ---

    private val hojeDaBalanca = LocalDate.of(2026, 12, 31)
    private fun atras(n: Int) = hojeDaBalanca.minusDays(n.toLong()).toString()

    private val prato = Alimento("Prato", 100.0, 10.0, 10.0, 2.0, origem = ORIGEM_MEU)

    /** Um dia com café, almoço e jantar somando [kcal]. */
    private fun comido(dia: String, kcal: Double) =
        listOf(Refeicao.CAFE, Refeicao.ALMOCO, Refeicao.JANTAR).map { Registro(0, dia, it, prato, kcal / 3) }

    private fun diasComidos(kcal: Double, quantos: Int = 21) = (1..quantos).flatMap { comido(atras(it), kcal) }

    /** 2 pesagens na 1ª e 2 na 3ª das últimas 3 semanas. */
    private fun pesagens(antes: Double, agora: Double) =
        listOf(atras(20) to antes, atras(15) to antes, atras(5) to agora, atras(0) to agora)

    @Test
    fun oAjusteDaBalancaEntraNaMetaSemPassarDoMinimo() {
        assertEquals(2063, Calculos.metaKcal(homem.copy(ajusteKcal = -100), 2026))
        assertEquals(2663, Calculos.metaKcal(homem.copy(objetivo = Objetivo.GANHAR, ajusteKcal = 100), 2026))
        assertEquals(2363, Calculos.metaKcal(homem.copy(objetivo = Objetivo.MANTER, ajusteKcal = -100), 2026))
        val pequena = homem.copy(
            sexo = Sexo.FEMININO, pesoKg = 50.0, alturaCm = 150.0, atividade = Atividade.SEDENTARIO,
            fase = Fase.DRASTICA, ajusteKcal = -100,
        )
        assertEquals(1200, Calculos.metaKcal(pequena, 2026))
        assertEquals(1800, Calculos.metaKcal(homem.copy(metaManualKcal = 1800, ajusteKcal = -100), 2026))
        assertNull(avisoDaMetaManual(1500, Sexo.MASCULINO))
        assertTrue(avisoDaMetaManual(1400, Sexo.MASCULINO)!!.contains("1.500"))
        assertTrue(avisoDaMetaManual(1150, Sexo.FEMININO)!!.contains("1.200"))
        assertNull(avisoDaMetaManual(null, Sexo.FEMININO))
    }

    @Test
    fun pesoPelaMediaDeSeteDias() {
        val pesos = listOf(atras(10) to 82.0, atras(4) to 81.0, atras(0) to 80.0)
        assertEquals(80.5, Balanca.media(pesos, hojeDaBalanca)!!, 0.001)
        assertEquals(82.0, Balanca.media(pesos, hojeDaBalanca.minusDays(7))!!, 0.001)
        assertNull(Balanca.media(pesos, hojeDaBalanca.minusDays(20)))
        assertEquals(listOf(82.0, 81.5, 80.5), Balanca.tendencia(pesos))
        assertTrue(Balanca.ehOMaisRecente(emptyList(), atras(3)))
        assertTrue(Balanca.ehOMaisRecente(pesos, atras(0)))
        assertFalse(Balanca.ehOMaisRecente(pesos, atras(1)))
    }

    @Test
    fun chegarNaMetaESubirEmManter() {
        assertEquals(3.0, Balanca.falta(Objetivo.PERDER, 75.0, 72.0)!!, 0.001)
        assertEquals(5.0, Balanca.falta(Objetivo.GANHAR, 75.0, 80.0)!!, 0.001)
        assertNull(Balanca.falta(Objetivo.MANTER, 75.0, 72.0))
        val desceu = listOf(atras(40) to 74.0, atras(3) to 72.2, atras(1) to 71.6)
        assertEquals(71.9, Balanca.chegouNaMeta(Objetivo.PERDER, 72.0, desceu, hojeDaBalanca)!!, 0.001)
        // Começou já abaixo da meta: não é ter chegado.
        assertNull(Balanca.chegouNaMeta(Objetivo.PERDER, 72.0, listOf(atras(1) to 71.0), hojeDaBalanca))
        val subiu = listOf(atras(40) to 76.0, atras(1) to 80.5)
        assertNotNull(Balanca.chegouNaMeta(Objetivo.GANHAR, 80.0, subiu, hojeDaBalanca))
        assertNull(Balanca.chegouNaMeta(Objetivo.MANTER, 72.0, desceu, hojeDaBalanca))
        assertEquals(2.0, Balanca.subiuEmManter(Objetivo.MANTER, 72.0, listOf(atras(1) to 74.0), hojeDaBalanca)!!, 0.001)
        assertNull(Balanca.subiuEmManter(Objetivo.MANTER, 72.0, listOf(atras(1) to 73.9), hojeDaBalanca))
    }

    @Test
    fun semanaDosSeteDiasAteOntemSoComDiaDeVerdade() {
        val registros = comido(atras(8), 3000.0) + comido(atras(3), 2150.0) + comido(atras(2), 2150.0) +
            comido(atras(0), 500.0) +
            // Só o café: não entra. Um almoço grande (mais de 60% da meta): entra.
            listOf(Registro(0, atras(4), Refeicao.CAFE, prato, 300.0)) +
            listOf(Registro(0, atras(5), Refeicao.ALMOCO, prato, 1400.0))
        val pesos = listOf(atras(10) to 81.0, atras(2) to 80.0)
        val s = semana(registros, mapOf(atras(2) to 2000), 2163, pesos, hojeDaBalanca)
        assertEquals(listOf(atras(5), atras(3), atras(2)), s.dias.map { it.dia })
        // No dia com a meta 2.000, 2.150 passa da faixa; no dia com a de hoje, cabe.
        assertEquals(1, s.diasNaFaixa)
        assertEquals(1900.0, s.mediaKcal!!, 0.001)
        assertEquals(-1.0, s.mudancaDoPeso!!, 0.001)
    }

    @Test
    fun balancaParadaPedeAjusteDeCemComOToque() {
        fun conferir(p: Perfil, antes: Double, agora: Double, registros: List<Registro>) =
            conferirNaBalanca(p, pesagens(antes, agora), registros, emptyMap(), hojeDaBalanca)
        val parado = conferir(homem, 80.0, 80.0, diasComidos(2150.0))!!
        assertEquals(SinalDaBalanca.PARADO, parado.tipo)
        assertEquals(-100, parado.ajusteKcal)
        val fora = conferir(homem, 80.0, 80.0, diasComidos(2400.0))!!
        assertEquals(SinalDaBalanca.PARADO, fora.tipo)
        assertEquals(Consumo.ACIMA, fora.consumo)
        assertEquals(0, fora.ajusteKcal)
        val rapido = conferir(homem, 80.0, 78.0, diasComidos(2150.0))!!
        assertEquals(SinalDaBalanca.RAPIDO_DEMAIS, rapido.tipo)
        assertEquals(100, rapido.ajusteKcal)
        assertNull(conferir(homem, 80.0, 79.2, diasComidos(2150.0)))
        assertEquals(0, conferir(homem.copy(fase = Fase.DRASTICA), 80.0, 80.0, diasComidos(1750.0))!!.ajusteKcal)
        assertEquals(0, conferir(homem.copy(metaManualKcal = 2000), 80.0, 80.0, diasComidos(2000.0))!!.ajusteKcal)
        val ganhar = homem.copy(objetivo = Objetivo.GANHAR, fase = Fase.DRASTICA)
        assertEquals(100, conferir(ganhar, 80.0, 80.0, diasComidos(2950.0))!!.ajusteKcal)
        assertEquals(-100, conferir(ganhar, 80.0, 81.0, diasComidos(2950.0))!!.ajusteKcal)
        assertNull(conferir(ganhar, 80.0, 80.5, diasComidos(2950.0)))
        assertNull(conferir(homem.copy(objetivo = Objetivo.MANTER), 80.0, 80.0, diasComidos(2350.0)))
        // Respondido há menos de 3 semanas, ou com pouco diário ou pouca pesagem: espera.
        assertNull(conferir(homem.copy(balancaVista = atras(20)), 80.0, 80.0, diasComidos(2150.0)))
        assertNotNull(conferir(homem.copy(balancaVista = atras(21)), 80.0, 80.0, diasComidos(2150.0)))
        assertNull(conferir(homem, 80.0, 80.0, diasComidos(2150.0, quantos = 14)))
        assertNull(conferirNaBalanca(homem, pesagens(80.0, 80.0).drop(1), diasComidos(2150.0), emptyMap(), hojeDaBalanca))
    }

    @Test
    fun balancaOlhaOsDoisLadosDaFaixaEOSentidoDoPeso() {
        fun conferir(p: Perfil, antes: Double, agora: Double, kcal: Double) =
            conferirNaBalanca(p, pesagens(antes, agora), diasComidos(kcal), emptyMap(), hojeDaBalanca)
        // Muito abaixo da faixa com o peso parado: não manda comer menos ainda.
        val pouco = conferir(homem, 80.0, 80.0, 1500.0)!!
        assertEquals(SinalDaBalanca.PARADO, pouco.tipo)
        assertEquals(Consumo.ABAIXO, pouco.consumo)
        assertEquals(0, pouco.ajusteKcal)
        // O peso subiu emagrecendo: é outro aviso, não "parado".
        val subiu = conferir(homem, 80.0, 81.0, 2150.0)!!
        assertEquals(SinalDaBalanca.CONTRARIO, subiu.tipo)
        assertEquals(-100, subiu.ajusteKcal)
        assertEquals(Consumo.ACIMA, conferir(homem, 80.0, 81.0, 2500.0)!!.consumo)
        val caiu = conferir(homem.copy(objetivo = Objetivo.GANHAR), 80.0, 79.0, 2550.0)!!
        assertEquals(SinalDaBalanca.CONTRARIO, caiu.tipo)
        assertEquals(100, caiu.ajusteKcal)
        // Os textos dizem o que o peso fez e para onde foi o comido.
        fun texto(a: AvisoDaBalanca, p: Perfil = homem) = textoDaBalanca(a, p) { "%.1f".format(it) }
        assertTrue(texto(subiu).first.contains("subiu"))
        assertTrue(texto(caiu, homem.copy(objetivo = Objetivo.GANHAR)).first.contains("caiu"))
        assertTrue(texto(pouco).second.contains("abaixo da faixa"))
        assertTrue(texto(pouco).second.contains("anotando tudo"))
        assertTrue(texto(conferir(homem, 80.0, 80.0, 2400.0)!!).second.contains("ficar dentro dela"))
    }

    @Test
    fun balancaNaoPedeApertoDepoisDeChegarNaMeta() {
        val pesos = listOf(atras(40) to 74.0) + pesagens(71.8, 71.8)
        assertNull(conferirNaBalanca(homem, pesos, diasComidos(2150.0), emptyMap(), hojeDaBalanca))
        // Meta que não combina com o objetivo (sem nunca ter estado do outro lado) não cala a balança.
        val ganhar = homem.copy(objetivo = Objetivo.GANHAR)
        assertNotNull(conferirNaBalanca(ganhar, pesagens(80.0, 80.0), diasComidos(2950.0), emptyMap(), hojeDaBalanca))
    }

    @Test
    fun oAjusteDizQuantoAMetaMudaDeVerdade() {
        val perto = homem.copy(fase = Fase.IDEAL, alturaCm = 165.0, pesoKg = 57.7)
        assertEquals(1571, Calculos.metaKcal(perto, 2026))
        val aviso = conferirNaBalanca(perto, pesagens(80.0, 80.0), diasComidos(1571.0), emptyMap(), hojeDaBalanca)!!
        assertEquals(-71, aviso.ajusteKcal)
        // Quase no mínimo seguro: sem botão para mexer 16 kcal.
        val noPiso = perto.copy(pesoKg = 53.7)
        assertEquals(1516, Calculos.metaKcal(noPiso, 2026))
        assertEquals(0, conferirNaBalanca(noPiso, pesagens(80.0, 80.0), diasComidos(1516.0), emptyMap(), hojeDaBalanca)!!.ajusteKcal)
    }

    @Test
    fun aMetaDoPesoComparaComUmaCasa() {
        assertEquals(0.0, Balanca.falta(Objetivo.PERDER, 72.7, 72.7f.toDouble())!!, 0.0)
        assertEquals(0.0, Balanca.falta(Objetivo.PERDER, 79.03, 79.0)!!, 0.0)
        assertEquals(0.0, Balanca.falta(Objetivo.GANHAR, 80.1f.toDouble(), 80.1)!!, 0.0)
    }

    @Test
    fun metaAtingidaSoDepoisDeEstarDoOutroLado() {
        fun texto(objetivo: Objetivo, peso: Double, meta: Double, pesos: List<Double>) =
            Balanca.textoDaMeta(objetivo, peso, meta, pesos.mapIndexed { i, p -> atras(pesos.size - i) to p }) { "%.1f".format(it) }
        assertTrue(texto(Objetivo.PERDER, 71.8, 72.0, listOf(75.0, 71.8)).contains("atingida"))
        // Emagrecer com a meta acima do peso de sempre: a meta é que está errada.
        assertTrue(texto(Objetivo.PERDER, 55.0, 65.0, listOf(55.0)).contains("não combina"))
        assertTrue(texto(Objetivo.PERDER, 75.0, 72.0, listOf(75.0)).startsWith("Faltam"))
        assertEquals("Você está na meta.", texto(Objetivo.PERDER, 65.0, 65.0, listOf(65.0)))
        assertTrue(texto(Objetivo.MANTER, 74.0, 72.0, listOf(74.0)).contains("acima da meta"))
    }

    @Test
    fun naFase3OCheckInMandaVoltarEOCartaoNaoRepete() {
        val p = homem.copy(fase = Fase.DRASTICA, inicioFase = atras(7), inicioFase3 = atras(14))
        assertEquals(14L, diasDemaisNaFase3(p.copy(fase3Adiada = atras(0)), hojeDaBalanca))
        val c = CheckIn.conselho(Sensacao.EQUILIBRIO, Fase.DRASTICA, diasNaFase3 = 14)
        assertEquals(listOf(Fase.IDEAL, Fase.DRASTICA), c.fases)
        assertTrue(c.recomendacao.contains("Fase 2"))
        // Com o check-in pendente, o cartão da Fase 3 não repete o mesmo aviso.
        val pesos = listOf(atras(1) to 80.0)
        assertNull(avisoDoPeso(p, pesos, emptyList(), emptyMap(), hojeDaBalanca))
        assertEquals(
            AvisoDoPeso.MuitoTempoNaFase3(14),
            avisoDoPeso(p.copy(inicioFase = atras(3)), pesos, emptyList(), emptyMap(), hojeDaBalanca),
        )
        // Perdendo rápido demais, o check-in não oferece avançar.
        val rapido = CheckIn.conselho(Sensacao.ENERGIA_ALTA, Fase.IDEAL, mudandoRapido = true)
        assertEquals(listOf(Fase.IDEAL), rapido.fases)
        assertEquals(listOf(Fase.ADAPTACAO), CheckIn.conselho(Sensacao.FOME_FRAQUEZA, Fase.ADAPTACAO, mudandoRapido = true).fases)
    }

    @Test
    fun treinoDeAcademiaContaComoForcaECordaSoPulando() {
        assertEquals(true to 0, Treino.classificar("Tríceps na corda", 40))
        assertEquals(true to 0, Treino.classificar("Leg press e cadeira extensora", 40))
        assertEquals(true to 0, Treino.classificar("Remada curvada e rosca direta", 40))
        assertEquals(false to 40, Treino.classificar("Pular corda", 20))
        assertEquals(false to 0, Treino.classificar("Exercício de correção postural", 30))
        assertEquals(false to 30, Treino.classificar("Trote leve", 30))
        assertEquals(false to 45, Treino.classificar("Beach tennis", 45))
        assertEquals(false to 60, Treino.classificar("Corri no parque", 30))
    }

    @Test
    fun fase3PorDuasSemanasPedeParaVoltar() {
        val hoje = atras(0)
        assertEquals(hoje, inicioDaFase3(Fase.IDEAL, null, Fase.DRASTICA, hoje))
        assertEquals(atras(30), inicioDaFase3(Fase.DRASTICA, atras(30), Fase.DRASTICA, hoje))
        assertEquals(hoje, inicioDaFase3(Fase.DRASTICA, null, Fase.DRASTICA, hoje))
        assertNull(inicioDaFase3(Fase.DRASTICA, atras(30), Fase.IDEAL, hoje))
        val p = homem.copy(fase = Fase.DRASTICA, inicioFase3 = atras(14))
        assertEquals(14L, fase3Demais(p, hojeDaBalanca))
        assertNull(fase3Demais(p.copy(inicioFase3 = atras(13)), hojeDaBalanca))
        assertNull(fase3Demais(p.copy(fase3Adiada = atras(2)), hojeDaBalanca))
        assertEquals(14L, fase3Demais(p.copy(fase3Adiada = atras(3)), hojeDaBalanca))
        assertNull(fase3Demais(p.copy(metaManualKcal = 1600), hojeDaBalanca))
        assertNull(fase3Demais(p.copy(objetivo = Objetivo.MANTER), hojeDaBalanca))
    }

    @Test
    fun umAvisoDoPesoPorVezOMaisImportante() {
        val p = homem.copy(fase = Fase.DRASTICA, inicioFase3 = atras(20))
        val pesos = listOf(atras(40) to 74.0, atras(1) to 71.5)
        fun aviso(q: Perfil) = avisoDoPeso(q, pesos, emptyList(), emptyMap(), hojeDaBalanca)
        assertTrue(aviso(p) is AvisoDoPeso.ChegouNaMeta)
        assertEquals(AvisoDoPeso.MuitoTempoNaFase3(20), aviso(p.copy(metaAdiada = atras(13))))
        assertTrue(aviso(p.copy(metaAdiada = atras(14))) is AvisoDoPeso.ChegouNaMeta)
    }

    @Test
    fun salvarOPerfilGuardaOsPrazos() {
        val hoje = atras(0)
        val primeiro = aoSalvarPerfil(Perfil(), homem, hoje)
        assertEquals(hoje, primeiro.inicioFase)
        assertNull(primeiro.balancaVista)
        val antigo = homem.copy(inicioFase = atras(30), ajusteKcal = -100)
        val naFase3 = aoSalvarPerfil(antigo, antigo.copy(fase = Fase.DRASTICA), hoje)
        assertEquals(hoje, naFase3.inicioFase3)
        assertEquals(hoje, naFase3.balancaVista)
        assertEquals(-100, naFase3.ajusteKcal)
        val depois = naFase3.copy(inicioFase = atras(20), inicioFase3 = atras(20), balancaVista = atras(20))
        val mesma = aoSalvarPerfil(depois, depois.copy(pesoKg = 79.0), hoje)
        assertEquals(atras(20), mesma.inicioFase)
        assertEquals(atras(20), mesma.inicioFase3)
        val manter = aoSalvarPerfil(depois, depois.copy(objetivo = Objetivo.MANTER), hoje)
        assertEquals(0, manter.ajusteKcal)
        assertEquals(hoje, manter.inicioFase3)
        assertEquals(hoje, aoSalvarPerfil(depois, depois.copy(metaManualKcal = 1600), hoje).inicioFase3)
        val ficou = aoResponderCheckIn(depois, Fase.DRASTICA, hoje)
        assertEquals(hoje, ficou.inicioFase)
        assertEquals(atras(20), ficou.inicioFase3)
        assertEquals(atras(20), ficou.balancaVista)
        val voltou = aoResponderCheckIn(depois, Fase.IDEAL, hoje)
        assertNull(voltou.inicioFase3)
        assertEquals(hoje, voltou.balancaVista)
    }

    @Test
    fun metaDaSemanaDeForcaEAerobico() {
        assertEquals(true to 0, Treino.classificar("Musculação", 60))
        assertEquals(false to 40, Treino.classificar("Caminhada leve", 40))
        assertEquals(false to 60, Treino.classificar("Corrida na esteira", 30))
        assertEquals(false to 60, Treino.classificar("Natação de costas", 30))
        assertEquals(true to 30, Treino.classificar("Musculação e caminhada", 60))
        assertEquals(true to 0, Treino.classificar("Academia: peito e tríceps", 50))
        assertEquals(false to 0, Treino.classificar("Alongamento", 20))
        fun treino(dia: Int, descricao: String, minutos: Int) = Exercicio(0, atras(dia), descricao, minutos, 0)
        val m = movimentoDaSemana(
            listOf(
                treino(0, "Musculação", 60), treino(0, "Flexões e agachamento", 15), treino(2, "Academia", 50),
                treino(3, "Caminhada", 40), treino(4, "Corrida", 30), treino(6, "Bicicleta", 50), treino(7, "Futebol", 90),
            ),
            hojeDaBalanca,
        )
        assertEquals(Movimento(2, 150), m)
        assertTrue(m.cumprido)
    }

    private fun nomes(vararg n: String) = n.map { item(it, 100.0, 10.0) }

    private fun confere(f: (Alimento) -> Boolean, sim: List<Alimento>, nao: List<Alimento>) {
        sim.forEach { assertTrue(it.nome, f(it)) }
        nao.forEach { assertFalse(it.nome, f(it)) }
    }

    @Test
    fun cadaHabitoEAchadoPeloNome() {
        confere(
            Jornada::ehEmbutido,
            nomes(
                "Salsicha", "Linguiça, porco, frita", "Presunto, sem capa de gordura", "Peito de peru", "Pizza de calabresa",
                "Pizza sabor calabresa", "Feijoada", "Virado à paulista", "Feijão tropeiro mineiro", "Lombo canadense",
                "Pão com mortadela", "Salsicha de frango",
            ),
            nomes("Pimenta calabresa", "Hambúrguer de soja", "Linguiça vegetal", "Pão sem bacon", "Salgadinho sabor bacon", "Peito de frango"),
        )
        confere(
            Jornada::ehBebidaAlcoolica,
            nomes("Cerveja, pilsen 2", "Cana, aguardente 1", "Vinho tinto", "Caipirinha", "Gin tônica", "Batida de coco com cachaça"),
            nomes("Cerveja sem álcool", "Carne ao vinho", "Batida de açaí", "Suco de uva", "Refrigerante, tipo guaraná"),
        )
        confere(
            Jornada::ehDoce,
            nomes("Chocolate, ao leite", "Bolo, pronto, chocolate", "Biscoito, doce, recheado com morango", "Doce, de leite, cremoso", "Goiaba, doce, cascão", "Sorvete de creme", "Paçoca, amendoim", "Torta de limão"),
            nomes("Caqui, chocolate, cru", "Bolo de carne", "Torta de frango", "Batata doce cozida", "Corvina de água doce", "Iogurte sabor chocolate", "Leite com chocolate", "Biscoito, polvilho doce", "Chá, erva-doce, infusão 5%", "Whey sabor chocolate"),
        )
        confere(
            Jornada::ehUltraprocessado,
            nomes("Macarrão, instantâneo", "Salgadinho de queijo", "Lasanha congelada", "Hambúrguer Seara", "Nuggets de frango", "Batata, frita, tipo chips, industrializada"),
            nomes("Lasanha, massa fresca, cozida", "Hambúrguer, bovino, grelhado", "Pão, trigo, francês"),
        )
        confere(
            Jornada::ehDelivery,
            nomes("Big Mac", "X-Salada", "Cachorro quente", "Pizza delivery", "Whopper do Burger King", "McChicken"),
            nomes("Arroz com feijão", "Marmita de frango", "Frango xadrez"),
        )
        confere(
            Jornada::ehFritura,
            nomes("Pastel, de carne, frito", "Coxinha de frango, frita", "Batata, inglesa, frita", "Frango à passarinho", "Bife à milanesa", "Batata palha"),
            nomes("Pastel, de carne, cru", "Pastel de nata", "Ovo frito", "Linguiça, porco, frita", "Frango, assado", "Batata frita na air fryer"),
        )
        confere(
            Jornada::ehCarneVermelha,
            nomes("Carne, bovina, patinho, sem gordura, grelhado", "Porco, pernil, assado", "Macarrão, molho bolognesa", "Feijoada", "Hambúrguer com bacon", "X-burger"),
            nomes("Frango, peito, grelhado", "Linguiça, porco, grelhada", "Lombo canadense", "Geléia, mocotó, natural", "Carne de soja", "Caldo de carne, tablete", "Leite, de vaca, integral"),
        )
        confere(
            Jornada::ehCafeOuChaAdocado,
            listOf(item("Café com açúcar", 40.0, 9.0), item("Café com leite adoçado", 60.0, 9.0), item("Capuccino, pó", 417.0, 74.0, origem = ORIGEM_TACO), item("Chá mate", 30.0, 7.5, origem = ORIGEM_TACO), item("Café", 20.0, 4.0, acucar = 4.0)),
            listOf(item("Café, infusão 10%", 9.0, 1.5), item("Café, pó, torrado", 419.0, 65.0), item("Café com leite", 40.0, 3.5), item("Chá pronto de limão", 30.0, 7.5), item("Café sem açúcar", 4.0, 0.5), item("Bala de café", 380.0, 80.0)),
        )
        confere(
            Jornada::ehSuco100,
            listOf(item("Laranja, pêra, suco", 33.0, 7.6), item("Suco de uva integral", 60.0, 14.0)),
            listOf(item("Suco de caixinha de uva", 55.0, 13.0, acucar = 12.0), item("Limão, galego, suco", 22.0, 7.3), item("Suco de tomate", 17.0, 4.0), item("Suco zero", 5.0, 1.0)),
        )
        confere(
            Jornada::ehRefriZeroOuAdocante,
            nomes("Coca-Cola Zero", "Guaraná diet", "Refrigerante light", "Adoçante líquido", "Sucralose"),
            nomes("Refrigerante, tipo cola", "Guaraná em pó", "Iogurte light"),
        )
    }

    @Test
    fun cafeinaPeloTipoDeBebida() {
        assertEquals(80.0, Jornada.cafeinaMg(item("Energético", 45.0, 11.0), 250.0), 0.5)
        assertEquals(80.0, Jornada.cafeinaMg(item("Café, infusão 10%", 9.0, 1.5), 200.0), 0.5)
        assertEquals(65.0, Jornada.cafeinaMg(item("Café expresso", 9.0, 1.5), 50.0), 0.5)
        assertEquals(0.0, Jornada.cafeinaMg(item("Café descafeinado", 2.0, 0.0), 200.0), 0.0)
        assertEquals(0.0, Jornada.cafeinaMg(item("Café, pó, torrado", 419.0, 65.0), 10.0), 0.0)
        assertEquals(35.0, Jornada.cafeinaMg(item("Coca-Cola", 42.0, 10.6), 350.0), 0.5)
    }

    private fun dia(d: String, vararg itens: Pair<Alimento, Double>) =
        itens.map { Registro(0, d, Refeicao.ALMOCO, it.first, it.second) }

    @Test
    fun aguaEProteinaContamContraAMeta() {
        val prato = dia("2026-11-02", item("Frango grelhado", 160.0, 0.0, prot = 30.0) to 200.0)
        assertEquals(EstadoDia.SEM_DADO, Jornada.estadoPeloDiario(Habito.AGUA, emptyList(), metaAguaMl = 2500))
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(Habito.AGUA, emptyList(), aguaMl = 2500, metaAguaMl = 2500))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.AGUA, emptyList(), aguaMl = 2000, metaAguaMl = 2500))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.AGUA, prato, metaAguaMl = 2500))
        // O refrigerante do dia aumenta a meta, como no quadro da água.
        val comCoca = prato + dia("2026-11-02", coca to 350.0)
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.AGUA, comCoca, aguaMl = 2500, metaAguaMl = 2500))
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(Habito.PROTEINA, prato, protMinima = 60.0))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.PROTEINA, prato, protMinima = 90.0))
        assertEquals(EstadoDia.SEM_DADO, Jornada.estadoPeloDiario(Habito.PROTEINA, emptyList(), protMinima = 90.0))
        // Na etapa da água, a meta de cada semana é o mesmo: 5 dias batendo a meta.
        val agua = (2..8).associate { "2026-11-%02d".format(it) to if (it <= 6) 2500 else 500 }
        val p = Jornada.progresso(
            Habito.AGUA, "2026-11-02", "2026-11-09", emptyList(), emptyMap(), seguro = false,
            medidas = MedidasDoDia(aguaMl = agua, metaAguaMl = 2500),
        )
        assertEquals(EstadoSemana.BOA, p.ultimaCompleta!!.estado)
        assertEquals("Hoje: ainda nada marcado ⚪", Jornada.textoHoje(p, seguro = false))
        val menos = Jornada.progresso(
            Habito.AGUA, "2026-11-02", "2026-11-09", emptyList(), emptyMap(), seguro = false,
            medidas = MedidasDoDia(aguaMl = agua + ("2026-11-06" to 100) + ("2026-11-09" to 500), metaAguaMl = 2500),
        )
        assertEquals(EstadoSemana.RUIM, menos.ultimaCompleta!!.estado)
        assertEquals("Semana passada: 4 dias na meta; a contagem recomeça.", Jornada.textoSemanaPassada(menos.ultimaCompleta!!, Habito.AGUA))
        assertEquals("Hoje, até agora: abaixo da meta de água ⏳", Jornada.textoHoje(menos, seguro = false))
    }

    @Test
    fun tetosPorSemanaContamDiasOuTotal() {
        val fritura = item("Pastel frito", 300.0, 30.0)
        val r = dia("2026-11-02", fritura to 100.0) + dia("2026-11-03", tabela[0] to 100.0) +
            dia("2026-11-04", tabela[0] to 100.0) + dia("2026-11-05", tabela[0] to 100.0) + dia("2026-11-06", tabela[0] to 100.0)
        val p = Jornada.progresso(Habito.FRITURA, "2026-11-02", "2026-11-09", r, emptyMap(), seguro = false, reduzir = true)
        assertEquals(EstadoSemana.BOA, p.ultimaCompleta!!.estado)
        val duas = Jornada.progresso(
            Habito.FRITURA, "2026-11-02", "2026-11-09", r + dia("2026-11-05", fritura to 100.0), emptyMap(), seguro = false, reduzir = true,
        )
        assertEquals(EstadoSemana.RUIM, duas.ultimaCompleta!!.estado)
        assertEquals("Semana passada: 2 dias com fritura, o teto é 1; a contagem recomeça.", Jornada.textoSemanaPassada(duas.ultimaCompleta!!, Habito.FRITURA, reduzir = true))
        assertEquals("Nesta semana: 0 de até 1 dia com fritura.", Jornada.textoDaSemana(duas))
        // Carne vermelha por gramas; o marcado à mão sem comida lançada conta uma porção.
        val bife = item("Carne, bovina, patinho, grelhado", 200.0, 0.0, prot = 35.0)
        val semana = dia("2026-11-02", bife to 200.0) + dia("2026-11-03", bife to 200.0) + (4..6).flatMap { dia("2026-11-0$it", tabela[0] to 100.0) }
        val carne = Jornada.progresso(Habito.CARNE_VERMELHA, "2026-11-02", "2026-11-09", semana, emptyMap(), seguro = false, reduzir = true)
        assertEquals(EstadoSemana.BOA, carne.ultimaCompleta!!.estado)
        val maisUm = Jornada.progresso(
            Habito.CARNE_VERMELHA, "2026-11-02", "2026-11-09", semana, mapOf("2026-11-05" to EstadoDia.DESLIZE, "2026-11-06" to EstadoDia.DESLIZE),
            seguro = false, reduzir = true,
        )
        assertEquals(EstadoSemana.RUIM, maisUm.ultimaCompleta!!.estado)
        assertEquals("Semana passada: 600 g, o teto é 500 g; a contagem recomeça.", Jornada.textoSemanaPassada(maisUm.ultimaCompleta!!, Habito.CARNE_VERMELHA, reduzir = true))
        // Álcool em doses.
        val cerveja = item("Cerveja, pilsen", 41.0, 3.3)
        assertEquals(2.0, Jornada.quantidadeDoDia(Habito.ALCOOL, dia("2026-11-02", cerveja to 700.0)), 0.001)
        assertEquals(1.0, Jornada.quantidadeDoDia(Habito.ALCOOL, dia("2026-11-02", item("Vinho tinto", 85.0, 2.6) to 150.0)), 0.001)
    }

    @Test
    fun tetosPorDiaEmReduzir() {
        val cafe = item("Café com açúcar", 24.0, 6.0, acucar = 6.0)
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(Habito.CAFE_CHA_ADOCADO, dia("2026-11-02", cafe to 50.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.CAFE_CHA_ADOCADO, dia("2026-11-02", cafe to 200.0), reduzir = true))
        val suco = item("Suco de laranja natural", 45.0, 10.0)
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(Habito.SUCO_100, dia("2026-11-02", suco to 150.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.SUCO_100, dia("2026-11-02", suco to 200.0), reduzir = true))
        val energetico = item("Energético", 45.0, 11.0)
        assertEquals(EstadoDia.NA_META, Jornada.estadoPeloDiario(Habito.ENERGETICO_CAFEINA, dia("2026-11-02", energetico to 1000.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.ENERGETICO_CAFEINA, dia("2026-11-02", energetico to 1500.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, Jornada.estadoPeloDiario(Habito.ENERGETICO_CAFEINA, dia("2026-11-02", energetico to 250.0)))
        assertEquals(EstadoDia.SEM_DADO, Jornada.estadoPeloDiario(Habito.CIGARRO, dia("2026-11-02", cafe to 50.0)))
    }

    @Test
    fun mantidosContinuamSendoConferidos() {
        val j = montada(montada().escolhas + mapOf(Habito.DOCES to Escolha.REDUZIR, Habito.CIGARRO to Escolha.ELIMINAR))
        val vencida = Jornada.comVitoria(j, Habito.BEBIDA_ACUCAR, "2026-11-15")
            .let { it.copy(escolhas = it.escolhas + (Habito.ALCOOL to Escolha.JA_NAO_FACO)) }
        val r = periodo("2026-11-10", "2026-11-16", comCoca = setOf("2026-11-12", "2026-11-13"))
        val c = Jornada.conferirMantidos(vencida, "2026-11-16", r)
        assertEquals(listOf(Habito.BEBIDA_ACUCAR, Habito.ALCOOL), c.map { it.habito })
        assertEquals("🔸 Bebida com açúcar: 2 dias", Jornada.textoConferencia(c[0]))
        assertEquals("✅ Bebida alcoólica: nenhum dia", Jornada.textoConferencia(c[1]))
        assertEquals("Mantidos: 🔸 Bebida com açúcar (2 dias) · ✅ Bebida alcoólica", Jornada.linhaDosMantidos(c))
        // A água abaixo da meta de hoje ainda não conta.
        val comAgua = vencida.copy(vencidas = vencida.vencidas + Vencida(Habito.AGUA, "2026-11-15"))
        val agua = Jornada.conferirMantidos(
            comAgua, "2026-11-16", r,
            MedidasDoDia(aguaMl = (10..16).associate { "2026-11-$it" to if (it == 16) 100 else 3000 }, metaAguaMl = 2500),
        ).first { it.habito == Habito.AGUA }
        assertEquals("✅ Água: 6 de 6 dias na meta", Jornada.textoConferencia(agua))
        val cigarro = comAgua.copy(vencidas = comAgua.vencidas + Vencida(Habito.CIGARRO, "2026-11-15"))
        assertEquals(
            "⚪ Cigarro: sem resposta, toque para marcar",
            Jornada.textoConferencia(Jornada.conferirMantidos(cigarro, "2026-11-16", r).first { it.habito == Habito.CIGARRO }),
        )
        assertTrue(Jornada.conferirMantidos(montada(), "2026-11-16", r).isEmpty())
    }

    // --- Açúcar lançado à parte e outros casos achados na revisão da jornada ---

    private fun refeicao(dia: String, r: Refeicao, vararg itens: Pair<Alimento, Double>) =
        itens.map { Registro(0, dia, r, it.first, it.second) }

    private fun doDia(h: Habito, r: List<Registro>, reduzir: Boolean = false, seguro: Boolean = false) =
        Jornada.estadoPeloDiario(h, r, reduzir, seguro = seguro)

    @Test
    fun oAcucarLancadoAParteContaNaBebidaDaRefeicao() {
        val cafe = daTaco("Café, infusão 10%")
        val acucar = daTaco("Açúcar, refinado")
        val mel = daTaco("Mel, de abelha")
        val mate = daTaco("Chá, mate, infusão 5%")
        val laranja = daTaco("Laranja, pêra, suco")
        val adocado = Habito.CAFE_CHA_ADOCADO
        val d = "2026-11-02"
        fun manha(vararg i: Pair<Alimento, Double>) = refeicao(d, Refeicao.CAFE, *i)
        // Café puro com o açúcar à parte: adoçado, em eliminar e acima de 5 g por xícara em reduzir.
        assertEquals(EstadoDia.DESLIZE, doDia(adocado, manha(cafe to 200.0, acucar to 20.0)))
        assertEquals(EstadoDia.DESLIZE, doDia(adocado, manha(cafe to 200.0, acucar to 20.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, doDia(adocado, manha(cafe to 200.0, acucar to 4.0)))
        assertEquals(EstadoDia.NA_META, doDia(adocado, manha(cafe to 200.0, acucar to 4.0), reduzir = true))
        assertEquals(
            EstadoDia.NA_META,
            doDia(adocado, manha(cafe to 50.0, cafe to 60.0, acucar to 8.0), reduzir = true),
        )
        // O mel adoça o chá; no café da manhã, o mel sem a bebida no nome costuma ser do pão.
        assertEquals(EstadoDia.DESLIZE, doDia(adocado, manha(mate to 200.0, mel to 15.0)))
        assertEquals(EstadoDia.NA_META, doDia(adocado, manha(cafe to 200.0, mel to 15.0)))
        // Em outra refeição, o açúcar não é do café.
        val separados = manha(cafe to 200.0) + refeicao(d, Refeicao.LANCHES, acucar to 20.0)
        assertEquals(EstadoDia.NA_META, doDia(adocado, separados))
        // O nome que diz a bebida também adoça, sem contar duas vezes.
        val doCafe = item("Açúcar do café", 387.0, 99.0, acucar = 99.0)
        assertEquals(EstadoDia.NA_META, doDia(adocado, manha(cafe to 50.0, cafe to 50.0, doCafe to 8.0), reduzir = true))
        assertEquals(EstadoDia.DESLIZE, doDia(adocado, manha(cafe to 50.0, doCafe to 8.0), reduzir = true))

        // Suco com açúcar à parte vira bebida com açúcar e deixa de ser suco 100%.
        val sucoAdocado = manha(laranja to 150.0, acucar to 10.0)
        assertEquals(EstadoDia.DESLIZE, doDia(Habito.BEBIDA_ACUCAR, sucoAdocado))
        assertEquals(EstadoDia.NA_META, doDia(Habito.BEBIDA_ACUCAR, sucoAdocado, reduzir = true))
        assertEquals(
            EstadoDia.DESLIZE,
            doDia(Habito.BEBIDA_ACUCAR, manha(laranja to 300.0, acucar to 10.0), reduzir = true),
        )
        assertEquals(EstadoDia.NA_META, doDia(Habito.SUCO_100, sucoAdocado))
        assertEquals(EstadoDia.DESLIZE, doDia(Habito.BEBIDA_ACUCAR, manha(daTaco("Limão, galego, suco") to 100.0, acucar to 10.0)))
        // Com café e suco na mesma refeição, o açúcar vai para o café.
        val osDois = manha(cafe to 100.0, laranja to 200.0, acucar to 10.0)
        assertEquals(EstadoDia.NA_META, doDia(Habito.BEBIDA_ACUCAR, osDois))
        assertEquals(EstadoDia.DESLIZE, doDia(adocado, osDois))
        // O açúcar que o nome diz ser do suco vai para o suco.
        val doSuco = item("Açúcar no suco", 387.0, 99.0, acucar = 99.0)
        assertEquals(EstadoDia.NA_META, doDia(Habito.SUCO_100, manha(cafe to 100.0, laranja to 200.0, doSuco to 10.0)))
    }

    @Test
    fun naIaOZeroDeAcucarEZeroMesmo() {
        // A IA sempre traz o açúcar livre: 0 é sem açúcar, mesmo com o carboidrato do leite.
        listOf("Cappuccino", "Café com leite desnatado", "Café com leite de aveia", "Latte").forEach { nome ->
            val a = item(nome, 35.0, 6.0)
            assertFalse(nome, Jornada.ehCafeOuChaAdocado(a))
        }
        assertFalse(Jornada.bebidaComAcucar(item("Bebida de soja sem sabor", 40.0, 6.0)))
        // Sem o açúcar informado (a TACO), o carboidrato continua contando.
        assertTrue(Jornada.ehCafeOuChaAdocado(item("Capuccino, pó", 417.0, 74.0, origem = ORIGEM_TACO)))
    }

    @Test
    fun registrarMaisUmDiaNaMetaNuncaPioraASemana() {
        val regra = Jornada.regra(Habito.AGUA, Escolha.INCLUIR)
        val ordem = mapOf(EstadoSemana.RUIM to 0, EstadoSemana.SEM_DADO to 1, EstadoSemana.BOA to 2)
        fun semana(e: List<EstadoDia>) = Jornada.avaliarSemana(
            e.mapIndexed { i, x -> DiaDaEtapa("2026-11-0${i + 2}", x, x, false, false) }, completa = true, regra = regra,
        )
        val estados = listOf(EstadoDia.SEM_DADO, EstadoDia.NA_META, EstadoDia.DESLIZE)
        var todas = listOf(emptyList<EstadoDia>())
        repeat(7) { todas = todas.flatMap { s -> estados.map { s + it } } }
        todas.forEach { s ->
            s.indices.filter { s[it] == EstadoDia.SEM_DADO }.forEach { i ->
                val depois = s.toMutableList().also { it[i] = EstadoDia.NA_META }
                assertTrue("$s -> $depois", ordem.getValue(semana(depois)) >= ordem.getValue(semana(s)))
            }
        }
        // A semana que não conta diz quantos dias ficaram na meta, e não quantos foram lançados.
        val agua = (2..5).associate { "2026-11-0$it" to if (it == 5) 100 else 3000 }
        val p = Jornada.progresso(
            Habito.AGUA, "2026-11-02", "2026-11-09", emptyList(), emptyMap(), seguro = false,
            medidas = MedidasDoDia(aguaMl = agua, metaAguaMl = 2500),
        )
        assertEquals(EstadoSemana.SEM_DADO, p.ultimaCompleta!!.estado)
        assertEquals("Semana passada: 3 dias na meta; ela não conta nem atrapalha.", Jornada.textoSemanaPassada(p.ultimaCompleta!!, Habito.AGUA))
    }

    @Test
    fun noModoSeguroAguaEProteinaVencidasNaoSaoCobradas() {
        var j = montada()
        listOf(Habito.BEBIDA_ACUCAR, Habito.EMBUTIDOS, Habito.ALCOOL, Habito.AGUA, Habito.PROTEINA).forEach {
            j = Jornada.comVitoria(j.copy(etapa = it, aguardando = false), it, "2026-11-15")
        }
        val seguro = Jornada.montar(j, true, j.escolhas, j.outros, "2026-11-20")
        assertFalse(Habito.AGUA in Jornada.mantidos(seguro))
        assertFalse(Habito.PROTEINA in Jornada.mantidos(seguro))
        assertTrue(Habito.BEBIDA_ACUCAR in Jornada.mantidos(seguro))
        // A vitória continua gravada: com a resposta de volta, elas voltam.
        val de = Jornada.montar(seguro, false, seguro.escolhas, seguro.outros, "2026-11-25")
        assertTrue(Habito.AGUA in Jornada.mantidos(de))
    }

    @Test
    fun mudarASaudeRecomecaAMesmaEtapa() {
        val escolhas = Jornada.escolhasIniciais(true) +
            mapOf(Habito.CIGARRO to Escolha.NAO_E_MEU_CASO, Habito.DOCES to Escolha.REDUZIR)
        val base = Jornada.montar(JornadaSalva(ligada = true), true, escolhas, emptyList(), "2026-11-02")
        val doces = base.copy(
            etapa = Habito.DOCES,
            vencidas = listOf(Habito.BEBIDA_ACUCAR, Habito.EMBUTIDOS, Habito.ALCOOL)
                .map { Vencida(it, "2026-11-10", Escolha.REDUZIR) },
            toques = listOf(Toque("2026-11-03", Habito.DOCES, EstadoDia.DESLIZE)),
        )
        val semModoSeguro = Jornada.montar(doces, false, doces.escolhas, doces.outros, "2026-11-20")
        assertEquals(Habito.DOCES, semModoSeguro.etapa)
        assertEquals("2026-11-20", semModoSeguro.inicioEtapa)
        assertTrue(semModoSeguro.toques.isEmpty())
        assertTrue(
            Jornada.textoDaEtapaNaMontagem(doces, semModoSeguro)
                .startsWith("A etapa \"${Habito.DOCES.titulo}\" recomeça hoje, com a meta nova."),
        )
    }

    @Test
    fun aListaDaMontagemSegueAOrdemDoCartao() {
        var j = montada(montada().escolhas + (Habito.DOCES to Escolha.ELIMINAR))
        while (j.etapa != Habito.DOCES) {
            j = Jornada.comProximaEtapa(Jornada.comVitoria(j, j.etapa!!, "2026-11-15"), "2026-11-20")
        }
        val de = Jornada.montar(j, false, j.escolhas + (Habito.CIGARRO to Escolha.ELIMINAR), j.outros, "2026-11-21")
        assertEquals(Habito.DOCES, de.etapa)
        val ordem = Jornada.ordemDasEtapas(de)
        assertEquals(Jornada.totalDeEtapas(de), ordem.size)
        assertEquals(Jornada.numeroDaEtapa(de), ordem.indexOf(Habito.DOCES) + 1)
        assertTrue(Jornada.textoDaEtapaNaMontagem(j, de).endsWith("${ordem.size - 1}. Doces; ${ordem.size}. Cigarro."))
        // A vencida que saiu do plano continua contando.
        val semAlcool = Jornada.montar(de, false, de.escolhas + (Habito.ALCOOL to Escolha.JA_NAO_FACO), de.outros, "2026-11-22")
        assertEquals(Jornada.totalDeEtapas(semAlcool), Jornada.ordemDasEtapas(semAlcool).size)
    }

    @Test
    fun aMetaDeAguaEADoDia() {
        val p = Perfil(pesoKg = 79.0)
        val pesos = listOf("2026-11-01" to 78.0, "2026-11-10" to 79.0)
        val metas = Calculos.metasDeAgua(p, pesos, mapOf("2026-11-03" to 3000), "2026-11-02", "2026-11-11", "2026-11-11")
        assertEquals(2730, metas["2026-11-02"])
        assertEquals(3000, metas["2026-11-03"])
        assertEquals(2730, metas["2026-11-09"])
        assertEquals(2765, metas["2026-11-10"])
        assertEquals(2765, metas["2026-11-11"])
        // Antes da primeira pesagem, vale a primeira; hoje, a de agora, mesmo com anotação velha.
        assertEquals(2730, Calculos.metaAguaNoDia(p, pesos, "2026-10-20"))
        val hoje = Calculos.metasDeAgua(p, pesos, mapOf("2026-11-11" to 1000), "2026-11-11", "2026-11-11", "2026-11-11")
        assertEquals(2765, hoje["2026-11-11"])
        // Quem bebeu 2750 ml bateu a meta de cada dia, mesmo com a de hoje maior.
        val agua = (2..8).associate { "2026-11-0$it" to 2750 }
        val progresso = Jornada.progresso(
            Habito.AGUA, "2026-11-02", "2026-11-09", emptyList(), emptyMap(), seguro = false,
            medidas = MedidasDoDia(aguaMl = agua, metaAguaMl = 2765, metaAguaDoDia = metas),
        )
        assertEquals(EstadoSemana.BOA, progresso.ultimaCompleta!!.estado)
    }

    @Test
    fun hojeAbaixoDaMetaEAmpulhetaENaoDeslize() {
        val medidas = MedidasDoDia(aguaMl = mapOf("2026-11-03" to 250), metaAguaMl = 2500)
        val p = Jornada.progresso(
            Habito.AGUA, "2026-11-02", "2026-11-03", emptyList(), emptyMap(), seguro = false, medidas = medidas,
        )
        assertEquals("⏳", Jornada.simboloDoDia(p.atual.dias[1]))
        assertTrue("⏳ hoje ainda dá tempo" in Jornada.legendaDaSemana(Habito.AGUA))
        assertEquals("Hoje, até agora: abaixo da meta de água ⏳", Jornada.textoHoje(p, seguro = false))
        // Nos mantidos, o mesmo: hoje não conta, e sem outros dias aparece como em curso.
        val vencida = Jornada.comVitoria(montada().copy(etapa = Habito.AGUA), Habito.AGUA, "2026-11-01")
        val agua = Jornada.conferirMantidos(vencida, "2026-11-03", emptyList(), medidas).first { it.habito == Habito.AGUA }
        assertEquals("⏳ Água: hoje ainda dá tempo", Jornada.textoConferencia(agua))
        assertEquals("abaixo da meta de proteína", Jornada.rotuloDoDia(Habito.PROTEINA, EstadoDia.DESLIZE))
    }

    @Test
    fun aCervejaSemAlcoolPeloNomeDoRotulo() {
        confere(
            Jornada::ehBebidaAlcoolica,
            nomes("Cerveja Zero Carb", "Cerveja zero glúten", "Cerveja 10,0% álcool", "Pinga"),
            nomes("Cerveja Zero", "Cerveja Brahma 0,0", "Cerveja 0% álcool", "Cerveja Heineken 0.0", "Chopp zero álcool"),
        )
    }

    @Test
    fun cachorroQuenteEMistoSaoEmbutidos() {
        confere(
            Jornada::ehEmbutido,
            nomes("Cachorro-quente", "Hot dog", "Misto quente", "Salsichinha em lata", "Linguicinha frita"),
            nomes("Pão de hot dog", "Cachorro quente vegano", "Linguicinha de soja"),
        )
    }

    @Test
    fun bebidaProntaComNomeDeCasaContaComoBebida() {
        val beb = Jornada::bebidaComAcucar
        listOf(
            item("Chá gelado de pêssego", 28.0, 7.0, acucar = 7.0),
            item("Chá Matte Leão Natural", 26.0, 6.5, acucar = 6.0, origem = ORIGEM_OFF),
            item("Mate Leão pêssego", 30.0, 7.5, acucar = 7.0, origem = ORIGEM_OFF),
            item("Guaraná natural", 40.0, 10.0, acucar = 9.0),
            item("Milk shake de morango", 110.0, 17.0, acucar = 14.0),
            item("Milk shake de sorvete", 150.0, 20.0, acucar = 18.0),
            item("Del Valle uva", 50.0, 12.0, acucar = 12.0, origem = ORIGEM_OFF),
        ).forEach {
            assertTrue(it.nome, beb(it))
            assertFalse(it.nome, Jornada.ehCafeOuChaAdocado(it))
        }
        // O chá de casa e o café gelado continuam no hábito do café e chá.
        listOf(
            item("Chá mate caseiro com açúcar", 20.0, 5.0, acucar = 5.0),
            item("Café gelado com açúcar", 30.0, 7.0, acucar = 6.0),
        ).forEach {
            assertFalse(it.nome, beb(it))
            assertTrue(it.nome, Jornada.ehCafeOuChaAdocado(it))
        }
        assertFalse(beb(item("Milk shake de whey", 70.0, 5.0, acucar = 3.0)))
        assertFalse(beb(item("Tomate seco", 200.0, 30.0, acucar = 20.0)))
    }

    @Test
    fun quibeChurrascoELanchesContamComoCarne() {
        confere(
            Jornada::ehCarneVermelha,
            listOf(daTaco("Quibe, assado"), daTaco("Quibe, frito"), daTaco("Quibe, cru")) +
                nomes("Churrasco", "X-salada", "X-tudo", "Big Mac", "Churrasco com farofa e picanha"),
            nomes("Sal para churrasco", "Pão de alho de churrasco", "Quibe de abóbora", "X-frango", "Chicken burger"),
        )
        assertEquals(100.0, Jornada.gramasDeCarne(item("Hambúrguer com queijo e pão", 250.0, 25.0), 300.0), 0.001)
        assertEquals(50.0, Jornada.gramasDeCarne(item("Cheeseburger", 300.0, 30.0), 150.0), 0.001)
        assertEquals(100.0, Jornada.gramasDeCarne(daTaco("Quibe, assado"), 100.0), 0.001)
    }

    @Test
    fun docePeloQueENaoPelaPalavra() {
        confere(
            Jornada::ehDoce,
            nomes("Arroz doce", "Maria mole", "Brigadeiros", "Biscoitos recheados", "Toddy Cookies", "Wafer Nescau", "Trufa de rum") +
                daTaco("Pêssego, enlatado, em calda"),
            nomes("Batata doce de forno", "Batata doce em cubos", "Milho verde doce em conserva"),
        )
        assertFalse(Jornada.ehBebidaAlcoolica(item("Trufa de rum", 500.0, 55.0, acucar = 40.0)))
        assertTrue(Jornada.bebidaComAcucar(item("Milk shake de cookies", 160.0, 22.0, acucar = 18.0)))
    }

    @Test
    fun oDrinkContaComoUmCopo() {
        val doses = { n: String, ml: Double -> Jornada.quantidadeDoDia(Habito.ALCOOL, dia("2026-11-02", item(n, 100.0, 5.0) to ml)) }
        assertEquals(1.5, doses("Caipirinha de vodka", 300.0), 0.001)
        assertEquals(1.0, doses("Mojito com rum", 200.0), 0.001)
        assertEquals(1.0, doses("Drink de gin com limão", 200.0), 0.001)
        assertEquals(1.0, doses("Pinga", 50.0), 0.001)
        // "Pingado" é café com leite.
        assertFalse(Jornada.ehBebidaAlcoolica(item("Pingado", 40.0, 5.0)))
    }

    @Test
    fun aBebidaNaEsperaContinuaConferida() {
        val jaNao = montada(montada().escolhas + (Habito.BEBIDA_ACUCAR to Escolha.JA_NAO_FACO))
        assertEquals(Habito.EMBUTIDOS, jaNao.etapa)
        val recaiu = Jornada.montar(jaNao, false, jaNao.escolhas + (Habito.BEBIDA_ACUCAR to Escolha.ELIMINAR), jaNao.outros, "2026-11-10")
        assertEquals(Habito.EMBUTIDOS, recaiu.etapa)
        assertTrue(Habito.BEBIDA_ACUCAR in Jornada.mantidos(recaiu))
        // Na etapa dela, ela não aparece nos mantidos.
        assertFalse(Habito.BEBIDA_ACUCAR in Jornada.mantidos(montada()))
    }

    @Test
    fun naGravidezOTetoDeCafeinaE200() {
        val cafe = daTaco("Café, infusão 10%")
        val r = dia("2026-11-02", cafe to 600.0)
        val h = Habito.ENERGETICO_CAFEINA
        assertEquals(EstadoDia.NA_META, doDia(h, r, reduzir = true))
        assertEquals(EstadoDia.DESLIZE, doDia(h, r, reduzir = true, seguro = true))
        val p = Jornada.progresso(h, "2026-11-02", "2026-11-02", r, emptyMap(), seguro = true, reduzir = true)
        assertEquals(EstadoDia.DESLIZE, p.hoje.estado)
        val escolhas = Jornada.escolhasIniciais(true) +
            mapOf(Habito.CIGARRO to Escolha.NAO_E_MEU_CASO, h to Escolha.REDUZIR)
        val j = Jornada.montar(JornadaSalva(ligada = true), true, escolhas, emptyList(), "2026-11-02").copy(etapa = h)
        assertTrue(Jornada.textoMeta(j), "200 mg" in Jornada.textoMeta(j) && "400" !in Jornada.textoMeta(j))
        val vencida = Jornada.comVitoria(j, h, "2026-11-02")
        assertEquals(EstadoDia.DESLIZE, Jornada.conferirMantidos(vencida, "2026-11-02", r).first { it.habito == h }.dias.last().estado)
    }

    @Test
    fun naoEMeuCasoDepoisDaVitoriaNaoDeixaARegraMaisDura() {
        var j = montada(montada().escolhas + (Habito.DOCES to Escolha.REDUZIR))
        j = Jornada.comVitoria(j.copy(etapa = Habito.DOCES), Habito.DOCES, "2026-11-15")
        assertEquals(Escolha.REDUZIR, j.vencidas.single().escolha)
        val naoE = j.copy(escolhas = j.escolhas + (Habito.DOCES to Escolha.NAO_E_MEU_CASO))
        val doce = item("Brigadeiro", 400.0, 60.0, acucar = 50.0)
        val r = dia("2026-11-16", doce to 30.0) + dia("2026-11-17", doce to 30.0)
        fun conf(s: JornadaSalva) = Jornada.conferirMantidos(s, "2026-11-17", r).first { it.habito == Habito.DOCES }
        assertFalse(conf(naoE).atencao)
        // As vitórias gravadas antes, sem a escolha, eram de quem reduzia.
        val antiga = naoE.copy(vencidas = listOf(Vencida(Habito.DOCES, "2026-11-15")))
        assertFalse(conf(antiga).atencao)
        // A escolha vai e volta no texto guardado.
        assertEquals(j.vencidas, Jornada.vencidasDeTexto(Jornada.vencidasParaTexto(j.vencidas)))
        assertEquals(antiga.vencidas, Jornada.vencidasDeTexto(Jornada.vencidasParaTexto(antiga.vencidas)))
    }

    @Test
    fun aProteinaDeHojeEADeAgora() {
        val anotadas = mapOf("2026-11-01" to 2000, "2026-11-02" to 1800)
        assertEquals(setOf("2026-11-01"), Calculos.protMinimaDosDias(anotadas, "2026-11-02").keys)
    }

    // --- Achados da segunda revisão ---

    @Test
    fun pingaSoContaQuandoEABebida() {
        confere(
            Jornada::ehBebidaAlcoolica,
            // Depois de "com" é drink, mesmo num prato (DECISOES.md, 25/10).
            nomes(
                "Pinga", "Dose de pinga", "Copo americano de pinga", "2 pingas", "Pinga com limão", "Café com pinga",
                "Mel com pinga", "Caldinho de feijão com pinga", "Velho Barreiro pinga", "Dose pinga",
                "100 ml de pinga", "1 dose de 50ml de pinga",
            ),
            nomes(
                "Frango pinga e frita", "Frango pinga-pinga", "Pinga e frita de porco", "Rosquinha de pinga",
                "Sequilho de pinga", "Pingado",
            ),
        )
        assertFalse(Bebidas.ehBebida("Biscoito de pinga"))
        // A trufa no nome de uma bebida é o sabor.
        assertTrue(Jornada.ehBebidaAlcoolica(item("Licor de trufa", 300.0, 30.0, acucar = 25.0)))
        assertFalse(Jornada.ehBebidaAlcoolica(item("Trufa de rum", 500.0, 55.0, acucar = 40.0)))
    }

    @Test
    fun subZeroEDoisMilkShakes() {
        confere(
            Jornada::ehBebidaAlcoolica,
            nomes("Cerveja Antarctica Sub Zero", "Cerveja Sub-Zero lata"),
            nomes("Cerveja Zero", "Cerveja Itaipava Zero Zero"),
        )
        val sabor = nomes(
            "Biscoito recheado sabor milk shake", "Sorvete sabor milk shake", "Wafer sabor milk shake",
            "Bala de milk shake", "Picolé milk shake", "Whey sabor milk shake",
        )
        sabor.forEach { assertFalse(it.nome, Jornada.bebidaComAcucar(it)) }
        sabor.dropLast(1).forEach { assertTrue(it.nome, Jornada.ehDoce(it)) }
        listOf("Milk shake de sorvete", "Chocolate milk shake", "Milkshake de Ovomaltine").forEach {
            assertTrue(it, Jornada.bebidaComAcucar(item(it, 150.0, 20.0, acucar = 18.0)))
        }
    }

    @Test
    fun paoEMolhoDeCachorroQuenteNaoSaoOLanche() {
        confere(
            Jornada::ehEmbutido,
            nomes("Pão com hot dog", "Cachorro quente com molho"),
            nomes(
                "Pão Hot Dog", "Pãozinho de hot dog", "Mini pão hot dog", "Bisnaguinha para cachorro quente",
                "Molho para cachorro quente",
            ),
        )
        confere(Jornada::ehDelivery, nomes("Cachorro-quente", "Pão com hot dog"), nomes("Pão Hot Dog", "Molho para cachorro quente"))
    }

    @Test
    fun saborNoNomeDaBebidaNaoViraDoce() {
        listOf("Toddynho sabor cookies", "Bebida láctea sabor cookies and cream", "Iogurte líquido sabor cookies")
            .forEach { assertTrue(it, Jornada.bebidaComAcucar(item(it, 90.0, 14.0, acucar = 12.0))) }
        listOf("Cappuccino sabor trufa", "Latte com cookies", "Mocha com wafer").forEach {
            val a = item(it, 60.0, 10.0, acucar = 8.0)
            assertTrue(it, Jornada.ehCafeOuChaAdocado(a))
            assertTrue(it, Jornada.cafeinaMg(a, 200.0) > 0)
        }
    }

    @Test
    fun churrascoComoPratoEOQuibeSemCarne() {
        confere(
            Jornada::ehCarneVermelha,
            nomes(
                "Churrasco com farofa", "Churrasco com vinagrete", "Churrasco com pão de alho", "Arroz com churrasco",
                "Prato de churrasco", "Farofa e churrasco", "Quibe de carne com abóbora",
                "Quibe de abóbora recheado com carne seca", "Quibe recheado com ricota", "Quibe recheado de ricota",
                "Quibe com recheio de ricota", "Espetinhos de churrasco", "200g de churrasco", "200 g de churrasco",
                "Marmitex de churrasco", "X-churrasco", "Prato feito de churrasco", "Porções de churrasco",
                "Sobras do churrasco",
            ),
            nomes(
                "Ruffles Churrasco", "Salgadinho de churrasco", "Fandangos Churrasco", "Molho de churrasco",
                "Queijo para churrasco", "Maionese de churrasco", "Quibe de berinjela", "Quibe de quinoa",
                "Quibe de grão de bico", "Churrasco de queijo coalho", "Churrasco de legumes", "Quibe abóbora",
                "Quibe sem carne", "Lanche natural com molho de churrasco", "Pão de alho de churrasco",
            ),
        )
        val h = item("Hambúrguer de carne sem pão", 250.0, 2.0)
        assertEquals(100.0, Jornada.gramasDeCarne(h, 100.0), 0.001)
        assertEquals(100.0, Jornada.gramasDeCarne(item("Hambúrguer bovino sem o pão", 250.0, 2.0), 100.0), 0.001)
    }

    @Test
    fun batataDoceNoPluralEOPeixeMariaMole() {
        confere(
            Jornada::ehDoce,
            nomes("Maria mole", "Maria mole de coco", "Doces de leite"),
            nomes(
                "Batatas doces em cubos", "Batatas doces em palitos", "Milhos doces em conserva", "Filé de maria mole",
                "Maria mole frita", "Pescada maria mole", "Maria mole assada", "Moqueca de maria mole",
            ),
        )
    }

    @Test
    fun oDoceComChocolateOuIogurteNaFrenteNaoViraBebida() {
        listOf("Chocolate trufa de café", "Chocolate wafer Nescau", "Iogurte com wafer Nescau").forEach {
            val a = item(it, 500.0, 55.0, acucar = 40.0)
            assertTrue(it, Jornada.ehDoce(a))
            assertFalse(it, Jornada.bebidaComAcucar(a))
            assertFalse(it, Jornada.ehCafeOuChaAdocado(a))
        }
        assertTrue(Jornada.bebidaComAcucar(item("Chocolate quente com wafer", 90.0, 12.0, acucar = 10.0)))
    }

    @Test
    fun oAcucarContaTambemNoSemAcucarNoLightENoGelado() {
        val acucar = daTaco("Açúcar, refinado")
        val d = "2026-11-02"
        fun manha(vararg i: Pair<Alimento, Double>) = refeicao(d, Refeicao.CAFE, *i)
        val adocado = Habito.CAFE_CHA_ADOCADO
        listOf("Café sem açúcar", "Café com leite light", "Café de garrafa").forEach {
            val cafe = item(it, 10.0, 1.0)
            assertEquals(it, EstadoDia.DESLIZE, doDia(adocado, manha(cafe to 100.0, acucar to 10.0)))
        }
        // Havendo café, o açúcar é dele, e não do suco.
        val laranja = item("Suco de laranja natural", 45.0, 10.0, acucar = 9.0)
        val semAcucar = item("Café sem açúcar", 2.0, 0.0)
        assertEquals(
            EstadoDia.NA_META,
            doDia(Habito.BEBIDA_ACUCAR, manha(semAcucar to 100.0, laranja to 200.0, acucar to 10.0)),
        )
        // Sem café, o açúcar vai para a limonada ou o chá gelado sem açúcar.
        listOf("Limonada sem açúcar", "Mate gelado", "Chá gelado sem açúcar").forEach {
            val a = item(it, 5.0, 1.0)
            assertEquals(it, EstadoDia.DESLIZE, doDia(Habito.BEBIDA_ACUCAR, manha(a to 300.0, acucar to 20.0)))
        }
        // O café de garrafa adoçado é café, e não bebida pronta.
        val garrafa = item("Café de garrafa adoçado", 30.0, 7.0, acucar = 6.0)
        assertTrue(Jornada.ehCafeOuChaAdocado(garrafa))
        assertFalse(Jornada.bebidaComAcucar(garrafa))
    }

    @Test
    fun aRecusaDaAguaFicaAoPassarPeloModoSeguro() {
        val escolhas = montada().escolhas + (Habito.AGUA to Escolha.NAO_E_MEU_CASO) +
            (Habito.PROTEINA to Escolha.NAO_E_MEU_CASO)
        val j = montada(escolhas)
        val seguro = Jornada.montar(j, true, Jornada.aoMudarSaude(j.escolhas, true), j.outros, "2026-11-05")
        val de = Jornada.montar(seguro, false, Jornada.aoMudarSaude(seguro.escolhas, false), seguro.outros, "2026-11-08")
        assertEquals(Escolha.NAO_E_MEU_CASO, de.escolhas[Habito.AGUA])
        assertEquals(Escolha.NAO_E_MEU_CASO, de.escolhas[Habito.PROTEINA])
        assertFalse(Habito.AGUA in Jornada.plano(de))
    }

    @Test
    fun semEtapaNoModoSeguroNaoDizQueVenceuAAgua() {
        var j = montada(montada().escolhas + (Habito.PROTEINA to Escolha.NAO_E_MEU_CASO))
        listOf(Habito.BEBIDA_ACUCAR, Habito.EMBUTIDOS, Habito.ALCOOL).forEach {
            j = Jornada.comVitoria(j.copy(etapa = it, aguardando = false), it, "2026-11-15")
        }
        j = Jornada.comProximaEtapa(j, "2026-11-16")
        assertEquals(Habito.AGUA, j.etapa)
        val escolhas = Jornada.aoMudarSaude(j.escolhas, true) +
            listOf(Habito.BEBIDA_ACUCAR, Habito.EMBUTIDOS, Habito.ALCOOL).associateWith { Escolha.ELIMINAR }
        val seguro = Jornada.montar(j, true, escolhas, j.outros, "2026-11-17")
        assertNull(seguro.etapa)
        val texto = Jornada.textoDaEtapaNaMontagem(j, seguro)
        assertTrue(texto, texto.startsWith("Você venceu todas as etapas do modo seguro"))
        assertEquals(Jornada.TEXTO_TUDO_VENCIDO, Jornada.textoSemEtapas(seguro = false, venceu = true))
        assertTrue("modo seguro" in Jornada.textoSemEtapas(seguro = true, venceu = false))
    }
}
