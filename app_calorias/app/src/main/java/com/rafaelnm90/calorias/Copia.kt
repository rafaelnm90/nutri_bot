package com.rafaelnm90.calorias

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate

/*
 * A cópia de segurança: um texto JSON com as tabelas do banco e as preferências, menos a
 * chave do Gemini, para guardar fora do celular (no Drive, por exemplo) e restaurar. Sem
 * Android: o Banco e os Ajustes leem e gravam os dados.
 */

private const val VERSAO_DA_COPIA = 1

/** Fora da cópia: a chave é senha, e a pessoa digita de novo se precisar. */
private val FORA_DA_COPIA = setOf("chave_gemini")

/** Todas as tabelas do app: o que a cópia leva. Faltando uma, restaurar apagaria o que havia nela. */
val TABELAS_DA_COPIA = listOf("registros", "meus_alimentos", "salvas", "agua", "jejum", "exercicios", "peso", "metas")

private val PREFERENCIAS_DA_COPIA = listOf("ajustes", "jornada")

/** As linhas de uma tabela: coluna -> texto, inteiro (Long), real (Double) ou nulo. */
typealias Linhas = List<Map<String, Any?>>

data class Copia(
    /** Dia em que a cópia foi feita (yyyy-MM-dd). */
    val criadaEm: String,
    val tabelas: Map<String, Linhas>,
    /** Preferências por arquivo ("ajustes", "jornada"): texto, Int, Long, Float ou Boolean. */
    val preferencias: Map<String, Map<String, Any>>,
) {
    val lancamentos get() = tabelas["registros"].orEmpty().size

    fun paraTexto(): String {
        val raiz = JSONObject().put("app", "calorias").put("versao", VERSAO_DA_COPIA).put("criada_em", criadaEm)
        val tabelasJson = JSONObject()
        for ((nome, linhas) in tabelas) {
            val lista = JSONArray()
            for (linha in linhas) {
                val o = JSONObject()
                for ((coluna, valor) in linha) o.put(coluna, valor ?: JSONObject.NULL)
                lista.put(o)
            }
            tabelasJson.put(nome, lista)
        }
        val preferenciasJson = JSONObject()
        for ((arquivo, valores) in preferencias) {
            val o = JSONObject()
            for ((chave, valor) in valores) {
                if (chave in FORA_DA_COPIA) continue
                // O tipo vai junto: ler um Float como Int trava o app.
                val tipo = when (valor) {
                    is String -> "texto"
                    is Int -> "inteiro"
                    is Long -> "longo"
                    is Float -> "real"
                    is Boolean -> "sim"
                    else -> continue
                }
                o.put(chave, JSONObject().put(tipo, if (valor is Float) valor.toDouble() else valor))
            }
            preferenciasJson.put(arquivo, o)
        }
        return raiz.put("tabelas", tabelasJson).put("preferencias", preferenciasJson).toString()
    }

    companion object {
        private const val NAO_E_COPIA = "Este arquivo não é uma cópia do app de calorias."

        fun ler(texto: String): Copia {
            val raiz = try {
                JSONObject(texto)
            } catch (e: JSONException) {
                throw ErroParaMostrar(NAO_E_COPIA)
            }
            val tabelasJson = raiz.optJSONObject("tabelas")
            val preferenciasJson = raiz.optJSONObject("preferencias")
            if (raiz.optString("app") != "calorias" || tabelasJson == null || preferenciasJson == null) {
                throw ErroParaMostrar(NAO_E_COPIA)
            }
            if (raiz.optInt("versao") > VERSAO_DA_COPIA) {
                throw ErroParaMostrar("Esta cópia é de uma versão mais nova do app: atualize o app antes.")
            }
            val tabelas = tabelasJson.chaves().associateWith { nome ->
                val lista = tabelasJson.optJSONArray(nome) ?: throw ErroParaMostrar(NAO_E_COPIA)
                (0 until lista.length()).map { i ->
                    val o = lista.optJSONObject(i) ?: throw ErroParaMostrar(NAO_E_COPIA)
                    o.chaves().associateWith { valorDaColuna(o.opt(it)) }
                }
            }
            val preferencias = preferenciasJson.chaves().associateWith { arquivo ->
                val o = preferenciasJson.optJSONObject(arquivo) ?: throw ErroParaMostrar(NAO_E_COPIA)
                buildMap<String, Any> {
                    for (chave in o.chaves()) {
                        if (chave in FORA_DA_COPIA) continue
                        val v = o.optJSONObject(chave) ?: continue
                        when {
                            v.has("texto") -> put(chave, v.optString("texto"))
                            v.has("inteiro") -> put(chave, v.optInt("inteiro"))
                            v.has("longo") -> put(chave, (v.opt("longo") as Number).toLong())
                            v.has("real") -> put(chave, v.optDouble("real").toFloat())
                            v.has("sim") -> put(chave, v.optBoolean("sim"))
                        }
                    }
                }
            }
            if (!tabelas.keys.containsAll(TABELAS_DA_COPIA) || !preferencias.keys.containsAll(PREFERENCIAS_DA_COPIA)) {
                throw ErroParaMostrar("A cópia está incompleta: restaurar apagaria parte dos dados.")
            }
            conferir(tabelas)
            return Copia(raiz.optString("criada_em"), tabelas, preferencias)
        }

        /** Um dia ou uma refeição que o app não entende fecharia a tela depois de restaurar. */
        private fun conferir(tabelas: Map<String, Linhas>) {
            for ((nome, linhas) in tabelas) {
                for (linha in linhas) {
                    val dia = linha["dia"]
                    val diaRuim = linha.containsKey("dia") && runCatching { LocalDate.parse(dia as String) }.isFailure
                    val refeicaoRuim = nome == "registros" && Refeicao.entries.none { it.name == linha["refeicao"] }
                    if (diaRuim || refeicaoRuim) throw ErroParaMostrar("A cópia está com defeito.")
                }
            }
        }

        private fun valorDaColuna(v: Any?): Any? = when (v) {
            null, JSONObject.NULL -> null
            is Int -> v.toLong()
            is Long, is Double, is String -> v
            is Number -> v.toDouble()
            else -> throw ErroParaMostrar(NAO_E_COPIA)
        }

        private fun JSONObject.chaves(): List<String> = buildList {
            val nomes = keys()
            while (nomes.hasNext()) add(nomes.next() as String)
        }
    }
}
