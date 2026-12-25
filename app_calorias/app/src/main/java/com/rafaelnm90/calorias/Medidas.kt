package com.rafaelnm90.calorias

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * As medidas caseiras (colher, concha, unidade) dos alimentos da TACO, com os gramas da tabela do
 * IBGE (assets/medidas.json, gerado pelo ferramentas/gerar_medidas.py). Sem Android: as telas de
 * quantidade usam.
 */

/** Uma medida caseira de um alimento e quantos gramas (ou ml) tem uma. */
data class Medida(val nome: String, val plural: String, val gramas: Double, val padrao: Boolean = false)

/** Tantas medidas iguais, de meia em meia: "1½ colher de sopa". */
data class Porcoes(val medida: Medida, val vezes: Double) {
    /** Os gramas com uma casa: 16,7 x 3 dá 50,1, e não 50,0999... */
    val gramas: Double get() = (medida.gramas * vezes * 10).roundToInt() / 10.0
}

object Medidas {
    private const val PASSO = 0.5
    private const val MAXIMO = 30.0

    /** {nome do alimento: medidas, na ordem da tela}. */
    fun ler(json: String): Map<String, List<Medida>> {
        val alimentos = JSONObject(json).optJSONObject("alimentos") ?: return emptyMap()
        val nomes = alimentos.keys()
        return buildMap {
            while (nomes.hasNext()) {
                val nome = nomes.next() as String
                val lista = alimentos.optJSONArray(nome) ?: continue
                put(
                    nome,
                    (0 until lista.length()).mapNotNull { i ->
                        val m = lista.optJSONObject(i) ?: return@mapNotNull null
                        Medida(m.optString("nome"), m.optString("plural"), m.optDouble("g"), m.optBoolean("padrao"))
                    },
                )
            }
        }
    }

    /** Com quanto a quantidade abre: a porção do alimento; sem ela, a medida padrão; sem as duas, 100 g. */
    fun inicial(porcaoG: Double?, medidas: List<Medida>): Double =
        porcaoG ?: medidas.firstOrNull { it.padrao }?.gramas ?: 100.0

    /**
     * A medida já marcada ao abrir: só a padrão, quando a quantidade dá um número certo de meias
     * dela (quem lançou 100 g de pão francês vê "2 unidades").
     */
    fun marcada(gramas: Double, medidas: List<Medida>): Porcoes? {
        val padrao = medidas.firstOrNull { it.padrao } ?: return null
        val meias = (gramas / (padrao.gramas * PASSO)).roundToInt()
        val porcoes = Porcoes(padrao, meias * PASSO)
        return porcoes.takeIf { meias >= 1 && porcoes.vezes <= MAXIMO && abs(porcoes.gramas - gramas) < 0.06 }
    }

    fun mais(porcoes: Porcoes): Porcoes = porcoes.copy(vezes = minOf(MAXIMO, porcoes.vezes + PASSO))

    fun menos(porcoes: Porcoes): Porcoes = porcoes.copy(vezes = maxOf(PASSO, porcoes.vezes - PASSO))

    /** "½ unidade", "1½ colher de sopa", "2 unidades": abaixo de 2, no singular. */
    fun descrever(porcoes: Porcoes): String {
        val inteiras = porcoes.vezes.toInt()
        val meia = porcoes.vezes - inteiras >= PASSO / 2
        val numero = when {
            inteiras == 0 -> "½"
            meia -> "$inteiras½"
            else -> "$inteiras"
        }
        return "$numero ${if (porcoes.vezes >= 2) porcoes.medida.plural else porcoes.medida.nome}"
    }
}
