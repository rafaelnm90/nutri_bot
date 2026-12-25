package com.rafaelnm90.calorias

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/*
 * O perfil da pessoa (Ajustes) guardado nas preferências do celular. A chave do
 * Gemini fica num arquivo à parte, "segredos", fora do backup do Google
 * (res/xml/regras_backup.xml e regras_de_extracao.xml): ela só sai do aparelho
 * nos pedidos ao próprio Gemini e na troca de celular por cabo.
 * A jornada de hábitos (JornadaAjustes) também fica num arquivo à parte.
 */
class Ajustes private constructor(contexto: Context) {
    private val prefs = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val segredos = contexto.getSharedPreferences("segredos", Context.MODE_PRIVATE)
    private val _perfil = MutableStateFlow(ler())

    val perfil: StateFlow<Perfil> = _perfil

    private fun ler(): Perfil {
        tirarAChaveDosAjustes()
        val padrao = Perfil()
        return Perfil(
            sexo = enumOu(prefs.getString("sexo", null), padrao.sexo),
            anoNascimento = prefs.getInt("ano_nascimento", padrao.anoNascimento),
            alturaCm = prefs.getFloat("altura_cm", padrao.alturaCm.toFloat()).toDouble(),
            pesoKg = prefs.getFloat("peso_kg", padrao.pesoKg.toFloat()).toDouble(),
            pesoMetaKg = prefs.getFloat("peso_meta_kg", padrao.pesoMetaKg.toFloat()).toDouble(),
            atividade = enumOu(prefs.getString("atividade", null), padrao.atividade),
            objetivo = enumOu(prefs.getString("objetivo", null), padrao.objetivo),
            fase = Fase.de(prefs.getInt("fase", padrao.fase.numero)),
            inicioFase = prefs.getString("inicio_fase", null),
            metaManualKcal = prefs.getInt("meta_manual", 0).takeIf { it > 0 },
            metaAguaManualMl = prefs.getInt("meta_agua_manual", 0).takeIf { it > 0 },
            copoMl = prefs.getInt("copo", padrao.copoMl),
            metaJejumHoras = prefs.getInt("meta_jejum", padrao.metaJejumHoras),
            lembretes = prefs.getBoolean("lembretes", padrao.lembretes),
            chaveGemini = segredos.getString("chave_gemini", "") ?: "",
            ajusteKcal = prefs.getInt("ajuste_kcal", 0),
            // Quem já estava na Fase 3 antes deste campo: conta do começo da fase.
            inicioFase3 = prefs.getString("inicio_fase3", null)
                ?: prefs.getString("inicio_fase", null).takeIf { prefs.getInt("fase", 1) == Fase.DRASTICA.numero },
            balancaVista = prefs.getString("balanca_vista", null),
            fase3Adiada = prefs.getString("fase3_adiada", null),
            metaAdiada = prefs.getString("meta_adiada", null),
        )
    }

    /** Versões antigas guardavam a chave junto do perfil, que vai para o backup: muda de arquivo. */
    private fun tirarAChaveDosAjustes() {
        val antiga = prefs.getString("chave_gemini", null) ?: return
        if (!segredos.contains("chave_gemini")) segredos.edit().putString("chave_gemini", antiga).apply()
        prefs.edit().remove("chave_gemini").apply()
    }

    /** Grava o perfil, com o que muda junto com ele (ver [aoSalvarPerfil]). */
    fun salvar(novo: Perfil) {
        val p = aoSalvarPerfil(_perfil.value, novo, LocalDate.now().toString())
        prefs.edit()
            .putString("sexo", p.sexo.name)
            .putInt("ano_nascimento", p.anoNascimento)
            .putFloat("altura_cm", p.alturaCm.toFloat())
            .putFloat("peso_kg", p.pesoKg.toFloat())
            .putFloat("peso_meta_kg", p.pesoMetaKg.toFloat())
            .putString("atividade", p.atividade.name)
            .putString("objetivo", p.objetivo.name)
            .putInt("fase", p.fase.numero)
            .putString("inicio_fase", p.inicioFase)
            .putInt("meta_manual", p.metaManualKcal ?: 0)
            .putInt("meta_agua_manual", p.metaAguaManualMl ?: 0)
            .putInt("copo", p.copoMl)
            .putInt("meta_jejum", p.metaJejumHoras)
            .putBoolean("lembretes", p.lembretes)
            .putInt("ajuste_kcal", p.ajusteKcal)
            .putString("inicio_fase3", p.inicioFase3)
            .putString("balanca_vista", p.balancaVista)
            .putString("fase3_adiada", p.fase3Adiada)
            .putString("meta_adiada", p.metaAdiada)
            .apply()
        segredos.edit().putString("chave_gemini", p.chaveGemini).apply()
        _perfil.value = p
    }

    /** Resposta do check-in semanal (ver [aoResponderCheckIn]). */
    fun concluirCheckIn(fase: Fase) {
        val p = aoResponderCheckIn(_perfil.value, fase, LocalDate.now().toString())
        prefs.edit()
            .putInt("fase", p.fase.numero)
            .putString("inicio_fase", p.inicioFase)
            .putString("inicio_fase3", p.inicioFase3)
            .putString("balanca_vista", p.balancaVista)
            .apply()
        _perfil.value = p
    }

    /** As preferências para a cópia de segurança (a chave mora à parte e não vai). */
    fun exportar(): Map<String, Any> = prefs.tudo()

