package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Test

/** Os textos de Ajustes: a meta explicada e os quadros fechados numa linha. */
class AjustesTeste {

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

    // Basal de 765 kcal: sedentária, gasta menos que o mínimo de 1.200.
    private val miuda = Perfil(
        sexo = Sexo.FEMININO,
        anoNascimento = 1950,
        alturaCm = 145.0,
        pesoKg = 40.0,
        atividade = Atividade.SEDENTARIO,
        objetivo = Objetivo.MANTER,
    )

    private fun explicar(p: Perfil) = explicacaoDaMeta(p, 2026) { it.toString() }

    private fun numero(v: Double) = if (v == Math.floor(v)) v.toInt().toString() else v.toString().replace('.', ',')

    @Test
    fun aExplicacaoDizOGastoEOQueAFaseTiraOuSoma() {
        assertEquals("Você gasta cerca de 2363 kcal por dia; o app tira 200 (fase 1).", explicar(homem))
        assertEquals(
            "Você gasta cerca de 2363 kcal por dia; o app soma 400 (fase 2).",
            explicar(homem.copy(objetivo = Objetivo.GANHAR, fase = Fase.IDEAL)),
        )
        assertEquals(
            "Você gasta cerca de 2363 kcal por dia; a meta é igual ao gasto.",
            explicar(homem.copy(objetivo = Objetivo.MANTER, ajusteKcal = -100)),
        )
    }

    @Test
    fun oAjusteDaBalancaVemComOSinalDele() {
        assertEquals(
            "Você gasta cerca de 2363 kcal por dia; o app tira 200 (fase 1). Ajuste da balança: −100 kcal.",
            explicar(homem.copy(ajusteKcal = -100)),
        )
        assertEquals(
            "Você gasta cerca de 2363 kcal por dia; o app tira 200 (fase 1). Ajuste da balança: +100 kcal.",
            explicar(homem.copy(ajusteKcal = 100)),
        )
    }

    @Test
    fun noMinimoSeguroAMetaParaNele() {
        val pequeno = homem.copy(pesoKg = 50.0, alturaCm = 150.0, atividade = Atividade.SEDENTARIO, fase = Fase.DRASTICA)
        assertEquals(
            "Você gasta cerca de 1515 kcal por dia; o app tira 600 (fase 3). " +
                "A meta parou no mínimo seguro de 1500 kcal.",
            explicar(pequeno),
        )
        // Mantendo o peso no mínimo, a meta já não é o gasto.
        assertEquals(
            "Você gasta cerca de 918 kcal por dia. A meta parou no mínimo seguro de 1200 kcal.",
            explicar(miuda),
        )
    }

    @Test
    fun metaAMaoEPerfilVazioTemFraseSo() {
        assertEquals("Meta digitada por você.", explicar(homem.copy(metaManualKcal = 1800)))
        assertEquals("Preencha altura e peso para calcular.", explicar(Perfil()))
    }

    @Test
    fun oPerfilFechadoMostraOsValores() {
        assertEquals(
            "Masculino · 36 anos · 175 cm · 80 kg · peso meta 72 kg",
            resumoDoPerfil(homem, 2026, ::numero),
        )
        assertEquals(
            "Feminino · 76 anos · 145 cm · 40 kg",
            resumoDoPerfil(miuda, 2026, ::numero),
        )
        assertEquals("Falta preencher a altura e o peso.", resumoDoPerfil(Perfil(), 2026, ::numero))
        assertEquals("Falta preencher a altura.", resumoDoPerfil(Perfil(pesoKg = 80.0), 2026, ::numero))
    }

    @Test
    fun oObjetivoFechadoMostraAFaseOuAMetaAMao() {
        fun resumo(p: Perfil) = resumoDoObjetivo(p) { it.toString() }
        assertEquals("Emagrecer · fase 1, Adaptação (−200\u00A0kcal)", resumo(homem))
        assertEquals(
            "Ganhar massa · fase 2, Ideal (+400\u00A0kcal)",
            resumo(homem.copy(objetivo = Objetivo.GANHAR, fase = Fase.IDEAL)),
        )
        assertEquals("Manter o peso", resumo(homem.copy(objetivo = Objetivo.MANTER)))
        assertEquals("Emagrecer · meta à mão de 1800 kcal", resumo(homem.copy(metaManualKcal = 1800)))
        assertEquals("Manter o peso · meta à mão de 2100 kcal", resumo(miuda.copy(metaManualKcal = 2100)))
    }

    @Test
    fun aAguaEOJejumFechadosMostramOQueVale() {
        fun resumo(p: Perfil) = resumoDaAguaEJejum(p) { it.toString() }
        assertEquals("Água 2800 ml por dia · copo de 250 ml · jejum de 16 h", resumo(homem))
        assertEquals(
            "Água 3000 ml por dia · copo de 300 ml · jejum de 14 h",
            resumo(homem.copy(metaAguaManualMl = 3000, copoMl = 300, metaJejumHoras = 14)),
        )
    }
}