    /** Troca as preferências pelas da cópia; a chave do Gemini, à parte, continua a deste celular. */
    fun restaurar(valores: Map<String, Any>) {
        prefs.trocarPor(valores)
        _perfil.value = ler()
    }

    private inline fun <reified T : Enum<T>> enumOu(nome: String?, padrao: T): T =
        enumValues<T>().firstOrNull { it.name == nome } ?: padrao

    companion object {
        @Volatile
        private var unico: Ajustes? = null

        fun de(contexto: Context): Ajustes =
            unico ?: synchronized(this) {
                unico ?: Ajustes(contexto.applicationContext).also { unico = it }
            }
    }
}

/**
 * A jornada de hábitos nas preferências "jornada", à parte do perfil: nunca usa as chaves
 * "fase" e "inicio_fase" das fases da dieta. As regras ficam em Nutricao.kt (Jornada); aqui
 * só se lê e se grava. As telas acompanham "salva", como acompanham o perfil.
 */
class JornadaAjustes private constructor(contexto: Context) {
    private val prefs = contexto.getSharedPreferences("jornada", Context.MODE_PRIVATE)
    private val _salva = MutableStateFlow(ler())

    val salva: StateFlow<JornadaSalva> = _salva

    /** O interruptor de Ajustes: vale na hora, sem o Salvar. Desligar não apaga nada. */
    fun ligar(ligada: Boolean) = gravar(_salva.value.copy(ligada = ligada))

    /** "Começar a jornada" (ou "Salvar as escolhas"): etapa nova começa hoje; a que já está em curso continua. */
    fun montar(seguro: Boolean, escolhas: Map<Habito, Escolha>, outros: List<OutroHabito>) =
        gravar(Jornada.montar(_salva.value, seguro, escolhas, outros, LocalDate.now().toString()))

    /** Toque num dia da semana da etapa; null volta ao que o diário diz. */
    fun tocar(dia: String, habito: Habito, estado: EstadoDia?) =
        gravar(Jornada.comToque(_salva.value, dia, habito, estado))

    fun vencer(habito: Habito, dia: String) = gravar(Jornada.comVitoria(_salva.value, habito, dia))

    /** "Começar a próxima" do cartão: a próxima etapa pendente começa hoje. */
    fun proxima() = gravar(Jornada.comProximaEtapa(_salva.value, LocalDate.now().toString()))

    private fun ler() = JornadaSalva(
        ligada = prefs.getBoolean("ligada", false),
        montada = prefs.getBoolean("montada", false),
        seguro = prefs.getBoolean("saude_sim", false),
        escolhas = Jornada.escolhasDeTexto(prefs.getString("escolhas", null)),
        outros = Jornada.outrosDeTexto(prefs.getString("outros", null)),
        etapa = Habito.deId(prefs.getString("etapa", null)),
        // Texto que não é data vira etapa sem início: o cartão do Diário, que reconta a etapa ao
        // abrir o app, mostra "sem etapa" em vez de fechar o app, e montar de novo começa hoje.
        inicioEtapa = prefs.getString("inicio_etapa", null)
            ?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess },
        vencidas = Jornada.vencidasDeTexto(prefs.getString("vencidas", null)),
        aguardando = prefs.getBoolean("aguardando", false),
        toques = Jornada.toquesDeTexto(prefs.getString("toques", null)),
    )

    fun exportar(): Map<String, Any> = prefs.tudo()

    fun restaurar(valores: Map<String, Any>) {
        prefs.trocarPor(valores)
        _salva.value = ler()
    }

    // Grava tudo de uma vez: o estado é pequeno, e assim nenhuma chave fica para trás.
    private fun gravar(nova: JornadaSalva) {
        prefs.edit()
            .putBoolean("ligada", nova.ligada)
            .putBoolean("montada", nova.montada)
            .putBoolean("saude_sim", nova.seguro)
            .putString("escolhas", Jornada.escolhasParaTexto(nova.escolhas))
            .putString("outros", Jornada.outrosParaTexto(nova.outros))
            .putString("etapa", nova.etapa?.id)
            .putString("inicio_etapa", nova.inicioEtapa)
            .putString("vencidas", Jornada.vencidasParaTexto(nova.vencidas))
            .putBoolean("aguardando", nova.aguardando)
            .putString("toques", Jornada.toquesParaTexto(nova.toques))
            .apply()
        _salva.value = nova
    }

    companion object {
        @Volatile
        private var unico: JornadaAjustes? = null

        fun de(contexto: Context): JornadaAjustes =
            unico ?: synchronized(this) {
                unico ?: JornadaAjustes(contexto.applicationContext).also { unico = it }
            }
    }
}

private fun SharedPreferences.tudo(): Map<String, Any> =
    buildMap { for ((chave, valor) in this@tudo.all) if (valor != null) put(chave, valor) }

/** Apaga o que havia e grava os valores, cada um com o seu tipo. */
private fun SharedPreferences.trocarPor(valores: Map<String, Any>) {
    val editor = edit().clear()
    for ((chave, valor) in valores) {
        when (valor) {
            is String -> editor.putString(chave, valor)
            is Int -> editor.putInt(chave, valor)
            is Long -> editor.putLong(chave, valor)
            is Float -> editor.putFloat(chave, valor)
            is Boolean -> editor.putBoolean(chave, valor)
        }
    }
    editor.commit()
}
