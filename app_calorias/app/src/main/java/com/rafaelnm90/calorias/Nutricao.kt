package com.rafaelnm90.calorias

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Regras de nutrição do app, sem nada de tela nem de Android: metas de calorias,
 * macros, água e micronutrientes, o açúcar do dia, fases da dieta e check-in
 * semanal, a balança (média do peso, resumo da semana e conferência da meta), os
 * exercícios da semana, busca de alimentos (e o aviso do peso cru ou em pó), leitura das
 * respostas da IA, a decisão dos lembretes e a jornada de hábitos (etapas,
 * semanas e a bebida com açúcar achada no diário). Usado pelas telas, pelos
 * lembretes e pelos testes locais (app/src/test).
 *
 * As regras vêm do nutri_bot do Rafael (DECISOES.md, "Regras do nutri_bot").
 */

/** Micronutrientes, fibra e açúcar de uma quantidade. Zero = não informado. */
data class Micros(
    val fibra: Double = 0.0,      // g
    val acucar: Double = 0.0,     // g
    val sodio: Double = 0.0,      // mg
    val calcio: Double = 0.0,     // mg
    val ferro: Double = 0.0,      // mg
    val zinco: Double = 0.0,      // mg
    val potassio: Double = 0.0,   // mg
    val vitaminaC: Double = 0.0,  // mg
    val vitaminaA: Double = 0.0,  // mcg
    // Nos de baixo ([Nutriente]), o zero que a fonte informa vem como ZERO_INFORMADO: zero mesmo
    // quer dizer que o alimento não tem o dado.
    val magnesio: Double = 0.0,    // mg
    val fosforo: Double = 0.0,     // mg
    val manganes: Double = 0.0,    // mg
    val cobre: Double = 0.0,       // mg
    val selenio: Double = 0.0,     // mcg
    val vitaminaB1: Double = 0.0,  // mg
    val vitaminaB2: Double = 0.0,  // mg
    val vitaminaB3: Double = 0.0,  // mg
    val vitaminaB6: Double = 0.0,  // mg
    val folato: Double = 0.0,      // mcg (vitamina B9)
    val vitaminaB12: Double = 0.0, // mcg
    val vitaminaD: Double = 0.0,   // mcg
    val vitaminaE: Double = 0.0,   // mg
) {
    fun vezes(f: Double) = Nutriente.entries.fold(
        Micros(
            fibra * f, acucar * f, sodio * f, calcio * f, ferro * f,
            zinco * f, potassio * f, vitaminaC * f, vitaminaA * f,
        ),
    ) { m, n -> n.com(m, n.ler(this) * f) }

    operator fun plus(o: Micros) = Nutriente.entries.fold(
        Micros(
            fibra + o.fibra, acucar + o.acucar, sodio + o.sodio, calcio + o.calcio, ferro + o.ferro,
            zinco + o.zinco, potassio + o.potassio, vitaminaC + o.vitaminaC, vitaminaA + o.vitaminaA,
        ),
    ) { m, n -> n.com(m, n.ler(this) + n.ler(o)) }

    companion object {
        val ZERO = Micros()
    }
}

private const val GRAMA_EM_MG = 1000.0
private const val GRAMA_EM_MCG = 1_000_000.0

/**
 * Os minerais e vitaminas além dos primeiros do app, num lugar só: a coluna do banco, as chaves na
 * resposta da IA, na taco.json e no Open Food Facts (que guarda tudo em gramas, daí o fator) e
 * como ler e trocar o valor.
 */
enum class Nutriente(
    val coluna: String,
    val chaveIa: String,
    val chaveTabela: String,
    val chaveOff: String,
    val fatorOff: Double,
    val ler: (Micros) -> Double,
    val com: (Micros, Double) -> Micros,
) {
    MAGNESIO("magnesio100", "magnesio_mg", "magnesio", "magnesium", GRAMA_EM_MG,
        { it.magnesio }, { m, v -> m.copy(magnesio = v) }),
    FOSFORO("fosforo100", "fosforo_mg", "fosforo", "phosphorus", GRAMA_EM_MG,
        { it.fosforo }, { m, v -> m.copy(fosforo = v) }),
    MANGANES("manganes100", "manganes_mg", "manganes", "manganese", GRAMA_EM_MG,
        { it.manganes }, { m, v -> m.copy(manganes = v) }),
    COBRE("cobre100", "cobre_mg", "cobre", "copper", GRAMA_EM_MG,
        { it.cobre }, { m, v -> m.copy(cobre = v) }),
    SELENIO("selenio100", "selenio_mcg", "selenio", "selenium", GRAMA_EM_MCG,
        { it.selenio }, { m, v -> m.copy(selenio = v) }),
    VITAMINA_B1("vitb1_100", "vitamina_b1_mg", "vitamina_b1", "vitamin-b1", GRAMA_EM_MG,
        { it.vitaminaB1 }, { m, v -> m.copy(vitaminaB1 = v) }),
    VITAMINA_B2("vitb2_100", "vitamina_b2_mg", "vitamina_b2", "vitamin-b2", GRAMA_EM_MG,
        { it.vitaminaB2 }, { m, v -> m.copy(vitaminaB2 = v) }),
    VITAMINA_B3("vitb3_100", "niacina_mg", "vitamina_b3", "vitamin-pp", GRAMA_EM_MG,
        { it.vitaminaB3 }, { m, v -> m.copy(vitaminaB3 = v) }),
    VITAMINA_B6("vitb6_100", "vitamina_b6_mg", "vitamina_b6", "vitamin-b6", GRAMA_EM_MG,
        { it.vitaminaB6 }, { m, v -> m.copy(vitaminaB6 = v) }),
    FOLATO("folato100", "folato_mcg", "folato", "vitamin-b9", GRAMA_EM_MCG,
        { it.folato }, { m, v -> m.copy(folato = v) }),
    VITAMINA_B12("vitb12_100", "vitamina_b12_mcg", "vitamina_b12", "vitamin-b12", GRAMA_EM_MCG,
        { it.vitaminaB12 }, { m, v -> m.copy(vitaminaB12 = v) }),
    VITAMINA_D("vitd100", "vitamina_d_mcg", "vitamina_d", "vitamin-d", GRAMA_EM_MCG,
        { it.vitaminaD }, { m, v -> m.copy(vitaminaD = v) }),
    VITAMINA_E("vite100", "vitamina_e_mg", "vitamina_e", "vitamin-e", GRAMA_EM_MG,
        { it.vitaminaE }, { m, v -> m.copy(vitaminaE = v) }),
}

/** [Alimento.incompletos] como o banco e o rascunho guardam: as colunas, separadas por vírgula. */
fun incompletosEmTexto(incompletos: Set<Nutriente>): String =
    Nutriente.entries.filter { it in incompletos }.joinToString(",") { it.coluna }

fun incompletosDeTexto(texto: String?): Set<Nutriente> {
    val colunas = texto.orEmpty().split(',').toSet()
    return Nutriente.entries.filterTo(mutableSetOf()) { it.coluna in colunas }
}

/** Um alimento com os valores de 100 g. A quantidade comida fica no Registro. */
data class Alimento(
    val nome: String,
    val kcal100: Double,
    val prot100: Double,
    val carb100: Double,
    val gord100: Double,
    val micros100: Micros = Micros.ZERO,
    /** Bebida alcoólica ou refrigerante: o volume bebido soma na meta de água do dia. */
    val pedeAgua: Boolean = false,
    /** Porção sugerida ao adicionar (ex.: 1 unidade = 50 g); sem ela, 100 g. */
    val porcaoG: Double? = null,
    val porcaoNome: String? = null,
    /** taco, meu (criado à mão), off (Open Food Facts) ou ia (estimado pela IA). */
    val origem: String = ORIGEM_TACO,
    val codigoBarras: String? = null,
    val categoria: String? = null,
    /** Receita feita com açúcar, mel ou parecidos: como bebida, não passa por suco natural. */
    val adocado: Boolean = false,
    /** Receita com comida que se cozinha e sem sal entre os ingredientes: o sódio sai baixo. */
    val faltaSal: Boolean = false,
    /**
     * Numa receita: os nutrientes cuja soma é só o mínimo, porque ingredientes que pesam nas
     * calorias não têm o dado. No dia, contam como sem o dado.
     */
    val incompletos: Set<Nutriente> = emptySet(),
) {
    fun kcal(gramas: Double) = kcal100 * gramas / 100
    fun prot(gramas: Double) = prot100 * gramas / 100
    fun carb(gramas: Double) = carb100 * gramas / 100
    fun gord(gramas: Double) = gord100 * gramas / 100
    fun micros(gramas: Double) = micros100.vezes(gramas / 100)
}

const val ORIGEM_TACO = "taco"
const val ORIGEM_MEU = "meu"
const val ORIGEM_OFF = "off"
const val ORIGEM_IA = "ia"

/** Receita montada no app; "incompleta" quando não se sabe o açúcar de algum ingrediente. */
const val ORIGEM_RECEITA = "receita"
const val ORIGEM_RECEITA_INCOMPLETA = "receita_incompleta"

/**
 * De onde vem o alimento, na linha dele na lista. O da TACO fica sem nada: é o caso comum, e o que
 * vale dizer é quando o valor veio de outro lugar.
 */
fun origemNaLinha(origem: String): String? = when (origem) {
    ORIGEM_TACO -> null
    ORIGEM_OFF -> "código de barras"
    ORIGEM_IA -> "estimado pela IA"
    ORIGEM_RECEITA, ORIGEM_RECEITA_INCOMPLETA -> "receita"
    else -> "meu alimento"
}

enum class Refeicao(val titulo: String, val emoji: String, private val plural: Boolean = false) {
    CAFE("Café da manhã", "☕"),
    ALMOCO("Almoço", "🍛"),
    JANTAR("Jantar", "🍲"),
    LANCHES("Lanches", "🍎", plural = true),
    ;

    /** "Adicionar ao Jantar", "Adicionar aos Lanches". */
    val adicionarAo get() = "Adicionar ${if (plural) "aos" else "ao"} $titulo"

    /** "O que você comeu no jantar?", "O que você comeu nos lanches?" */
    val oQueComeu get() = "O que você comeu ${if (plural) "nos" else "no"} ${titulo.lowercase()}?"

    companion object {
        /** A refeição do botão de adicionar do Diário, pela hora do dia: fora do café, do almoço e do jantar, lanche. */
        fun daHora(hora: Int): Refeicao = when (hora) {
            in 5..10 -> CAFE
            in 11..14 -> ALMOCO
            in 18..22 -> JANTAR
            else -> LANCHES
        }
    }
}

/** O que foi comido: o alimento (por 100 g) e quantos gramas (ou ml, nas bebidas). */
data class Registro(
    val id: Long,
    val dia: String,
    val refeicao: Refeicao,
    val alimento: Alimento,
    val gramas: Double,
) {
    val kcal get() = alimento.kcal(gramas)
    val prot get() = alimento.prot(gramas)
    val carb get() = alimento.carb(gramas)
    val gord get() = alimento.gord(gramas)
    val micros get() = alimento.micros(gramas)

    /** Água a mais que o dia pede por causa desta bebida (1 ml para cada ml bebido). */
    val aguaExtraMl get() = if (alimento.pedeAgua) gramas else 0.0
}

/**
 * Um alimento de "Meus alimentos", com o número dele no banco (para corrigir ou apagar).
 * [nomesAntigos]: os nomes que ele teve antes das correções; o diário antigo só guarda o nome.
 */
data class MeuAlimento(val id: Long, val alimento: Alimento, val nomesAntigos: List<String> = emptyList())

/**
 * Os recentes vêm dos lançamentos antigos, com os valores daquele dia: o da TACO passa a usar
 * a tabela de agora e o que foi corrigido em "Meus alimentos" (o nome de agora ou um antigo), os
 * valores novos, sempre na quantidade que a pessoa usou da última vez. Um nome antigo que
 * também serviu a outro alimento salvo não troca nada: não dá para saber qual foi lançado. Com
 * [soNomeUnico], vale o mesmo para o nome de agora de dois alimentos.
 */
fun comCorrecoes(
    recentes: List<Alimento>,
    salvos: List<MeuAlimento>,
    taco: List<Alimento> = emptyList(),
    soNomeUnico: Boolean = false,
): List<Alimento> {
    val ordenados = salvos.sortedBy { it.id }
    // Quantos alimentos já tiveram cada nome, o de agora ou um antigo.
    val donos = ordenados.flatMap { s -> (s.nomesAntigos + s.alimento.nome).distinct() }.groupingBy { it }.eachCount()
    val antigos = ordenados.flatMap { s -> s.nomesAntigos.map { it to s.alimento } }
        .filter { donos[it.first] == 1 }.toMap()
    // O nome de agora vale antes do nome antigo de outro alimento.
    var porNome = antigos + ordenados.associate { it.alimento.nome to it.alimento }
    if (soNomeUnico) porNome = porNome - donos.filterValues { it > 1 }.keys
    val daTabela = taco.associateBy { it.nome }
    return recentes.map { r ->
        val atual = when (r.origem) {
            ORIGEM_TACO -> daTabela[r.nome]
            ORIGEM_IA -> null
            else -> porNome[r.nome]
        }
        atual?.copy(porcaoG = r.porcaoG, porcaoNome = r.porcaoNome) ?: r
    }
}

/** [comCorrecoes] nos itens de uma refeição salva ou repetida: a quantidade de cada um fica. */
fun comValoresDeAgora(
    itens: List<Pair<Alimento, Double>>,
    salvos: List<MeuAlimento>,
    taco: List<Alimento> = emptyList(),
): List<Pair<Alimento, Double>> =
    // Repetir não pode trocar um alimento por outro que só tem o mesmo nome.
    comCorrecoes(itens.map { it.first }, salvos, taco, soNomeUnico = true)
        .zip(itens) { a, (_, gramas) -> a to gramas }

/**
 * "0" de açúcar ou de sódio informado não é o mesmo que campo vazio (desconhecido): fica
 * guardado como um valor que arredonda para zero, para as contas saberem que foi informado.
 */
const val ZERO_INFORMADO = 0.001

/**
 * Os recentes na ordem em que estavam ([antes], pelos nomes): o que acaba de ser lançado não pula
 * para o alto, senão o toque seguinte cairia em outro. Os de nome novo vêm na frente.
 */
fun naOrdemDeAntes(recentes: List<Alimento>, antes: List<String>): List<Alimento> {
    val lugar = antes.withIndex().associate { (i, nome) -> nome to i }
    // A ordenação é estável: entre os novos, o mais recente continua primeiro.
    return recentes.sortedBy { lugar[it.nome] ?: -1 }
}

/** O valor digitado ou lido do rótulo, com o zero marcado como informado. */
internal fun zeroInformado(v: Double): Double = if (v <= 0) ZERO_INFORMADO else v

/** Uma refeição guardada com um nome, para lançar de novo com um toque. */
data class RefeicaoSalva(val nome: String, val itens: List<Pair<Alimento, Double>>) {
    val kcal get() = itens.sumOf { (a, g) -> a.kcal(g) }
}

/** "3 itens · 420 kcal", para o botão de repetir e a lista das refeições salvas. */
fun resumoDosItens(itens: Int, kcal: Double): String =
    "$itens ${if (itens == 1) "item" else "itens"} · ${kcal.roundToInt()} kcal"

/**
 * O rodapé da tela de adicionar: o que a refeição escolhida já tem e quanto o dia ainda pede,
 * pela mesma conta do anel do Diário. [registros] são os do dia em que a comida está entrando.
 */
fun fraseAoAdicionar(refeicao: Refeicao, registros: List<Registro>, metaKcal: Int, escrever: (Int) -> String): String {
    val daRefeicao = registros.filter { it.refeicao == refeicao }.somar().kcal.roundToInt()
    val passou = passouDaMeta(registros.somar().kcal, metaKcal)
    val doDia = if (passou > 0) {
        "${escrever(passou)} kcal acima da meta no dia"
    } else {
        "faltam ${escrever(-passou)} kcal no dia"
    }
    // Os espaços que não quebram deixam a linha comprida se dividir só depois do ponto: a
    // refeição em cima e o dia inteiro embaixo.
    return "${refeicao.titulo}: ${escrever(daRefeicao)} kcal\u00A0· " + doDia.replace(' ', '\u00A0')
}

data class Exercicio(val id: Long, val dia: String, val descricao: String, val minutos: Int, val kcal: Int)

data class Macros(val kcal: Double, val prot: Double, val carb: Double, val gord: Double) {
    operator fun plus(o: Macros) = Macros(kcal + o.kcal, prot + o.prot, carb + o.carb, gord + o.gord)

    companion object {
        val ZERO = Macros(0.0, 0.0, 0.0, 0.0)
    }
}

fun List<Registro>.somar(): Macros =
    fold(Macros.ZERO) { soma, r -> soma + Macros(r.kcal, r.prot, r.carb, r.gord) }

fun List<Registro>.somarMicros(): Micros = fold(Micros.ZERO) { soma, r -> soma + r.micros }

fun List<Registro>.aguaExtraMl(): Int = sumOf { it.aguaExtraMl }.roundToInt()

enum class Sexo(val titulo: String) { MASCULINO("Masculino"), FEMININO("Feminino") }

enum class Atividade(val titulo: String, val fator: Double) {
    SEDENTARIO("Sedentário (quase sem exercício)", 1.2),
    LEVE("Leve (exercício 1 a 3 dias por semana)", 1.375),
    MODERADO("Moderado (3 a 5 dias por semana)", 1.55),
    INTENSO("Intenso (6 ou 7 dias por semana)", 1.725),
}

enum class Objetivo(val titulo: String) {
    PERDER("Emagrecer"),
    MANTER("Manter o peso"),
    GANHAR("Ganhar massa"),
}

/** As três fases do nutri_bot: quanto a meta fica abaixo (emagrecer) ou acima (ganhar) do gasto. */
enum class Fase(val numero: Int, val nome: String, val ajusteKcal: Int, val explicacao: String) {
    ADAPTACAO(1, "Adaptação", 200, "Ótima para começar sem choque e criar o hábito."),
    IDEAL(2, "Ideal", 400, "A recomendada: equilibra o resultado com a saúde e a massa magra."),
    DRASTICA(3, "Drástica", 600, "Uso pontual para quebrar platôs. Por muito tempo, há risco de perder massa muscular."),
    ;

    companion object {
        fun de(numero: Int) = entries.firstOrNull { it.numero == numero } ?: ADAPTACAO
    }
}

/** Tudo o que a pessoa configura em Ajustes. Altura 0 = perfil ainda não preenchido. */
data class Perfil(
    val sexo: Sexo = Sexo.MASCULINO,
    val anoNascimento: Int = 1990,
    val alturaCm: Double = 0.0,
    val pesoKg: Double = 0.0,
    val pesoMetaKg: Double = 0.0,
    val atividade: Atividade = Atividade.LEVE,
    val objetivo: Objetivo = Objetivo.PERDER,
    val fase: Fase = Fase.ADAPTACAO,
    /** Dia em que a fase atual começou (yyyy-MM-dd); o check-in vem 7 dias depois. */
    val inicioFase: String? = null,
    /** Meta digitada à mão; quando existe, vale no lugar da calculada. */
    val metaManualKcal: Int? = null,
    /** Meta de água digitada à mão; sem ela, 35 ml por kg. */
    val metaAguaManualMl: Int? = null,
    val copoMl: Int = 250,
    val metaJejumHoras: Int = 16,
    val lembretes: Boolean = true,
    val chaveGemini: String = "",
    /** Ajuste da meta pela balança, de 100 em 100, só com o toque da pessoa; some ao trocar o objetivo. */
    val ajusteKcal: Int = 0,
    /** Dia em que a Fase 3 começou: o check-in recomeça o inicioFase, este não. */
    val inicioFase3: String? = null,
    /** Dia em que a pessoa respondeu cada aviso do peso: ele espera antes de voltar. */
    val balancaVista: String? = null,
    val fase3Adiada: String? = null,
    val metaAdiada: String? = null,
) {
    val preenchido get() = alturaCm > 0 && pesoKg > 0

    fun idade(anoAtual: Int) = anoAtual - anoNascimento
}

/** Faixa aceita de um valor do dia: dentro dela, ✅. */
data class Faixa(val min: Double, val max: Double) {
    operator fun contains(valor: Double) = valor >= min && valor <= max
}

/**
 * Sinal das calorias do dia: ✅ na faixa e ❌ acima dela. Abaixo, ⏳ enquanto o
 * dia não acabou (ainda dá tempo de comer) e ❌ nos dias que já passaram.
 */
fun sinalDaFaixa(valor: Double, faixa: Faixa, diaEmCurso: Boolean): String = when {
    valor in faixa -> "✅"
    valor < faixa.min && diaEmCurso -> "⏳"
    else -> "❌"
}

/** Quantas kcal passaram da meta (negativo: faltam). A bola do resumo mostra este número. */
fun passouDaMeta(consumidas: Double, meta: Int): Int = (consumidas - meta).roundToInt()

/**
 * A frase do resumo: onde o dia está na faixa, sem repetir o número da bola (a conta com a meta
 * está nela). Abaixo da faixa, hoje ainda dá tempo de comer.
 */
fun fraseDaFaixa(consumidas: Double, meta: Int, diaEmCurso: Boolean, escrever: (Int) -> String): String {
    val faixa = Calculos.faixaKcal(meta)
    return when {
        consumidas > faixa.max -> "Acima da faixa."
        consumidas >= faixa.min -> "Na faixa ideal! Excelente controle."
        // Meta digitada abaixo do mínimo de 1.200: já passou dela e ainda está abaixo da faixa.
        passouDaMeta(consumidas, meta) >= 0 -> "Abaixo do mínimo de ${escrever(faixa.min.roundToInt())} kcal."
        diaEmCurso -> "Abaixo da faixa: ainda dá tempo."
        else -> "Ficou abaixo da faixa."
    }
}

/**
 * O recado embaixo dos macros, só quando o dia saiu mesmo da faixa: acima dela, ou abaixo num dia
 * que já passou (hoje, abaixo, ainda dá tempo). Nos outros casos, null.
 */
fun lembreteDaFaixa(consumidas: Double, meta: Int, diaEmCurso: Boolean): String? {
    val faixa = Calculos.faixaKcal(meta)
    val fora = consumidas > faixa.max || (!diaEmCurso && consumidas < faixa.min)
    return if (fora) "Um dia fora não estraga nada: o que muda o peso é a média das semanas." else null
}

/** A linha que explica o "Gastas" do resumo: o basal e o exercício, que não mexem na meta. */
fun textoDoGasto(basal: Int, basalDoDia: Int, exercicio: Int, diaEmCurso: Boolean, escrever: (Int) -> String): String =
    "🔥 Gastas: ${escrever(basal)} kcal do basal" +
        (if (diaEmCurso) " até agora (${escrever(basalDoDia)} no dia)" else "") +
        " + ${escrever(exercicio)} de exercício. Não muda a meta."

/** A água do dia no resumo, com ✅ na meta. */
fun textoDaAgua(ml: Int, metaMl: Int, escrever: (Int) -> String): String =
    "💧 ${escrever(ml)} / ${escrever(metaMl)} ml" + if (ml >= metaMl) " ✅" else ""

/** Quanto a meta de água do dia cresceu por causa de bebida alcoólica ou refrigerante. */
fun textoDaAguaExtra(extraMl: Int, diaEmCurso: Boolean, escrever: (Int) -> String): String =
    "+${escrever(extraMl)} ml na meta ${if (diaEmCurso) "de hoje" else "do dia"} por causa de bebida " +
        "alcoólica ou refrigerante."

/**
 * Sinal da proteína, que é um mínimo (ela segura a massa magra na dieta): abaixo, ⏳ no
 * dia em curso e ❌ nos que passaram; acima, ✅. [comTeto]: no modo seguro da jornada,
 * que inclui doença nos rins, o excesso continua ❌.
 */
fun sinalDaProteina(valor: Double, faixa: Faixa, comTeto: Boolean, diaEmCurso: Boolean): String = when {
    valor < faixa.min -> if (diaEmCurso) "⏳" else "❌"
    comTeto && valor > faixa.max -> "❌"
    else -> "✅"
}

object Calculos {
    private const val META_SEM_PERFIL = 2000
    private const val AGUA_SEM_PERFIL = 2000
    private const val AGUA_ML_POR_KG = 35

    /** Gasto em repouso pela fórmula de Mifflin-St Jeor. */
    fun gastoBasal(p: Perfil, anoAtual: Int): Double {
        val base = 10 * p.pesoKg + 6.25 * p.alturaCm - 5 * p.idade(anoAtual)
        return if (p.sexo == Sexo.MASCULINO) base + 5 else base - 161
    }

    /**
     * O basal de [dia] para o "Gastas" do resumo: hoje, pelo peso do perfil; num dia passado, pelo
     * peso que valia nele, como a água.
     */
    fun basalDoDia(p: Perfil, pesos: List<Pair<String, Double>>, dia: String, hoje: String, anoAtual: Int): Double {
        val kg = if (dia == hoje) null else (pesos.lastOrNull { it.first <= dia } ?: pesos.firstOrNull())?.second
        return gastoBasal(p.copy(pesoKg = kg ?: p.pesoKg), anoAtual)
    }

    /** O basal gasto até [minutos] depois da meia-noite: o corpo gasta o dia todo, por igual. */
    fun basalAteAgora(basalDoDia: Double, minutos: Int): Double = basalDoDia * minutos / (24 * 60)

    /** Gasto do dia: o de repouso vezes o fator de atividade. */
    fun gastoDiario(p: Perfil, anoAtual: Int) = gastoBasal(p, anoAtual) * p.atividade.fator

    /** Meta de calorias do dia: a manual, ou o gasto do dia com o ajuste da fase. */
    fun metaKcal(p: Perfil, anoAtual: Int): Int {
        p.metaManualKcal?.let { return it }
        if (!p.preenchido) return META_SEM_PERFIL
        return max(metaDaFase(p, anoAtual), minimoSeguro(p.sexo).toDouble()).roundToInt()
    }

    /**
     * A meta de calorias que vale em [dia], como no Diário: hoje, a de agora; num dia passado, a
     * anotada nele ou, sem ela, a de agora.
     */
    fun metaKcalNoDia(dia: String, hoje: String, metaDeAgora: Int, anotadas: Map<String, Int>): Int =
        if (dia == hoje) metaDeAgora else anotadas[dia] ?: metaDeAgora

    /** A conta da fase, antes do mínimo seguro. */
    private fun metaDaFase(p: Perfil, anoAtual: Int): Double {
        val gasto = gastoDiario(p, anoAtual)
        return when (p.objetivo) {
            Objetivo.PERDER -> gasto - p.fase.ajusteKcal + p.ajusteKcal
            Objetivo.MANTER -> gasto
            Objetivo.GANHAR -> gasto + p.fase.ajusteKcal + p.ajusteKcal
        }
    }

    /** A conta deu menos que o mínimo seguro, e a meta parou nele. */
    fun metaNoMinimoSeguro(p: Perfil, anoAtual: Int): Boolean =
        p.metaManualKcal == null && p.preenchido && metaDaFase(p, anoAtual) < minimoSeguro(p.sexo)

    /**
     * O que vale é ficar na faixa, não acertar o número: 100 kcal para baixo ou
     * para cima da meta, nunca abaixo de 1.200.
     */
    fun faixaKcal(meta: Int): Faixa {
        val piso = max(1200.0, meta - 100.0)
        // Quando o piso de 1.200 corta a faixa (meta abaixo de 1.300), ela continua
        // com os 200 kcal de largura a partir dele: meta 1.000 dá 1.200 a 1.400.
        return Faixa(piso, max(meta + 100.0, piso + 200.0))
    }

    /** Divisão do nutri_bot: 30% proteína, 40% carboidrato e 30% gordura. */
    fun metaMacros(kcal: Int) = Macros(
        kcal = kcal.toDouble(),
        prot = kcal * 0.30 / 4,
        carb = kcal * 0.40 / 4,
        gord = kcal * 0.30 / 9,
    )

    fun faixaProt(meta: Macros) = Faixa(max(0.0, meta.prot - 15), meta.prot + 15)
    fun faixaCarb(meta: Macros) = Faixa(max(0.0, meta.carb - 20), meta.carb + 20)
    fun faixaGord(meta: Macros) = Faixa(max(0.0, meta.gord - 10), meta.gord + 10)

    /** Meta de água sem as bebidas do dia: a manual, ou 35 ml por kg. */
    fun metaAguaMl(p: Perfil): Int =
        p.metaAguaManualMl ?: if (p.pesoKg > 0) (p.pesoKg * AGUA_ML_POR_KG).roundToInt() else AGUA_SEM_PERFIL

    /** A meta de um dia passado sem anotação: a manual, ou 35 ml por kg do peso que valia nele. */
    fun metaAguaNoDia(p: Perfil, pesos: List<Pair<String, Double>>, dia: String): Int {
        val kg = (pesos.lastOrNull { it.first <= dia } ?: pesos.firstOrNull())?.second ?: p.pesoKg
        return metaAguaMl(p.copy(pesoKg = kg))
    }

    /**
     * O mínimo de proteína de cada dia passado, pela meta anotada nele. Hoje fica de fora: vale a
     * meta de agora, porque a anotada pelo Diário pode ainda ser a de antes.
     */
    fun protMinimaDosDias(anotadas: Map<String, Int>, hoje: String): Map<String, Double> =
        anotadas.filterKeys { it != hoje }.mapValues { faixaProt(metaMacros(it.value)).min }

    /**
     * A meta de água de cada dia de [de] a [ate]: a anotada no dia ou, sem ela, a do peso que valia
     * nele. Hoje vale sempre a de agora. Uma pesagem nova não muda os dias que já passaram.
     */
    fun metasDeAgua(
        p: Perfil,
        pesos: List<Pair<String, Double>>,
        anotadas: Map<String, Int>,
        de: String,
        ate: String,
        hoje: String,
    ): Map<String, Int> =
        generateSequence(LocalDate.parse(de)) { it.plusDays(1) }
            .takeWhile { !it.isAfter(LocalDate.parse(ate)) }
            .map { it.toString() }
            .associateWith { dia -> if (dia == hoje) metaAguaMl(p) else anotadas[dia] ?: metaAguaNoDia(p, pesos, dia) }
}

enum class TipoMeta { MINIMO, MAXIMO, FAIXA }

/** Os grupos do cartão de nutrientes, na ordem em que aparecem. */
enum class GrupoNutriente(val titulo: String) {
    CONTROLAR("Fibras e limites"),
    MINERAIS("Minerais"),
    VITAMINAS("Vitaminas"),
}

/** A meta de um nutriente monitorado no resumo do dia. */
data class MetaNutriente(
    val nome: String,
    val emoji: String,
    val unidade: String,
    val tipo: TipoMeta,
    /** O mínimo (MINIMO e FAIXA) ou o máximo (MAXIMO). */
    val valor: Double,
    /** O teto, só na FAIXA. */
    val teto: Double? = null,
    val grupo: GrupoNutriente = GrupoNutriente.CONTROLAR,
    /** Nos minerais e vitaminas novos, o que ler para saber de que alimentos falta o dado. */
    val nutriente: Nutriente? = null,
    /** Sem ❌: o alvo aparece, mas a comida não é a fonte principal (vitamina D, do sol). */
    val semCobranca: Boolean = false,
    val ler: (Micros) -> Double,
) {
    fun ok(consumido: Double): Boolean = when (tipo) {
        TipoMeta.MINIMO -> consumido >= valor
        TipoMeta.MAXIMO -> consumido <= valor
        TipoMeta.FAIXA -> consumido >= valor && consumido <= (teto ?: Double.MAX_VALUE)
    }
}

/** Num dia em curso, um mínimo ainda não alcançado é o que falta comer, não uma falha. */
fun aAlcancar(m: MetaNutriente, consumido: Double, diaEmCurso: Boolean): Boolean =
    diaEmCurso && m.tipo != TipoMeta.MAXIMO && consumido < m.valor

/** ✅ OK, ⏳ a alcançar hoje, ❌ fora, ❔ sem dado para julgar, ou só informativo. */
enum class SituacaoNutriente { OK, A_ALCANCAR, FORA, SEM_DADO, SO_INFORMA }

/**
 * [faltaDado]: o total pode ser maior do que o somado (falta o dado de parte do dia). Um máximo
 * abaixo do limite fica em dúvida, e um mínimo não alcançado também; o que já passou ou já
 * alcançou continua valendo.
 */
fun situacaoDoNutriente(
    m: MetaNutriente,
    consumido: Double,
    diaEmCurso: Boolean,
    faltaDado: Boolean,
): SituacaoNutriente {
    val passouDoTeto = m.tipo == TipoMeta.FAIXA && consumido > (m.teto ?: Double.MAX_VALUE)
    return when {
        passouDoTeto || m.tipo == TipoMeta.MAXIMO && consumido > m.valor -> SituacaoNutriente.FORA
        m.ok(consumido) -> if (faltaDado && m.tipo == TipoMeta.MAXIMO) SituacaoNutriente.SEM_DADO else SituacaoNutriente.OK
        m.semCobranca -> SituacaoNutriente.SO_INFORMA
        faltaDado -> SituacaoNutriente.SEM_DADO
        aAlcancar(m, consumido, diaEmCurso) -> SituacaoNutriente.A_ALCANCAR
        else -> SituacaoNutriente.FORA
    }
}

/** Acima dessa parte das calorias do dia sem o dado, um total baixo não quer dizer que faltou. */
const val PARTE_SEM_DADO = 0.25

/** Sem o dado do nutriente, ou só com parte dele (uma receita incompleta). */
private fun semDado(n: Nutriente, a: Alimento) = n.ler(a.micros100) == 0.0 || n in a.incompletos

/** Se falta o dado deste nutriente em alimentos que somam mais de [PARTE_SEM_DADO] do dia. */
fun faltaDadoNoDia(m: MetaNutriente, registros: List<Registro>): Boolean {
    val n = m.nutriente ?: return false
    val sem = registros.filter { semDado(n, it.alimento) }.sumOf { it.kcal }
    return sem > registros.sumOf { it.kcal } * PARTE_SEM_DADO
}

/**
 * Os registros da TACO valem com a fibra, os minerais e as vitaminas da tabela de agora, pelo nome:
 * o lançado antes de eles entrarem no app, ou antes de um acerto na tabela, fica certo. O alimento
 * da TACO não se edita, então nada escrito à mão se perde. Os outros ficam como estão: o dado
 * deles não existe.
 */
fun comNutrientesDaTabela(registros: List<Registro>, tabela: List<Alimento>): List<Registro> {
    val porNome = tabela.associateBy { it.nome }
    return registros.map { r ->
        val a = r.alimento
        val atual = porNome[a.nome]?.takeIf { a.origem == ORIGEM_TACO } ?: return@map r
        r.copy(alimento = a.copy(micros100 = atual.micros100))
    }
}

/**
 * O período da média dos nutrientes: os 7 dias até [dia] (o que se está vendo), sem o de hoje,
 * que ainda não acabou. Vendo hoje, são os mesmos dias da "Sua semana".
 */
fun periodoDaMedia(dia: LocalDate, hoje: LocalDate): Pair<LocalDate, LocalDate> {
    val ate = minOf(dia, hoje.minusDays(1))
    return ate.minusDays(6) to ate
}

/**
 * Os registros dos dias que contam na média (os mesmos de [diasContados]) e quantos são eles.
 * Um dia só com o café puxaria a média para baixo.
 */
fun registrosDaMedia(
    registros: List<Registro>,
    metas: Map<String, Int>,
    metaDeHoje: Int,
    de: LocalDate,
    ate: LocalDate,
): Pair<List<Registro>, Int> {
    val dias = diasContados(registros, metas, metaDeHoje, de, ate).mapTo(HashSet()) { it.dia }
    return registros.filter { it.dia in dias } to dias.size
}

/** O que o cartão de nutrientes julga: um dia ([dias] = 1) ou a média por dia de vários. */
class NutrientesVistos(val registros: List<Registro>, val dias: Int = 1) {
    private val porDia = 1.0 / max(1, dias)
    val micros = registros.somarMicros().vezes(porDia)
    val acucar = Acucar.doDia(registros).let { it.copy(gramas = it.gramas * porDia) }
    val semSal = Sodio.semSalNoDia(registros)
    val semSodio = Sodio.semDadoNoDia(registros)
    val receitas = Sodio.receitasSemSodioNoDia(registros)
    val salLancado = Sodio.salLancado(registros)

    fun valor(m: MetaNutriente) = if (m.nome == MetasNutrientes.ACUCAR) acucar.gramas else m.ler(micros)

    /** Falta o dado de alguma parte da comida: o total real pode ser maior. */
    fun faltaDado(m: MetaNutriente) = when (m.nome) {
        MetasNutrientes.ACUCAR -> acucar.semDado.isNotEmpty()
        MetasNutrientes.SODIO -> semSal.isNotEmpty() || semSodio.isNotEmpty() || receitas.isNotEmpty()
        else -> faltaDadoNoDia(m, registros)
    }
}

/** Quanto de um nutriente veio de um alimento. */
data class Parte(val nome: String, val valor: Double)

/**
 * De onde veio: o total que o cartão mostra, as partes (da maior para a menor) e os alimentos sem o
 * dado (ou só com parte dele).
 */
data class DeOndeVem(val partes: List<Parte>, val total: Double, val semDado: List<String>) {
    /**
     * As linhas da janela: as [maximo] maiores partes e, numa só, o que falta para o total, com as
     * outras e as que são pequenas demais para aparecer pelo nome.
     */
    fun linhas(maximo: Int): List<Parte> {
        // Juntar um alimento só não encurtaria a lista.
        val listadas = if (partes.size > maximo + 1) partes.take(maximo) else partes
        val resto = total - listadas.sumOf { it.valor }
        // Menos de 0,5% do total apareceria como 0%.
        return if (listadas.isNotEmpty() && resto >= total / 200) {
            listadas + Parte("Outros alimentos", resto)
        } else {
            listadas
        }
    }
}

/** Abaixo disto do alvo, a parte de um alimento não aparece (o zero informado vem como quase zero). */
private const val PARTE_QUE_APARECE = 0.005

/** Quanto veio deste registro (null sem o dado) e se é só parte do que ele tem. */
private fun noRegistro(m: MetaNutriente, r: Registro): Pair<Double?, Boolean> {
    val a = r.alimento
    return when {
        m.nome == MetasNutrientes.ACUCAR -> when (val por100 = Acucar.por100(a)) {
            // A receita incompleta soma o açúcar que se sabe, como no total do dia.
            null -> (a.micros100.acucar * r.gramas / 100).takeIf { a.origem == ORIGEM_RECEITA_INCOMPLETA } to true
            else -> por100 * r.gramas / 100 to false
        }
        m.nome == MetasNutrientes.SODIO && Sodio.semDado(a) -> null to true
        m.nutriente != null && m.nutriente.ler(a.micros100) == 0.0 -> null to true
        // O zero informado não é nada: somado, muito refrigerante viraria fonte de vitamina.
        m.nutriente != null && m.nutriente.ler(a.micros100) <= ZERO_INFORMADO -> 0.0 to (m.nutriente in a.incompletos)
        else -> m.ler(r.micros) to (m.nutriente != null && m.nutriente in a.incompletos)
    }
}

/** Os alimentos que trouxeram o nutriente, em quantidade por dia. */
fun deOndeVem(m: MetaNutriente, vistos: NutrientesVistos): DeOndeVem {
    val porNome = LinkedHashMap<String, Double>()
    val semDado = LinkedHashSet<String>()
    vistos.registros.forEach { r ->
        val (valor, falta) = noRegistro(m, r)
        if (valor != null) porNome.merge(r.alimento.nome, valor / max(1, vistos.dias), Double::plus)
        if (falta) semDado += r.alimento.nome
    }
    val partes = porNome.entries.filter { it.value >= m.valor * PARTE_QUE_APARECE }
        .map { Parte(it.key, it.value) }
        .sortedWith(compareByDescending<Parte> { it.valor }.thenBy { it.nome })
    return DeOndeVem(partes, porNome.values.sum(), semDado.toList())
}

/** Comidas do dia a dia e quantas medidas caseiras fazem uma porção delas. */
internal val PORCOES_DO_DIA_A_DIA: List<Pair<String, Double>> = listOf(
    "Feijão, carioca, cozido" to 1.0,
    "Feijão, preto, cozido" to 1.0,
    "Lentilha, cozida" to 1.0,
    "Arroz, integral, cozido" to 4.0,
    "Aveia, flocos, crua" to 3.0,
    "Pão, trigo, forma, integral" to 2.0,
    "Carne, bovina, patinho, sem gordura, grelhado" to 1.0,
    "Frango, peito, sem pele, grelhado" to 1.0,
    "Porco, pernil, assado" to 2.0,
    // Uma só: duas já dão mais de um quarto do limite de sódio do dia.
    "Sardinha, conserva em óleo" to 1.0,
    "Salmão, sem pele, fresco, grelhado" to 1.0,
    "Merluza, filé, assado" to 1.0,
    "Atum, conserva em óleo" to 4.0,
    "Ovo, de galinha, inteiro, cozido/10minutos" to 2.0,
    "Leite, de vaca, desnatado, pó" to 2.0,
    "Iogurte, natural, desnatado" to 1.0,
    "Iogurte, natural" to 1.0,
    "Queijo, minas, frescal" to 1.0,
    "Queijo, mozarela" to 2.0,
    "Banana, prata, crua" to 1.0,
    "Laranja, pêra, crua" to 1.0,
    "Mexerica, Rio, crua" to 1.0,
    "Mamão, Papaia, cru" to 1.0,
    "Goiaba, vermelha, com casca, crua" to 1.0,
    "Kiwi, cru" to 1.0,
    "Acerola, crua" to 5.0,
    "Caju, cru" to 1.0,
    "Abacate, cru" to 3.0,
    "Manga, Palmer, crua" to 3.0,
    "Morango, cru" to 8.0,
    "Melancia, crua" to 1.0,
    "Maçã, Fuji, com casca, crua" to 1.0,
    "Couve, manteiga, refogada" to 3.0,
    "Espinafre, Nova Zelândia, refogado" to 3.0,
    "Brócolis, cozido" to 5.0,
    "Abóbora, cabotian, cozida" to 3.0,
    "Cenoura, cozida" to 3.0,
    "Beterraba, cozida" to 3.0,
    "Couve-flor, cozida" to 3.0,
    "Tomate, com semente, cru" to 5.0,
    "Batata, doce, cozida" to 2.0,
    "Batata, inglesa, cozida" to 4.0,
    "Mandioca, cozida" to 1.0,
    "Castanha-do-Brasil, crua" to 1.0,
    "Castanha-de-caju, torrada, salgada" to 10.0,
    "Amendoim, torrado, salgado" to 1.0,
    "Linhaça, semente" to 1.0,
    "Noz, crua" to 4.0,
    "Soja, extrato solúvel, natural, fluido" to 1.0,
    "Soja, queijo (tofu)" to 3.0,
)

/**
 * O que conta contra um limite nas sugestões: o que está em tela ou o de hoje, o que for maior.
 * Na média ou num dia passado, o que já foi comido hoje também pesa.
 */
fun comidoParaSugerir(vistos: NutrientesVistos, hoje: NutrientesVistos): (MetaNutriente) -> Double =
    { m -> max(vistos.valor(m), hoje.valor(m)) }

/** Um alimento com bastante do nutriente: a porção e quanto dele ela traz. */
data class BoaFonte(val alimento: Alimento, val porcoes: Porcoes, val valor: Double)

/** Menos que esta parte do alvo numa porção não é bastante. */
private const val FONTE_MINIMA = 0.10
private const val FONTES_LISTADAS = 6

/** De um limite já passado, menos que esta parte numa porção não pesa. */
private const val PARTE_DO_TETO_QUE_PESA = 0.05

/** A vitamina D do leite em pó é a do enriquecido; o comum quase não tem. */
private val FONTE_QUE_NAO_VALE = mapOf(Nutriente.VITAMINA_D to setOf("Leite, de vaca, desnatado, pó"))

/**
 * As comidas do dia a dia com mais do nutriente, por porção. Para um limite (açúcar, sódio) não há
 * o que sugerir. Nenhuma faz passar de um limite superior, contando o que já entrou ([jaComeu]: no
 * dia, ou na média). [fora] tira o que a pessoa deixou de comer.
 */
fun ondeTemBastante(
    m: MetaNutriente,
    metas: List<MetaNutriente>,
    tabela: List<Alimento>,
    medidas: Map<String, List<Medida>>,
    jaComeu: (MetaNutriente) -> Double = { 0.0 },
    fora: (Alimento) -> Boolean = { false },
): List<BoaFonte> {
    if (m.tipo == TipoMeta.MAXIMO) return emptyList()
    val porNome = tabela.associateBy { it.nome }
    val comTeto = metas.filter { it.teto != null }
    val naoVale = m.nutriente?.let { FONTE_QUE_NAO_VALE[it] }.orEmpty()
    return PORCOES_DO_DIA_A_DIA.mapNotNull { (nome, vezes) ->
        val a = porNome[nome]?.takeIf { nome !in naoVale && !fora(it) } ?: return@mapNotNull null
        val doAlimento = medidas[nome].orEmpty()
        val medida = doAlimento.firstOrNull { it.padrao } ?: doAlimento.firstOrNull() ?: return@mapNotNull null
        val porcoes = Porcoes(medida, vezes)
        val micros = a.micros(porcoes.gramas)
        val passa = comTeto.any { t ->
            val v = t.ler(micros)
            val teto = t.teto!!
            v > teto || jaComeu(t) + v > teto && (t.nome == m.nome || v >= teto * PARTE_DO_TETO_QUE_PESA)
        }
        val valor = m.ler(micros)
        if (passa || valor < m.valor * FONTE_MINIMA) null else BoaFonte(a, porcoes, valor)
    }
        .sortedByDescending { it.valor }
        .distinctBy { it.alimento.nome.substringBefore(",") }
        .take(FONTES_LISTADAS)
}

/** Quantos nutrientes em falta o cartão fechado cita pelo nome. */
private const val NUTRIENTES_EM_FALTA_CITADOS = 3

/**
 * O cartão de nutrientes fechado, em até 2 linhas. Na 1ª, os limites (açúcar e sódio, e as faixas
 * que passaram do teto). Na 2ª, os mínimos mais longe de serem alcançados (a menor parte do alvo já
 * comida), sem a vitamina D, que vem do sol, e sem os que estão com dado faltando. [valorDe]: o
 * quanto entrou de cada um. Sem nada lançado ([lancou] falso), só isso.
 */
fun resumoDosNutrientes(
    situacoes: List<Pair<MetaNutriente, SituacaoNutriente>>,
    valorDe: (MetaNutriente) -> Double,
    diaEmCurso: Boolean,
    lancou: Boolean,
): String {
    if (!lancou) return "Nada lançado ainda."
    // Só a primeira letra: "vitamina A", "vitamina B12".
    fun nomes(lista: List<Pair<MetaNutriente, SituacaoNutriente>>) =
        lista.map { it.first.nome.replaceFirstChar { c -> c.lowercase() } }
    fun emLista(n: List<String>) =
        if (n.size < 2) n.joinToString() else n.dropLast(1).joinToString(", ") + " e " + n.last()
    fun frase(n: List<String>) = emLista(n).replaceFirstChar { it.uppercase() }

    val limites = situacoes.filter { it.first.tipo == TipoMeta.MAXIMO }
    val passaram = situacoes.filter { (m, _) ->
        when (m.tipo) {
            TipoMeta.MAXIMO -> valorDe(m) > m.valor
            TipoMeta.FAIXA -> valorDe(m) > (m.teto ?: Double.MAX_VALUE)
            TipoMeta.MINIMO -> false
        }
    }
    val incompletos = limites.filter { it.second == SituacaoNutriente.SEM_DADO }
    val primeira = buildList {
        if (passaram.isNotEmpty()) add("${frase(nomes(passaram))} acima do limite")
        if (incompletos.isNotEmpty()) {
            add("${frase(nomes(incompletos))} ${if (incompletos.size > 1) "incompletos" else "incompleto"}")
        }
        if (isEmpty() && limites.isNotEmpty()) add("${frase(nomes(limites))} dentro do limite")
    }.joinToString(" · ")

    val faltam = situacoes.filter { (m, s) ->
        m.tipo != TipoMeta.MAXIMO && !m.semCobranca && s != SituacaoNutriente.SEM_DADO && valorDe(m) < m.valor
    }.sortedBy { valorDe(it.first) / it.first.valor }.take(NUTRIENTES_EM_FALTA_CITADOS)
    // O mínimo sem dado fica fora das faltas, mas não dá para dizer que está na meta.
    val semDado = situacoes.any { (m, s) -> m.tipo != TipoMeta.MAXIMO && s == SituacaoNutriente.SEM_DADO }
    val segunda = when {
        faltam.isEmpty() && semDado -> "O resto está na meta ou sem dado (❔)."
        faltam.isEmpty() -> "O resto está na meta."
        diaEmCurso -> "Falta mais: ${emLista(nomes(faltam))}"
        else -> "Ficou mais longe: ${emLista(nomes(faltam))}"
    }
    return listOf(primeira, segunda).filter { it.isNotEmpty() }.joinToString("\n")
}

object MetasNutrientes {
    /** O açúcar não vem na TACO: o resumo conta ele à parte (objeto Acucar). */
    const val ACUCAR = "Açúcar"
    const val SODIO = "Sódio"
    const val FIBRA_MINIMA = 25.0

    /** As metas do nutri_bot, por idade e sexo (DRIs), na ordem em que aparecem no resumo. */
    fun de(p: Perfil, anoAtual: Int): List<MetaNutriente> {
        val idade = p.idade(anoAtual)
        val mulher = p.sexo == Sexo.FEMININO
        val minerais = GrupoNutriente.MINERAIS
        val vitaminas = GrupoNutriente.VITAMINAS

        /** Mineral ou vitamina dos novos: mínimo (ou faixa) e o dado conferido alimento por alimento. */
        fun novo(
            nome: String,
            emoji: String,
            n: Nutriente,
            alvo: Double,
            grupo: GrupoNutriente,
            unidade: String = "mg",
            teto: Double? = null,
            semCobranca: Boolean = false,
        ) = MetaNutriente(
            nome, emoji, unidade, if (teto == null) TipoMeta.MINIMO else TipoMeta.FAIXA, alvo, teto, grupo, n,
            semCobranca, n.ler,
        )

        fun minimo(
            nome: String,
            emoji: String,
            alvo: Double,
            grupo: GrupoNutriente,
            ler: (Micros) -> Double,
        ) = MetaNutriente(nome, emoji, "mg", TipoMeta.MINIMO, alvo, grupo = grupo, ler = ler)

        return listOf(
            MetaNutriente("Fibras", "🌾", "g", TipoMeta.MINIMO, FIBRA_MINIMA) { it.fibra },
            MetaNutriente(ACUCAR, "🍬", "g", TipoMeta.MAXIMO, 50.0) { it.acucar },
            MetaNutriente(SODIO, "🧂", "mg", TipoMeta.MAXIMO, 2000.0) { it.sodio },
            minimo(
                "Cálcio", "🥛",
                if (mulher) (if (idade >= 51) 1200.0 else 1000.0) else (if (idade >= 71) 1200.0 else 1000.0),
                minerais,
            ) { it.calcio },
            minimo("Ferro", "🧲", if (mulher && idade < 51) 18.0 else 8.0, minerais) { it.ferro },
            novo(
                "Magnésio", "🥜", Nutriente.MAGNESIO,
                if (mulher) (if (idade <= 30) 310.0 else 320.0) else (if (idade <= 30) 400.0 else 420.0),
                minerais,
            ),
            minimo("Zinco", "🥩", if (mulher) 8.0 else 11.0, minerais) { it.zinco },
            minimo("Potássio", "🍌", 3500.0, minerais) { it.potassio },
            novo("Fósforo", "🐟", Nutriente.FOSFORO, 700.0, minerais),
            // Castanha-do-pará passa do teto com poucas unidades.
            novo("Selênio", "🌰", Nutriente.SELENIO, 55.0, minerais, "mcg", teto = 400.0),
            novo("Cobre", "🫘", Nutriente.COBRE, 0.9, minerais),
            novo("Manganês", "🍍", Nutriente.MANGANES, if (mulher) 1.8 else 2.3, minerais),
            MetaNutriente(
                "Vitamina A", "🥕", "mcg", TipoMeta.FAIXA, if (mulher) 700.0 else 900.0, 3000.0, vitaminas,
            ) { it.vitaminaA },
            minimo("Vitamina C", "🍊", if (mulher) 75.0 else 90.0, vitaminas) { it.vitaminaC },
            novo(
                "Vitamina D", "☀️", Nutriente.VITAMINA_D, if (idade > 70) 20.0 else 15.0, vitaminas, "mcg",
                semCobranca = true,
            ),
            novo("Vitamina E", "🥑", Nutriente.VITAMINA_E, 15.0, vitaminas),
            novo("Vitamina B1", "🍚", Nutriente.VITAMINA_B1, if (mulher) 1.1 else 1.2, vitaminas),
            novo("Vitamina B2", "🥚", Nutriente.VITAMINA_B2, if (mulher) 1.1 else 1.3, vitaminas),
            novo("Vitamina B3", "🍗", Nutriente.VITAMINA_B3, if (mulher) 14.0 else 16.0, vitaminas),
            novo(
                "Vitamina B6", "🍠", Nutriente.VITAMINA_B6,
                if (idade <= 50) 1.3 else if (mulher) 1.5 else 1.7, vitaminas,
            ),
            novo("Folato (B9)", "🥬", Nutriente.FOLATO, 400.0, vitaminas, "mcg"),
            novo("Vitamina B12", "🍤", Nutriente.VITAMINA_B12, 2.4, vitaminas, "mcg"),
        )
    }
}

/** Como a pessoa se sentiu na semana, no check-in das fases. */
enum class Sensacao(val titulo: String) {
    FOME_FRAQUEZA("😫 Muita fome / Fraqueza"),
    EQUILIBRIO("😐 Fome moderada / Energia OK"),
    ENERGIA_ALTA("😎 Sem fome / Energia alta"),
}

/** O diagnóstico do check-in e as fases que fazem sentido escolher a seguir (a atual sempre entra). */
data class Conselho(val diagnostico: String, val recomendacao: String, val fases: List<Fase>)

object CheckIn {
    const val DIAS = 7L

    /** Já passou uma semana na fase (só para quem quer emagrecer ou ganhar massa). */
    fun pendente(p: Perfil, hoje: LocalDate): Boolean {
        if (p.objetivo == Objetivo.MANTER || p.metaManualKcal != null) return false
        val inicio = p.inicioFase?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return ChronoUnit.DAYS.between(inicio, hoje) >= DIAS
    }

    /**
     * Os botões do check-in. [diasNaFase3] (só depois de 2 semanas nela): manda voltar.
     * [mudandoRapido]: o peso muda rápido demais pela balança, e avançar de fase não é opção.
     */
    fun conselho(sensacao: Sensacao, fase: Fase, diasNaFase3: Long? = null, mudandoRapido: Boolean = false): Conselho {
        if (fase == Fase.DRASTICA && diasNaFase3 != null) {
            return Conselho(
                "Você está há $diasNaFase3 dias na Fase 3.",
                "A Fase 3 é para uso pontual: o mais seguro agora é voltar para a Fase 2.",
                listOf(Fase.IDEAL, Fase.DRASTICA),
            )
        }
        val normal = conselhoPelaSensacao(sensacao, fase)
        if (!mudandoRapido || normal.fases.none { it.numero > fase.numero }) return normal
        return Conselho(
            normal.diagnostico,
            "O peso está mudando rápido demais: não é hora de avançar de fase.",
            normal.fases.filter { it.numero <= fase.numero }.ifEmpty { listOf(fase) },
        )
    }

    private fun conselhoPelaSensacao(sensacao: Sensacao, fase: Fase): Conselho {
        val anterior = Fase.entries.firstOrNull { it.numero == fase.numero - 1 }
        val proxima = Fase.entries.firstOrNull { it.numero == fase.numero + 1 }
        return when (sensacao) {
            Sensacao.FOME_FRAQUEZA -> Conselho(
                "Seu corpo está sinalizando um nível alto de estresse.",
                "O ideal agora é recuar ou manter a fase atual, protegendo os músculos e o metabolismo antes de novas mudanças.",
                listOfNotNull(anterior, fase),
            )
            Sensacao.EQUILIBRIO -> Conselho(
                "Você chegou a um ótimo ponto de equilíbrio.",
                "O mais seguro é manter esta fase para consolidar os resultados.",
                listOfNotNull(fase, proxima),
            )
            Sensacao.ENERGIA_ALTA -> Conselho(
                "Você está com uma excelente reserva de energia.",
                "Com essa disposição, dá para avançar para a próxima fase, se quiser acelerar.",
                listOfNotNull(proxima, fase),
            )
        }
    }
}

/** Abaixo disso a dieta deixa de ser segura sem acompanhamento. */
fun minimoSeguro(sexo: Sexo) = if (sexo == Sexo.MASCULINO) 1500 else 1200

fun avisoDaMetaManual(kcal: Int?, sexo: Sexo): String? =
    if (kcal != null && kcal < minimoSeguro(sexo)) {
        "⚠️ Abaixo de ${if (sexo == Sexo.MASCULINO) "1.500" else "1.200"} kcal, só com acompanhamento médico."
    } else {
        null
    }

// --- Ajustes: a meta explicada e os quadros fechados numa linha ---

/**
 * De onde sai a meta, em Ajustes: o gasto do dia, o que a fase tira ou soma, o ajuste da balança
 * e o mínimo seguro. O nome da fórmula fica só nas fontes: não ajuda a entender a conta.
 */
fun explicacaoDaMeta(p: Perfil, anoAtual: Int, escrever: (Int) -> String): String {
    if (p.metaManualKcal != null) return "Meta digitada por você."
    if (!p.preenchido) return "Preencha altura e peso para calcular."
    val gasto = "Você gasta cerca de ${escrever(Calculos.gastoDiario(p, anoAtual).roundToInt())} kcal por dia"
    val noMinimo = Calculos.metaNoMinimoSeguro(p, anoAtual)
    val minimo = "A meta parou no mínimo seguro de ${escrever(minimoSeguro(p.sexo))} kcal."
    if (p.objetivo == Objetivo.MANTER) {
        // No mínimo seguro a meta já não é o gasto.
        return if (noMinimo) "$gasto. $minimo" else "$gasto; a meta é igual ao gasto."
    }
    val verbo = if (p.objetivo == Objetivo.PERDER) "tira" else "soma"
    return listOfNotNull(
        "$gasto; o app $verbo ${escrever(p.fase.ajusteKcal)} (fase ${p.fase.numero}).",
        // Numa frase à parte: emendado no "tira", um "e mais 100" se leria como tirar mais 100.
        p.ajusteKcal.takeIf { it != 0 }
            ?.let { "Ajuste da balança: ${if (it > 0) "+" else "−"}${escrever(abs(it))} kcal." },
        minimo.takeIf { noMinimo },
    ).joinToString(" ")
}

/** O quadro Perfil fechado, numa linha. [numero] escreve o peso e a altura como na tela. */
fun resumoDoPerfil(p: Perfil, anoAtual: Int, numero: (Double) -> String): String {
    if (!p.preenchido) {
        val falta = listOfNotNull("a altura".takeIf { p.alturaCm <= 0 }, "o peso".takeIf { p.pesoKg <= 0 })
        return "Falta preencher ${falta.joinToString(" e ")}."
    }
    return listOfNotNull(
        p.sexo.titulo,
        "${p.idade(anoAtual)} anos",
        "${numero(p.alturaCm)} cm",
        "${numero(p.pesoKg)} kg",
        p.pesoMetaKg.takeIf { it > 0 }?.let { "peso meta ${numero(it)} kg" },
    ).joinToString(" · ")
}

/** O quadro Objetivo e fase fechado: o objetivo e o que acerta a meta, a fase ou o número à mão. */
fun resumoDoObjetivo(p: Perfil, escrever: (Int) -> String): String {
    val meta = p.metaManualKcal
    val plano = when {
        meta != null -> "meta à mão de ${escrever(meta)} kcal"
        p.objetivo == Objetivo.MANTER -> null
        else -> {
            val sinal = if (p.objetivo == Objetivo.PERDER) "−" else "+"
            // O espaço que não quebra deixa o número e o "kcal" na mesma linha.
            "fase ${p.fase.numero}, ${p.fase.nome} ($sinal${escrever(p.fase.ajusteKcal)}\u00A0kcal)"
        }
    }
    return listOfNotNull(p.objetivo.titulo, plano).joinToString(" · ")
}

/** O quadro Água e jejum fechado: a meta de água que vale (à mão ou pelo peso), o copo e o jejum. */
fun resumoDaAguaEJejum(p: Perfil, escrever: (Int) -> String): String =
    "Água ${escrever(Calculos.metaAguaMl(p))} ml por dia · copo de ${escrever(p.copoMl)} ml · " +
        "jejum de ${p.metaJejumHoras} h"

// --- Ajustes: valor fora da faixa é quase sempre erro de digitação ---

/**
 * O que está errado num campo de Ajustes, ou null. Fora destas faixas a meta sairia errada sem
 * a pessoa perceber (altura 1,75 em vez de 175, ano 90, peso com um zero a mais). Campo vazio
 * passa: é perfil ainda por preencher.
 */
object Conferir {
    fun altura(texto: String, cm: Double?) =
        fora(texto, cm, 100.0, 250.0, "Altura em centímetros, de 100 a 250 (1,75 m é 175).")

    fun peso(texto: String, kg: Double?) = fora(texto, kg, 20.0, 400.0, "Peso em quilos, de 20 a 400.")

    fun ano(texto: String, anoAtual: Int): String? {
        if (texto.isBlank()) return null
        val ano = texto.trim().toIntOrNull()
        return if (ano != null && anoAtual - ano in 10..110) null else "Ano com 4 dígitos, como 1990."
    }

    fun calorias(texto: String, kcal: Int?) =
        fora(texto, kcal?.toDouble(), 500.0, 10_000.0, "De 500 a 10.000 kcal.")

    fun agua(texto: String, ml: Int?) =
        fora(texto, ml?.toDouble(), 500.0, 10_000.0, "De 500 a 10.000 ml (2 litros são 2000).")

    fun copo(texto: String, ml: Int?) = fora(texto, ml?.toDouble(), 50.0, 2_000.0, "De 50 a 2.000 ml.")

    fun jejum(texto: String, horas: Double?) = fora(texto, horas, 1.0, 72.0, "De 1 a 72 horas.")

    private fun fora(texto: String, valor: Double?, min: Double, max: Double, erro: String): String? =
        if (texto.isBlank() || (valor != null && valor in min..max)) null else erro
}

// --- A balança: a média do peso, a semana e a meta conferida com o peso ---

/** Um peso sozinho sobe e desce com água e sal: o app olha a média destes dias. */
const val DIAS_DA_MEDIA = 7L

/** A Fase 3 por mais de 2 semanas pede o aviso de voltar (a regra do nutri_bot). */
const val DIAS_MAXIMOS_NA_FASE_3 = 14L

/** Depois de "Continuar por enquanto" e de "Ainda não", o aviso espera estes dias. */
const val DIAS_SEM_AVISO_DA_FASE_3 = 3L
const val DIAS_SEM_AVISO_DA_META = 14L

private fun diasDesde(dia: String?, hoje: LocalDate): Long? =
    dia?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { ChronoUnit.DAYS.between(it, hoje) }

/** Os pesos: (dia yyyy-MM-dd, kg), do mais antigo ao mais novo, como o banco devolve. */
object Balanca {
    fun entre(pesos: List<Pair<String, Double>>, de: LocalDate, ate: LocalDate): List<Double> {
        val periodo = de.toString()..ate.toString()
        return pesos.filter { it.first in periodo }.map { it.second }
    }

    /** A média das pesagens nos [DIAS_DA_MEDIA] dias que terminam em [ate]; null sem nenhuma neles. */
    fun media(pesos: List<Pair<String, Double>>, ate: LocalDate): Double? =
        entre(pesos, ate.minusDays(DIAS_DA_MEDIA - 1), ate).takeIf { it.isNotEmpty() }?.average()

    /**
     * O quanto mudou desde o começo: a média dos 7 dias da primeira pesagem contra a dos 7 dias
     * da última, com pelo menos 14 dias entre elas (um dia sozinho sobe e desce com água e sal).
     */
    fun desdeOComeco(pesos: List<Pair<String, Double>>): Double? {
        val primeiro = pesos.firstOrNull()?.first?.let { LocalDate.parse(it) } ?: return null
        val ultimo = LocalDate.parse(pesos.last().first)
        if (ChronoUnit.DAYS.between(primeiro, ultimo) < 2 * DIAS_DA_MEDIA) return null
        val inicio = entre(pesos, primeiro, primeiro.plusDays(DIAS_DA_MEDIA - 1)).average()
        return media(pesos, ultimo)?.let { it - inicio }
    }

    /** A média de 7 dias no dia de cada pesagem: a linha do gráfico. */
    fun tendencia(pesos: List<Pair<String, Double>>): List<Double> =
        pesos.map { media(pesos, LocalDate.parse(it.first)) ?: it.second }

    /**
     * Quanto falta para a meta no sentido do objetivo; zero ou menos = chegou. Null sem
     * meta ou em "Manter". Compara com uma casa, como a tela mostra: a meta volta das
     * preferências com casas a mais (72,7 vira 72,699997).
     */
    fun falta(objetivo: Objetivo, peso: Double, meta: Double): Double? = when {
        meta <= 0 || objetivo == Objetivo.MANTER -> null
        objetivo == Objetivo.PERDER -> umaCasaDecimal(peso) - umaCasaDecimal(meta)
        else -> umaCasaDecimal(meta) - umaCasaDecimal(peso)
    }

    private fun umaCasaDecimal(x: Double) = Math.round(x * 10) / 10.0

    /**
     * A frase da aba Peso sobre a meta ([peso]: a média ou o último). "Meta atingida" só com
     * alguma pesagem do outro lado; sem isso, a meta não combina com o objetivo.
     */
    fun textoDaMeta(
        objetivo: Objetivo,
        peso: Double,
        meta: Double,
        pesos: List<Pair<String, Double>>,
        kg: (Double) -> String,
    ): String {
        val falta = falta(objetivo, peso, meta)
        return when {
            falta == null && abs(peso - meta) < 0.05 -> "Você está na meta."
            falta == null -> "${kg(abs(peso - meta))} kg ${if (peso > meta) "acima" else "abaixo"} da meta."
            falta > 0 -> "Faltam ${kg(falta)} kg para a meta."
            pesos.any { (falta(objetivo, it.second, meta) ?: 0.0) > 0 } -> "🎉 Meta atingida."
            falta == 0.0 -> "Você está na meta."
            else -> "O peso meta não combina com o objetivo \"${objetivo.titulo}\": confira em Ajustes."
        }
    }

    /**
     * A média, quando ela chegou na meta e alguma pesagem estava do outro lado (começar já
     * abaixo da meta não é chegar).
     */
    fun chegouNaMeta(objetivo: Objetivo, meta: Double, pesos: List<Pair<String, Double>>, hoje: LocalDate): Double? {
        val media = media(pesos, hoje) ?: return null
        val falta = falta(objetivo, media, meta) ?: return null
        if (falta > 0 || pesos.none { (falta(objetivo, it.second, meta) ?: 0.0) > 0 }) return null
        return media
    }

    /** Só o peso mais novo atualiza o do perfil, que calcula as metas: um dia passado não. */
    fun ehOMaisRecente(pesos: List<Pair<String, Double>>, dia: String): Boolean =
        pesos.isEmpty() || dia >= pesos.last().first

    /** Em "Manter", quanto a média passou da meta, quando passou 2 kg ou mais. */
    fun subiuEmManter(objetivo: Objetivo, meta: Double, pesos: List<Pair<String, Double>>, hoje: LocalDate): Double? {
        if (objetivo != Objetivo.MANTER || meta <= 0) return null
        val media = media(pesos, hoje) ?: return null
        return (media - meta).takeIf { it >= 2.0 }
    }
}

/** Um dia do diário que entra nas médias: o que foi comido e a meta daquele dia. */
data class DiaContado(val dia: String, val kcal: Double, val prot: Double, val meta: Int)

/**
 * Os dias de [de] a [ate] anotados de verdade: com 3 refeições ou mais, ou pelo menos 60%
 * da meta (um dia só com o café puxaria a média para baixo). A meta de cada dia é a que
 * valeu nele ([metas]) ou, sem ela anotada, a de hoje.
 */
fun diasContados(
    registros: List<Registro>,
    metas: Map<String, Int>,
    metaDeHoje: Int,
    de: LocalDate,
    ate: LocalDate,
): List<DiaContado> {
    val periodo = de.toString()..ate.toString()
    return registros.filter { it.dia in periodo }.groupBy { it.dia }.mapNotNull { (dia, doDia) ->
        val meta = metas[dia] ?: metaDeHoje
        val kcal = doDia.sumOf { it.kcal }
        if (doDia.map { it.refeicao }.distinct().size < 3 && kcal < meta * 0.6) {
            null
        } else {
            DiaContado(dia, kcal, doDia.sumOf { it.prot }, meta)
        }
    }.sortedBy { it.dia }
}

/** Os 7 dias até ontem (o de hoje ainda não acabou) e o peso pela média. */
data class Semana(val dias: List<DiaContado>, val peso: Double?, val pesoAntes: Double?) {
    val mediaKcal get() = dias.map { it.kcal }.takeIf { it.isNotEmpty() }?.average()
    val mediaProt get() = dias.map { it.prot }.takeIf { it.isNotEmpty() }?.average()
    val diasNaFaixa get() = dias.count { it.kcal in Calculos.faixaKcal(it.meta) }
    val mudancaDoPeso get() = if (peso != null && pesoAntes != null) peso - pesoAntes else null
}

fun semana(
    registros: List<Registro>,
    metas: Map<String, Int>,
    metaDeHoje: Int,
    pesos: List<Pair<String, Double>>,
    hoje: LocalDate,
) = Semana(
    diasContados(registros, metas, metaDeHoje, hoje.minusDays(7), hoje.minusDays(1)),
    Balanca.media(pesos, hoje),
    Balanca.media(pesos, hoje.minusDays(DIAS_DA_MEDIA)),
)

/** "+0,6 kg", "−0,6 kg" ou "0,0 kg": quanto o peso mudou, com o sinal. [kg] escreve como a tela. */
fun variacaoDoPeso(mudanca: Double, kg: (Double) -> String): String {
    val tamanho = kg(abs(mudanca))
    // O que arredonda para zero vai sem sinal: "-0,0" não quer dizer nada.
    val sinal = when {
        tamanho == kg(0.0) -> ""
        mudanca > 0 -> "+"
        else -> "−"
    }
    return "$sinal$tamanho kg"
}

/**
 * O cartão "Sua semana" da aba Peso, em linhas curtas: os dias anotados, as médias contra o que
 * vale hoje e o peso pela média. Sem dia anotado, uma frase só no lugar das calorias.
 */
fun linhasDaSemana(
    s: Semana,
    metaDeHoje: Int,
    proteinaComTeto: Boolean,
    inteiro: (Double) -> String,
    kg: (Double) -> String,
): List<String> = buildList {
    val media = s.mediaKcal
    if (media == null) {
        add("Nenhum dia anotado nos 7 dias até ontem (vale o dia com 3 refeições ou mais).")
    } else {
        val faixa = Calculos.faixaKcal(metaDeHoje)
        add("Os 7 dias até ontem")
        add("Dias anotados: ${s.dias.size} · na faixa: ${s.diasNaFaixa}")
        add("Média: ${inteiro(media)} kcal (faixa de hoje: ${inteiro(faixa.min)} a ${inteiro(faixa.max)})")
        s.mediaProt?.let {
            val prot = Calculos.faixaProt(Calculos.metaMacros(metaDeHoje))
            // No modo seguro da jornada a proteína também tem teto.
            val alvo = if (proteinaComTeto) {
                "de ${inteiro(prot.min)} a ${inteiro(prot.max)} g"
            } else {
                "pelo menos ${inteiro(prot.min)} g"
            }
            add("Proteína: ${inteiro(it)} g por dia ($alvo)")
        }
    }
    s.peso?.let { peso ->
        val mudou = s.mudancaDoPeso?.let { " (${variacaoDoPeso(it, kg)} em uma semana)" }.orEmpty()
        add("Peso pela média: ${kg(peso)} kg$mudou")
    }
}

/**
 * Onde escrever o maior e o menor peso à esquerda do gráfico: o alto de cada texto, em pixels,
 * com [yMaior] e [yMenor] na altura de cada peso e [texto] a altura da letra. Quando os dois se
 * atropelariam (pesos quase iguais, ou a meta longe espremendo a linha), o maior fica logo acima e
 * o menor logo abaixo do meio deles; nenhum sai do gráfico.
 */
fun lugarDosPesos(yMaior: Float, yMenor: Float, texto: Float, altura: Float): Pair<Float, Float> {
    val juntos = yMenor - yMaior < texto
    val meio = (yMaior + yMenor) / 2
    // Primeiro o maior, deixando lugar para o menor embaixo dele.
    val maior = (if (juntos) meio - texto else yMaior - texto / 2).coerceIn(0f, max(0f, altura - 2 * texto))
    val menor = if (juntos) maior + texto else yMenor - texto / 2
    return maior to menor.coerceIn(maior + texto, max(maior + texto, altura - texto))
}

/** PARADO: a média quase não andou; CONTRARIO: andou para o outro lado do objetivo. */
enum class SinalDaBalanca { PARADO, CONTRARIO, RAPIDO_DEMAIS }

/** O que foi comido, na média dos dias anotados, contra a faixa de cada dia. */
enum class Consumo { ABAIXO, NA_FAIXA, ACIMA }

/**
 * [mudancaKg]: a média desta semana menos a de 2 semanas antes. [ajusteKcal]: o que somar na
 * meta; 0 = sem botão (comendo fora da faixa, o primeiro passo é voltar para ela).
 */
data class AvisoDaBalanca(
    val tipo: SinalDaBalanca,
    val mudancaKg: Double,
    val ajusteKcal: Int,
    val consumo: Consumo = Consumo.NA_FAIXA,
)

const val PASSO_DO_AJUSTE = 100

/** Um ajuste que o mínimo seguro corta para menos que isto não vale um botão. */
const val MENOR_AJUSTE = 50

/** Entre uma resposta e o próximo aviso da balança, e o prazo que ela olha. */
const val DIAS_ENTRE_AJUSTES = 21L

/** Dias anotados, dos últimos 21, para o app confiar no diário ao olhar a balança. */
const val DIAS_ANOTADOS_PARA_O_AJUSTE = 15

/** Menos que isto em 2 semanas é peso parado. */
const val PARADO_KG = 0.2

/**
 * A meta conferida com a balança: o peso parado (ou andando para o outro lado) há 3 semanas,
 * ou mudando rápido demais, vira uma sugestão de 100 kcal, nunca uma mudança sozinha. Precisa
 * de 2 pesagens na 1ª e na 3ª semana e do diário anotado em 15 dos 21 dias. Quem já chegou
 * ao peso meta não recebe sugestão de apertar mais.
 */
fun conferirNaBalanca(
    p: Perfil,
    pesos: List<Pair<String, Double>>,
    registros: List<Registro>,
    metas: Map<String, Int>,
    hoje: LocalDate,
): AvisoDaBalanca? {
    if (p.objetivo == Objetivo.MANTER) return null
    val desdeAResposta = diasDesde(p.balancaVista, hoje)
    if (desdeAResposta != null && desdeAResposta < DIAS_ENTRE_AJUSTES) return null
    val antes = Balanca.entre(pesos, hoje.minusDays(20), hoje.minusDays(14))
    val agora = Balanca.entre(pesos, hoje.minusDays(6), hoje)
    if (antes.size < 2 || agora.size < 2) return null
    val metaDeHoje = Calculos.metaKcal(p, hoje.year)
    val dias = diasContados(registros, metas, metaDeHoje, hoje.minusDays(21), hoje.minusDays(1))
    if (dias.size < DIAS_ANOTADOS_PARA_O_AJUSTE) return null

    val mudanca = agora.average() - antes.average()
    // No sentido do objetivo: o perdido ao emagrecer, o ganho ao ganhar massa.
    val sentido = if (p.objetivo == Objetivo.PERDER) 1 else -1
    val andou = -mudanca * sentido
    // Mais de 1% do peso por semana ao emagrecer (0,5% ao ganhar), em 2 semanas.
    val rapidoDemais = antes.average() * if (p.objetivo == Objetivo.PERDER) 0.02 else 0.01
    val consumo = consumoNaFaixa(dias)
    if (andou > rapidoDemais) {
        val ajuste = ajustePossivel(p, sentido * PASSO_DO_AJUSTE, hoje.year)
        return AvisoDaBalanca(SinalDaBalanca.RAPIDO_DEMAIS, mudanca, ajuste, consumo)
    }
    if (andou >= PARADO_KG) return null
    // Já chegou ao peso meta: a balança não pede para apertar mais.
    if (Balanca.chegouNaMeta(p.objetivo, p.pesoMetaKg, pesos, hoje) != null) return null
    val tipo = if (andou <= -PARADO_KG) SinalDaBalanca.CONTRARIO else SinalDaBalanca.PARADO
    val ajuste = when {
        // Comendo fora da faixa, o primeiro passo é voltar para ela, não mudar a meta.
        consumo != Consumo.NA_FAIXA -> 0
        // Emagrecendo na Fase 3 a meta já é a mais baixa: não há o que apertar.
        p.objetivo == Objetivo.PERDER && p.fase == Fase.DRASTICA -> 0
        else -> ajustePossivel(p, -sentido * PASSO_DO_AJUSTE, hoje.year)
    }
    return AvisoDaBalanca(tipo, mudanca, ajuste, consumo)
}

/** A média do que foi comido contra a média das faixas dos mesmos dias. */
private fun consumoNaFaixa(dias: List<DiaContado>): Consumo {
    val kcal = dias.map { it.kcal }.average()
    val faixas = dias.map { Calculos.faixaKcal(it.meta) }
    return when {
        kcal > faixas.map { it.max }.average() -> Consumo.ACIMA
        kcal < faixas.map { it.min }.average() -> Consumo.ABAIXO
        else -> Consumo.NA_FAIXA
    }
}

/**
 * O título e o texto do aviso da balança: o que o peso fez e o que foi comido nesses dias.
 * [kg] escreve o peso como a tela (uma casa).
 */
fun textoDaBalanca(a: AvisoDaBalanca, p: Perfil, kg: (Double) -> String): Pair<String, String> {
    val emagrecer = p.objetivo == Objetivo.PERDER
    val mudou = "${if (a.mudancaKg > 0) "+" else ""}${kg(a.mudancaKg)} kg da 1ª para a 3ª semana"
    val comido = if (a.consumo == Consumo.ACIMA) "acima" else "abaixo"
    // Comendo para o lado que atrapalha o objetivo, o passo é voltar para a faixa; para o outro,
    // a conta não fecha: provavelmente falta anotar algo ou a pesagem varia.
    val foraDaFaixa = if ((a.consumo == Consumo.ACIMA) == emagrecer) {
        "o que você comeu ficou, na média, $comido da faixa. Antes de mudar a meta, vale ficar dentro dela " +
            "por 2 ou 3 semanas."
    } else {
        "o que você comeu ficou, na média, $comido da faixa. Confira se está anotando tudo (óleo, molhos, " +
            "bebidas) e se pese sempre do mesmo jeito: de manhã, depois de ir ao banheiro."
    }
    val oQueFazer = when {
        a.ajusteKcal < 0 -> "O corpo passa a gastar um pouco menos: dá para comer ${abs(a.ajusteKcal)} kcal a " +
            "menos ou andar uns 25 minutos a mais por dia."
        a.ajusteKcal > 0 -> "Para ganhar, falta um pouco de energia: ${a.ajusteKcal} kcal a mais por dia."
        p.metaManualKcal != null -> "A sua meta é digitada à mão: se quiser, mude em Ajustes."
        emagrecer && p.fase == Fase.DRASTICA -> "Na Fase 3 o app não aperta mais a meta: o caminho é se mexer " +
            "mais (uns 25 minutos de caminhada gastam 100 kcal)."
        emagrecer -> "A meta já está no mínimo seguro: o caminho é se mexer mais (uns 25 minutos de caminhada " +
            "gastam 100 kcal)."
        else -> "Se quiser, aumente a meta à mão em Ajustes."
    }
    val naFaixa = a.consumo == Consumo.NA_FAIXA
    return when (a.tipo) {
        SinalDaBalanca.PARADO -> "⚖️ Peso parado há 3 semanas" to
            if (naFaixa) "Você anotou direitinho, mas a média quase não andou: $mudou. $oQueFazer"
            else "A média quase não andou ($mudou), e $foraDaFaixa"
        SinalDaBalanca.CONTRARIO -> "⚖️ O peso ${if (a.mudancaKg > 0) "subiu" else "caiu"} em 3 semanas" to
            if (naFaixa) "Você anotou direitinho, mas a média foi para o outro lado: $mudou. $oQueFazer"
            else "A média foi para o outro lado ($mudou), e $foraDaFaixa"
        SinalDaBalanca.RAPIDO_DEMAIS -> {
            // Perdendo rápido comendo menos que a faixa (ou ganhando rápido comendo mais): voltar a ela.
            val voltar = when {
                emagrecer && a.consumo == Consumo.ABAIXO -> " Você comeu, na média, abaixo da faixa: comece voltando a ela."
                !emagrecer && a.consumo == Consumo.ACIMA -> " Você comeu, na média, acima da faixa: comece voltando a ela."
                else -> ""
            }
            if (emagrecer) "⚠️ Perdendo rápido demais" to "$mudou. Assim vai embora também o músculo.$voltar"
            else "⚠️ Ganhando rápido demais" to "$mudou. Boa parte disso vira gordura.$voltar"
        }
    }
}

/**
 * Quanto a meta muda de verdade com o ajuste: 0 com a meta à mão, ou quando o mínimo seguro
 * deixaria a mudança pequena demais.
 */
private fun ajustePossivel(p: Perfil, ajuste: Int, ano: Int): Int {
    val muda = Calculos.metaKcal(p.copy(ajusteKcal = p.ajusteKcal + ajuste), ano) - Calculos.metaKcal(p, ano)
    return if (abs(muda) >= MENOR_AJUSTE) muda else 0
}

/**
 * O perfil como deve ser gravado. Mudar a fase ou o objetivo recomeça a contagem do
 * check-in e faz a balança esperar 3 semanas; trocar de objetivo zera o ajuste dela.
 */
fun aoSalvarPerfil(antigo: Perfil, novo: Perfil, hoje: String): Perfil {
    val mudouDePlano = novo.fase != antigo.fase || novo.objetivo != antigo.objetivo
    // Trocar de objetivo (ou pôr ou tirar a meta à mão) recomeça a contagem da Fase 3.
    val mesmaContagem = novo.objetivo == antigo.objetivo &&
        (novo.metaManualKcal == null) == (antigo.metaManualKcal == null)
    return novo.copy(
        chaveGemini = novo.chaveGemini.trim(),
        inicioFase = if (mudouDePlano || antigo.inicioFase == null) hoje else antigo.inicioFase,
        inicioFase3 = inicioDaFase3(antigo.fase, antigo.inicioFase3.takeIf { mesmaContagem }, novo.fase, hoje),
        ajusteKcal = if (novo.objetivo != antigo.objetivo) 0 else novo.ajusteKcal,
        balancaVista = if (mudouDePlano) hoje else novo.balancaVista,
    )
}

/** O perfil depois do check-in: a contagem recomeça hoje, mesmo ficando na mesma fase. */
fun aoResponderCheckIn(antigo: Perfil, fase: Fase, hoje: String): Perfil = antigo.copy(
    fase = fase,
    inicioFase = hoje,
    inicioFase3 = inicioDaFase3(antigo.fase, antigo.inicioFase3, fase, hoje),
    balancaVista = if (fase != antigo.fase) hoje else antigo.balancaVista,
)

/** O dia em que a Fase 3 começou: o mesmo enquanto a pessoa fica nela. */
fun inicioDaFase3(antiga: Fase, inicioAntigo: String?, nova: Fase, hoje: String): String? = when {
    nova != Fase.DRASTICA -> null
    antiga == Fase.DRASTICA -> inicioAntigo ?: hoje
    else -> hoje
}

/** Há quantos dias a pessoa está na Fase 3, passadas as 2 semanas; null fora disso. */
fun diasDemaisNaFase3(p: Perfil, hoje: LocalDate): Long? {
    if (p.objetivo == Objetivo.MANTER || p.metaManualKcal != null || p.fase != Fase.DRASTICA) return null
    return diasDesde(p.inicioFase3, hoje)?.takeIf { it >= DIAS_MAXIMOS_NA_FASE_3 }
}

/** O mesmo, para o aviso do Diário: quieto por uns dias depois de "Continuar por enquanto". */
fun fase3Demais(p: Perfil, hoje: LocalDate): Long? {
    val adiado = diasDesde(p.fase3Adiada, hoje)
    if (adiado != null && adiado < DIAS_SEM_AVISO_DA_FASE_3) return null
    return diasDemaisNaFase3(p, hoje)
}

/** O aviso do Diário sobre o peso: um por vez, o mais importante primeiro. */
sealed class AvisoDoPeso {
    data class ChegouNaMeta(val media: Double) : AvisoDoPeso()
    data class MuitoTempoNaFase3(val dias: Long) : AvisoDoPeso()
    data class SubiuEmManter(val kg: Double) : AvisoDoPeso()
    data class DaBalanca(val aviso: AvisoDaBalanca) : AvisoDoPeso()
}

fun avisoDoPeso(
    p: Perfil,
    pesos: List<Pair<String, Double>>,
    registros: List<Registro>,
    metas: Map<String, Int>,
    hoje: LocalDate,
): AvisoDoPeso? {
    val adiada = diasDesde(p.metaAdiada, hoje)
    if (adiada == null || adiada >= DIAS_SEM_AVISO_DA_META) {
        Balanca.chegouNaMeta(p.objetivo, p.pesoMetaKg, pesos, hoje)?.let { return AvisoDoPeso.ChegouNaMeta(it) }
        Balanca.subiuEmManter(p.objetivo, p.pesoMetaKg, pesos, hoje)?.let { return AvisoDoPeso.SubiuEmManter(it) }
    }
    // Com o check-in semanal na tela, é ele que manda voltar da Fase 3 (um aviso só).
    if (!CheckIn.pendente(p, hoje)) fase3Demais(p, hoje)?.let { return AvisoDoPeso.MuitoTempoNaFase3(it) }
    return conferirNaBalanca(p, pesos, registros, metas, hoje)?.let { AvisoDoPeso.DaBalanca(it) }
}

// --- Exercícios da semana ---

/**
 * A meta da OMS (2020) por semana: 150 minutos de aeróbico (o vigoroso conta em dobro) e
 * 2 dias de força. A descrição do treino é a que a IA devolveu.
 */
object Treino {
    const val META_DIAS_DE_FORCA = 2
    const val META_MINUTOS_AEROBICOS = 150

    private val FORCA = listOf(
        "muscula", "forca", "crossfit", "funcional", "pilates", "agachament", "flexao", "flexoes",
        "abdomin", "supino", "halter", "calistenia", "levantament", "kettlebell", "elastico",
        "rosca", "remada", "puxada", "stiff", "prancha", "panturrilha", "crucifixo", "pump",
    )

    /** Só são força sem um aeróbico junto: "natação de costas" é natação. */
    private val FORCA_SE_SOZINHO = listOf(
        "academia", "peso", "pesos", "perna", "pernas", "peito", "costas", "ombro", "ombros",
        "braco", "bracos", "biceps", "triceps", "gluteo", "gluteos",
    )
    // "corre" sozinho pegaria "correção postural": só as formas de correr.
    private val AEROBICO = listOf(
        "caminh", "andar", "andei", "andando", "corri", "correr", "corrend", "correu", "trote", "cooper",
        "bicicleta", "bike", "pedal", "ciclis", "spinning", "natac", "nadar", "nadei", "nadando", "nado",
        "danc", "zumba", "jump", "step", "eliptico", "transport", "esteira", "futebol", "futsal", "futevolei",
        "volei", "basquete", "handebol", "tenis", "tennis", "padel", "squash", "remo", "hiit", "escada",
        "trilha", "hidro", "patins", "skate", "boxe", "muay", "jiu", "judo", "capoeira", "surf", "aerobic",
    )
    private val VIGOROSO = listOf(
        "corri", "correr", "corrend", "correu", "futebol", "futsal", "futevolei", "basquete", "handebol",
        "squash", "natac", "nadar", "nadei", "nadando", "nado", "hiit", "boxe", "muay", "jiu", "judo",
        "spinning",
    )

    /** "Corda" só conta como aeróbico pulando: "tríceps na corda" é musculação. */
    private val PULAR = setOf("pular", "pulando", "pulei", "pula", "pulou", "pulo")

    /** Se foi de força e quantos minutos de aeróbico valem; num treino misto, metade deles. */
    fun classificar(descricao: String, minutos: Int): Pair<Boolean, Int> {
        val palavras = Busca.palavras(descricao)
        fun tem(lista: List<String>) = palavras.any { p -> lista.any { p.startsWith(it) } }
        val pulaCorda = "corda" in palavras && palavras.any { it in PULAR }
        val aerobico = tem(AEROBICO) || pulaCorda
        val legPress = "leg" in palavras && "press" in palavras
        val forca = tem(FORCA) || legPress || (!aerobico && palavras.any { it in FORCA_SE_SOZINHO })
        if (!aerobico) return forca to 0
        val base = if (forca) minutos / 2 else minutos
        return forca to if (tem(VIGOROSO) || pulaCorda) base * 2 else base
    }
}

data class Movimento(val diasDeForca: Int, val minutosAerobicos: Int) {
    val cumprido
        get() = diasDeForca >= Treino.META_DIAS_DE_FORCA && minutosAerobicos >= Treino.META_MINUTOS_AEROBICOS
}

/** Os exercícios dos 7 dias até hoje. */
fun movimentoDaSemana(exercicios: List<Exercicio>, hoje: LocalDate): Movimento {
    val periodo = hoje.minusDays(6).toString()..hoje.toString()
    val daSemana = exercicios.filter { it.dia in periodo }.map { it.dia to Treino.classificar(it.descricao, it.minutos) }
    return Movimento(
        daSemana.filter { it.second.first }.map { it.first }.distinct().size,
        daSemana.sumOf { it.second.second },
    )
}

/** Quanto a próxima refeição deve ter, para a IA sugerir pratos que cabem no dia. */
data class AlvoRefeicao(val periodo: String, val kcal: Int)

object Sugestao {
    /**
     * A fatia ideal do dia para o horário (café 25%, almoço 35%, lanche 15%,
     * jantar 25%), sem passar do que falta. Depois das 19 h, se faltam até 600
     * kcal, o alvo é fechar o dia. Null se faltam 50 kcal ou menos.
     */
    fun alvo(meta: Int, consumidas: Double, hora: Int): AlvoRefeicao? {
        val falta = meta - consumidas
        if (falta <= 50) return null
        val (periodo, fatia) = when {
            hora < 11 -> "café da manhã" to 0.25
            hora < 15 -> "almoço" to 0.35
            hora < 19 -> "lanche da tarde" to 0.15
            else -> "jantar ou ceia" to 0.25
        }
        var alvo = min(falta, meta * fatia)
        if (hora >= 19 && falta <= 600) alvo = falta
        return AlvoRefeicao(periodo, alvo.roundToInt())
    }
}

/** O que já entrou de proteína e fibra, para a sugestão da IA mirar no que falta. */
fun situacaoDaSugestao(
    proteina: Double,
    faixa: Faixa,
    comTeto: Boolean,
    fibra: Double,
    minimoFibra: Double,
    consumido: Macros? = null,
    meta: Macros? = null,
): String {
    val falaProteina = if (proteina < faixa.min) {
        "Proteína: ${proteina.roundToInt()} g de um mínimo de ${faixa.min.roundToInt()} g " +
            "(faltam ${(faixa.min - proteina).roundToInt()} g)."
    } else {
        "Proteína: o mínimo do dia já foi atingido."
    }
    val teto = if (comTeto) " Não passe de ${faixa.max.roundToInt()} g no dia, por causa da saúde." else ""
    val falaFibra = if (fibra < minimoFibra) {
        "Fibras: ${fibra.roundToInt()} g de ${minimoFibra.roundToInt()} g."
    } else {
        "Fibras: o mínimo do dia já foi atingido."
    }
    val falaResto = if (consumido != null && meta != null) {
        " Gorduras: ${consumido.gord.roundToInt()} g de uma meta de ${meta.gord.roundToInt()} g. " +
            "Carboidratos: ${consumido.carb.roundToInt()} g de ${meta.carb.roundToInt()} g."
    } else {
        ""
    }
    return "$falaProteina$teto $falaFibra$falaResto"
}

object Lembretes {
    const val HORA_INICIO = 8
    const val HORA_FIM = 22

    /** Quanto do dia ativo (8 h às 22 h) já passou, de 0 a 1; null fora dessa janela. */
    fun fracaoDoDia(hora: Int, minuto: Int): Double? {
        if (hora < HORA_INICIO || hora >= HORA_FIM) return null
        return ((hora - HORA_INICIO) + minuto / 60.0) / (HORA_FIM - HORA_INICIO)
    }

    /**
     * Lembra de beber água quando o atraso em relação ao esperado para a hora
     * passa de 600 ml. Espera 2,5 h entre avisos se o atraso passa de 1 L, e 4 h
     * nos outros casos.
     */
    fun aguaAtrasada(metaMl: Int, bebidoMl: Int, fracao: Double, horasDesdeUltimo: Double): Boolean {
        val atraso = metaMl * fracao - bebidoMl
        if (atraso < 600 || bebidoMl >= metaMl) return false
        val espera = if (atraso >= 1000) 2.5 else 4.0
        return horasDesdeUltimo >= espera
    }

    /**
     * Lembra de comer quando o que foi comido está mais de 35% do dia atrás do
     * esperado para a hora. Espera 3 h entre avisos se o atraso passa de 50%, e
     * 5 h nos outros casos. Em jejum, nunca.
     */
    fun comidaAtrasada(
        metaKcal: Int,
        consumidas: Double,
        fracao: Double,
        horasDesdeUltimo: Double,
        emJejum: Boolean,
    ): Boolean {
        if (emJejum || metaKcal <= 0 || consumidas >= metaKcal) return false
        val atraso = fracao - consumidas / metaKcal
        if (atraso <= 0.35) return false
        val espera = if (atraso > 0.50) 3.0 else 5.0
        return horasDesdeUltimo >= espera
    }

    /**
     * O texto do lembrete de comida. Sem nada lançado no dia, pode ser só o registro que
     * falta, e o aviso de comer pouco não cabe. [falta]: as kcal já escritas como na tela.
     */
    fun textoComida(objetivo: Objetivo, algoLancado: Boolean, falta: String): String {
        if (!algoLancado) {
            return "Ainda não há nada lançado hoje. Se já comeu, registre no app; se não, é hora de comer: " +
                "faltam $falta kcal. 🍽️"
        }
        val alerta = when (objetivo) {
            Objetivo.GANHAR -> "Você está atrasado no superávit para este horário. Lembre-se: precisa comer para construir músculos."
            Objetivo.PERDER -> "Você está comendo menos do que o planejado para este horário. Cuidado com intervalos grandes: eles trazem fome e exagero mais tarde."
            Objetivo.MANTER -> "Você está um pouco atrasado na energia do dia."
        }
        return "$alerta Ainda faltam $falta kcal hoje. Depois, registre no app. 🍽️"
    }
}

/** Folga depois da meta do jejum antes de o app achar que ele ficou aberto por esquecimento. */
const val FOLGA_DO_JEJUM_HORAS = 4

/**
 * Jejum que passou muito da meta: quase sempre a pessoa comeu e não encerrou. Aí os
 * lembretes de comida voltam e o cartão pergunta quando ela voltou a comer.
 */
fun jejumEsquecido(inicio: Long, metaHoras: Int, agora: Long): Boolean =
    agora - inicio > (metaHoras + FOLGA_DO_JEJUM_HORAS) * 3_600_000L

/**
 * O aviso de jejum cumprido sai uma vez por jejum ([avisadoId] e [avisadoEm] são o jejum e a hora do
 * último aviso). Mudar o início não o repete, a não ser que a meta passe para depois do aviso. No
 * esquecido, bem depois da meta, ele já não vale.
 */
fun avisarJejumCumprido(id: Long, inicio: Long, metaHoras: Int, agora: Long, avisadoId: Long, avisadoEm: Long): Boolean {
    val naMeta = inicio + metaHoras * 3_600_000L
    return (id != avisadoId || naMeta > avisadoEm) && agora >= naMeta && !jejumEsquecido(inicio, metaHoras, agora)
}

/** O instante em que a pessoa voltou a comer; null se for antes do início do jejum ou ainda não chegou. */
fun fimDoJejum(inicio: Long, dia: LocalDate, hora: LocalTime, agora: Long, zona: ZoneId): Long? =
    LocalDateTime.of(dia, hora).atZone(zona).toInstant().toEpochMilli().takeIf { it > inicio && it <= agora }

/** EAN-13 que começa com 2 é etiqueta de balança do próprio mercado: muda a cada pesagem. */
fun codigoDeBalanca(codigo: String): Boolean = codigo.length == 13 && codigo.startsWith("2")

/**
 * O horário digitado: "20:30", "20h30", "20h" ou "2030" e "830". O teclado numérico de muitos
 * celulares não tem os dois pontos. Null quando não é um horário.
 */
fun lerHora(texto: String): LocalTime? {
    val partes = texto.trim().split(':', 'h', 'H', '.', ',').map { it.trim() }.filter { it.isNotEmpty() }
    val inteiros = partes.map { it.toIntOrNull() ?: return null }
    val (h, m) = when {
        partes.size == 1 && partes[0].length in 3..4 -> inteiros[0] / 100 to inteiros[0] % 100
        partes.size == 1 -> inteiros[0] to 0
        partes.size == 2 -> inteiros[0] to inteiros[1]
        else -> return null
    }
    if (h !in 0..23 || m !in 0..59) return null
    return LocalTime.of(h, m)
}

object Busca {
    private val acentos = Regex("\\p{M}+")
    private val separadores = Regex("[^a-z0-9]+")

    /** Minúsculas e sem acento: "Feijão" acha "feijao" e vice-versa. */
    fun normalizar(texto: String): String =
        Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(acentos, "")

    fun palavras(texto: String) = normalizar(texto).split(separadores).filter { it.isNotBlank() }

    /** Palavras de ligação: "pão de forma" também acha "Pão, trigo, forma". */
    private val LIGACOES = setOf(
        "de", "da", "do", "das", "dos", "e", "o", "a", "os", "as", "em", "no", "na", "nos", "nas", "um", "uma",
    )

    /** Como se fala e como a TACO escreve. */
    private val SINONIMOS = mapOf(
        "mussarela" to "mozarela", "mucarela" to "mozarela", "mussarella" to "mozarela", "mozzarella" to "mozarela",
        "macaxeira" to "mandioca", "aipim" to "mandioca", "jerimum" to "abobora",
        "mexerica" to "tangerina", "bergamota" to "tangerina", "bolacha" to "biscoito", "cafezinho" to "cafe",
        "boi" to "bovina", "vaca" to "bovina", "mignon" to "mingnon", "kibe" to "quibe", "strogonoff" to "estrogonofe",
        "strogonofe" to "estrogonofe", "estrogonoff" to "estrogonofe", "cachaca" to "aguardente", "pinga" to "aguardente",
        "papaya" to "papaia", "maizena" to "maisena", "miojo" to "instantaneo", "torresmo" to "toucinho",
    )

    /** Escritos numa palavra só o que a TACO separa. */
    private val EXPRESSOES = mapOf("contrafile" to "contra file")

    /** "Café sem açúcar" é o café: com estas, o "sem açúcar" sai da busca. */
    private val SEM_ACUCAR_E_O_COMUM = setOf("cafe", "cafezinho", "cha", "suco", "leite", "iogurte", "vitamina")

    private val GENERO = listOf(
        "cozido" to "cozida", "cru" to "crua", "grelhado" to "grelhada", "frito" to "frita",
        "assado" to "assada", "moido" to "moida", "refogado" to "refogada", "congelado" to "congelada",
        "recheado" to "recheada", "isotonico" to "isotonica",
    ).flatMap { (a, b) -> listOf(a to b, b to a) }.toMap()

    private val PREPARADOS = setOf(
        "cozido", "cozida", "grelhado", "grelhada", "frito", "frita", "assado", "assada", "refogado", "refogada",
    )

    /** Os mais comuns no prato: vêm primeiro entre os parecidos. */
    private val COMUNS = listOf(
        "Arroz, tipo 1, cozido", "Feijão, carioca, cozido", "Feijão, preto, cozido",
        "Carne, bovina, patinho, sem gordura, grelhado", "Frango, peito, sem pele, grelhado",
        "Ovo, de galinha, inteiro, cozido/10minutos", "Ovo, de galinha, inteiro, frito",
        "Pão, trigo, francês", "Pão, trigo, forma, integral", "Banana, prata, crua", "Banana, nanica, crua",
        "Maçã, Fuji, com casca, crua", "Laranja, pêra, crua", "Batata, inglesa, cozida", "Batata, doce, cozida",
        "Mandioca, cozida", "Tomate, com semente, cru", "Alface, crespa, crua", "Café, infusão 10%",
        "Queijo, mozarela", "Iogurte, natural", "Açúcar, refinado", "Óleo, de soja",
        "Azeite, de oliva, extra virgem", "Manteiga, com sal", "Aveia, flocos, crua", "Cerveja, pilsen 2",
        "Refrigerante, tipo cola", "Goiaba, vermelha, com casca, crua", "Laranja, pêra, suco",
    ).map { normalizar(it) }

    /** As formas que também valem para uma palavra digitada: sinônimo, singular, masculino e feminino. */
    private fun variantes(palavra: String): List<String> {
        val formas = mutableListOf(palavra)
        SINONIMOS[palavra]?.let { formas += it }
        if (palavra.length >= 4) {
            when {
                palavra.endsWith("oes") || palavra.endsWith("aes") -> formas += palavra.dropLast(3) + "ao"
                palavra.endsWith("eis") -> formas += palavra.dropLast(3) + "el"
                palavra.endsWith("ais") -> formas += palavra.dropLast(3) + "al"
                // "amendoins" e "vagens"; "nozes" e "hambúrgueres".
                palavra.endsWith("ns") -> formas += listOf(palavra.dropLast(2) + "m", palavra.dropLast(1))
                palavra.endsWith("res") || palavra.endsWith("zes") ->
                    formas += listOf(palavra.dropLast(2), palavra.dropLast(1))
                palavra.endsWith("s") -> formas += palavra.dropLast(1)
            }
        }
        return (formas + formas.mapNotNull { GENERO[it] }).distinct()
    }

    /**
     * Se o alimento atende por todas as [ditas]: pelo nome ou por um nome do dia a dia, como palavra
     * inteira, no singular ou no plural. "ovos" pega o ovo, "peixe" pega a sardinha, e "sal" não
     * pega o salmão.
     */
    fun atendePor(a: Alimento, ditas: List<String>): Boolean {
        val procurar = ditas.filterNot { it in LIGACOES }
        if (procurar.isEmpty()) return false
        val nome = normalizar(a.nome)
        val doAlimento = palavras(a.nome) + apelidosDoComeco(a, nome) + apelidos(a, nome, a.categoria)
        return procurar.all { p -> variantes(p).any { it in doAlimento } }
    }

    /** As palavras que procuram: sem as de ligação, a não ser que só haja elas. */
    private fun procuradas(termo: String): List<String> {
        var texto = normalizar(termo)
        for ((junto, separado) in EXPRESSOES) texto = texto.replace(junto, separado)
        var todas = palavras(texto)
        if (todas.any { it in SEM_ACUCAR_E_O_COMUM }) {
            val sem = todas.indices.firstOrNull { todas[it] == "sem" && todas.getOrNull(it + 1) == "acucar" }
            if (sem != null) todas = todas.filterIndexed { i, _ -> i != sem && i != sem + 1 }
        }
        return todas.filterNot { it in LIGACOES }.ifEmpty { todas }
    }

    private class Achado(
        val alimento: Alimento,
        val naoComeca: Int,
        val inexato: Int,
        val noFim: Int,
        val naoUsado: Int,
        val comum: Int,
        val semPreparo: Int,
    )

    /** Nomes do dia a dia que a TACO não escreve e que valem como o começo do nome. */
    private fun apelidosDoComeco(a: Alimento, nome: String): List<String> = when {
        a.origem != ORIGEM_TACO -> emptyList()
        nome.startsWith("carne, bovina,") && "grelhad" in nome -> listOf("bife")
        nome == "frango, peito, sem pele, grelhado" -> listOf("bife")
        nome == "refrigerante, tipo cola" -> listOf("coca")
        else -> emptyList()
    }

    /** Os outros nomes do dia a dia, que só ajudam a achar. */
    private fun apelidos(a: Alimento, nome: String, categoria: String?): List<String> {
        if (a.origem != ORIGEM_TACO) return emptyList()
        val primeira = nome.substringBefore(",").trim()
        return buildList {
            // Os peixes da TACO não têm "peixe" no nome: vale a categoria.
            if (categoria == "Pescados e frutos do mar" && primeira !in setOf("camarao", "caranguejo")) add("peixe")
            if (primeira == "porco" || primeira == "frango") add("carne")
            if (nome.startsWith("frango, peito, sem pele")) add("file")
            if (nome.startsWith("arroz, tipo") || nome.startsWith("acucar, ") || nome == "queijo, minas, frescal") {
                add("branco")
            }
            if (nome.startsWith("cafe, infusao")) add("preto")
            if (nome.startsWith("castanha-do-brasil")) add("para")
            if (nome.startsWith("soja, extrato soluvel, natural")) add("leite")
            if (nome.startsWith("batata, baroa")) addAll(listOf("mandioquinha", "salsa"))
            if (nome == "shoyu") addAll(listOf("molho", "soja"))
            if ("conserva" in nome || "enlatad" in nome) add("lata")
        }
    }

    /**
     * Alimentos cujo nome tem todas as palavras digitadas (no começo de alguma
     * palavra do nome). A ordem: os que começam pela primeira palavra digitada;
     * os que têm as palavras inteiras ("maçã" antes de "macarrão");
     * os que já vêm prontos (o cru que se come cozido e o pó vão para o fim,
     * objeto Preparo); os já usados ([usados]: recentes e meus alimentos); os mais
     * comuns no prato; os preparados (cozido, grelhado...); e o nome mais curto.
     */
    fun buscar(
        alimentos: List<Alimento>,
        termo: String,
        limite: Int = 60,
        usados: List<Alimento> = emptyList(),
    ): List<Alimento> {
        val formas = procuradas(termo).map { variantes(it) }
        if (formas.isEmpty()) return emptyList()
        // Os recentes vêm do banco sem a categoria: ela vem do mesmo nome na TACO.
        val categorias = categoriaPorNome(alimentos)
        val jaUsados = usados.mapTo(HashSet()) { normalizar(it.nome) }
        return alimentos
            .mapNotNull { a ->
                val categoria = a.categoria ?: categorias[a.nome]
                val nome = normalizar(a.nome)
                val original = palavras(a.nome)
                val comoComeco = apelidosDoComeco(a, nome)
                val doNome = original + comoComeco + apelidos(a, nome, categoria)
                if (!formas.all { f -> doNome.any { n -> f.any { n.startsWith(it) } } }) return@mapNotNull null
                val comeco = listOfNotNull(original.firstOrNull()) + comoComeco
                Achado(
                    alimento = a,
                    naoComeca = if (formas.first().any { f -> comeco.any { it.startsWith(f) } }) 0 else 1,
                    inexato = if (formas.all { f -> f.any { it in doNome } }) 0 else 1,
                    noFim = if (Preparo.vaiParaOFim(a, categoria)) 1 else 0,
                    naoUsado = if (nome in jaUsados) 0 else 1,
                    comum = COMUNS.indexOf(nome).takeIf { it >= 0 } ?: COMUNS.size,
                    semPreparo = if (doNome.any { it in PREPARADOS }) 0 else 1,
                )
            }
            .sortedWith(
                compareBy<Achado> { it.naoComeca }
                    .thenBy { it.inexato }
                    .thenBy { it.noFim }
                    .thenBy { it.naoUsado }
                    .thenBy { it.comum }
                    .thenBy { it.semPreparo }
                    .thenBy { it.alimento.nome.length }
            )
            .map { it.alimento }
            .distinctBy { normalizar(it.nome) }
            .take(limite)
    }

    /** Com estas, a busca por leite não é a do leite de vaca de caixinha. */
    private val OUTROS_LEITES = setOf(
        "coco", "condensado", "cabra", "po", "fermentado", "achocolatado", "soja", "amendoa", "amendoas",
        "aveia", "arroz", "castanha",
    )

    /**
     * Aviso no alto dos resultados quando a tabela TACO não tem o alimento do jeito que
     * se come; null no resto das buscas.
     */
    fun dica(termo: String): String? {
        val w = procuradas(termo)
        return when {
            w.isEmpty() -> null
            w.first() == "leite" && w.none { it in OUTROS_LEITES } ->
                "Na tabela TACO, o leite de vaca é em pó: para o leite de caixinha, use o código de barras ou Descrever."
            w.first().startsWith("macarrao") && w.none { it == "molho" || it == "instantaneo" } ->
                "A tabela TACO só tem o macarrão cru: se você pesou cozido, use Descrever."
            else -> null
        }
    }
}

/** A categoria de cada alimento que a traz (os da TACO), pelo nome. */
fun categoriaPorNome(alimentos: List<Alimento>): Map<String, String> =
    alimentos.mapNotNull { a -> a.categoria?.let { a.nome to it } }.toMap()

/**
 * Alimentos da TACO cujo peso não é o do prato: crus que se comem cozidos (150 g de arroz
 * cru têm 537 kcal; cozido, 192), pós que vão para a água ou o leite e misturas para preparar.
 */
object Preparo {
    const val AVISO_CRU = "⚠️ Peso cru, antes de cozinhar"
    const val AVISO_PO = "⚠️ Peso do pó, antes de misturar"
    const val AVISO_MISTURA = "⚠️ Peso da mistura, antes de preparar"

    private val COZIDOS_DEPOIS = setOf(
        "Cereais e derivados", "Leguminosas e derivados", "Carnes e derivados", "Pescados e frutos do mar",
    )

    /** Das outras categorias, o que ninguém come cru: as raízes (e o pão de queijo, abaixo). */
    private val RAIZES = setOf("batata", "mandioca", "inhame", "cara")

    /** Comidos do jeito que são. */
    private val COMIDOS_CRUS = setOf("aveia", "amendoim")

    /** Da TACO, pós que o nome não diz. */
    private val POS_SEM_DIZER = listOf(
        "Cereais, mingau, milho, infantil", "Cereais, mistura para vitamina, trigo, cevada e aveia",
        "Farinha, láctea, de cereais",
    ).mapTo(HashSet()) { Busca.normalizar(it) }

    private fun partes(nome: String) = nome.split(",").map { Busca.normalizar(it.trim()) }

    private fun cru(partes: List<String>) = partes.any { it == "cru" || it == "crua" }

    private fun comidoCozido(partes: List<String>, categoria: String?) =
        (categoria in COZIDOS_DEPOIS && partes.first() !in COMIDOS_CRUS) ||
            partes.first() in RAIZES || partes.take(2) == listOf("pao", "de queijo")

    /** O aviso para mostrar junto do alimento, ou null. [categoria]: a da TACO, pelo nome. */
    fun aviso(a: Alimento, categoria: String? = a.categoria): String? {
        if (a.origem != ORIGEM_TACO) return null
        val nome = Busca.normalizar(a.nome)
        val partes = partes(a.nome)
        return when {
            "mistura para" in partes -> AVISO_MISTURA
            nome in POS_SEM_DIZER || partes.any { it == "po" || it.endsWith(" em po") } -> AVISO_PO
            // O macarrão instantâneo não tem "cru" no nome, mas é seco.
            nome == "macarrao, instantaneo" || (cru(partes) && comidoCozido(partes, categoria)) -> AVISO_CRU
            else -> null
        }
    }

    /** Na busca, vai depois dos parecidos o que tem aviso e o ovo cru. */
    fun vaiParaOFim(a: Alimento, categoria: String? = a.categoria): Boolean =
        aviso(a, categoria) != null ||
            (a.origem == ORIGEM_TACO && categoria == "Ovos e derivados" && cru(partes(a.nome)))
}

/** O açúcar de um dia: os gramas que se sabem e o que tem açúcar sem dizer quanto. */
data class AcucarDoDia(val gramas: Double, val semDado: List<String>)

/**
 * A tabela TACO não traz o açúcar. O que conta é o açúcar livre, como na recomendação da
 * OMS: o das frutas inteiras, verduras e leite não entra. No açúcar, mel, suco, caldo de
 * cana e refrigerante da TACO, o carboidrato é o açúcar; nos doces e adoçados não dá para
 * saber. No código de barras e nos alimentos criados à mão sem o açúcar, o doce e a
 * bebida adoçada também ficam sem dado.
 */
object Acucar {
    private val TACO_SO_ACUCAR = setOf(
        "acucar", "mel", "melado", "rapadura", "glicose de milho", "refrigerante", "bebida isotonica",
    )
    private val TACO_DOCE = listOf(
        "achocolatado", "chocolate", "cocada", "doce", "geleia", "maria mole", "marmelada", "quindim", "bolo",
        "capuccino", "gelatina", "mingau",
    )

    /** Da TACO, adoçados que o nome não mostra como doce. */
    private val TACO_ADOCADOS = listOf(
        "Açaí, polpa, com xarope de guaraná e glucose", "Bebida láctea, pêssego", "Canjica, com leite integral",
        "Cereais, mingau, milho, infantil", "Cereais, mistura para vitamina, trigo, cevada e aveia",
        "Cereal matinal, milho", "Chantilly, spray, com gordura vegetal", "Curau, milho verde",
        "Curau, milho verde, mistura para", "Farinha, láctea, de cereais", "Leite, fermentado", "Paçoca, amendoim",
        "Pamonha, barra para cozimento, pré-cozida", "Pé-de-moleque, amendoim", "Queijo, petit suisse, morango",
    ).mapTo(HashSet()) { Busca.normalizar(it) }

    /** Depois destas, "doce" não é açúcar: batata-doce, milho-doce, polvilho doce, erva-doce, água doce. */
    private val ANTES_DE_DOCE_SEM_ACUCAR = setOf("batata", "milho", "polvilho", "erva", "agua")

    /** O "doce" na posição [i] é o de um alimento sem açúcar posto ("milho verde doce"). */
    internal fun doceSemAcucar(palavras: List<String>, i: Int) =
        palavras.getOrNull(i - 1) in ANTES_DE_DOCE_SEM_ACUCAR ||
            (palavras.getOrNull(i - 1) == "verde" && palavras.getOrNull(i - 2) == "milho")

    private fun temDoce(palavras: List<String>) = palavras.indices.any {
        palavras[it] == "doce" && !doceSemAcucar(palavras, it)
    }

    /** Nos alimentos da pessoa e do código de barras, o nome que diz que é doce. */
    private val DOCES_PELO_NOME = setOf(
        "acucar", "mel", "melado", "rapadura", "xarope", "calda", "compota", "caramelo", "chocolate",
        "achocolatado", "bombom", "trufa", "brigadeiro", "beijinho", "cocada", "quindim", "pacoca", "moleque",
        "goiabada", "marmelada", "geleia", "condensado", "bolo", "biscoito", "bolacha", "wafer", "cookie",
        "brownie", "rocambole", "panetone", "chocotone", "churros", "donut", "sorvete", "picole", "pudim",
        "mousse", "musse", "pave", "gelatina", "bala", "jujuba", "pirulito", "marshmallow", "chantilly",
        "granola", "nutella", "danone", "danoninho", "acai", "curau", "canjica", "pamonha", "nescau", "toddy",
        "ovomaltine",
    )

    /** Duas palavras juntas que dizem que é adoçado. */
    private val DOCES_EM_PAR = listOf(
        "creme" to "avela", "leite" to "fermentado", "bebida" to "lactea", "farinha" to "lactea",
        "petit" to "suisse", "cereal" to "matinal", "leite" to "moca", "do" to "amor",
    )
    private val SEM_ACUCAR = setOf("zero", "diet")

    /** "bombons" -> "bombom", "cookies" -> "cookie". */
    internal fun noSingular(palavra: String) = when {
        palavra.length < 4 || !palavra.endsWith("s") -> palavra
        palavra.endsWith("ns") -> palavra.dropLast(2) + "m"
        else -> palavra.dropLast(1)
    }

    private val LATICINIOS = setOf("leite", "queijo", "requeijao")

    /**
     * O nome começa por leite, iogurte, queijo ou creme de leite, cujo açúcar pode ser o natural. Fruta
     * não: "Activia Morango" viraria "Morango (Activia)" e passaria na frente da fruta na busca.
     */
    internal fun comecaNatural(nome: String): Boolean {
        val palavras = Busca.palavras(nome)
        val primeira = noSingular(palavras.firstOrNull() ?: return false)
        return primeira in LATICINIOS || primeira == "iogurte" ||
            (primeira == "creme" && palavras.getOrNull(1) == "de" && palavras.getOrNull(2) == "leite")
    }

    /** Sozinha, o açúcar dela é o da própria fruta, que não conta. */
    internal val FRUTAS = setOf(
        "banana", "maca", "pera", "mamao", "melancia", "melao", "manga", "uva", "laranja", "tangerina",
        "mexerica", "abacaxi", "morango", "kiwi", "goiaba", "pessego", "ameixa", "caqui", "figo", "acerola",
        "abacate", "caju", "jabuticaba",
    )

    /**
     * Depois do nome da fruta, só estas palavras: a variedade, o corte ou o estado dela (fresca ou
     * seca). Qualquer outra (a marca, "do amor", "caseira") diz que já é outro produto.
     */
    private val JEITOS_DA_FRUTA = setOf(
        "prata", "nanica", "maca", "terra", "ouro", "pera", "lima", "bahia", "natal", "seleta", "fuji", "gala",
        "verde", "vermelha", "vermelho", "roxa", "roxo", "branca", "branco", "rosada", "italia", "rubi",
        "niagara", "thompson", "vitoria", "palmer", "tommy", "atkins", "rosa", "espada", "haden", "papaia",
        "papaya", "formosa", "perola", "havai", "poncan", "pokan", "murcote", "murcott", "cravo", "in",
        "natura", "fresca", "fresco", "crua", "cru", "madura", "maduro", "organica", "organico", "inteira",
        "inteiro", "picada", "picado", "fatiada", "fatiado", "cortada", "cortado", "rodela", "congelada",
        "congelado", "passa", "seca", "seco", "desidratada", "desidratado", "liofilizada", "liofilizado",
        "semente", "caroco", "casca", "polpa", "unidade", "bandeja", "com", "sem", "de", "da", "do", "em",
    )

    /**
     * Junto de um laticínio, dizem que levou açúcar ou virou outra coisa (além dos
     * [DOCES_PELO_NOME]).
     */
    private val MUDA_O_LEITE = setOf(
        "condensado", "doce", "cristalizado", "cristalizada", "adocado", "adocada", "sabor", "fermentado",
        "lactea", "suco", "nectar", "refresco", "bebida", "soja", "amendoa", "aveia", "arroz", "baunilha",
        "morango", "fruta", "ameixa",
    )

    /**
     * Acima disto em 100 g, o leite, o iogurte e o queijo levaram açúcar: a lactose deles fica por
     * volta de 5 g (só o leite em pó e o evaporado a concentram).
     */
    private const val LACTOSE_MAXIMA = 10.0

    /**
     * O rótulo (e o Open Food Facts) dá o açúcar total: no leite, no queijo, no iogurte natural e
     * na fruta, ele não é açúcar livre.
     */
    private fun soAcucarNatural(a: Alimento, palavras: List<String>): Boolean {
        val primeira = palavras.firstOrNull() ?: return false
        val singular = noSingular(primeira)
        val semAcucar = palavras.windowed(2).any { it == listOf("sem", "acucar") }
        val resto = palavras.drop(1)
        if (singular in FRUTAS) {
            return resto.all {
                it in JEITOS_DA_FRUTA || noSingular(it) in JEITOS_DA_FRUTA || it.first().isDigit() ||
                    (it == "acucar" && semAcucar)
            }
        }
        val laticinio = singular in LATICINIOS ||
            (singular == "creme" && palavras.getOrNull(1) == "de" && palavras.getOrNull(2) == "leite") ||
            (singular == "iogurte" && "natural" in palavras)
        if (!laticinio) return false
        val concentrado = "po" in palavras || "evaporado" in palavras
        if (a.micros100.acucar > LACTOSE_MAXIMA && !concentrado) return false
        val todas = palavras + palavras.map { noSingular(it) }
        if (DOCES_EM_PAR.any { (x, y) -> x in todas && y in todas }) return false
        // "Danone" é marca de iogurte natural também: os adoçados dela dizem sabor, fruta ou mel.
        return resto.flatMap { listOf(it, noSingular(it)) }.none {
            (it in MUDA_O_LEITE || (it in DOCES_PELO_NOME && it != "danone")) && !(it == "acucar" && semAcucar)
        }
    }

    /** Gramas de açúcar em 100 g, ou null quando tem açúcar mas não se sabe quanto. */
    fun por100(a: Alimento): Double? {
        // Na receita incompleta, o que se sabe é só uma parte (somada à parte em doDia).
        if (a.origem == ORIGEM_RECEITA_INCOMPLETA) return null
        val palavras = Busca.palavras(a.nome)
        if ((a.origem == ORIGEM_OFF || a.origem == ORIGEM_MEU) && soAcucarNatural(a, palavras)) return 0.0
        if (a.micros100.acucar > 0) return a.micros100.acucar
        return when (a.origem) {
            ORIGEM_TACO -> tacoPor100(a, Busca.normalizar(a.nome.substringBefore(",").trim()), palavras)
            // A IA já estimou o açúcar, e a receita somou o dos ingredientes: zero é zero.
            ORIGEM_IA, ORIGEM_RECEITA -> 0.0
            else -> if (podeTerAcucar(a, palavras)) null else 0.0
        }
    }

    private fun tacoPor100(a: Alimento, primeira: String, palavras: List<String>): Double? = when {
        primeira in TACO_SO_ACUCAR || "suco" in palavras || (primeira == "cana" && "caldo" in palavras) -> a.carb100
        Busca.normalizar(a.nome) in TACO_ADOCADOS || TACO_DOCE.any { primeira.startsWith(it) } -> null
        temDoce(palavras) -> null
        "calda" in palavras || "condensado" in palavras || "achocolatado" in palavras -> null
        primeira == "iogurte" && "sabor" in palavras -> null
        "acucar" in palavras -> null
        else -> 0.0
    }

    private fun podeTerAcucar(a: Alimento, palavras: List<String>): Boolean {
        // "Doce de leite zero lactose" continua doce: esse "zero" não é o do açúcar.
        val zero = palavras.indices.any {
            palavras[it] in SEM_ACUCAR &&
                !(palavras[it] == "zero" && palavras.getOrNull(it + 1) in Jornada.ZERO_QUE_NAO_E_ACUCAR)
        }
        if (zero || palavras.windowed(2).any { it == listOf("sem", "acucar") }) return false
        val singulares = palavras.map { noSingular(it) }
        val todas = palavras + singulares
        val doce = temDoce(palavras) || temDoce(singulares) || todas.any { it in DOCES_PELO_NOME } ||
            DOCES_EM_PAR.any { (x, y) -> x in todas && y in todas } ||
            ("iogurte" in todas && "sabor" in palavras)
        return (doce && a.carb100 >= 5) || Jornada.bebidaComAcucar(a)
    }

    fun doDia(registros: List<Registro>): AcucarDoDia {
        var gramas = 0.0
        val semDado = mutableListOf<String>()
        for (r in registros) {
            val por100 = por100(r.alimento)
            if (por100 == null) {
                semDado += r.alimento.nome
                if (r.alimento.origem == ORIGEM_RECEITA_INCOMPLETA) gramas += r.alimento.micros100.acucar * r.gramas / 100
            } else {
                gramas += por100 * r.gramas / 100
            }
        }
        return AcucarDoDia(gramas, semDado.distinct())
    }
}

/**
 * A TACO mede a comida cozida, grelhada, assada, refogada ou frita sem o sal do preparo, e o
 * sódio dela sai baixo demais. A receita feita com comida dessas, ou crua que se cozinha, e sem
 * sal entre os ingredientes entra junto: em casa quase sempre vai sal.
 */
object Sodio {
    private val PREPARADOS = setOf(
        "cozido", "cozida", "grelhado", "grelhada", "assado", "assada", "refogado", "refogada", "frito", "frita",
    )

    /** Acima disto em 100 g o alimento já vem salgado (linguiça, charque, pão de queijo). */
    private const val JA_SALGADO_MG = 200.0

    fun semSal(a: Alimento): Boolean = when (a.origem) {
        ORIGEM_TACO -> a.micros100.sodio < JA_SALGADO_MG && Busca.palavras(a.nome).any { it in PREPARADOS }
        ORIGEM_RECEITA, ORIGEM_RECEITA_INCOMPLETA -> a.faltaSal
        else -> false
    }

    /** "Sal, grosso", "Sal refinado": o sal em si, e não salame, salada ou salsa. */
    private fun ehSal(a: Alimento) = Busca.palavras(a.nome).firstOrNull() == "sal"

    /** A receita ficou sem o sal do preparo (ver a explicação acima). */
    fun receitaSemSal(ingredientes: List<Pair<Alimento, Double>>): Boolean =
        ingredientes.none { (a, _) -> ehSal(a) } &&
            ingredientes.any { (a, _) -> semSal(a) || Preparo.aviso(a) == Preparo.AVISO_CRU }

    private fun ehReceita(a: Alimento) = a.origem == ORIGEM_RECEITA || a.origem == ORIGEM_RECEITA_INCOMPLETA

    /** A comida do dia preparada sem o sal (fora as receitas, que têm o próprio aviso). */
    fun semSalNoDia(registros: List<Registro>): List<String> =
        registros.filter { !ehReceita(it.alimento) && semSal(it.alimento) }.map { it.alimento.nome }.distinct()

    /** As receitas do dia sem o sal do preparo ou com um ingrediente sem o sódio. */
    fun receitasSemSodioNoDia(registros: List<Registro>): List<String> =
        registros.filter { ehReceita(it.alimento) && semSal(it.alimento) }.map { it.alimento.nome }.distinct()

    /** Feito à mão ou lido pelo código de barras sem o sódio: ele falta na conta, não é zero. */
    fun semDado(a: Alimento): Boolean =
        (a.origem == ORIGEM_MEU || a.origem == ORIGEM_OFF) && a.micros100.sodio == 0.0

    fun semDadoNoDia(registros: List<Registro>): List<String> =
        registros.filter { semDado(it.alimento) }.map { it.alimento.nome }.distinct()

    /** O sal já foi lançado no dia: o aviso deixa de pedir para lançar de novo. */
    fun salLancado(registros: List<Registro>): Boolean = registros.any { ehSal(it.alimento) }
}

object Bebidas {
    /** Palavras de bebida alcoólica. */
    private val ALCOOL = listOf(
        "cerveja", "chope", "chopp", "vinho", "espumante", "champanhe", "cachaca", "caipirinha",
        "caipiroska", "vodka", "whisky", "uisque", "gin", "rum", "tequila", "licor", "conhaque",
        "sake", "drink", "aguardente", "mojito", "mule", "cuba", "negroni", "aperol", "spritz", "sangria",
        "quentao", "daiquiri",
    )

    /** Palavras de refrigerante (inclusive zero). */
    private val REFRI = listOf("refrigerante", "coca", "pepsi", "fanta", "sprite", "soda", "tonica", "guarana")

    /** Palavras que marcam bebida alcoólica ou refrigerante: as duas somam igual na meta de água. */
    private val PALAVRAS = ALCOOL + REFRI

    /** Comidas que levam bebida no preparo ou no nome: não pedem água. */
    private val PREPAROS = listOf(
        "molho", "vinagre", "xarope", "bolo", "sorvete", "calda", "bicarbonato", "pao", "bala", "trufa", "trufas",
        "bombom", "bombons",
    )

    /** Só a palavra inteira: "pingado" é café com leite, não pinga. */
    private val ALCOOL_SO_INTEIRA = setOf("pinga", "pingas")
    private val MEDIDAS_DE_PINGA = setOf(
        "dose", "doses", "copo", "copos", "copinho", "shot", "shots", "martelinho", "gole", "goles", "calice",
        "garrafa", "garrafinha", "corote", "lata", "latinha", "ml", "litro", "litros",
    )
    private val VOLUME_NO_NOME = Regex("[0-9]+(ml|l)")
    private val SABORES_DE_BEBIDA = setOf("trufa", "trufas", "bombom", "bombons")

    // "Frango pinga e frita" é o jeito de fritar, e "rosquinha de pinga" é a rosca: depois de "de", só
    // uma medida ("dose de pinga") faz da palavra a bebida.
    private fun ehPinga(w: List<String>, i: Int): Boolean {
        if (w[i] !in ALCOOL_SO_INTEIRA) return false
        val antes = w.getOrNull(i - 1)
        val depois = w.getOrNull(i + 1)
        val fritura = depois?.startsWith("frit") == true ||
            (depois == "e" && w.getOrNull(i + 2)?.startsWith("frit") == true) ||
            depois in ALCOOL_SO_INTEIRA || antes in ALCOOL_SO_INTEIRA
        if (fritura) return false
        if (antes != "de") return true
        val medida = w.getOrNull(i - 2).orEmpty()
        return medida in MEDIDAS_DE_PINGA || medida.matches(VOLUME_NO_NOME) || w.getOrNull(i - 3) in MEDIDAS_DE_PINGA
    }

    /**
     * "Frango ao vinho", "Costela na cerveja": a bebida depois destas palavras tempera o
     * prato. "com" fica de fora porque é o jeito de escrever drink ("Limonada com vodka").
     */
    private val LIGACOES = setOf("ao", "aos", "a", "as", "na", "nas", "no", "nos", "em")

    /** Outras bebidas: a quantidade aparece em ml. */
    private val OUTRAS_BEBIDAS = listOf(
        "suco", "agua", "cha", "cafe", "leite", "bebida", "refresco", "isotonico", "energetico", "vitamina",
    )

    /** Pelo nome, se é bebida (para mostrar em ml em vez de g). */
    fun ehBebida(nome: String): Boolean {
        val doNome = Busca.palavras(nome)
        if ("po" in doNome || "condensado" in doNome || "cozido" in doNome) return false
        return pedeAgua(nome) || doNome.firstOrNull() in OUTRAS_BEBIDAS
    }

    /** Pelo nome, se a bebida faz o dia pedir mais água (regra do nutri_bot). */
    fun pedeAgua(nome: String): Boolean {
        val doNome = Busca.palavras(nome)
        val primeira = doNome.firstOrNull() ?: return false
        // "Guaraná em pó", cocada, "xarope de guaraná" e "frango ao molho de vinho" não são bebida; a
        // trufa no nome de uma bebida ("Licor de trufa") é só o sabor.
        val bebidaNaFrente = ehAlcoolOuRefri(primeira)
        val preparo = doNome.any {
            it.startsWith("cocad") || it in PREPAROS && !(bebidaNaFrente && it in SABORES_DE_BEBIDA)
        }
        if ("po" in doNome || preparo) return false
        // "Batida de coco" é o drink; "banana batida com leite" é vitamina.
        if (primeira == "batida") return true
        // Nome que começa por bebida é bebida inteiro; nos outros, a bebida logo
        // depois de "ao", "na", "no"... é do preparo ("Frango ao vinho").
        val comecaPorBebida = bebidaNaFrente || primeira in ALCOOL_SO_INTEIRA || primeira in OUTRAS_BEBIDAS
        return doNome.indices.any { i ->
            (ehAlcoolOuRefri(doNome[i]) || ehPinga(doNome, i)) &&
                (comecaPorBebida || i == 0 || doNome[i - 1] !in LIGACOES)
        }
    }

    /**
     * Pelo nome, se tem palavra de bebida alcoólica ("Cerveja sem álcool" também
     * tem). Não olha o preparo: serve para quem já sabe que o item é bebida.
     */
    fun temAlcool(nome: String): Boolean {
        val doNome = Busca.palavras(nome)
        if (doNome.firstOrNull() == "batida") return true
        // "Energy drink" é energético, não drink.
        return doNome.indices.any { i ->
            (casa(doNome[i], ALCOOL) || ehPinga(doNome, i)) &&
                !(doNome[i] == "drink" && doNome.getOrNull(i - 1) == "energy")
        }
    }

    // "refri" só como palavra inteira, para "refrito" não contar.
    private fun ehAlcoolOuRefri(palavra: String) =
        palavra == "refri" || casa(palavra, PALAVRAS)

    private fun casa(palavra: String, lista: List<String>) =
        lista.any { p -> palavra == p || (p.length >= 5 && palavra.startsWith(p)) }
}

/** Alimento criado à mão com os valores do rótulo (100 g); a regra da água vem do nome. */
fun alimentoFeitoAMao(
    nome: String,
    kcal100: Double,
    prot100: Double,
    carb100: Double,
    gord100: Double,
    porcaoG: Double?,
    codigoBarras: String?,
    acucar100: Double? = null,
    fibra100: Double? = null,
    sodio100: Double? = null,
) = Alimento(
    nome = nome.trim(),
    kcal100 = kcal100,
    prot100 = prot100,
    carb100 = carb100,
    gord100 = gord100,
    micros100 = Micros(
        acucar = acucar100?.let(::zeroInformado) ?: 0.0,
        fibra = fibra100 ?: 0.0,
        sodio = sodio100?.let(::zeroInformado) ?: 0.0,
    ),
    pedeAgua = Bebidas.pedeAgua(nome),
    porcaoG = porcaoG,
    origem = ORIGEM_MEU,
    codigoBarras = codigoBarras,
)

/**
 * O açúcar que já vem no campo ao corrigir: o da receita incompleta é só uma parte, e salvar sem
 * mexer faria a parte passar por total.
 */
fun acucarNoCampo(a: Alimento?): Double? =
    a?.takeIf { it.origem != ORIGEM_RECEITA_INCOMPLETA }?.micros100?.acucar?.takeIf { it > 0 }

/**
 * Um alimento salvo com os valores corrigidos: açúcar, fibra e sódio só mudam se foram
 * preenchidos; o resto, o código de barras e a origem continuam como estavam.
 */
fun corrigirAlimento(
    antes: Alimento,
    nome: String,
    kcal100: Double,
    prot100: Double,
    carb100: Double,
    gord100: Double,
    porcaoG: Double?,
    acucar100: Double?,
    fibra100: Double? = null,
    sodio100: Double? = null,
): Alimento {
    val acucar = acucar100?.let(::zeroInformado)
    // O campo mostra uma casa decimal: 266,666... volta como 266,7 e continua a mesma porção.
    val mesmaPorcao = porcaoG != null && antes.porcaoG != null && abs(porcaoG - antes.porcaoG) < 0.05
    val micros = antes.micros100.copy(
        acucar = acucar ?: antes.micros100.acucar,
        fibra = fibra100 ?: antes.micros100.fibra,
        sodio = sodio100?.let(::zeroInformado) ?: antes.micros100.sodio,
    )
    return antes.copy(
        nome = nome.trim(),
        kcal100 = kcal100,
        prot100 = prot100,
        carb100 = carb100,
        gord100 = gord100,
        micros100 = micros,
        pedeAgua = if (nome.trim() == antes.nome) antes.pedeAgua else Bebidas.pedeAgua(nome),
        porcaoG = if (mesmaPorcao) antes.porcaoG else porcaoG,
        porcaoNome = if (mesmaPorcao || porcaoG == antes.porcaoG) antes.porcaoNome else null,
        // Com o sódio digitado, o sal da receita passa a estar na conta.
        faltaSal = antes.faltaSal && (sodio100 == null || abs(sodio100 - antes.micros100.sodio) < 1),
        // A receita incompleta com o açúcar preenchido passa a ter o açúcar sabido.
        origem = if (acucar != null && antes.origem == ORIGEM_RECEITA_INCOMPLETA) ORIGEM_RECEITA else antes.origem,
    )
}

/**
 * O dia que o Diário mostra quando o app volta para a frente. Quem estava vendo
 * "hoje" e voltou num dia novo passa para o dia novo; um dia antigo escolhido de
 * propósito fica. Todos no formato yyyy-MM-dd.
 */
fun diaAoVoltar(dia: String, ultimoHoje: String, agora: String): String =
    if (agora != ultimoHoje && dia == ultimoHoje) agora else dia

/**
 * O peso que o perfil passa a usar ao apagar um registro (pesos do mais antigo ao
 * mais novo): o anterior, se o apagado era o mais recente; null se nada muda.
 */
fun pesoDepoisDeApagar(pesos: List<Pair<String, Double>>, apagado: String): Double? {
    if (pesos.lastOrNull()?.first != apagado) return null
    return pesos.dropLast(1).lastOrNull()?.second
}

/**
 * Aviso da meta de jejum em Ajustes: acima de 24 h, só com médico. O máximo é 72 h: acima
 * dele, o Salvar de Ajustes fica com a meta que já estava, e o aviso diz isso.
 */
fun avisoDoJejum(horas: Double?): String? = when {
    horas == null || horas <= 24 -> null
    horas > 72 -> "O máximo é 72 h. Jejum acima de 24 h, só com acompanhamento médico."
    else -> "Jejum acima de 24 h, só com acompanhamento médico."
}

/** Um alimento que a IA achou na foto ou na descrição, com os valores da quantidade estimada. */
data class ItemEstimado(
    val nome: String,
    val gramas: Double,
    val kcal: Double,
    val prot: Double,
    val carb: Double,
    val gord: Double,
    val micros: Micros = Micros.ZERO,
    val aguaExtraMl: Double = 0.0,
    /** Falso no que a IA viu fora da balança da foto (ex.: um copo ao lado do prato). */
    val naBalanca: Boolean = true,
) {
    /** Passa para valores de 100 g, para o diário poder mudar a quantidade depois. */
    fun comoAlimento(): Alimento {
        val fator = if (gramas > 0) 100 / gramas else 1.0
        return Alimento(
            nome = nome,
            kcal100 = kcal * fator,
            prot100 = prot * fator,
            carb100 = carb * fator,
            gord100 = gord * fator,
            micros100 = micros.vezes(fator),
            // A IA já aplica a regra da água no item: o nome não passa por cima dela.
            pedeAgua = aguaExtraMl > 0,
            porcaoG = gramas,
            origem = ORIGEM_IA,
        )
    }
}

/**
 * O que a IA devolveu: os itens, ou só uma resposta em texto quando não era comida. Na foto, também
 * o que ela leu na balança e uma frase sobre o que usou da imagem.
 */
data class RespostaIa(
    val itens: List<ItemEstimado>,
    val resposta: String,
    val balanca: LeituraBalanca? = null,
    val observacao: String = "",
)

/** O número do visor da balança na foto e o peso do recipiente, quando a IA acha que ele está na conta. */
data class LeituraBalanca(val visorG: Double, val recipienteG: Double = 0.0) {
    /** Só a comida: o visor, menos o recipiente quando ele está na conta. */
    fun comidaG(recipiente: Double): Double = (visorG - recipiente.coerceAtLeast(0.0)).coerceAtLeast(0.0)
}

/**
 * A quantidade de um item na revisão da IA: a [base] é a estimativa dela ou o que a pessoa digitou,
 * [gramas] é o que aparece no campo e a [fixa] é a que a pessoa disse, que a balança não muda.
 */
data class Quantia(val base: Double, val gramas: Double = base, val fixa: Boolean = false)

object Pesagem {
    /**
     * As fixas ficam como estão e o resto do peso vai para os outros itens de [pesar], sempre a partir
     * da base de cada um, nunca da divisão anterior: cada tecla no peso reparte de novo e, partindo
     * do resultado, um item pequeno sumiria. Sem peso, ou com as fixas já somando o peso, voltam as
     * bases.
     */
    fun repartir(quantias: List<Quantia>, pesar: List<Boolean>, comidaG: Double): List<Quantia> {
        val livres = quantias.indices.map { pesar[it] && !quantias[it].fixa }
        val fixas = quantias.indices.filter { pesar[it] && quantias[it].fixa }.sumOf { quantias[it].base }
        val novas = dividir(quantias.map { it.base }, livres, comidaG - fixas)
        return quantias.mapIndexed { i, q -> if (q.fixa) q else q.copy(gramas = novas[i]) }
    }

    /**
     * Os itens que voltam de um "Corrigir" no item [original], mandado para a IA com [enviadoG].
     * Sem mexer na quantidade (as gramas somam o mesmo), a balança segue mandando neles, com a
     * estimativa do original repartida na mesma proporção: "foi frito e não assado" não pode
     * prender o item num peso que a balança vai mudar. Mexendo, a quantidade é a que a pessoa
     * disse, como a de um item que ela digitou.
     */
    fun corrigidos(original: Quantia, enviadoG: Double, novas: List<Double>): List<Quantia> {
        val soma = novas.sum()
        // Menos de 1 g de diferença é o arredondamento: o pedido vai com as gramas inteiras.
        val livre = !original.fixa && soma > 0 && abs(soma - enviadoG) < 1
        val base = original.base.takeIf { it > 0 } ?: enviadoG
        return novas.map { g -> if (livre) Quantia(base * g / soma, g) else Quantia(g, fixa = true) }
    }

    /**
     * As gramas de cada item para os de [pesar] somarem [comidaG], cada um na mesma proporção, em
     * gramas inteiras. Os outros ficam como estão. Sem o que dividir, voltam as mesmas. Quem tinha
     * alguma quantidade fica com ao menos 1 g, para não sumir do diário.
     */
    fun dividir(gramas: List<Double>, pesar: List<Boolean>, comidaG: Double): List<Double> {
        val alvo = comidaG.roundToInt()
        val soma = gramas.indices.filter { pesar[it] }.sumOf { gramas[it] }
        if (soma <= 0 || alvo <= 0) return gramas
        val exatas = gramas.mapIndexed { i, g -> if (pesar[i]) g * alvo / soma else g }
        val inteiras = exatas.mapIndexed { i, g -> if (pesar[i]) floor(g) else g }
        // O que o arredondamento deixou vai, de 1 em 1 g, para quem perdeu a maior fração.
        val sobra = alvo - inteiras.indices.filter { pesar[it] }.sumOf { inteiras[it] }.roundToInt()
        val maiores = gramas.indices.filter { pesar[it] }.sortedByDescending { exatas[it] - inteiras[it] }.take(sobra)
        val novas = inteiras.mapIndexed { i, g -> if (i in maiores) g + 1 else g }.toMutableList()
        for (i in novas.indices) {
            if (!pesar[i] || gramas[i] <= 0 || novas[i] > 0) continue
            novas[i] = 1.0
            // O grama sai do item maior, para a soma continuar a mesma.
            val maior = novas.indices.filter { pesar[it] && novas[it] > 1 }.maxByOrNull { novas[it] }
            if (maior != null) novas[maior] = novas[maior] - 1
        }
        return novas
    }
}

/**
 * O texto de um campo da resposta, ou vazio sem ele: no Android, o optString de um campo null
 * devolve a palavra "null".
 */
internal fun JSONObject.texto(chave: String): String = if (isNull(chave)) "" else optString(chave)

object LeitorIa {
    /** Tira bloco ```json e devolve o primeiro objeto ou lista JSON do texto, ou null. */
    private fun json(texto: String): Any? {
        val limpo = texto.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val inicio = limpo.indexOfFirst { it == '{' || it == '[' }
        if (inicio < 0) return null
        val corpo = limpo.substring(inicio)
        return try {
            if (corpo.startsWith("[")) JSONArray(corpo) else JSONObject(corpo)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Lê a resposta de foto ou descrição:
     * {"e_comida": true, "resposta": "", "itens": [{"nome", "gramas", "kcal", "proteina",
     * "carboidrato", "gordura", "fibra", "acucar", "sodio_mg", ..., "agua_extra_ml"}]}.
     * Aceita a lista solta. Itens sem nome ou sem gramas ficam de fora.
     */
    fun ler(texto: String): RespostaIa {
        val raiz = json(texto) ?: return RespostaIa(emptyList(), "")
        val lista = when (raiz) {
            is JSONArray -> raiz
            is JSONObject -> raiz.optJSONArray("itens") ?: JSONArray()
            else -> JSONArray()
        }
        val obj = raiz as? JSONObject
        val resposta = obj?.texto("resposta").orEmpty().trim()
        val itens = mutableListOf<ItemEstimado>()
        // O que a IA disse de cada item sobre a balança; nulo quando não disse.
        val marcas = mutableListOf<Boolean?>()
        for (i in 0 until lista.length()) {
            val o = lista.optJSONObject(i) ?: continue
            val nome = o.texto("nome").trim()
            val gramas = o.medida("gramas")
            if (nome.isEmpty() || gramas <= 0) continue
            marcas += if (o.isNull("na_balanca")) null else o.optBoolean("na_balanca", true)
            itens += ItemEstimado(
                nome = nome.replaceFirstChar { it.uppercase() },
                gramas = gramas,
                kcal = o.medida("kcal"),
                prot = o.medida("proteina"),
                carb = o.medida("carboidrato"),
                gord = o.medida("gordura"),
                micros = Nutriente.entries.fold(
                    Micros(
                        fibra = o.numero("fibra"),
                        acucar = o.numero("acucar"),
                        sodio = o.numero("sodio_mg"),
                        calcio = o.numero("calcio_mg"),
                        ferro = o.numero("ferro_mg"),
                        zinco = o.numero("zinco_mg"),
                        potassio = o.numero("potassio_mg"),
                        vitaminaC = o.numero("vitamina_c_mg"),
                        vitaminaA = o.numero("vitamina_a_mcg"),
                    ),
                ) { m, n -> n.com(m, o.informado(n.chaveIa)) },
                aguaExtraMl = o.medida("agua_extra_ml"),
            )
        }
        var visor = obj?.medida("balanca_g") ?: 0.0
        var recipiente = obj?.medida("recipiente_g") ?: 0.0
        // A balança em quilos mostra "0,532" e a IA às vezes não converte: um número abaixo de 10 que,
        // em quilos, não passa de 5 vezes a soma dos itens é quilo (um dígito a menos, como 8 em vez de
        // 532, passaria). Um prato de menos de 2 g também está em quilos.
        if (visor < 10 && visor * 1000 <= itens.sumOf { it.gramas } * 5) visor *= 1000
        if (recipiente < 2) recipiente *= 1000
        // Recipiente mais pesado que o visor não existe: a balança foi zerada com ele.
        val balanca = if (visor > 0) LeituraBalanca(visor, recipiente.takeIf { it < visor } ?: 0.0) else null

        // Sem dizer nada, a bebida fica fora da balança (costuma estar num copo ao lado), a não ser
        // que só haja bebida. A marca da IA só vale com um visor lido e algum item nela: sem balança
        // na foto, ela costuma responder que está tudo fora.
        fun bebida(item: ItemEstimado) = item.aguaExtraMl > 0 || Bebidas.ehBebida(item.nome)
        val soBebida = itens.all { bebida(it) }
        val padrao = itens.map { soBebida || !bebida(it) }
        val daIa = itens.indices.map { marcas[it] ?: padrao[it] }
        val naBalanca = if (balanca != null && daIa.any { it }) daIa else padrao
        return RespostaIa(
            itens.mapIndexed { i, item -> item.copy(naBalanca = naBalanca[i]) },
            resposta,
            balanca,
            obj?.texto("observacao").orEmpty().trim(),
        )
    }

    /**
     * Lê a resposta do exercício: {"e_exercicio", "descricao", "minutos", "kcal", "resposta"}.
     * Devolve o exercício (sem id nem dia) ou a resposta em texto quando não era exercício.
     */
    fun lerExercicio(texto: String): Pair<Exercicio?, String> {
        val o = json(texto) as? JSONObject ?: return null to ""
        val resposta = o.texto("resposta").trim()
        val descricao = o.texto("descricao").trim()
        val kcal = o.numero("kcal").roundToInt()
        if (!o.optBoolean("e_exercicio", false) || descricao.isEmpty() || kcal <= 0) return null to resposta
        val minutos = o.numero("minutos").roundToInt().takeIf { it > 0 } ?: 30
        return Exercicio(0, "", descricao.replaceFirstChar { it.uppercase() }, minutos, kcal) to resposta
    }

    private fun JSONObject.numero(chave: String): Double {
        val v = optDouble(chave, 0.0)
        return if (v.isNaN() || v < 0) 0.0 else v
    }

    /**
     * O número que a IA manda como medida. O pedido não impede o texto com a unidade ("532 g",
     * "0,5 kg", "532,0"), que o optDouble leria como zero. Unidade que não é de peso nem de volume
     * ("2 colheres") fica zero.
     */
    private fun JSONObject.medida(chave: String): Double {
        val v = when (val cru = opt(chave)) {
            is Number -> cru.toDouble()
            is String -> emNumero(cru)
            else -> 0.0
        }
        return if (v.isNaN() || v < 0) 0.0 else v
    }

    private val MEDIDA = Regex("""^~?\s*(\d+(?:[.,]\d+)*)\s*(\p{L}*)""")

    private fun emNumero(texto: String): Double {
        val (numero, unidade) = MEDIDA.find(texto.trim())?.destructured ?: return 0.0
        return when (unidade.lowercase()) {
            // Em quilos ou litros, o ponto é o decimal ("0.532 kg"), e não o do milhar.
            "kg", "l", "litro", "litros" -> (numero.replace(',', '.').toDoubleOrNull() ?: 0.0) * 1000
            "", "g", "gr", "grama", "gramas", "ml", "kcal", "cal" -> lerNumero(numero) ?: 0.0
            else -> 0.0
        }
    }

    /** O número que veio na resposta, com o zero marcado como informado; sem ele, sem o dado. */
    private fun JSONObject.informado(chave: String): Double {
        val v = optDouble(chave, Double.NaN)
        return if (v.isNaN() || v < 0) 0.0 else zeroInformado(v)
    }
}

object Taco {
    /**
     * Lê o taco.json gerado pelo workflow App Calorias: TACO a partir da tabela oficial:
     * lista de {"nome", "categoria", "kcal", "proteina", "carboidrato", "gordura",
     * "fibra", "sodio", "calcio", "ferro", "zinco", "potassio", "vitamina_c",
     * "vitamina_a" e as chaves de [Nutriente]}, valores de 100 g (minerais e vitamina C em mg,
     * vitamina A em mcg). Nas de [Nutriente], a que falta é a que as tabelas não têm.
     */
    fun ler(json: String): List<Alimento> {
        val lista = try {
            JSONArray(json)
        } catch (e: Exception) {
            return emptyList()
        }
        val alimentos = mutableListOf<Alimento>()
        for (i in 0 until lista.length()) {
            val o = lista.optJSONObject(i) ?: continue
            val nome = o.optString("nome").trim()
            if (nome.isEmpty()) continue
            val categoria = o.optString("categoria").ifBlank { null }
            alimentos += Alimento(
                nome = nome,
                kcal100 = o.valor("kcal"),
                prot100 = o.valor("proteina"),
                carb100 = o.valor("carboidrato"),
                gord100 = o.valor("gordura"),
                micros100 = Nutriente.entries.fold(
                    Micros(
                        fibra = o.valor("fibra"),
                        sodio = o.valor("sodio"),
                        calcio = o.valor("calcio"),
                        ferro = o.valor("ferro"),
                        zinco = o.valor("zinco"),
                        potassio = o.valor("potassio"),
                        vitaminaC = o.valor("vitamina_c"),
                        vitaminaA = o.valor("vitamina_a"),
                    ),
                ) { m, n -> n.com(m, if (o.has(n.chaveTabela)) zeroInformado(o.valor(n.chaveTabela)) else 0.0) },
                pedeAgua = Bebidas.pedeAgua(nome),
                origem = ORIGEM_TACO,
                categoria = categoria,
            )
        }
        return alimentos
    }

    private fun JSONObject.valor(chave: String): Double {
        val v = optDouble(chave, 0.0)
        return if (v.isNaN() || v < 0) 0.0 else v
    }
}

// --- Jornada de hábitos (DECISOES.md, "Jornada de hábitos") ---

/** Onde o hábito aparece na montagem, e com que botões. */
/** CONSTRUIR: água e proteína, que se ganham batendo a meta do dia, e não saindo de algo. */
enum class GrupoHabito { OBRIGATORIO, CIGARRO, CONSTRUIR, REDUZIR }

/**
 * Os hábitos da jornada, com os textos da tela. O id fica gravado nas
 * preferências "jornada": nunca mudar um id, só acrescentar hábitos novos.
 */
enum class Habito(
    val id: String,
    val grupo: GrupoHabito,
    val titulo: String,
    /** O que conta como o hábito. */
    val oQueConta: String,
    /** Por que sair; vazio nos de reduzir, que mostram só o teto. */
    val motivo: String,
    /** O teto sugerido para Reduzir (nos obrigatórios, só no modo seguro); vazio no cigarro. */
    val teto: String,
    val fonte: String,
    /** A troca sugerida, em minúsculas (a tela põe "Troca:" na frente); vazio quando não há. */
    val troca: String = "",
    /** Como o pedido de Sugerir refeição chama o hábito; null quando não é comida nem bebida. */
    val paraIa: String? = null,
) {
    BEBIDA_ACUCAR(
        "bebida_acucar", GrupoHabito.OBRIGATORIO, "Bebida com açúcar",
        "Conta: refrigerante comum, néctar e suco de caixinha adoçado, suco e limonada com açúcar (mesmo feitos " +
            "em casa), refresco em pó, chá pronto, achocolatado (pronto ou no leite) e chocolate quente, bebida " +
            "láctea e leite fermentado adoçados, caldo de cana, energético comum e isotônico fora do treino. " +
            "Não conta: água, água de coco, leite puro, refri zero, café e chá adoçados em casa e suco 100% de " +
            "fruta (esses três últimos ficam no Reduzir).",
        "Açúcar líquido não tira a fome e soma calorias sem você perceber: uma lata de 350 ml tem uns 35 g de " +
            "açúcar, quase todo o teto de 50 g do app. Não contam como deslize o isotônico em treino de mais de 1 hora " +
            "ou no calor forte e o açúcar para tratar hipoglicemia de quem usa insulina ou remédio que pode baixar " +
            "demais o açúcar: corrija o dia com um toque.",
        "Até 1 copo de 200 ml por dia, uns 20 g de açúcar, ou nada (OMS, 2015: de preferência abaixo de 5% das calorias).",
        "OMS, açúcares (2015): açúcar livre abaixo de 10% das calorias; Guia Alimentar (Ministério da Saúde, 2014), " +
            "passo 4; DiMeglio e Mattes, International Journal of Obesity (2000): com 450 kcal por dia em refrigerante, " +
            "as pessoas não comeram menos no resto do dia e engordaram; com as mesmas calorias em jujuba, comeram menos. " +
            "Exceções: ACSM (2007) e ADA (2025).",
        troca = "água, água com gás ou chá sem açúcar; refri zero só como ponte.",
        paraIa = "bebida com açúcar (refrigerante comum, suco de caixinha ou néctar, refresco, chá pronto, achocolatado pronto)",
    ),
    EMBUTIDOS(
        "embutidos", GrupoHabito.OBRIGATORIO, "Embutidos e carne processada",
        "Salsicha, presunto, peito de peru, mortadela, salame, linguiça, calabresa e bacon.",
        "Causam câncer de intestino: cada 50 g por dia aumentam o risco em cerca de 18%. Não é regra de peso, e uma " +
            "fatia de vez em quando tem risco pequeno, por isso um deslize não apaga nada.",
        "Pouco ou nada: até 1 vez por semana, porção pequena (número sugerido pelo app, sem fonte oficial).",
        "IARC (2015): carne processada no grupo 1, o de causa comprovada de câncer; WCRF/AICR (2018): pouca, se " +
            "alguma; INCA (Informe 413, novembro de 2021): evitar a carne processada.",
        troca = "frango, ovo, carne fresca, atum ou queijo branco.",
        paraIa = "embutidos e carne processada (salsicha, presunto, peito de peru, mortadela, salame, linguiça, calabresa, bacon)",
    ),
    ALCOOL(
        "alcool", GrupoHabito.OBRIGATORIO, "Bebida alcoólica",
        "Cerveja, vinho, destilados e drinks.",
        "Nenhuma dose é segura para o câncer. O álcool tem 7 kcal por grama, e beber muito está ligado a ganho de " +
            "peso e desmonta a dieta do dia. Meta zero: um deslize por semana é perdoado e não apaga o que você já conquistou.",
        // O teto só aparece no modo seguro, e só se a pessoa trocar o Eliminar por Reduzir. O modo
        // seguro inclui quem está grávida ou amamentando, tem doença do fígado ou usa insulina ou
        // remédio que baixa o açúcar. Na gravidez, nada, sem exceção: não há quantidade segura. Nos
        // outros três casos, nada sem o médico liberar.
        "Na gravidez: nada, porque não há quantidade segura. Na amamentação, em doença do fígado ou com insulina " +
            "ou remédio que pode baixar demais o açúcar: nada, ou só o que o seu médico liberar. Nos outros casos, " +
            "até 2 doses por semana (Canadá, 2023). Dose: 1 lata de cerveja, 1 taça de vinho ou 1 dose de " +
            "destilado (VIGITEL, Ministério da Saúde, 2023).",
        "OMS Europa, Lancet Public Health (2023): não há nível seguro; Ministério da Saúde (Nota Técnica nº 263/2024, " +
            "reforçada em março de 2026); Traversy e Chaput, Current Obesity Reports (2015): beber muito está ligado a ganho de peso.",
        troca = "água com gás com limão, chá gelado sem açúcar ou, fora da gravidez, cerveja sem álcool.",
        paraIa = "bebida alcoólica",
    ),
    CIGARRO(
        "cigarro", GrupoHabito.CIGARRO, "Cigarro",
        "Cigarro e outros jeitos de fumar tabaco (palheiro, charuto, narguilé).",
        "Para o fumo não há nível sem risco. O diário não vê o cigarro: na etapa dele, a conferência é por toque.",
        "",
        "Surgeon General dos EUA (2010): não há nível sem risco na fumaça do tabaco; Aubin e outros, BMJ (2012); " +
            "Hu e outros, NEJM (2018).",
    ),
    AGUA(
        "agua", GrupoHabito.CONSTRUIR, "Água",
        "A água marcada no app, contra a meta do dia: 35 ml por kg (ou a sua, em Ajustes), mais o volume das " +
            "bebidas alcoólicas e dos refrigerantes do dia.",
        "",
        "Bater a meta de água do dia em pelo menos 5 dias da semana.",
        "Meta de água do app.",
        troca = "uma garrafa à vista e um copo antes de cada refeição.",
    ),
    PROTEINA(
        "proteina", GrupoHabito.CONSTRUIR, "Proteína",
        "A proteína das refeições lançadas, contra o mínimo do dia, o mesmo do Resumo.",
        "A proteína ajuda a segurar a massa magra na dieta.",
        "Bater o mínimo de proteína do dia em pelo menos 5 dias da semana.",
        "Meta de proteína do app.",
        troca = "ovo, frango, peixe, carne magra, iogurte, queijo branco ou feijão em cada refeição.",
    ),
    CAFE_CHA_ADOCADO(
        "cafe_cha_adocado", GrupoHabito.REDUZIR, "Café e chá adoçados em casa",
        "Açúcar, mel ou melado no café e no chá.",
        "",
        "Baixar aos poucos até 1 colher de chá rasa (uns 4 g) por xícara, ou nada.",
        "OMS, açúcares (2015): açúcar livre abaixo de 10% das calorias; AHA, Johnson e outros, Circulation (2009): " +
            "até uns 37 g de açúcar adicionado por dia para homem e 25 g para mulher.",
        paraIa = "café ou chá com açúcar",
    ),
    SUCO_100(
        "suco_100", GrupoHabito.REDUZIR, "Suco 100% de fruta",
        "Suco natural, integral ou de caixinha sem adição de açúcar.",
        "",
        "Até 150 ml por dia, junto com a refeição. A fruta inteira é melhor.",
        "OMS (2015): o açúcar do suco conta como açúcar livre; NHS, Eatwell Guide (2016): no máximo 150 ml por dia.",
        paraIa = "suco de fruta",
    ),
    DOCES(
        "doces", GrupoHabito.REDUZIR, "Doces",
        "Chocolate, bolo, sorvete, pudim, brigadeiro, bala e biscoito recheado.",
        "",
        "Até 3 dias por semana, uma porção pequena e planejada (número sugerido pelo app, sem fonte oficial).",
        "OMS (2015): açúcar livre abaixo de 10% das calorias; Guia Alimentar (Ministério da Saúde, 2014): evitar o " +
            "doce ultraprocessado.",
        paraIa = "doces (chocolate, bolo, sorvete, pudim, brigadeiro, bala, biscoito recheado)",
    ),
    ULTRAPROCESSADOS(
        "ultraprocessados", GrupoHabito.REDUZIR, "Ultraprocessados",
        "Salgadinho de pacote, macarrão instantâneo e congelados prontos (bebida, embutido e doce têm item próprio).",
        "",
        "Fora do dia a dia: até 1 ou 2 vezes por semana (número sugerido pelo app, sem fonte oficial).",
        "Guia Alimentar (Ministério da Saúde, 2014), passo 4: evitar; Hall e outros, Cell Metabolism (2019): com a " +
            "dieta ultraprocessada, 508 kcal a mais por dia.",
        paraIa = "ultraprocessados (salgadinho de pacote, macarrão instantâneo, congelados prontos)",
    ),
    DELIVERY(
        "delivery", GrupoHabito.REDUZIR, "Delivery, fast food e lanche de rua",
        "Rede de fast food, pedido de delivery e lanche de rua. Marmita, prato feito e restaurante por quilo não contam.",
        "",
        "Até 2 vezes por semana; até 1 é o mais seguro.",
        "Guia Alimentar (Ministério da Saúde, 2014), passo 9: evitar redes de fast food; Pereira e outros, Lancet " +
            "(2005): mais de 2 vezes por semana, contra menos de 1, deu 4,5 kg a mais em 15 anos.",
        paraIa = "fast food e lanche de rua",
    ),
    FRITURA(
        "fritura", GrupoHabito.REDUZIR, "Fritura",
        "Fritura por imersão: pastel, coxinha, batata frita, torresmo e empanados.",
        "",
        "Até 1 vez por semana, trocando por forno, air fryer ou grelha (número sugerido pelo app, sem fonte oficial).",
        "OMS, alimentação saudável (2020): preferir cozido ou no vapor; Qin e outros, Heart (2021): no maior consumo, " +
            "28% mais eventos graves do coração e dos vasos, 22% mais doença coronariana e 37% mais insuficiência " +
            "cardíaca (só estudos de observação).",
        paraIa = "frituras (pastel, coxinha, batata frita, empanados)",
    ),
    CARNE_VERMELHA(
        "carne_vermelha", GrupoHabito.REDUZIR, "Carne vermelha",
        "Boi, porco e carneiro.",
        "",
        "Até 500 g de carne cozida por semana.",
        "WCRF/AICR (2018): de 350 a 500 g cozida por semana; INCA (Informe 413, novembro de 2021).",
        paraIa = "carne vermelha (boi, porco, carneiro)",
    ),
    BELISCAR(
        "beliscar", GrupoHabito.REDUZIR, "Beliscar entre as refeições",
        "Comer fora das refeições e dos lanches planejados.",
        "",
        "Comer nos horários das refeições e dos lanches planejados. Aqui, até 2 dias por semana fora disso " +
            "(número sugerido pelo app, sem fonte oficial).",
        "Guia Alimentar (Ministério da Saúde, 2014), passo 5: evitar beliscar nos intervalos. Evidência fraca a moderada.",
    ),
    DEPOIS_JANTAR(
        "depois_jantar", GrupoHabito.REDUZIR, "Comer depois do jantar",
        "O que você come entre o jantar e a hora de dormir.",
        "",
        "Jantar no horário, com proteína e fibra. Aqui, até 2 dias por semana comendo depois do jantar (número " +
            "sugerido pelo app, sem fonte oficial).",
        "Ruddick-Collins e outros, Cell Metabolism (2022): com as mesmas calorias, comer mais cedo deu menos fome; " +
            "Vujović e outros, Cell Metabolism (2022): comer tarde aumentou a fome. Evidência fraca.",
    ),
    REFRI_ZERO(
        "refri_zero", GrupoHabito.REDUZIR, "Refri zero e adoçante",
        "Refrigerante zero, diet ou light e adoçante.",
        "",
        "Ponte para sair do refri comum; o destino é água, água com gás, chá e café sem açúcar. Até 3 dias por semana " +
            "para começar (número sugerido pelo app, sem fonte oficial).",
        "OMS, adoçantes (2023): não usar para controlar o peso (recomendação condicional, que não vale para quem já " +
            "tem diabetes); McGlynn e outros, JAMA Network Open (2022): trocar o refri comum pelo zero tirou 1,06 kg, " +
            "igual à troca por água.",
        paraIa = "refrigerante zero e adoçante",
    ),
    ENERGETICO_CAFEINA(
        "energetico_cafeina", GrupoHabito.REDUZIR, "Energético e cafeína",
        "Energético sem açúcar, café forte e outras bebidas com cafeína (o energético comum já está em Bebida com açúcar).",
        "",
        "Até 400 mg de cafeína por dia e 200 mg de uma vez; na gravidez e na amamentação, até 200 mg por dia. " +
            "Uma lata de 250 ml de energético tem uns 80 mg.",
        "EFSA, segurança da cafeína (2015).",
        paraIa = "energético e bebida com muita cafeína",
    ),
    ;

    companion object {
        fun deId(id: String?): Habito? = entries.firstOrNull { it.id == id }
    }
}

/** O que a pessoa escolheu para cada hábito na montagem. */
enum class Escolha(val id: String) {
    ELIMINAR("eliminar"),
    REDUZIR("reduzir"),
    /** Só nos obrigatórios: o hábito começa como mantido, sem etapa. */
    JA_NAO_FACO("ja_nao_faco"),
    /** Só na água e na proteína: entra como etapa. */
    INCLUIR("incluir"),
    NAO_E_MEU_CASO("nao_e_meu_caso"),
    ;

    companion object {
        fun deId(id: String?): Escolha? = entries.firstOrNull { it.id == id }
    }
}

/** Como ficou um dia da etapa. Nunca "falhou": um deslize não apaga nada. */
enum class EstadoDia(val id: String) {
    NA_META("na_meta"),
    DESLIZE("deslize"),
    /** Nada lançado no diário: não conta a favor nem contra. */
    SEM_DADO("sem_dado"),
    ;

    companion object {
        fun deId(id: String?): EstadoDia? = entries.firstOrNull { it.id == id }
    }
}

enum class EstadoSemana { BOA, RUIM, SEM_DADO, EM_CURSO }

/** Um dia da etapa: o que vale (o toque, se houver) e o que o diário diz. */
data class DiaDaEtapa(
    /** yyyy-MM-dd */
    val dia: String,
    val estado: EstadoDia,
    val peloDiario: EstadoDia,
    val tocado: Boolean,
    /** Depois de hoje: aparece na semana, mas não conta e não aceita toque. */
    val futuro: Boolean,
    /** Gramas de carne vermelha ou doses de álcool, para os tetos por semana; 0 nos outros. */
    val quantidade: Double = 0.0,
    /** Hoje, abaixo da meta de água ou proteína: ainda dá tempo, e não conta como dia fora. */
    val emCurso: Boolean = false,
)

/** Como uma semana é contada. */
enum class TipoRegra {
    /** Nenhum dia com o hábito; 1 deslize por semana é perdoado. */
    NENHUM_DIA,
    /** Dentro do teto, ou batendo a meta, em 5 dias ou mais. */
    CINCO_DIAS_NA_META,
    /** No máximo [Regra.maximo] dias com o hábito na semana. */
    DIAS_NA_SEMANA,
    /** No máximo [Regra.maximo] (gramas ou doses) na semana. */
    TOTAL_NA_SEMANA,
}

data class Regra(val tipo: TipoRegra, val maximo: Double = 0.0)

/**
 * O que a jornada lê além das refeições, para a água e a proteína: a água marcada de cada dia,
 * a meta de água sem as bebidas e o mínimo de proteína de cada dia (o da meta anotada no dia).
 */
data class MedidasDoDia(
    val aguaMl: Map<String, Int> = emptyMap(),
    val metaAguaMl: Int = 0,
    val protMinima: Map<String, Double> = emptyMap(),
    val protMinimaPadrao: Double = 0.0,
    /** A meta de água de cada dia (Calculos.metasDeAgua); sem ela, [metaAguaMl]. */
    val metaAguaDoDia: Map<String, Int> = emptyMap(),
)

/** Uma semana da etapa: 7 dias seguidos a partir do dia em que a etapa começou. */
data class SemanaDaEtapa(
    /** 1 é a semana do início da etapa. */
    val numero: Int,
    /** Sempre 7. */
    val dias: List<DiaDaEtapa>,
    val estado: EstadoSemana,
    val diasComDado: Int,
    val deslizes: Int,
)

data class ProgressoEtapa(
    val habito: Habito,
    /** A semana que tem o dia de hoje (ainda não conta). */
    val atual: SemanaDaEtapa,
    /** A semana fechada mais recente; null na primeira semana. */
    val ultimaCompleta: SemanaDaEtapa?,
    /** Semanas boas seguidas até agora, de 0 a 2; sempre 0 no modo seguro. */
    val seguidas: Int,
    /** Último dia da 2ª semana boa seguida; null se ainda não venceu (e sempre no modo seguro). */
    val vencidaEm: String?,
    val hoje: DiaDaEtapa,
    /** A etapa está em Reduzir: o dia na meta é o que fica dentro do teto (os textos dizem isso). */
    val reduzir: Boolean = false,
    val regra: Regra = Regra(TipoRegra.NENHUM_DIA),
    /** As 2 semanas boas fecharam ontem: hoje ainda dá para corrigir, e a vitória vem amanhã. */
    val venceAmanha: Boolean = false,
)

/** Um hábito mantido nos últimos 7 dias: ele continua sendo conferido depois de vencido. */
data class Conferencia(
    val habito: Habito,
    val regra: Regra,
    val reduzir: Boolean,
    /** De 6 dias atrás até hoje. */
    val dias: List<DiaDaEtapa>,
) {
    val comOHabito get() = dias.count { it.estado == EstadoDia.DESLIZE && !it.emCurso }
    val naMeta get() = dias.count { it.estado == EstadoDia.NA_META }
    val comDado get() = dias.count { it.estado != EstadoDia.SEM_DADO && !it.emCurso }
    val total get() = dias.sumOf { it.quantidade }

    /** Passou do que a regra aceita: a linha pede atenção, sem tirar o que foi conquistado. */
    val atencao: Boolean
        get() = when (regra.tipo) {
            TipoRegra.NENHUM_DIA -> comOHabito > Jornada.DESLIZES_PERDOADOS
            TipoRegra.CINCO_DIAS_NA_META -> comOHabito > 2
            TipoRegra.DIAS_NA_SEMANA -> comOHabito > regra.maximo
            TipoRegra.TOTAL_NA_SEMANA -> total > regra.maximo + 0.05
        }
}

/** Hábito escrito pela pessoa em "Outro hábito": Eliminar ou Reduzir. */
data class OutroHabito(val nome: String, val escolha: Escolha)

/** Etapa vencida: o hábito, o dia da vitória (yyyy-MM-dd) e a escolha com que foi vencida. */
data class Vencida(val habito: Habito, val dia: String, val escolha: Escolha? = null)

/** Correção de um dia feita pela pessoa: vale mais que o diário. Só NA_META ou DESLIZE. */
data class Toque(val dia: String, val habito: Habito, val estado: EstadoDia)

/** Tudo o que a jornada guarda nas preferências "jornada" (Ajustes.kt, JornadaAjustes). */
data class JornadaSalva(
    val ligada: Boolean = false,
    val montada: Boolean = false,
    /** Respondeu sim na pergunta de saúde: modo seguro. */
    val seguro: Boolean = false,
    val escolhas: Map<Habito, Escolha> = emptyMap(),
    val outros: List<OutroHabito> = emptyList(),
    /** A etapa em curso e o dia em que ela começou (yyyy-MM-dd). */
    val etapa: Habito? = null,
    val inicioEtapa: String? = null,
    val vencidas: List<Vencida> = emptyList(),
    /** Venceu a etapa e espera o toque em "Começar a próxima". */
    val aguardando: Boolean = false,
    val toques: List<Toque> = emptyList(),
)

/** O que o cartão do Diário mostra. */
enum class MomentoDaJornada { MONTAR, EM_CURSO, VENCIDA, SEM_ETAPA }

/** O que nunca entra como eliminar em "Outro hábito", com o porquê. */
enum class Bloqueio(val explicacao: String) {
    REFEICAO(
        "Uma refeição inteira não entra como eliminar: pular refeição para compensar é sinal de alerta, " +
            "não uma etapa. Se quiser, marque Reduzir."
    ),
    GRUPO(
        "Um grupo inteiro (arroz, feijão, pão, fruta, leite, óleo) não entra como eliminar: tira nutrientes e não " +
            "emagrece mais. Dieta pobre em carboidrato e dieta pobre em gordura emagreceram igual em 1 ano (Gardner e " +
            "outros, JAMA, 2018). Se for por motivo médico, siga o médico, sem etapa. Se quiser, marque Reduzir."
    ),
    SAL(
        "O sal não entra como eliminar: no Brasil ele é a fonte de iodo (ANVISA, RDC 23/2013). O teto de sódio, " +
            "2.000 mg por dia, já está no cartão Nutrientes. Se quiser, marque Reduzir."
    ),
    AGUA(
        "A água não entra como eliminar: o corpo precisa dela todo dia. Se o médico mandou limitar líquidos, siga o médico."
    ),
}

/**
 * O peso meta dá IMC abaixo do mínimo saudável para a idade. [imc] e [pesoMinimoKg] já vêm com
 * uma casa, arredondados para o lado do aviso (Jornada.avisoImc).
 */
data class AvisoImc(val imc: Double, val minimo: Double, val pesoMinimoKg: Double)

/** "milk", "shake": as duas palavras seguidas no nome, nesta ordem. */
private fun List<String>.temSeguidas(x: String, y: String) = indices.any { this[it] == x && getOrNull(it + 1) == y }

object Jornada {
    const val SEMANAS_PARA_VENCER = 2
    const val DIAS_COM_DADO_NA_SEMANA = 5
    const val DESLIZES_PERDOADOS = 1
    const val MAX_OUTROS = 5
    const val MAX_NOME_OUTRO = 40

    // O remédio que pode baixar demais o açúcar (sulfonilureia) também pode dar hipoglicemia, como a
    // insulina, embora com risco menor (ADA, 2025), e a amamentação vai junto com a gravidez. Em
    // lista, porque são muitos casos para uma frase só na tela do celular.
    const val PERGUNTA_SAUDE = "Algum destes é o seu caso?\n" +
        "• doença nos rins, no coração ou no fígado;\n" +
        "• uso de insulina ou de remédio para diabetes que pode baixar demais o açúcar (como glibenclamida ou " +
        "gliclazida);\n" +
        "• gravidez ou amamentação;\n" +
        "• transtorno alimentar, agora ou no passado."
    const val TEXTO_MODO_SEGURO = "Modo seguro: sem cadeado (você escolhe entre eliminar e reduzir) e sem contar " +
        "semanas seguidas (você passa de etapa quando quiser). Siga o seu médico."
    const val TEXTO_MODO_SEGURO_CARTAO = "Modo seguro: você passa de etapa quando quiser. Siga o seu médico."
    const val TEXTO_RESPOSTA_SAUDE = "A resposta fica só no app, como o seu diário, e não vai para a IA."
    const val TEXTO_SUS = "O SUS trata de graça quem quer parar de fumar, com acompanhamento e, se preciso, remédio " +
        "(Programa Nacional de Controle do Tabagismo, INCA). Procure o posto de saúde (Unidade Básica de Saúde) " +
        "mais perto de você."
    // O medo de engordar segura muita gente no cigarro: por isso o aviso do peso vem junto do
    // benefício de parar, que é bem maior.
    const val TEXTO_PESO_CIGARRO = "Parar de fumar costuma trazer uns 4 a 5 kg no primeiro ano (Aubin e outros, " +
        "BMJ, 2012): leve isso em conta na meta de peso. Mesmo assim, parar faz muito mais bem à saúde do que " +
        "esses quilos fazem mal (Hu e outros, NEJM, 2018)."
    const val TEXTO_LALLY = "Vencer a etapa não quer dizer que o hábito já ficou automático: no estudo de Lally e " +
        "outros (2010), isso levou em média 66 dias, de 18 a 254. Por isso ele fica nos mantidos."
    const val TEXTO_TUDO_VENCIDO = "Você venceu todas as etapas que escolheu. Os hábitos seguem conferidos nos " +
        "mantidos."
    /** No modo seguro, no lugar da primeira parada (na gravidez, por exemplo, não é hora de emagrecer). */
    const val TEXTO_PRIMEIRA_PARADA_SEGURO = "Com a sua resposta de saúde, combine a meta de peso com o seu médico."
    /** No fim do cartão do que sai da rotina, depois do álcool: sem botões e sem etapa. */
    const val TEXTO_GORDURA_TRANS = "Gordura trans: o óleo parcialmente hidrogenado, a principal fonte dela, é " +
        "proibido nos alimentos no Brasil desde 2023 (ANVISA, RDC 632/2022), por isso ela não vira etapa."

    // --- Bebida com açúcar ---

    // Abaixo de 2,5 g de açúcar por 100 ml é "baixo teor" (Regulamento CE 1924/2006). Quando o açúcar
    // vem zero (no app, não informado), o carboidrato faz o papel dele, com folga para o que não é açúcar.
    const val ACUCAR_MINIMO_100 = 2.5
    const val CARBOIDRATO_MINIMO_100 = 5.0

    // As kcal que o carboidrato, a proteína e a gordura não explicam vêm do álcool (7 kcal por grama).
    // 15 kcal por 100 ml são uns 2 g de álcool; no refri e no suco, a sobra fica perto de zero.
    const val KCAL_DE_ALCOOL_MINIMA_100 = 15.0

    /**
     * O teto da bebida com açúcar em Reduzir (só no modo seguro), o mesmo do texto em
     * Habito.BEBIDA_ACUCAR.teto: até 1 copo de 200 ml por dia. Acima dele, o dia é deslize.
     */
    const val TETO_BEBIDA_REDUZIR_ML = 200.0

    /** Os tetos por dia dos outros hábitos a reduzir, os mesmos do texto de cada um. */
    const val TETO_SUCO_ML = 150.0
    const val TETO_ACUCAR_XICARA_G = 5.0
    const val TETO_CAFEINA_MG = 400.0

    /** Com a resposta de saúde (gravidez e amamentação entre elas), o teto é o da EFSA na gravidez. */
    const val TETO_CAFEINA_SEGURO_MG = 200.0
    const val TEXTO_TETO_CAFEINA_SEGURO = "Com a sua resposta de saúde, até 200 mg de cafeína por dia. " +
        "Uma lata de 250 ml de energético tem uns 80 mg."

    /** Entre a 2ª semana boa e a vitória há um dia, para ainda corrigir o último dia da semana. */
    const val TEXTO_VENCE_AMANHA = "Duas semanas boas! Hoje ainda dá para corrigir o último dia; " +
        "amanhã a etapa é vencida."

    /** Nomes de bebida que o Bebidas.ehBebida não reconhece (ele só olha a primeira palavra). */
    private val NOMES_DE_BEBIDA = setOf(
        "suco", "nectar", "refresco", "tang", "limonada", "laranjada", "achocolatado", "toddynho", "garapa",
        "energetico", "isotonico", "isotonica", "gatorade", "powerade", "monster", "redbull", "icetea", "lipton",
        "fuze", "kuat", "sukita", "schweppes", "itubaina", "tubaina", "dolly", "guaraviton", "refri", "refrigerante",
        "yakult", "nescau", "toddy", "kapo", "ades", "mate", "matte",
    )

    /** Pares de palavras que, juntas no nome, dizem que é bebida. */
    private val PARES_DE_BEBIDA = listOf(
        "caldo" to "cana", "red" to "bull", "ice" to "tea", "bebida" to "lactea",
        "iogurte" to "beber", "iogurte" to "liquido", "chocolate" to "quente", "del" to "valle",
    )

    /** Comida que leva nome de bebida ("Bolo de laranja com suco", "Bala de refresco"): não é bebida. */
    private val COMIDA_COM_NOME_DE_BEBIDA = setOf(
        "bolo", "sorvete", "picole", "bala", "calda", "xarope", "molho", "pudim", "mousse", "musse", "torta",
        "gelatina", "biscoito", "bolacha", "cobertura", "recheio", "recheado", "recheada", "bombom", "cereal",
        "barra", "barrinha", "pao", "brigadeiro", "geleia", "mingau", "pave",
    )

    private val SEM_ACUCAR = setOf("zero", "diet", "light", "sugarfree")

    // "Zero lactose" e "zero gordura" não falam do açúcar; "zero álcool" também não.
    internal val ZERO_QUE_NAO_E_ACUCAR = setOf(
        "lactose", "gordura", "gorduras", "gluten", "colesterol", "sodio", "conservantes", "alcool",
    )
    private val CAFE = setOf(
        "cafe", "cafezinho", "cappuccino", "capuccino", "capucino", "expresso", "espresso", "latte", "macchiato",
        "mocha", "mocaccino",
    )
    // Lipton e Fuze são as marcas de chá pronto da lista de nomes: "Chá Fuze pêssego" é o pronto.
    private val CHA_PRONTO = setOf(
        "pronto", "pronta", "industrializado", "lata", "garrafa", "caixinha", "lipton", "fuze",
    )
    private val AGUA_QUE_E_OUTRA_BEBIDA = setOf("tonica", "coco", "saborizada", "saborizado")

    private val CHA = setOf("cha", "chimarrao", "mate", "matte")

    // Na folha, no sachê ou no pó, o mate ainda não é a bebida pronta.
    private val CHA_SECO = setOf("tostado", "erva", "sache", "saches", "folha", "folhas", "granel", "po")

    /** O chá pronto: o que o nome diz, o gelado e o mate Leão. O feito em casa não é. */
    private fun chaPronto(w: List<String>): Boolean {
        if (w.none { it in CHA }) return false
        if (w.any { it in CHA_PRONTO }) return true
        if ("caseiro" in w || ("feito" in w && "casa" in w)) return false
        val gelado = w.any { it == "gelado" || it == "gelada" || it == "iced" }
        val mateLeao = ("mate" in w || "matte" in w) && "leao" in w && w.none { it in CHA_SECO }
        return gelado || mateLeao
    }

    // O chá do código de barras com açúcar no rótulo é o pronto; sachê e folha vêm sem açúcar.
    private fun chaDoRotulo(a: Alimento, w: List<String>) =
        a.origem == ORIGEM_OFF && a.micros100.acucar > 0 && w.any { it in CHA }

    private fun ehMilkShake(w: List<String>) = "milkshake" in w || w.temSeguidas("milk", "shake")

    // Cookie, wafer, chocotone e trufa levam nome de bebida ("Toddy cookies", "Trufa de rum"), a
    // não ser que a bebida venha na frente ("Café com wafer" é o café) ou que seja só o sabor
    // ("Toddynho sabor cookies").
    private val DOCE_COM_NOME_DE_BEBIDA = setOf("cookie", "cookies", "wafer", "wafers", "chocotone", "trufa", "trufas")
    private val PRIMEIRA_DA_BEBIDA = setOf(
        "cafe", "cafezinho", "cappuccino", "capuccino", "capucino", "expresso", "espresso", "latte", "mocha",
        "mocaccino", "pingado", "cha", "leite", "suco", "vitamina", "milk", "milkshake", "shake", "bebida",
        "achocolatado", "toddynho", "refrigerante", "cerveja", "licor",
    )

    // "Chocolate quente" e "iogurte de beber" também são bebida; a barra de chocolate e o pote, não.
    private fun comecaComoBebida(w: List<String>) = w.first() in PRIMEIRA_DA_BEBIDA ||
        w.temSeguidas("chocolate", "quente") || (w.first() == "iogurte" && ("liquido" in w || "beber" in w))

    private fun comidaComNomeDeBebida(w: List<String>) =
        w.any { it in COMIDA_COM_NOME_DE_BEBIDA || it.startsWith("cocad") } ||
            (w.indices.any { w[it] in DOCE_COM_NOME_DE_BEBIDA && w.getOrNull(it - 1) != "sabor" } &&
                !comecaComoBebida(w))

    // No biscoito, no sorvete ou na bala, o "milk shake" é o sabor. "Chocolate milk shake" é a bebida.
    private fun soOSaborDeMilkShake(w: List<String>): Boolean {
        val primeira = Acucar.noSingular(w.first())
        return primeira in COMIDA_COM_NOME_DE_BEBIDA || (primeira in DOCES && primeira != "chocolate") ||
            w.temSeguidas("sabor", "milk") || w.temSeguidas("sabor", "milkshake")
    }

    // A IA traz sempre o açúcar livre, e a receita completa soma o dos ingredientes: zero é zero.
    private fun acucarInformado(a: Alimento) =
        a.micros100.acucar > 0 || a.origem == ORIGEM_IA || a.origem == ORIGEM_RECEITA

    /** Leite com isto já não é leite puro. */
    private val LEITE_COM_OUTRA_COISA = setOf(
        "achocolatado", "chocolate", "choco", "nescau", "toddy", "ovomaltine", "fermentado", "condensado", "mel",
        "acucar", "adocado", "adocada", "sabor", "morango", "baunilha", "shake", "milkshake",
    )

    /** Suco 100%: fica no Reduzir, não na bebida com açúcar. */
    private val SUCO_SEM_ACUCAR = setOf("100", "integral", "natural", "espremido", "fresco")

    /** Suco com estas palavras é o adoçado ou o de caixinha. */
    private val SUCO_ADOCADO = setOf(
        "nectar", "adocado", "adocada", "acucar", "caixinha", "caixa", "lata", "garrafa", "pronto", "industrializado",
        "refresco", "po", "tang",
    )

    /**
     * Se o item é bebida com açúcar para a etapa:
     * 1. comida com nome de bebida não é bebida;
     * 2. é bebida pelo nome (lista da jornada, Bebidas.ehBebida, Bebidas.pedeAgua) ou pela marca "pede água";
     * 3. ficam de fora álcool (pelo nome ou pelas kcal; a cerveja sem álcool também), zero/diet/light/sem
     *    açúcar, água, água de coco, café, chá feito em casa, leite puro e, sem açúcar, néctar ou refresco
     *    no nome, "natural", suco 100% e vitamina;
     * 4. o resto conta com açúcar a partir de 2,5 g por 100 ml ou, com o açúcar zero (não informado),
     *    com carboidrato a partir de 5 g por 100 ml.
     */
    fun bebidaComAcucar(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        if (!ehBebida(a, w)) return false

        // "Espumante sem álcool" e "drink sem álcool" são bebida com açúcar; a cerveja sem álcool
        // fica de fora, porque é a troca sugerida para o álcool.
        val cerveja = w.any { it.startsWith("cerveja") || it == "chope" || it == "chopp" }
        if ((Bebidas.temAlcool(a.nome) && (!semAlcool(w) || cerveja)) || pareceAlcool(a)) return false
        if (temZero(w) || semAcucar(w)) return false
        if (w.first() == "agua" && w.none { it in AGUA_QUE_E_OUTRA_BEBIDA }) return false
        if ("agua" in w && "coco" in w) return false
        if (w.any { it in CAFE }) return false
        if (w.any { it in CHA } && !chaPronto(w) && !chaDoRotulo(a, w)) return false
        // "Sem açúcar" já saiu acima: aqui, açúcar no nome (ou nos ingredientes da receita) quer
        // dizer que foi adoçado. Néctar, refresco e Tang são adoçados mesmo com "natural" no nome
        // ("Néctar de uva Natural One").
        val adocado = a.adocado || w.any {
            it.startsWith("acucar") || it.startsWith("adocad") || it == "nectar" || it == "refresco" || it == "tang"
        }
        if (w.first() == "leite" && w.none { it in LEITE_COM_OUTRA_COISA } && !adocado) return false
        // "Guaraná natural" e "Chá Matte Leão Natural" levam açúcar: o "natural" não tira.
        if ("natural" in w && !adocado && w.none { it == "guarana" || it in CHA }) return false
        if ("suco" in w && !adocado && !sucoConta(w, a.origem)) return false
        if (("vitamina" in w || "smoothie" in w) && !adocado) return false

        val acucar = a.micros100.acucar
        // Na receita incompleta o açúcar é só uma parte: o carboidrato ainda diz se conta.
        val semTotal = !acucarInformado(a) || a.origem == ORIGEM_RECEITA_INCOMPLETA
        return acucar >= ACUCAR_MINIMO_100 || (semTotal && a.carb100 >= CARBOIDRATO_MINIMO_100)
    }

    private fun ehBebida(a: Alimento, w: List<String> = Busca.palavras(a.nome)): Boolean {
        if (w.isEmpty()) return false
        // "Milk shake de sorvete" é bebida, mesmo com sorvete no nome; o de whey não é doce.
        if (ehMilkShake(w) && !soOSaborDeMilkShake(w)) return w.none { it == "whey" || it.startsWith("prote") }
        if (comidaComNomeDeBebida(w)) return false
        return w.any { it in NOMES_DE_BEBIDA } || PARES_DE_BEBIDA.any { (x, y) -> x in w && y in w } ||
            a.pedeAgua || Bebidas.ehBebida(a.nome) || Bebidas.pedeAgua(a.nome)
    }

    // Na cerveja, o zero é o do álcool ("Cerveja Zero", "Brahma 0,0", "0% álcool"), menos o de
    // outra coisa ("zero glúten", "10,0% álcool").
    private fun semAlcool(w: List<String>): Boolean {
        val cerveja = w.any { it.startsWith("cerveja") || it == "chope" || it == "chopp" }
        return w.indices.any { i ->
            val proxima = w.getOrNull(i + 1).orEmpty()
            val depoisDeNumero = w.getOrNull(i - 1)?.all { it.isDigit() } == true
            ((w[i] == "sem" || w[i] == "zero") && proxima.startsWith("alcool")) ||
                (cerveja && w[i] == "zero" && w.getOrNull(i - 1) != "sub" && proxima != "grau" &&
                    proxima !in ZERO_DE_OUTRA_COISA) ||
                (cerveja && w[i] == "0" && !depoisDeNumero && (proxima == "0" || proxima.startsWith("alcool")))
        }
    }

    private val ZERO_DE_OUTRA_COISA = setOf(
        "gluten", "lactose", "carboidrato", "carboidratos", "carb", "carbo", "caloria", "calorias", "kcal", "acucar",
    )

    private fun temZero(w: List<String>): Boolean = w.indices.any { i ->
        w[i] in SEM_ACUCAR && !(w[i] == "zero" && w.getOrNull(i + 1) in ZERO_QUE_NAO_E_ACUCAR)
    }

    /** Ingredientes que adoçam uma receita. */
    private val ADOCANTES = setOf(
        "acucar", "mel", "melado", "rapadura", "xarope", "calda", "groselha", "condensado", "achocolatado",
        "nescau", "toddy",
    )

    /**
     * O ingrediente adoça a receita: açúcar, mel, leite condensado ou uma bebida com açúcar.
     * Zero, diet e sem açúcar tiram o açúcar; light só tira o da bebida pronta, não o dos
     * adoçantes (o leite condensado light continua doce).
     */
    fun adoca(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        val zero = w.indices.any { i ->
            w[i] == "diet" || w[i] == "sugarfree" ||
                (w[i] == "zero" && w.getOrNull(i + 1) !in ZERO_QUE_NAO_E_ACUCAR)
        }
        if (zero || semAcucar(w)) return false
        if (w.any { it in ADOCANTES }) return true
        if ("light" in w) return false
        return a.adocado || w.any { it.startsWith("adocad") } || bebidaComAcucar(a)
    }

    // "sem açúcar", "sem adição de açúcar", "sugar free", "0% açúcar".
    private fun semAcucar(w: List<String>): Boolean = w.indices.any { i ->
        val proxima = w.getOrNull(i + 1).orEmpty()
        (w[i] == "sem" && (proxima.startsWith("acucar") || proxima.startsWith("adicao"))) ||
            (w[i] == "sugar" && proxima == "free") ||
            (w[i] == "0" && proxima.startsWith("acucar"))
    }

    // Suco sem nada que diga como é: o do código de barras e o criado à mão (com os valores do
    // rótulo) são de caixinha; o da IA e o da TACO, natural.
    private fun sucoConta(w: List<String>, origem: String): Boolean = when {
        w.any { it in SUCO_SEM_ACUCAR } -> false
        w.any { it in SUCO_ADOCADO } -> true
        else -> origem == ORIGEM_OFF || origem == ORIGEM_MEU
    }

    private fun pareceAlcool(a: Alimento): Boolean {
        if (!a.pedeAgua) return false
        val explicadas = 4 * maxOf(a.carb100, a.micros100.acucar) + 4 * a.prot100 + 9 * a.gord100
        return a.kcal100 - explicadas >= KCAL_DE_ALCOOL_MINIMA_100
    }

    // --- O que o diário mostra de cada hábito ---

    /** Hábitos que o diário não vê: a conferência é só por toque. */
    fun soPorToque(h: Habito) = h == Habito.CIGARRO || h == Habito.BELISCAR || h == Habito.DEPOIS_JANTAR

    private val VEGETAL = setOf("vegetal", "vegetariano", "vegetariana", "vegano", "vegana", "soja")

    private val EMBUTIDOS = setOf(
        "salsicha", "salsichas", "salsichao", "linguica", "linguicas", "calabresa", "presunto", "apresuntado",
        "mortadela", "salame", "salaminho", "bacon", "paio", "chourico", "pepperoni", "peperoni", "blanquet",
        "salsichinha", "salsichinhas", "linguicinha", "linguicinhas",
    )

    // Antes destas, o embutido é só o tempero ou nem está lá ("sem bacon", "pimenta calabresa").
    private val SEM_O_EMBUTIDO = setOf("sem", "pimenta", "tempero", "aroma", "caldo")

    // "Sabor bacon" no salgadinho e no miojo é só o gosto; na pizza, é o que vai em cima.
    private val SO_O_SABOR_DE = setOf(
        "salgadinho", "salgadinhos", "biscoito", "bolacha", "chips", "miojo", "macarrao", "molho",
    )

    private val SO_O_PAO = setOf("pao", "paozinho", "bisnaga", "bisnaguinha", "molho")

    // "Pão de hot dog", "Pão Hot Dog" e "molho para cachorro quente" são só o pão ou o molho; o
    // "pão com hot dog" é o lanche.
    private fun soOPaoDoLanche(w: List<String>): Boolean {
        val i = w.indexOfFirst { it != "mini" }
        return i >= 0 && w[i] in SO_O_PAO && w.getOrNull(i + 1) != "com"
    }

    fun ehEmbutido(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        if (w.any { it in VEGETAL }) return false
        val soOSabor = w.any { it in SO_O_SABOR_DE }
        val noNome = w.indices.any { i ->
            val antes = w.getOrNull(i - 1)
            w[i] in EMBUTIDOS && antes !in SEM_O_EMBUTIDO && !(antes == "sabor" && soOSabor)
        }
        // Os pratos que levam linguiça ou bacon de costume.
        val prato = "feijoada" in w || ("feijao" in w && "tropeiro" in w) || ("virado" in w && "paulista" in w)
        // Os lanches com salsicha ou presunto.
        val lanche = !soOPaoDoLanche(w) &&
            (w.temSeguidas("cachorro", "quente") || w.temSeguidas("hot", "dog") || w.temSeguidas("misto", "quente"))
        return noNome || prato || lanche || ("peito" in w && "peru" in w && "frango" !in w) ||
            ("lombo" in w && ("canadense" in w || "defumado" in w)) ||
            ("toucinho" in w && "defumado" in w)
    }

    // "Batida" é o drink, menos a de açaí ou com whey, aveia ou leite (sem ser o condensado).
    private fun vitaminaChamadaDeBatida(w: List<String>): Boolean =
        w.firstOrNull() == "batida" &&
            (w.any { it == "acai" || it == "whey" || it == "aveia" || it == "proteina" } ||
                ("leite" in w && "condensado" !in w))

    fun ehBebidaAlcoolica(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        if (semAlcool(w) || vitaminaChamadaDeBatida(w) || !ehBebida(a, w)) return false
        return Bebidas.temAlcool(a.nome) || pareceAlcool(a)
    }

    private val BEBIDA_DE_TACA = setOf("vinho", "espumante", "champanhe", "sangria", "quentao", "aperol", "spritz")
    private val DESTILADOS = setOf(
        "cachaca", "vodka", "whisky", "uisque", "gin", "rum", "tequila", "conhaque", "aguardente", "licor", "sake",
        "pinga", "pingas",
    )
    private val DRINKS = setOf("caipirinha", "caipiroska", "mojito", "batida", "drink", "daiquiri")
    private val MISTURAS = setOf("tonica", "refrigerante", "coca", "suco", "energetico", "guarana", "agua", "leite")

    /** Doses como as do VIGITEL: 1 lata de cerveja, 1 taça de vinho ou 1 dose de destilado; drink, 1 copo. */
    fun doses(a: Alimento, ml: Double): Double {
        val w = Busca.palavras(a.nome)
        val porDose = when {
            w.any { it.startsWith("cerveja") || it == "chope" || it == "chopp" } -> 350.0
            w.any { it in BEBIDA_DE_TACA } -> 150.0
            // "Caipirinha de vodka" é um copo de drink, e não 6 doses de vodka.
            w.any { it in DRINKS } -> 200.0
            w.any { it in DESTILADOS } && w.none { it in MISTURAS } -> 50.0
            else -> 200.0
        }
        return ml / porDose
    }

    private val DOCES = setOf(
        "chocolate", "chocolates", "bolo", "bolos", "sorvete", "sorvetes", "picole", "pudim", "brigadeiro",
        "beijinho", "cajuzinho", "bala", "balas", "bombom", "bombons", "trufa", "brownie", "cookie", "cookies",
        "pacoca", "goiabada", "marmelada", "mousse", "musse", "pave", "pirulito", "quindim", "churros", "donut",
        "donuts", "panetone", "chocotone", "moleque", "sobremesa", "wafer",
    )

    private val SEM_O_DOCE = setOf("sem", "sabor", "aroma")

    // "Filé de maria mole" e "maria mole frita" são o peixe, não o doce.
    private val PEIXE = setOf(
        "file", "files", "filezinho", "isca", "iscas", "peixe", "pescada", "pescadinha", "posta", "postas",
        "moqueca", "frita", "frito", "fritas", "fritos", "assada", "assado", "grelhada", "grelhado", "cozida",
        "cozido", "ensopada", "ensopado", "empanada", "empanado", "milanesa",
    )

    // "Bolo de carne" e "torta de frango" são salgados; caqui chocolate é fruta; whey é proteína.
    private val NAO_E_DOCE = setOf("caqui", "carne", "frango", "salgado", "salgada", "whey")

    /** Sobremesa e doce; a bebida ("chocolate quente", "achocolatado") é da etapa da bebida. */
    fun ehDoce(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        // No plural também: "Brigadeiros", "Biscoitos recheados".
        val s = w.map { Acucar.noSingular(it) }
        if (w.any { it in NAO_E_DOCE } || s.any { it in NAO_E_DOCE } || ehBebida(a, w)) return false
        // "Sem chocolate" e "sabor chocolate" (iogurte, whey) não são o doce.
        val pelaPalavra = w.indices.any { i ->
            (w[i] in DOCES || s[i] in DOCES || w[i].startsWith("cocad")) && w.getOrNull(i - 1) !in SEM_O_DOCE
        }
        val biscoitoRecheado = s.any { it == "biscoito" || it == "bolacha" } && w.any { it.startsWith("rechead") }
        // "Doce de leite" e "goiaba, doce cascão"; "batata doce", "milho doce" e "água doce" não.
        val doce = w.indices.any { i ->
            s[i] == "doce" && !Acucar.doceSemAcucar(s, i) &&
                (i == 0 || w.getOrNull(i + 1) in setOf("de", "em", "cascao"))
        }
        val torta = "torta" in s && w.any { it in setOf("limao", "maca", "morango", "holandesa", "banana", "doce") }
        val frutaEmCalda = ("calda" in w || "compota" in s) && s.any { it in Acucar.FRUTAS }
        return pelaPalavra || biscoitoRecheado || doce || torta || frutaEmCalda ||
            w.temSeguidas("arroz", "doce") || (w.temSeguidas("maria", "mole") && w.none { it in PEIXE })
    }

    private val ULTRA = setOf(
        "salgadinho", "salgadinhos", "doritos", "cheetos", "ruffles", "fandangos", "pringles", "chips", "miojo",
        "lamen", "nugget", "nuggets", "steak",
    )
    private val MARCAS_DE_CONGELADO = setOf("sadia", "seara", "perdigao", "aurora")

    /** Salgadinho de pacote, macarrão instantâneo e congelados prontos (os outros têm hábito próprio). */
    fun ehUltraprocessado(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        val prontoCongelado = w.any { it == "lasanha" || it == "pizza" || it == "hamburguer" } &&
            w.any { it.startsWith("congelad") || it in MARCAS_DE_CONGELADO }
        return w.any { it in ULTRA } || ("macarrao" in w && "instantaneo" in w) || ("cup" in w && "noodles" in w) ||
            ("sopa" in w && ("instantanea" in w || "pacote" in w)) || prontoCongelado
    }

    private val FAST_FOOD = setOf(
        "mcdonald", "mcdonalds", "mcchicken", "bigmac", "whopper", "subway", "habibs", "ifood", "delivery", "xis",
        "xburger", "xburguer", "xsalada", "xtudo",
    )
    private val PARES_DE_FAST_FOOD = listOf(
        "big" to "mac", "burger" to "king", "bob" to "s", "cachorro" to "quente", "hot" to "dog", "fast" to "food",
    )
    private val LANCHE_X = setOf("burger", "burguer", "salada", "tudo", "bacon", "egg", "calabresa", "frango")

    /** Rede de fast food, delivery e lanche de rua, pelo que o nome diz; o resto é o toque. */
    fun ehDelivery(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        return w.any { it in FAST_FOOD } ||
            PARES_DE_FAST_FOOD.any { (x, y) ->
                w.temSeguidas(x, y) && !((x == "cachorro" || x == "hot") && soOPaoDoLanche(w))
            } ||
            LANCHE_X.any { w.temSeguidas("x", it) }
    }

    private val FRITOS = setOf(
        "coxinha", "torresmo", "milanesa", "empanado", "empanada", "empanados", "empanadas", "rissole", "risole",
        "acaraje", "churros", "passarinho", "tempura",
    )
    private val FRITO = setOf("frito", "frita", "fritos", "fritas")

    // Fritos na frigideira, e não por imersão.
    private val DE_FRIGIDEIRA = setOf(
        "ovo", "ovos", "linguica", "linguicas", "linguicinha", "linguicinhas", "hamburguer", "bisteca", "cebola", "alho",
    )
    private val SEM_OLEO_DE_IMERSAO = setOf("assado", "assada", "forno", "airfryer", "fryer")

    fun ehFritura(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        // O pastel "cru" da tabela ainda não foi frito.
        if (w.any { it in SEM_OLEO_DE_IMERSAO || it == "cru" || it == "crua" }) return false
        if (w.any { it in FRITOS } || ("batata" in w && "palha" in w)) return true
        if ("pastel" in w) return w.none { it == "nata" || it == "belem" }
        return w.any { it in FRITO } && w.none { it in DE_FRIGIDEIRA }
    }

    private val CARNES = setOf(
        "carne", "carnes", "bife", "bifes", "boi", "bovina", "bovino", "porco", "suina", "suino", "picanha",
        "alcatra", "contrafile", "patinho", "acem", "musculo", "coxao", "lagarto", "maminha", "fraldinha", "cupim",
        "costela", "costelinha", "pernil", "lombo", "bisteca", "carneiro", "cordeiro", "almondega", "almondegas",
        "hamburguer", "charque", "bolonhesa", "bolognesa", "mocoto", "buchada", "dobradinha",
        "barreado", "carreteiro", "sarapatel", "feijoada", "quibe", "quibes", "kibe", "kibes", "churrasco",
    )
    private val SANDUICHES = setOf(
        "cheeseburger", "bigmac", "whopper", "xburger", "xburguer", "xsalada", "xtudo", "xbacon", "xegg",
    )
    private val SANDUICHE_X = listOf("salada", "tudo", "bacon", "egg")
    // Churrasco é a carne na frente do nome, depois de "com", "e" ou "x" ("X-churrasco"), ou num prato ou
    // porção ("espetinho de churrasco", "200 g de churrasco"); como sabor ou tempero ("Ruffles
    // churrasco", "sal para churrasco"), não.
    private val PRATOS_DE_CHURRASCO = setOf(
        "espetinho", "espeto", "prato", "pratinho", "porcao", "porcoes", "marmita", "marmitinha", "marmitex",
        "quentinha", "refeicao", "refeicoes", "almoco", "jantar", "rodizio", "buffet", "tabua", "misto",
        "sanduiche", "lanche", "pizza", "pedaco", "pedacinho", "fatia", "sobra", "resto", "g", "gramas", "kg",
        "quilo",
    )
    private val PESO_NO_NOME = Regex("[0-9]+(g|kg)")
    private val CHURRASCO_SEM_CARNE = setOf("legumes", "queijo", "coalho", "abacaxi")

    private fun ehChurrasco(w: List<String>) = w.indices.any { i ->
        val antes = w.getOrNull(i - 1)
        w[i] == "churrasco" &&
            (i == 0 || antes == "com" || antes == "e" || antes == "x" || antes == "xis" ||
                ((antes == "de" || antes == "do") && ehPorcaoDeChurrasco(w, i - 2))) &&
            !(w.getOrNull(i + 1) == "de" && w.getOrNull(i + 2) in CHURRASCO_SEM_CARNE)
    }

    // "Espetinhos de", "200g de" ou "prato feito de" churrasco.
    private fun ehPorcaoDeChurrasco(w: List<String>, j: Int): Boolean {
        val p = w.getOrNull(j) ?: return false
        return p in PRATOS_DE_CHURRASCO || Acucar.noSingular(p) in PRATOS_DE_CHURRASCO || p.matches(PESO_NO_NOME) ||
            (p == "feito" && w.getOrNull(j - 1) == "prato")
    }

    // "Quibe de abóbora" (ou de berinjela, quinoa...) é sem carne.
    private val QUIBE_SEM_CARNE = setOf(
        "abobora", "abobrinha", "berinjela", "cenoura", "quinoa", "lentilha", "grao", "legumes", "ricota", "soja",
        "pts",
    )
    private val PARES_DE_CARNE = listOf(
        "contra" to "file", "file" to "mignon", "x" to "burger", "x" to "burguer", "vaca" to "atolada",
        "virado" to "paulista",
    )

    // Aves, peixes, imitações de carne e temperos.
    private val NAO_E_VERMELHA = setOf(
        "frango", "galinha", "galeto", "peru", "ave", "chester", "pato", "peixe", "atum", "sardinha", "salmao",
        "bacalhau", "tilapia", "merluza", "pescada", "tambaqui", "pacu", "pintado", "camarao", "caranguejo", "soja",
        "vegetal", "vegetariano", "vegetariana", "vegano", "vegana", "jaca", "caju", "caldo", "tempero", "sabor",
        "geleia", "chicken",
    )

    /** Carne de boi, porco e carneiro; o embutido tem o hábito dele. */
    fun ehCarneVermelha(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        // Sai só o que é o próprio embutido ("linguiça de porco"): na feijoada e no hambúrguer com
        // bacon há a carne e o embutido.
        val oProprioEmbutido = w.firstOrNull() in EMBUTIDOS ||
            ("lombo" in w && ("canadense" in w || "defumado" in w))
        // "Quibe de abóbora" e "quibe sem carne" não têm carne; "quibe de carne com abóbora" e "quibe
        // recheado de ricota" têm.
        val quibeVegetal = w.any { it.startsWith("quibe") || it.startsWith("kibe") } &&
            (w.temSeguidas("sem", "carne") || ("carne" !in w && w.indices.any { i ->
                (w[i] == "abobora" || (w.getOrNull(i - 1) == "de" && w[i] in QUIBE_SEM_CARNE)) &&
                    w.take(i).none { it == "recheio" || it.startsWith("rechead") }
            }))
        if (w.any { it in NAO_E_VERMELHA } || oProprioEmbutido || quibeVegetal) return false
        return w.any { it != "churrasco" && it in CARNES || it in SANDUICHES } || ehChurrasco(w) ||
            PARES_DE_CARNE.any { (x, y) -> x in w && y in w } ||
            SANDUICHE_X.any { w.temSeguidas("x", it) } || w.temSeguidas("big", "mac")
    }

    /** A carne em si conta inteira; no prato misturado (pastel, macarrão à bolonhesa), um terço. */
    fun gramasDeCarne(a: Alimento, gramas: Double): Double {
        val w = Busca.palavras(a.nome)
        val primeira = w.firstOrNull()
        // "Hambúrguer com queijo e pão" é o sanduíche, e não 300 g de carne; "sem pão", é a carne.
        val semPao = w.indices.any {
            w[it] == "sem" &&
                (w.getOrNull(it + 1) == "pao" || (w.getOrNull(it + 1) == "o" && w.getOrNull(it + 2) == "pao"))
        }
        val sanduiche = w.any { it in SANDUICHES } ||
            (primeira == "hamburguer" && !semPao && w.any { it == "pao" || it == "queijo" || it == "sanduiche" })
        val carne = !sanduiche && (primeira in CARNES && primeira != "feijoada" || primeira == "contra" || primeira == "file")
        return if (carne) gramas else gramas / 3
    }

    private val CAFE_E_CHA = CAFE + setOf("cha", "chimarrao", "mate", "matte", "pingado")
    private val COM_LEITE = setOf("leite", "cappuccino", "capuccino", "capucino", "latte", "mocha", "mocaccino", "pingado")
    private val ADOCA_A_XICARA = setOf("mel", "melado", "rapadura", "condensado")

    // Sem o açúcar informado, o carboidrato do café e do chá é quase todo açúcar.
    private fun acucarDoCafe100(a: Alimento) = if (acucarInformado(a)) a.micros100.acucar else a.carb100

    // O açúcar lançado à parte: a TACO não traz o açúcar separado dos carboidratos, que são ele.
    private fun acucarDoAdocante100(a: Alimento) = if (a.micros100.acucar > 0) a.micros100.acucar else a.carb100

    /** Café ou chá adoçado em casa; o chá pronto é bebida com açúcar, e o zero não tem açúcar. */
    fun ehCafeOuChaAdocado(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        if (w.none { it in CAFE_E_CHA } || comidaComNomeDeBebida(w)) return false
        if (chaPronto(w) || chaDoRotulo(a, w) || temZero(w) || semAcucar(w)) return false
        val noNome = a.adocado || w.any { it.startsWith("acucar") || it.startsWith("adocad") || it in ADOCA_A_XICARA }
        // Pó e grão de café ainda não são a bebida (o cappuccino em pó já vem adoçado).
        if (!noNome && w.any { it == "po" || it == "grao" || it == "graos" } && w.none { it in COM_LEITE }) return false
        // Com leite, a lactose sozinha já passa do mínimo do café puro.
        val minimo = if (w.any { it in COM_LEITE }) CARBOIDRATO_MINIMO_100 else ACUCAR_MINIMO_100
        return noNome || acucarDoCafe100(a) >= minimo
    }

    // O açúcar posto na xícara: com leite, sem a parte da lactose (uns 3 g por 100 ml).
    private fun acucarDaXicara(a: Alimento, ml: Double): Double {
        val lactose = if (Busca.palavras(a.nome).any { it in COM_LEITE }) 3.0 else 0.0
        return maxOf(0.0, acucarDoCafe100(a) - lactose) * ml / 100
    }

    /** Suco sem açúcar posto (o adoçado é bebida com açúcar); limão e tomate são tempero e salada. */
    fun ehSuco100(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        if ("suco" !in w || w.any { it == "limao" || it == "tomate" } || comidaComNomeDeBebida(w)) return false
        return !temZero(w) && !bebidaComAcucar(a) && a.carb100 >= 3
    }

    private val REFRIS = setOf(
        "refrigerante", "refri", "coca", "pepsi", "fanta", "sprite", "soda", "tonica", "guarana", "kuat", "sukita",
        "schweppes",
    )
    private val ADOCANTE_DE_MESA = setOf("adocante", "sucralose", "stevia", "aspartame", "sacarina")

    fun ehRefriZeroOuAdocante(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        if (w.any { it in ADOCANTE_DE_MESA }) return true
        // "Guaraná em pó" não é refrigerante.
        return "po" !in w && (temZero(w) || semAcucar(w)) && w.any { it in REFRIS }
    }

    /** Cafeína estimada em mg, por valores típicos por ml, para o teto de 400 mg (EFSA, 2015). */
    fun cafeinaMg(a: Alimento, ml: Double): Double {
        val w = Busca.palavras(a.nome)
        if (w.any { it.startsWith("descafein") } || (w.isNotEmpty() && comidaComNomeDeBebida(w))) return 0.0
        if ("sem" in w && "cafeina" in w) return 0.0
        val porMl = when {
            w.any { it == "energetico" || it == "monster" || it == "redbull" || it == "tnt" } ||
                ("red" in w && "bull" in w) || ("energy" in w && "drink" in w) -> 0.32
            // O pó não é bebida pronta: só o de guaraná entra, e por grama.
            "po" in w -> if ("guarana" in w) 35.0 else 0.0
            w.any { it == "expresso" || it == "espresso" || it == "ristretto" } -> 1.3
            w.any { it in COM_LEITE && it != "leite" } -> 0.3
            w.any { it in CAFE } -> if ("leite" in w) 0.25 else 0.4
            "mate" in w || "chimarrao" in w || ("cha" in w && w.any { it == "preto" || it == "verde" }) -> 0.2
            w.any { it == "coca" || it == "pepsi" } || ("refrigerante" in w && "cola" in w) -> 0.1
            else -> 0.0
        }
        return porMl * ml
    }

    /** Menos que isto de cafeína (um chocolate, um gole) não conta como "teve cafeína". */
    private const val CAFEINA_MINIMA_MG = 10.0

    private fun temOHabito(h: Habito, a: Alimento, gramas: Double): Boolean = when (h) {
        Habito.BEBIDA_ACUCAR -> bebidaComAcucar(a)
        Habito.EMBUTIDOS -> ehEmbutido(a)
        Habito.ALCOOL -> ehBebidaAlcoolica(a)
        Habito.CAFE_CHA_ADOCADO -> ehCafeOuChaAdocado(a)
        Habito.SUCO_100 -> ehSuco100(a)
        Habito.DOCES -> ehDoce(a)
        Habito.ULTRAPROCESSADOS -> ehUltraprocessado(a)
        Habito.DELIVERY -> ehDelivery(a)
        Habito.FRITURA -> ehFritura(a)
        Habito.CARNE_VERMELHA -> ehCarneVermelha(a)
        Habito.REFRI_ZERO -> ehRefriZeroOuAdocante(a)
        Habito.ENERGETICO_CAFEINA -> cafeinaMg(a, gramas) >= CAFEINA_MINIMA_MG
        Habito.CIGARRO, Habito.BELISCAR, Habito.DEPOIS_JANTAR, Habito.AGUA, Habito.PROTEINA -> false
    }

    /** Doses de álcool ou gramas de carne vermelha do dia, para os tetos por semana; 0 nos outros. */
    fun quantidadeDoDia(h: Habito, registrosDoDia: List<Registro>): Double = when (h) {
        Habito.ALCOOL -> registrosDoDia.filter { ehBebidaAlcoolica(it.alimento) }
            .sumOf { doses(it.alimento, it.gramas) }
        Habito.CARNE_VERMELHA -> registrosDoDia.filter { ehCarneVermelha(it.alimento) }
            .sumOf { gramasDeCarne(it.alimento, it.gramas) }
        else -> 0.0
    }

    // --- O açúcar lançado à parte ---
    //
    // A TACO traz o café puro e o açúcar em itens separados, e o pedido à IA manda listar o açúcar
    // do café à parte: o que adoça conta para a bebida da mesma refeição.

    private val ADOCANTES_A_PARTE = setOf("acucar", "mel", "melado", "rapadura")
    private val SUCOS = setOf("suco", "limonada", "laranjada")
    private val PO_OU_GRAO = setOf("po", "grao", "graos")

    private fun ehAdocanteAParte(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        return w.firstOrNull() in ADOCANTES_A_PARTE && !temZero(w) && !semAcucar(w)
    }

    /** Café ou chá que ainda não conta como adoçado e pode levar o açúcar lançado à parte. */
    private fun cafeOuChaPuro(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        return w.any { it in CAFE_E_CHA } && !comidaComNomeDeBebida(w) && !chaPronto(w) && !chaDoRotulo(a, w) &&
            !ehCafeOuChaAdocado(a) && !ehAdocanteAParte(a) &&
            !(w.any { it in PO_OU_GRAO } && w.none { it in COM_LEITE })
    }

    /** Suco, limonada ou chá pronto que, sozinho, não conta como bebida com açúcar. */
    private fun sucoPuro(a: Alimento): Boolean {
        val w = Busca.palavras(a.nome)
        return (w.any { it in SUCOS } || chaPronto(w)) && "tomate" !in w && !comidaComNomeDeBebida(w) &&
            (!temZero(w) || semAcucar(w)) && !ehAdocanteAParte(a) && !bebidaComAcucar(a)
    }

    /**
     * O que o açúcar lançado à parte adoçou numa refeição: as xícaras, os itens de açúcar e os
     * gramas que foram para elas, e os sucos.
     */
    private class AcucarAParte(
        val xicaras: List<Registro>,
        val adocantes: List<Registro>,
        val gramas: Double,
        val sucos: List<Registro>,
    )

    /**
     * O açúcar vai para o café ou o chá antes do suco (é neles que costuma ir), a não ser que o
     * nome dele diga o suco; o mel e o melado sem a bebida no nome só contam no chá, porque no
     * café da manhã costumam ser do pão. Um toque no dia corrige quando não for.
     */
    private fun acucarAParte(refeicao: List<Registro>): AcucarAParte {
        val puros = refeicao.filter { cafeOuChaPuro(it.alimento) }
        var noCafeOuCha = false
        var soNoCha = false
        var noSuco = false
        var gramas = 0.0
        val adocantes = mutableListOf<Registro>()
        refeicao.filter { ehAdocanteAParte(it.alimento) }.forEach { r ->
            val w = Busca.palavras(r.alimento.nome)
            val melSemBebida = w.first() != "acucar" && w.none { it in CAFE_E_CHA }
            val temDestino = puros.any { p -> !melSemBebida || Busca.palavras(p.alimento.nome).any { it in CHA } }
            when {
                w.any { it in SUCOS } -> noSuco = true
                temDestino -> {
                    if (melSemBebida) soNoCha = true else noCafeOuCha = true
                    gramas += acucarDoAdocante100(r.alimento) * r.gramas / 100
                    adocantes += r
                }
                !melSemBebida && w.none { it in CAFE_E_CHA } -> noSuco = true
            }
        }
        val xicaras = when {
            noCafeOuCha -> puros
            soNoCha -> puros.filter { p -> Busca.palavras(p.alimento.nome).any { it in CHA } }
            else -> emptyList()
        }
        val sucos = if (noSuco) refeicao.filter { sucoPuro(it.alimento) } else emptyList()
        return AcucarAParte(xicaras, adocantes, gramas, sucos)
    }

    /**
     * O dia pelo diário. Sem nada lançado (na água, sem copo nem comida), sem dado; o cigarro, o
     * beliscar e o comer depois do jantar o diário não vê. Em [reduzir], nos tetos por dia, o que
     * passa do teto é deslize; nos tetos por semana, o dia com o hábito já é marcado, e a semana
     * diz se passou. Na água e na proteína, o deslize é o dia abaixo da meta. Com a resposta de
     * saúde ([seguro]), o teto da cafeína é menor.
     */
    fun estadoPeloDiario(
        habito: Habito,
        registrosDoDia: List<Registro>,
        reduzir: Boolean = false,
        aguaMl: Int = 0,
        metaAguaMl: Int = 0,
        protMinima: Double = 0.0,
        seguro: Boolean = false,
    ): EstadoDia {
        if (soPorToque(habito)) return EstadoDia.SEM_DADO
        if (registrosDoDia.isEmpty() && (habito != Habito.AGUA || aguaMl <= 0)) return EstadoDia.SEM_DADO
        val aParte = registrosDoDia.groupBy { it.refeicao }.values.map { acucarAParte(it) }
        val xicarasAdocadas = aParte.flatMap { it.xicaras }
        val sucosAdocados = aParte.flatMap { it.sucos }
        // O açúcar que já contou nas xícaras não conta de novo como item ("Açúcar do café").
        val nasXicaras = aParte.flatMap { it.adocantes }
        // O suco adoçado à parte é bebida com açúcar e deixa de ser suco 100%.
        fun bebidas() = registrosDoDia.filter { bebidaComAcucar(it.alimento) && !ehAdocanteAParte(it.alimento) } +
            sucosAdocados
        fun sucos100() = registrosDoDia.filter { ehSuco100(it.alimento) && it !in sucosAdocados }
        val deslize = when {
            habito == Habito.AGUA -> aguaMl < metaAguaMl + registrosDoDia.aguaExtraMl()
            // Meio grama de folga, para o arredondamento do Resumo não virar deslize.
            habito == Habito.PROTEINA -> registrosDoDia.sumOf { it.prot } < protMinima - 0.5
            reduzir && habito == Habito.BEBIDA_ACUCAR -> bebidas().sumOf { it.gramas } > TETO_BEBIDA_REDUZIR_ML
            reduzir && habito == Habito.SUCO_100 -> sucos100().sumOf { it.gramas } > TETO_SUCO_ML
            reduzir && habito == Habito.CAFE_CHA_ADOCADO -> registrosDoDia.any {
                ehCafeOuChaAdocado(it.alimento) && it !in nasXicaras &&
                    acucarDaXicara(it.alimento, it.gramas) > TETO_ACUCAR_XICARA_G
            } || aParte.any { it.gramas > TETO_ACUCAR_XICARA_G * it.xicaras.size }
            reduzir && habito == Habito.ENERGETICO_CAFEINA ->
                registrosDoDia.sumOf { cafeinaMg(it.alimento, it.gramas) } >
                    if (seguro) TETO_CAFEINA_SEGURO_MG else TETO_CAFEINA_MG
            habito == Habito.BEBIDA_ACUCAR ->
                registrosDoDia.any { temOHabito(habito, it.alimento, it.gramas) } || sucosAdocados.isNotEmpty()
            habito == Habito.CAFE_CHA_ADOCADO ->
                registrosDoDia.any { temOHabito(habito, it.alimento, it.gramas) } || xicarasAdocadas.isNotEmpty()
            habito == Habito.SUCO_100 -> sucos100().isNotEmpty()
            else -> registrosDoDia.any { temOHabito(habito, it.alimento, it.gramas) }
        }
        return if (deslize) EstadoDia.DESLIZE else EstadoDia.NA_META
    }

    // --- Semanas e progresso ---

    /** Como as semanas do hábito são contadas, pela escolha da montagem. */
    fun regra(h: Habito, e: Escolha?): Regra = when {
        h.grupo == GrupoHabito.CONSTRUIR -> Regra(TipoRegra.CINCO_DIAS_NA_META)
        e != Escolha.REDUZIR -> Regra(TipoRegra.NENHUM_DIA)
        else -> when (h) {
            Habito.BEBIDA_ACUCAR, Habito.CAFE_CHA_ADOCADO, Habito.SUCO_100, Habito.ENERGETICO_CAFEINA ->
                Regra(TipoRegra.CINCO_DIAS_NA_META)
            Habito.EMBUTIDOS, Habito.FRITURA -> Regra(TipoRegra.DIAS_NA_SEMANA, 1.0)
            Habito.ULTRAPROCESSADOS, Habito.DELIVERY, Habito.BELISCAR, Habito.DEPOIS_JANTAR ->
                Regra(TipoRegra.DIAS_NA_SEMANA, 2.0)
            Habito.DOCES, Habito.REFRI_ZERO -> Regra(TipoRegra.DIAS_NA_SEMANA, 3.0)
            Habito.ALCOOL -> Regra(TipoRegra.TOTAL_NA_SEMANA, 2.0)
            Habito.CARNE_VERMELHA -> Regra(TipoRegra.TOTAL_NA_SEMANA, 500.0)
            Habito.CIGARRO, Habito.AGUA, Habito.PROTEINA -> Regra(TipoRegra.NENHUM_DIA)
        }
    }

    /**
     * Semana boa: 5 dias ou mais com dado e dentro da regra. A ruim zera as seguidas mesmo com
     * poucos dias, quando já não dá para ser boa (2 deslizes, o teto da semana estourado, 3 dias
     * fora da meta). Sem dado, não conta nem quebra. A semana em curso ainda não conta.
     */
    fun avaliarSemana(
        dias: List<DiaDaEtapa>,
        completa: Boolean,
        regra: Regra = Regra(TipoRegra.NENHUM_DIA),
    ): EstadoSemana {
        if (!completa) return EstadoSemana.EM_CURSO
        val comDado = dias.count { it.estado != EstadoDia.SEM_DADO }
        val deslizes = dias.count { it.estado == EstadoDia.DESLIZE }
        val naMeta = dias.count { it.estado == EstadoDia.NA_META }
        val ruim = when (regra.tipo) {
            // Os deslizes vêm antes dos dias lançados: 2 já passam do perdão, seja qual for o
            // resto da semana (DECISOES.md, "Jornada de hábitos").
            TipoRegra.NENHUM_DIA -> deslizes > DESLIZES_PERDOADOS
            // Só quando já não dá para ser boa (3 dias fora): registrar mais um dia bom nunca piora.
            TipoRegra.CINCO_DIAS_NA_META -> deslizes > 7 - DIAS_COM_DADO_NA_SEMANA
            TipoRegra.DIAS_NA_SEMANA -> deslizes > regra.maximo
            TipoRegra.TOTAL_NA_SEMANA -> dias.sumOf { it.quantidade } > regra.maximo + 0.05
        }
        val suficiente = if (regra.tipo == TipoRegra.CINCO_DIAS_NA_META) naMeta else comDado
        return when {
            ruim -> EstadoSemana.RUIM
            suficiente < DIAS_COM_DADO_NA_SEMANA -> EstadoSemana.SEM_DADO
            else -> EstadoSemana.BOA
        }
    }

    private fun porcaoPadrao(h: Habito) = when (h) {
        Habito.ALCOOL -> 1.0
        Habito.CARNE_VERMELHA -> 100.0
        else -> 0.0
    }

    private fun diaDaEtapa(
        habito: Habito,
        d: LocalDate,
        hoje: LocalDate,
        porDia: Map<String, List<Registro>>,
        toques: Map<String, EstadoDia>,
        reduzir: Boolean,
        m: MedidasDoDia,
        seguro: Boolean,
    ): DiaDaEtapa {
        val s = d.toString()
        val futuro = d.isAfter(hoje)
        val registros = if (futuro) emptyList() else porDia[s].orEmpty()
        val diario = if (futuro) {
            EstadoDia.SEM_DADO
        } else {
            estadoPeloDiario(
                habito, registros, reduzir, m.aguaMl[s] ?: 0, m.metaAguaDoDia[s] ?: m.metaAguaMl,
                m.protMinima[s] ?: m.protMinimaPadrao, seguro,
            )
        }
        val toque = if (futuro) null else toques[s]?.takeIf { it != EstadoDia.SEM_DADO }
        val quantidade = quantidadeDoDia(habito, registros)
        // A água e a proteína de hoje ainda dá tempo de bater.
        val emCurso = habito.grupo == GrupoHabito.CONSTRUIR && d == hoje && toque == null && diario == EstadoDia.DESLIZE
        return DiaDaEtapa(
            s, toque ?: diario, diario, toque != null, futuro,
            when (toque) {
                EstadoDia.NA_META -> 0.0
                // Marcado à mão sem nada no diário, conta uma porção comum.
                EstadoDia.DESLIZE -> maxOf(quantidade, porcaoPadrao(habito))
                else -> quantidade
            },
            emCurso,
        )
    }

    /**
     * Reconta a etapa do zero a cada leitura: dá para lançar comida em dia passado, então
     * nada de contador gravado. Semanas de 7 dias a partir do início; só as completas contam;
     * semana ruim zera as seguidas e semana sem dado só espera; 2 boas seguidas vencem, um dia
     * depois do fim da 2ª, para ainda dar para corrigir o último dia dela.
     * No modo seguro não há contagem: a pessoa passa de etapa quando quiser.
     * [registros]: os do início da etapa até hoje; [toques]: dia (yyyy-MM-dd) e o estado tocado;
     * [reduzir]: a etapa está em Reduzir (emReduzir), e o dia na meta é o que fica dentro do teto;
     * [medidas]: a água e as metas, para as etapas de água e proteína.
     */
    fun progresso(
        habito: Habito,
        inicio: String,
        hoje: String,
        registros: List<Registro>,
        toques: Map<String, EstadoDia>,
        seguro: Boolean,
        reduzir: Boolean = false,
        medidas: MedidasDoDia = MedidasDoDia(),
    ): ProgressoEtapa {
        val ini = LocalDate.parse(inicio)
        // Relógio do celular antes do início: fica no primeiro dia, sem semana negativa.
        val h = maxOf(LocalDate.parse(hoje), ini)
        val porDia = registros.groupBy { it.dia }
        val regra = regra(habito, if (reduzir) Escolha.REDUZIR else Escolha.ELIMINAR)

        fun dia(d: LocalDate) = diaDaEtapa(habito, d, h, porDia, toques, reduzir, medidas, seguro)

        val indiceAtual = (ChronoUnit.DAYS.between(ini, h) / 7).toInt()

        fun semana(k: Int): SemanaDaEtapa {
            val dias = (0 until 7).map { dia(ini.plusDays(7L * k + it)) }
            return SemanaDaEtapa(
                numero = k + 1,
                dias = dias,
                estado = avaliarSemana(dias, completa = k < indiceAtual, regra = regra),
                diasComDado = dias.count { it.estado != EstadoDia.SEM_DADO },
                deslizes = dias.count { it.estado == EstadoDia.DESLIZE },
            )
        }

        val completas = (0 until indiceAtual).map { semana(it) }
        var seguidas = 0
        var vencidaEm: String? = null
        var venceAmanha = false
        if (!seguro) {
            for (s in completas) {
                when (s.estado) {
                    EstadoSemana.BOA -> seguidas++
                    EstadoSemana.RUIM -> seguidas = 0
                    else -> {}
                }
                if (seguidas >= SEMANAS_PARA_VENCER) {
                    val ultimo = s.dias.last().dia
                    if (h.isAfter(LocalDate.parse(ultimo).plusDays(1))) vencidaEm = ultimo else venceAmanha = true
                    break
                }
            }
        }
        return ProgressoEtapa(
            habito, semana(indiceAtual), completas.lastOrNull(), seguidas, vencidaEm, dia(h), reduzir, regra,
            venceAmanha,
        )
    }

    // --- Montagem ---

    /** Os botões de cada hábito, na ordem da tela. */
    fun opcoes(h: Habito, seguro: Boolean): List<Escolha> = when (h.grupo) {
        GrupoHabito.OBRIGATORIO ->
            if (seguro) listOf(Escolha.ELIMINAR, Escolha.REDUZIR, Escolha.JA_NAO_FACO)
            else listOf(Escolha.ELIMINAR, Escolha.JA_NAO_FACO)
        GrupoHabito.CIGARRO -> listOf(Escolha.ELIMINAR, Escolha.NAO_E_MEU_CASO)
        // No modo seguro não há etapa de água nem de proteína (DECISOES.md, "Jornada de hábitos").
        GrupoHabito.CONSTRUIR -> if (seguro) emptyList() else listOf(Escolha.INCLUIR, Escolha.NAO_E_MEU_CASO)
        GrupoHabito.REDUZIR -> listOf(Escolha.ELIMINAR, Escolha.REDUZIR, Escolha.NAO_E_MEU_CASO)
    }

    /**
     * Já marcada ao abrir: o obrigatório em Eliminar, com cadeado. No modo seguro, sem cadeado, a
     * bebida com açúcar e os embutidos começam em Reduzir, e o álcool em Eliminar. O de reduzir
     * começa em "Não é meu caso"; o cigarro sem nada, até a pessoa responder.
     */
    fun escolhaInicial(h: Habito, seguro: Boolean): Escolha? = when (h.grupo) {
        // O álcool fica em Eliminar também no modo seguro, o mais seguro para quem respondeu sim: na
        // gravidez e em doença do fígado o indicado é álcool zero, e com insulina ou remédio que pode
        // baixar demais o açúcar ele pode dar hipoglicemia horas depois (ADA, 2025). DECISOES.md,
        // "Jornada de hábitos".
        GrupoHabito.OBRIGATORIO -> if (seguro && h != Habito.ALCOOL) Escolha.REDUZIR else Escolha.ELIMINAR
        GrupoHabito.CIGARRO -> null
        GrupoHabito.CONSTRUIR -> if (seguro) null else Escolha.INCLUIR
        GrupoHabito.REDUZIR -> Escolha.NAO_E_MEU_CASO
    }

    fun escolhasIniciais(seguro: Boolean): Map<Habito, Escolha> =
        Habito.entries.mapNotNull { h -> escolhaInicial(h, seguro)?.let { h to it } }.toMap()

    /** Texto do botão. */
    fun rotulo(h: Habito, e: Escolha, seguro: Boolean): String = when {
        h.grupo == GrupoHabito.CIGARRO && e == Escolha.ELIMINAR -> "Vou parar"
        h.grupo == GrupoHabito.OBRIGATORIO && e == Escolha.ELIMINAR && !seguro -> "Vou eliminar"
        e == Escolha.ELIMINAR -> "Eliminar"
        e == Escolha.REDUZIR -> "Reduzir"
        e == Escolha.JA_NAO_FACO -> "Já não faço"
        e == Escolha.INCLUIR -> "Incluir"
        else -> "Não é meu caso"
    }

    /**
     * A resposta de saúde mudou: os obrigatórios voltam à marcação inicial do modo novo, a de
     * [escolhaInicial] (no seguro, a bebida com açúcar e os embutidos em Reduzir, e o álcool em
     * Eliminar). "Já não faço" fica.
     */
    fun aoMudarSaude(escolhas: Map<Habito, Escolha>, seguro: Boolean): Map<Habito, Escolha> =
        escolhas.toMutableMap().apply {
            Habito.entries.filter { it.grupo == GrupoHabito.OBRIGATORIO }.forEach { h ->
                if (this[h] != Escolha.JA_NAO_FACO) this[h] = escolhaInicial(h, seguro)!!
            }
            // Fora do modo seguro, água e proteína aparecem marcadas; a escolha já feita fica.
            if (!seguro) Habito.entries.filter { it.grupo == GrupoHabito.CONSTRUIR }.forEach { h ->
                if (this[h] == null) this[h] = Escolha.INCLUIR
            }
        }

    /**
     * Tira o que o modo não aceita (Reduzir num obrigatório fora do modo seguro) e completa o que
     * falta. A recusa da água e da proteína fica também no modo seguro, para não voltar marcada.
     */
    fun escolhasValidas(escolhas: Map<Habito, Escolha>, seguro: Boolean): Map<Habito, Escolha> =
        Habito.entries.mapNotNull { h ->
            val e = escolhas[h]?.takeIf {
                it in opcoes(h, seguro) || (h.grupo == GrupoHabito.CONSTRUIR && it == Escolha.NAO_E_MEU_CASO)
            } ?: escolhaInicial(h, seguro)
            e?.let { h to it }
        }.toMap()

    /** O que falta para começar; null quando está tudo respondido. */
    fun faltaResponder(saude: Boolean?, escolhas: Map<Habito, Escolha>): String? {
        val semSaude = saude == null
        val semCigarro = escolhas[Habito.CIGARRO] == null
        return when {
            semSaude && semCigarro -> "Responda à pergunta de saúde e à do cigarro para começar."
            semSaude -> "Responda à pergunta de saúde para começar."
            semCigarro -> "Responda à pergunta do cigarro para começar."
            else -> null
        }
    }

    /** O hábito vira etapa. */
    fun temEtapa(h: Habito, e: Escolha?, seguro: Boolean): Boolean = when (h.grupo) {
        GrupoHabito.OBRIGATORIO, GrupoHabito.REDUZIR -> e == Escolha.ELIMINAR || e == Escolha.REDUZIR
        GrupoHabito.CIGARRO -> e == Escolha.ELIMINAR
        // Quem montou antes de a água e a proteína existirem não respondeu: elas entram.
        GrupoHabito.CONSTRUIR -> !seguro && e != Escolha.NAO_E_MEU_CASO
    }

    /**
     * A ordem das etapas: bebida com açúcar, embutidos, álcool, cigarro, água, proteína e os
     * hábitos a reduzir, na ordem da montagem (a ordem da enum).
     */
    fun plano(s: JornadaSalva): List<Habito> = Habito.entries.filter { temEtapa(it, s.escolhas[it], s.seguro) }

    /** As etapas ainda não vencidas, na ordem. */
    fun pendentes(s: JornadaSalva): List<Habito> = plano(s).filterNot { jaVencida(s, it) }

    /** A etapa que "Começar a próxima" começa; null quando não sobra nenhuma. */
    fun proximaEtapa(s: JornadaSalva): Habito? =
        pendentes(s).firstOrNull { it != s.etapa || s.inicioEtapa == null }

    /** O "M" de "Etapa N de M". */
    fun totalDeEtapas(s: JornadaSalva): Int = (plano(s) + s.vencidas.map { it.habito }).distinct().size

    /**
     * Montar de novo com a mesma etapa em curso e a mesma resposta de saúde guarda o início dela
     * e os toques. Mudou a resposta de saúde, a etapa recomeça: as semanas do modo seguro não
     * foram contadas, e a meta delas era outra.
     */
    fun continuaAEtapa(atual: JornadaSalva, etapa: Habito?, seguro: Boolean = atual.seguro): Boolean =
        atual.montada && etapa != null && atual.etapa == etapa && atual.inicioEtapa != null && atual.seguro == seguro

    /** A etapa já foi vencida uma vez: ela não volta a contar e fica nos mantidos. */
    fun jaVencida(s: JornadaSalva, etapa: Habito?): Boolean = etapa != null && s.vencidas.any { it.habito == etapa }

    /**
     * Grava a montagem. Montar de novo com a mesma etapa em curso guarda o início dela e os toques;
     * a espera de "Começar a próxima" também fica; etapa vencida nunca volta a contar. Sem etapa em
     * curso (ou com ela fora das escolhas), começa hoje a primeira pendente.
     */
    fun montar(
        atual: JornadaSalva,
        seguro: Boolean,
        escolhas: Map<Habito, Escolha>,
        outros: List<OutroHabito>,
        hoje: String,
    ): JornadaSalva {
        val validas = escolhasValidas(escolhas, seguro)
        val base = atual.copy(
            ligada = true,
            montada = true,
            seguro = seguro,
            escolhas = validas,
            // A tela já barra, e a regra também: refeição, grupo, sal e água nunca entram como eliminar.
            outros = outros.filterNot { it.escolha == Escolha.ELIMINAR && bloqueioDeEliminar(it.nome) != null }
                .take(MAX_OUTROS),
        )
        val etapa = atual.etapa
        // Já venceu e ainda não tocou em "Começar a próxima": continua esperando.
        if (etapa != null && atual.aguardando && jaVencida(atual, etapa)) return base
        if (etapa != null && continuaAEtapa(atual, etapa, seguro) && temEtapa(etapa, validas[etapa], seguro) &&
            !jaVencida(atual, etapa)
        ) {
            return base.copy(aguardando = false)
        }
        // A resposta de saúde mudou: a mesma etapa recomeça hoje, com a meta nova e sem os toques da antiga.
        if (etapa != null && atual.montada && atual.inicioEtapa != null && atual.seguro != seguro &&
            temEtapa(etapa, validas[etapa], seguro) && !jaVencida(atual, etapa)
        ) {
            return base.copy(inicioEtapa = hoje, aguardando = false, toques = atual.toques.filterNot { it.habito == etapa })
        }
        val nova = pendentes(base).firstOrNull()
        return base.copy(
            etapa = nova,
            inicioEtapa = nova?.let { hoje },
            aguardando = false,
            // A resposta de saúde mudou e a etapa recomeça com outra meta: os toques dela saem.
            toques = if (etapa != null && atual.seguro != seguro) {
                atual.toques.filterNot { it.habito == etapa }
            } else {
                atual.toques
            },
        )
    }

    /** "Começar a próxima": a primeira pendente começa hoje; sem nenhuma, fica sem etapa. */
    fun comProximaEtapa(atual: JornadaSalva, hoje: String): JornadaSalva {
        val emCurso = atual.etapa != null && atual.inicioEtapa != null && !atual.aguardando
        if (!atual.montada || emCurso) return atual
        val nova = proximaEtapa(atual)
        return atual.copy(etapa = nova, inicioEtapa = nova?.let { hoje }, aguardando = false)
    }

    /** Toque num dia; null (ou sem dado) apaga a correção e volta ao que o diário diz. */
    fun comToque(atual: JornadaSalva, dia: String, habito: Habito, estado: EstadoDia?): JornadaSalva {
        val resto = atual.toques.filterNot { it.dia == dia && it.habito == habito }
        val novo = estado?.takeIf { it != EstadoDia.SEM_DADO }?.let { Toque(dia, habito, it) }
        return atual.copy(toques = if (novo == null) resto else resto + novo)
    }

    /** Grava a vitória uma vez só: um deslize lançado depois não apaga o que foi conquistado. */
    fun comVitoria(atual: JornadaSalva, habito: Habito, dia: String): JornadaSalva {
        if (atual.etapa != habito) return atual
        val vencidas = if (atual.vencidas.any { it.habito == habito }) {
            atual.vencidas
        } else {
            atual.vencidas + Vencida(habito, dia, atual.escolhas[habito])
        }
        return atual.copy(vencidas = vencidas, aguardando = true)
    }

    fun toquesDo(s: JornadaSalva, habito: Habito): Map<String, EstadoDia> =
        s.toques.filter { it.habito == habito }.associate { it.dia to it.estado }

    /** A etapa em curso está em Reduzir (só no modo seguro): a meta do dia é o teto, não o zero. */
    fun emReduzir(s: JornadaSalva): Boolean = s.etapa != null && s.escolhas[s.etapa] == Escolha.REDUZIR

    fun momento(s: JornadaSalva): MomentoDaJornada = when {
        !s.montada -> MomentoDaJornada.MONTAR
        s.etapa == null || s.inicioEtapa == null -> MomentoDaJornada.SEM_ETAPA
        s.aguardando -> MomentoDaJornada.VENCIDA
        else -> MomentoDaJornada.EM_CURSO
    }

    /** O número da etapa em curso: as vencidas antes dela mais um. */
    fun numeroDaEtapa(s: JornadaSalva): Int = s.vencidas.count { it.habito != s.etapa } + 1

    /** A ordem em que as etapas acontecem, a mesma do "Etapa N de M": as vencidas, a em curso e as que faltam. */
    fun ordemDasEtapas(s: JornadaSalva): List<Habito> =
        (s.vencidas.map { it.habito } + listOfNotNull(s.etapa) + pendentes(s)).distinct()

    /**
     * Os "Já não faço" e os vencidos, na ordem da lista, e a bebida com açúcar mesmo esperando a
     * vez. No modo seguro, a água e a proteína não são cobradas (há quem precise limitar as duas);
     * a vitória fica gravada.
     */
    fun mantidos(s: JornadaSalva): List<Habito> = Habito.entries.filter { h ->
        if (s.seguro && h.grupo == GrupoHabito.CONSTRUIR) return@filter false
        s.escolhas[h] == Escolha.JA_NAO_FACO || s.vencidas.any { it.habito == h } || bebidaNaEspera(s, h)
    }

    // A bebida com açúcar que ainda espera a vez não fica sem conferência.
    private fun bebidaNaEspera(s: JornadaSalva, h: Habito) = h == Habito.BEBIDA_ACUCAR && s.montada &&
        s.etapa != h && temEtapa(h, s.escolhas[h], s.seguro)

    /**
     * Os mantidos nos últimos 7 dias: vencido ou "Já não faço" continua sendo conferido pelo diário
     * (ou pelo toque). Na água e na proteína, o dia de hoje abaixo da meta ainda não conta.
     * "Não é meu caso" depois da vitória não deixa a regra mais dura: vale a escolha com que o
     * hábito foi vencido.
     */
    fun conferirMantidos(
        s: JornadaSalva,
        hoje: String,
        registros: List<Registro>,
        medidas: MedidasDoDia = MedidasDoDia(),
    ): List<Conferencia> {
        val h = LocalDate.parse(hoje)
        val porDia = registros.groupBy { it.dia }
        return mantidos(s).map { habito ->
            val marcada = s.escolhas[habito]
            // As vitórias gravadas sem a escolha eram de quem reduzia, nos hábitos de reduzir.
            val escolha = if (marcada == Escolha.NAO_E_MEU_CASO) {
                s.vencidas.firstOrNull { it.habito == habito }?.escolha
                    ?: Escolha.REDUZIR.takeIf { habito.grupo == GrupoHabito.REDUZIR }
            } else {
                marcada
            }
            val reduzir = escolha == Escolha.REDUZIR
            val toques = toquesDo(s, habito)
            val dias = (6 downTo 0).map {
                diaDaEtapa(habito, h.minusDays(it.toLong()), h, porDia, toques, reduzir, medidas, s.seguro)
            }
            Conferencia(habito, regra(habito, escolha), reduzir, dias)
        }
    }

    private fun simbolo(c: Conferencia) = when {
        c.comDado == 0 && c.dias.any { it.emCurso } -> "⏳"
        c.comDado == 0 -> "⚪"
        c.atencao -> "🔸"
        else -> "✅"
    }

    /** Todos os mantidos numa linha só: "Mantidos: 🔸 Bebida com açúcar (2 dias) · ✅ Bebida alcoólica". */
    fun linhaDosMantidos(lista: List<Conferencia>): String = "Mantidos: " + lista.joinToString(" · ") { c ->
        val quanto = when {
            !c.atencao || c.comDado == 0 -> null
            c.regra.tipo == TipoRegra.TOTAL_NA_SEMANA -> quantidade(c.habito, c.total)
            c.habito.grupo == GrupoHabito.CONSTRUIR -> "${c.naMeta} de ${dias(c.comDado)}"
            else -> dias(c.comOHabito)
        }
        "${simbolo(c)} ${c.habito.titulo}" + (quanto?.let { " ($it)" } ?: "")
    }

    /** Um mantido no quadro dos 7 dias: "✅ Bebida com açúcar: nenhum dia". */
    fun textoConferencia(c: Conferencia): String {
        val texto = when {
            c.comDado == 0 && c.dias.any { it.emCurso } -> "hoje ainda dá tempo"
            c.comDado == 0 -> if (soPorToque(c.habito)) "sem resposta, toque para marcar" else "nada lançado"
            c.regra.tipo == TipoRegra.CINCO_DIAS_NA_META && c.habito.grupo == GrupoHabito.CONSTRUIR ->
                "${c.naMeta} de ${dias(c.comDado)} na meta"
            c.regra.tipo == TipoRegra.CINCO_DIAS_NA_META -> "${dias(c.comOHabito)} acima do teto"
            c.regra.tipo == TipoRegra.DIAS_NA_SEMANA -> "${dias(c.comOHabito)}, o teto é ${numero(c.regra.maximo)}"
            c.regra.tipo == TipoRegra.TOTAL_NA_SEMANA ->
                "${quantidade(c.habito, c.total)}, o teto é ${quantidade(c.habito, c.regra.maximo)}"
            c.comOHabito == 0 -> "nenhum dia"
            else -> dias(c.comOHabito)
        }
        return "${simbolo(c)} ${c.habito.titulo}: $texto"
    }

    private fun dias(n: Int) = if (n == 1) "1 dia" else "$n dias"

    // Uma casa, com vírgula, e sem ",0" (pt-BR).
    private fun numero(v: Double): String {
        val t = (v * 10).roundToInt()
        return if (t % 10 == 0) "${t / 10}" else "${t / 10},${t % 10}"
    }

    private fun quantidade(h: Habito, v: Double): String = when {
        h == Habito.CARNE_VERMELHA -> "${v.roundToInt()} g"
        v > 1.0001 -> "${numero(v)} doses"
        else -> "${numero(v)} dose"
    }

    /** O que o pedido de Sugerir refeição manda evitar: o eliminado (e o "Já não faço"), com a jornada ligada. */
    fun evitarNaSugestao(s: JornadaSalva): List<String> {
        if (!s.ligada || !s.montada) return emptyList()
        val habitos = Habito.entries.filter { h ->
            val e = s.escolhas[h]
            h.paraIa != null && (e == Escolha.ELIMINAR || e == Escolha.JA_NAO_FACO)
        }.mapNotNull { it.paraIa }
        return habitos + s.outros.filter { it.escolha == Escolha.ELIMINAR }.map { it.nome }
    }

    /**
     * Se a comida saiu da rotina com a jornada ligada: um hábito dela em Eliminar ou em "Já não
     * faço", ou um "Outro hábito" em eliminar, pelo nome do alimento.
     */
    fun saiuDaRotina(s: JornadaSalva, a: Alimento): Boolean {
        if (!s.ligada || !s.montada) return false
        val porHabito = Habito.entries.any { h ->
            val e = s.escolhas[h]
            h.paraIa != null && (e == Escolha.ELIMINAR || e == Escolha.JA_NAO_FACO) && temOHabito(h, a, 100.0)
        }
        if (porHabito) return true
        return s.outros.filter { it.escolha == Escolha.ELIMINAR }.any { outro ->
            Busca.atendePor(a, Busca.palavras(outro.nome).filter { it !in PALAVRAS_SOLTAS })
        }
    }

    // --- Outro hábito ---

    private val PALAVRAS_SOLTAS = setOf(
        "o", "a", "os", "as", "de", "da", "do", "das", "dos", "com", "sem", "e", "no", "na", "nos", "nas", "em",
        "comer", "pular", "tomar", "beber", "fazer", "meu", "minha", "todo", "toda", "todos", "todas",
        // Jeitos comuns de escrever o corte: "cortar o pão", "parar de comer arroz", "nada de pão".
        "nao", "nada", "zero", "cortar", "tirar", "parar", "deixar", "evitar", "ficar", "usar", "colocar", "por",
        "qualquer", "tipo", "tipos", "geral", "inteiro", "inteira", "dia", "dias", "derivados",
    )
    private val REFEICOES = listOf(
        listOf("cafe", "manha"), listOf("almoco"), listOf("jantar"), listOf("janta"), listOf("lanche"),
        listOf("lanches"), listOf("lanche", "tarde"), listOf("lanche", "manha"), listOf("ceia"), listOf("refeicao"),
        listOf("refeicoes"), listOf("desjejum"), listOf("cafe", "tarde"),
    )
    private val GRUPOS = setOf(
        "arroz", "feijao", "pao", "paes", "fruta", "frutas", "leite", "laticinios", "oleo", "oleos", "carboidrato",
        "carboidratos", "gordura", "gorduras", "gluten", "lactose",
    )
    private val AGUA_PURA = setOf("mineral", "filtrada", "gas", "potavel", "torneira", "gelada", "pura")

    /**
     * Por que o nome não entra como eliminar; null quando pode. Sem as palavras soltas, só grupos
     * valem como o grupo ("pão" e "arroz e feijão" sim, "pão de queijo" não), e o sal e a água
     * como primeira palavra.
     */
    fun bloqueioDeEliminar(nome: String): Bloqueio? {
        val w = Busca.palavras(nome).filter { it !in PALAVRAS_SOLTAS }
        if (w.isEmpty()) return null
        return when {
            w in REFEICOES -> Bloqueio.REFEICAO
            w.all { it in GRUPOS } -> Bloqueio.GRUPO
            w[0] == "sal" || w[0] == "sodio" -> Bloqueio.SAL
            w[0] == "agua" && (w.size == 1 || w[1] in AGUA_PURA) -> Bloqueio.AGUA
            else -> null
        }
    }

    // --- Onde quer chegar ---

    /**
     * A primeira parada de quem quer emagrecer com o peso meta longe (mais de 10% abaixo do
     * peso de hoje): perder de 5% a 10% (AHA/ACC/TOS, 2013). Devolve os pesos com 5% e com
     * 10% a menos; null quando não se aplica.
     */
    fun primeiraParada(pesoKg: Double, pesoMetaKg: Double, objetivo: Objetivo): Pair<Double, Double>? {
        if (objetivo != Objetivo.PERDER || pesoKg <= 0 || pesoMetaKg <= 0) return null
        if (pesoMetaKg >= pesoKg * 0.90) return null
        return pesoKg * 0.95 to pesoKg * 0.90
    }

    /**
     * A linha da primeira parada na montagem; null quando ela não aparece. No modo seguro, no lugar
     * dela, a meta de peso fica com o médico. [kg] escreve o peso como a tela (uma casa).
     */
    fun textoPrimeiraParada(
        pesoKg: Double,
        pesoMetaKg: Double,
        objetivo: Objetivo,
        seguro: Boolean,
        kg: (Double) -> String,
    ): String? {
        val (com5, com10) = primeiraParada(pesoKg, pesoMetaKg, objetivo) ?: return null
        if (seguro) return TEXTO_PRIMEIRA_PARADA_SEGURO
        return "📍 Primeira parada: perder de 5% a 10% do peso de hoje, chegando entre ${kg(com10)} e " +
            "${kg(com5)} kg. Ela já traz boa parte do benefício para a saúde (diretriz AHA/ACC/TOS, 2013)."
    }

    fun imc(pesoKg: Double, alturaCm: Double): Double? =
        if (pesoKg > 0 && alturaCm > 0) pesoKg / ((alturaCm / 100) * (alturaCm / 100)) else null

    /** IMC 18,5 (OMS); a partir dos 60 anos, 22 (Lipschitz, a régua do SISVAN). */
    fun imcMinimo(idade: Int): Double = if (idade >= 60) 22.0 else 18.5

    /** Aviso leve, sem travar nada, quando o peso meta dá IMC abaixo do mínimo saudável. */
    fun avisoImc(pesoMetaKg: Double, alturaCm: Double, idade: Int): AvisoImc? {
        val valor = imc(pesoMetaKg, alturaCm) ?: return null
        val minimo = imcMinimo(idade)
        if (valor >= minimo) return null
        val m = alturaCm / 100
        // A tela mostra uma casa: o IMC vai para baixo e o peso mínimo para cima, para nunca
        // aparecer "18,5, abaixo de 18,5" nem um peso mínimo que ainda daria o aviso.
        return AvisoImc(floor(valor * 10) / 10, minimo, ceil(minimo * m * m * 10) / 10)
    }

    // --- Textos do cartão e da montagem ---

    // Como o dia sem e com o hábito aparece; na água e na proteína, na meta ou abaixo dela.
    private fun rotulosDoDia(h: Habito): Pair<String, String> = when (h) {
        Habito.BEBIDA_ACUCAR -> "sem bebida com açúcar" to "teve bebida com açúcar"
        Habito.EMBUTIDOS -> "sem embutido" to "teve embutido"
        Habito.ALCOOL -> "sem álcool" to "teve álcool"
        Habito.CIGARRO -> "não fumou" to "fumou"
        Habito.AGUA -> "bateu a meta de água" to "abaixo da meta de água"
        Habito.PROTEINA -> "bateu a meta de proteína" to "abaixo da meta de proteína"
        Habito.CAFE_CHA_ADOCADO -> "sem café ou chá adoçado" to "teve café ou chá adoçado"
        Habito.SUCO_100 -> "sem suco" to "teve suco"
        Habito.DOCES -> "sem doce" to "teve doce"
        Habito.ULTRAPROCESSADOS -> "sem ultraprocessado" to "teve ultraprocessado"
        Habito.DELIVERY -> "sem delivery nem fast food" to "teve delivery ou fast food"
        Habito.FRITURA -> "sem fritura" to "teve fritura"
        Habito.CARNE_VERMELHA -> "sem carne vermelha" to "teve carne vermelha"
        Habito.BELISCAR -> "não beliscou" to "beliscou"
        Habito.DEPOIS_JANTAR -> "nada depois do jantar" to "comeu depois do jantar"
        Habito.REFRI_ZERO -> "sem refri zero nem adoçante" to "teve refri zero ou adoçante"
        Habito.ENERGETICO_CAFEINA -> "sem cafeína" to "teve cafeína"
    }

    /**
     * Como o dia aparece. "Nas refeições" porque a água do copo e os exercícios não contam. Nos
     * tetos por dia em Reduzir ([reduzir]), a meta é o teto.
     */
    fun rotuloDoDia(h: Habito, e: EstadoDia, reduzir: Boolean = false): String = when {
        e == EstadoDia.SEM_DADO -> when {
            soPorToque(h) -> "sem resposta"
            h == Habito.AGUA -> "nada marcado"
            else -> "nada lançado nas refeições"
        }
        reduzir && h.grupo != GrupoHabito.CONSTRUIR && regra(h, Escolha.REDUZIR).tipo == TipoRegra.CINCO_DIAS_NA_META ->
            if (e == EstadoDia.NA_META) "dentro do teto" else "passou do teto"
        else -> rotulosDoDia(h).let { if (e == EstadoDia.NA_META) it.first else it.second }
    }

    /**
     * A legenda embaixo da semana. O "·" é o dia que ainda não chegou, por isso os itens se
     * separam por vírgula.
     */
    fun legendaDaSemana(h: Habito, reduzir: Boolean = false): String {
        val naMeta = rotuloDoDia(h, EstadoDia.NA_META, reduzir)
        // Depois de "sem bebida com açúcar", basta "teve".
        val deslize = if (!reduzir && h == Habito.BEBIDA_ACUCAR) "teve" else rotuloDoDia(h, EstadoDia.DESLIZE, reduzir)
        val toque = if (soPorToque(h)) "Toque num dia para marcar." else "Toque num dia para corrigir."
        val emCurso = if (h.grupo == GrupoHabito.CONSTRUIR) "⏳ hoje ainda dá tempo, " else ""
        return "✅ $naMeta, 🔸 $deslize, $emCurso⚪ ${rotuloDoDia(h, EstadoDia.SEM_DADO)}, · ainda não chegou. $toque"
    }

    /** Sem vermelho e sem "falhou": o deslize é laranja. */
    fun simboloDoDia(d: DiaDaEtapa): String = when {
        d.futuro -> "·"
        d.emCurso -> "⏳"
        d.estado == EstadoDia.NA_META -> "✅"
        d.estado == EstadoDia.DESLIZE -> "🔸"
        else -> "⚪"
    }

    /** Letra do dia da semana, como nos calendários: D S T Q Q S S. */
    fun letraDoDia(dia: String): String = LETRAS[LocalDate.parse(dia).dayOfWeek.value - 1]

    // DayOfWeek.value vai de 1 (segunda) a 7 (domingo).
    private val LETRAS = listOf("S", "T", "Q", "Q", "S", "S", "D")

    /** A meta escrita do hábito, como ela é julgada: com a resposta de saúde, a cafeína é 200 mg. */
    fun tetoDe(h: Habito, seguro: Boolean): String =
        if (h == Habito.ENERGETICO_CAFEINA && seguro) TEXTO_TETO_CAFEINA_SEGURO else h.teto

    /** A linha da meta no cartão. */
    fun textoMeta(s: JornadaSalva): String {
        val etapa = s.etapa ?: return ""
        val nome = etapa.titulo.lowercase()
        return when {
            etapa.grupo == GrupoHabito.CONSTRUIR -> "Meta: ${etapa.teto.replaceFirstChar { it.lowercase() }}"
            emReduzir(s) -> "Meta: reduzir. ${tetoDe(etapa, s.seguro)}"
            s.seguro -> "Meta: nenhum dia com $nome."
            else -> "Meta: nenhum dia com $nome. Um deslize por semana é perdoado."
        }
    }

    /** Depois da linha "Semana passada": o toque nela abre os 7 dias da semana que fechou. */
    const val TEXTO_VER_SEMANA_PASSADA = "Toque para ver os dias e corrigir."

    /** Em quantos dias de cada semana nova a linha "Semana passada" fica no cartão; depois, em Detalhes. */
    private const val DIAS_COM_A_SEMANA_PASSADA = 2

    /** No começo da semana nova, o que mais se corrige é o fim da que acabou de fechar. */
    fun semanaPassadaAVista(p: ProgressoEtapa): Boolean =
        p.ultimaCompleta != null && p.atual.dias.take(DIAS_COM_A_SEMANA_PASSADA).any { it.dia == p.hoje.dia }

    fun textoSemanaPassada(semana: SemanaDaEtapa, h: Habito, reduzir: Boolean = false): String {
        val regra = regra(h, if (reduzir) Escolha.REDUZIR else Escolha.ELIMINAR)
        return when (semana.estado) {
            EstadoSemana.BOA -> "Semana passada: boa."
            EstadoSemana.RUIM -> "Semana passada: " + when (regra.tipo) {
                TipoRegra.NENHUM_DIA -> "${dias(semana.deslizes)} com ${h.titulo.lowercase()}"
                TipoRegra.CINCO_DIAS_NA_META -> if (h.grupo == GrupoHabito.CONSTRUIR) {
                    "${dias(semana.dias.count { it.estado == EstadoDia.NA_META })} na meta"
                } else {
                    "${dias(semana.deslizes)} acima do teto"
                }
                TipoRegra.DIAS_NA_SEMANA ->
                    "${dias(semana.deslizes)} com ${h.titulo.lowercase()}, o teto é ${numero(regra.maximo)}"
                TipoRegra.TOTAL_NA_SEMANA ->
                    "${quantidade(h, semana.dias.sumOf { it.quantidade })}, o teto é ${quantidade(h, regra.maximo)}"
            } + "; a contagem recomeça."
            else -> if (regra.tipo == TipoRegra.CINCO_DIAS_NA_META) {
                val naMeta = dias(semana.dias.count { it.estado == EstadoDia.NA_META })
                val onde = if (h.grupo == GrupoHabito.CONSTRUIR) "na meta" else "dentro do teto"
                "Semana passada: $naMeta $onde; ela não conta nem atrapalha."
            } else {
                val (um, varios) = if (soPorToque(h)) "dia marcado" to "dias marcados" else "dia lançado" to "dias lançados"
                "Semana passada: ${semana.diasComDado} ${if (semana.diasComDado == 1) um else varios}; " +
                    "ela não conta nem atrapalha."
            }
        }
    }

    /** "Nesta semana: 2 de até 3 dias com doces", nos tetos por semana; null nos outros. */
    fun textoDaSemana(p: ProgressoEtapa): String? = when (p.regra.tipo) {
        TipoRegra.DIAS_NA_SEMANA ->
            "Nesta semana: ${p.atual.deslizes} de até ${dias(p.regra.maximo.toInt())} com ${p.habito.titulo.lowercase()}."
        TipoRegra.TOTAL_NA_SEMANA -> "Nesta semana: ${quantidade(p.habito, p.atual.dias.sumOf { it.quantidade })} " +
            "de até ${quantidade(p.habito, p.regra.maximo)}."
        else -> null
    }

    fun textoHoje(p: ProgressoEtapa, seguro: Boolean): String {
        val d = p.hoje
        val rotulo = rotuloDoDia(p.habito, d.estado, p.reduzir)
        val simbolo = simboloDoDia(d)
        return when {
            d.tocado -> "Hoje: $rotulo $simbolo" + if (soPorToque(p.habito)) "" else " (corrigido por você)"
            // A água e a proteína ainda dá tempo de bater até o fim do dia.
            p.habito.grupo == GrupoHabito.CONSTRUIR && d.estado == EstadoDia.DESLIZE -> "Hoje, até agora: $rotulo ⏳"
            d.estado == EstadoDia.NA_META -> "Hoje, até agora: $rotulo $simbolo"
            d.estado == EstadoDia.SEM_DADO -> "Hoje: ainda $rotulo $simbolo"
            seguro || p.regra.tipo != TipoRegra.NENHUM_DIA -> "Hoje: $rotulo $simbolo"
            p.atual.deslizes <= DESLIZES_PERDOADOS -> "Hoje: $rotulo $simbolo. Um deslize por semana é perdoado."
            else -> "Hoje: $rotulo $simbolo. A próxima semana é uma nova chance."
        }
    }

    /** Os botões de hoje nos hábitos que só o toque vê: sem o hábito e com ele. */
    fun botoesDeHoje(h: Habito): Pair<String, String>? = when (h) {
        Habito.CIGARRO -> "Hoje não fumei" to "Fumei hoje"
        Habito.BELISCAR -> "Não belisquei" to "Belisquei"
        Habito.DEPOIS_JANTAR -> "Nada depois do jantar" to "Comi depois do jantar"
        else -> null
    }

    /** O aviso de que não há etapa a começar; no modo seguro, sem a água e a proteína. */
    fun textoSemEtapas(seguro: Boolean, venceu: Boolean): String = when {
        venceu && seguro -> "Você venceu todas as etapas do modo seguro, que não tem etapa de água nem de " +
            "proteína. Os hábitos seguem conferidos nos mantidos."
        venceu -> TEXTO_TUDO_VENCIDO
        seguro -> "Nada a trabalhar no modo seguro, que não tem etapa de água nem de proteína."
        else -> "Nada a trabalhar: o que você escolheu já está nos mantidos."
    }

    /**
     * O fim da montagem: o que acontece ao salvar. [depois] é a montagem já feita com as escolhas
     * ([montar]), e [antes], a gravada.
     */
    fun textoDaEtapaNaMontagem(antes: JornadaSalva, depois: JornadaSalva): String {
        val plano = plano(depois)
        val etapa = depois.etapa
        val comoSeVence = if (depois.seguro) {
            "No modo seguro, você passa de etapa quando quiser."
        } else {
            "Você vence cada etapa com 2 semanas boas seguidas, cada uma com 5 dias ou mais lançados " +
                "(ou marcados), e a próxima espera o seu toque."
        }
        val agora = when {
            plano.isEmpty() -> textoSemEtapas(depois.seguro, venceu = false)
            etapa == null || (depois.aguardando && pendentes(depois).isEmpty()) ->
                textoSemEtapas(depois.seguro, venceu = true)
            depois.aguardando -> "A etapa \"${etapa.titulo}\" já foi vencida: no Diário, toque em \"Começar a próxima\"."
            antes.montada && antes.etapa == etapa && antes.inicioEtapa != null && antes.seguro != depois.seguro ->
                "A etapa \"${etapa.titulo}\" recomeça hoje, com a meta nova. $comoSeVence"
            antes.montada && antes.etapa == etapa && antes.inicioEtapa == depois.inicioEtapa ->
                "A etapa em curso, \"${etapa.titulo}\", continua de onde está."
            else -> "Hoje começa a etapa \"${etapa.titulo}\". $comoSeVence"
        }
        if (plano.isEmpty()) return agora
        val ordem = ordemDasEtapas(depois)
            .mapIndexed { i, h -> "${i + 1}. ${h.titulo}" + if (jaVencida(depois, h)) " (vencida)" else "" }
        return "$agora\n\nA ordem das etapas: ${ordem.joinToString("; ")}."
    }

    // --- Preferências em texto (JSON) ---

    fun escolhasParaTexto(e: Map<Habito, Escolha>): String {
        val o = JSONObject()
        Habito.entries.forEach { h -> e[h]?.let { o.put(h.id, it.id) } }
        return o.toString()
    }

    fun escolhasDeTexto(texto: String?): Map<Habito, Escolha> {
        val o = objeto(texto) ?: return emptyMap()
        return Habito.entries.mapNotNull { h -> Escolha.deId(o.optString(h.id))?.let { h to it } }.toMap()
    }

    fun outrosParaTexto(outros: List<OutroHabito>): String {
        val a = JSONArray()
        outros.forEach { a.put(JSONObject().put("nome", it.nome).put("escolha", it.escolha.id)) }
        return a.toString()
    }

    fun outrosDeTexto(texto: String?): List<OutroHabito> = linhas(texto).mapNotNull { o ->
        val nome = o.optString("nome").trim()
        val escolha = Escolha.deId(o.optString("escolha"))
        if (nome.isEmpty() || escolha == null) null else OutroHabito(nome, escolha)
    }

    fun vencidasParaTexto(v: List<Vencida>): String {
        val a = JSONArray()
        v.forEach { vencida ->
            val o = JSONObject().put("habito", vencida.habito.id).put("dia", vencida.dia)
            vencida.escolha?.let { o.put("escolha", it.id) }
            a.put(o)
        }
        return a.toString()
    }

    fun vencidasDeTexto(texto: String?): List<Vencida> = linhas(texto).mapNotNull { o ->
        val h = Habito.deId(o.optString("habito"))
        val dia = o.optString("dia")
        if (h == null || dia.isEmpty()) null else Vencida(h, dia, Escolha.deId(o.optString("escolha")))
    }

    fun toquesParaTexto(t: List<Toque>): String {
        val a = JSONArray()
        t.forEach { a.put(JSONObject().put("dia", it.dia).put("habito", it.habito.id).put("estado", it.estado.id)) }
        return a.toString()
    }

    fun toquesDeTexto(texto: String?): List<Toque> = linhas(texto).mapNotNull { o ->
        val h = Habito.deId(o.optString("habito"))
        val e = EstadoDia.deId(o.optString("estado"))?.takeIf { it != EstadoDia.SEM_DADO }
        val dia = o.optString("dia")
        if (h == null || e == null || dia.isEmpty()) null else Toque(dia, h, e)
    }

    private fun objeto(texto: String?): JSONObject? =
        if (texto.isNullOrBlank()) null else try { JSONObject(texto) } catch (e: Exception) { null }

    // Texto quebrado vira lista vazia: a jornada recomeça sem derrubar o app.
    private fun linhas(texto: String?): List<JSONObject> {
        if (texto.isNullOrBlank()) return emptyList()
        val a = try { JSONArray(texto) } catch (e: Exception) { return emptyList() }
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }
}

// --- Receitas e valores digitados ---

object Receita {
    /**
     * A receita como um alimento: os valores de 100 g da panela pronta e a porção de 1/[porcoes]
     * dela. Sem o peso pronto, vale a soma dos ingredientes (o cozimento muda a água, não as
     * calorias).
     */
    fun montar(nome: String, ingredientes: List<Pair<Alimento, Double>>, pesoProntoG: Double?, porcoes: Int): Alimento {
        require(ingredientes.isNotEmpty() && porcoes >= 1)
        val peso = pesoProntoG?.takeIf { it > 0 } ?: ingredientes.sumOf { it.second }
        val f = 100 / peso
        val acucares = ingredientes.map { (a, g) -> Acucar.por100(a)?.let { it * g / 100 } }
        val micros = ingredientes.fold(Micros.ZERO) { soma, (a, g) -> soma + a.micros(g) }
        val kcal = ingredientes.sumOf { (a, g) -> a.kcal(g) }
        // Sem o dado em ingredientes que pesam nas calorias, a soma é só o mínimo: fica marcada, e o
        // resumo não diz que faltou B12 num dia de frango, de que a tabela não tem o dado.
        val incompletos = Nutriente.entries.filterTo(mutableSetOf()) { n ->
            ingredientes.filter { (a, _) -> semDado(n, a) }.sumOf { (a, g) -> a.kcal(g) } > kcal * PARTE_SEM_DADO
        }
        return Alimento(
            nome = nome.trim(),
            kcal100 = kcal * f,
            prot100 = ingredientes.sumOf { (a, g) -> a.prot(g) } * f,
            carb100 = ingredientes.sumOf { (a, g) -> a.carb(g) } * f,
            gord100 = ingredientes.sumOf { (a, g) -> a.gord(g) } * f,
            micros100 = micros.copy(acucar = acucares.sumOf { it ?: 0.0 }).vezes(f),
            pedeAgua = Bebidas.pedeAgua(nome),
            porcaoG = peso / porcoes,
            porcaoNome = if (porcoes == 1) "a receita toda" else "1 porção de $porcoes",
            origem = if (acucares.any { it == null }) ORIGEM_RECEITA_INCOMPLETA else ORIGEM_RECEITA,
            adocado = ingredientes.any { (a, _) -> Jornada.adoca(a) },
            faltaSal = Sodio.receitaSemSal(ingredientes) || ingredientes.any { (a, _) -> Sodio.semDado(a) },
            incompletos = incompletos,
        )
    }
}

/**
 * Calorias que não batem com os carboidratos, as proteínas e as gorduras (4, 4 e 9 por grama)
 * quase sempre são erro de digitação ou do rótulo do código de barras. O álcool tem calorias
 * próprias: bebida fica de fora.
 */
fun avisoDasCalorias(a: Alimento): String? {
    if (a.pedeAgua || a.prot100 + a.carb100 + a.gord100 <= 0) return null
    val pelosMacros = 4 * a.prot100 + 4 * a.carb100 + 9 * a.gord100
    if (abs(a.kcal100 - pelosMacros) <= max(40.0, 0.25 * a.kcal100)) return null
    return "⚠️ Pelos carboidratos, proteínas e gorduras seriam umas ${pelosMacros.roundToInt()} kcal em 100 g: " +
        "confira os valores."
}

/**
 * Os ingredientes da receita sendo montada, em texto: se o Android fechar o app no meio, ela
 * volta como estava.
 */
object Rascunho {
    fun paraJson(a: Alimento): JSONObject {
        val m = a.micros100
        val o = JSONObject()
            .put("nome", a.nome).put("kcal", a.kcal100).put("prot", a.prot100).put("carb", a.carb100)
            .put("gord", a.gord100).put("fibra", m.fibra).put("acucar", m.acucar).put("sodio", m.sodio)
            .put("calcio", m.calcio).put("ferro", m.ferro).put("zinco", m.zinco).put("potassio", m.potassio)
            .put("vitc", m.vitaminaC).put("vita", m.vitaminaA).put("agua", a.pedeAgua).put("origem", a.origem)
            .put("adocado", a.adocado).put("falta_sal", a.faltaSal)
            .put("incompletos", incompletosEmTexto(a.incompletos))
        Nutriente.entries.forEach { o.put(it.coluna, it.ler(m)) }
        a.porcaoG?.let { o.put("porcao_g", it) }
        a.porcaoNome?.let { o.put("porcao_nome", it) }
        a.codigoBarras?.let { o.put("codigo", it) }
        a.categoria?.let { o.put("categoria", it) }
        return o
    }

    fun deJson(o: JSONObject): Alimento {
        fun numero(chave: String) = o.optDouble(chave, 0.0)
        fun texto(chave: String) = o.opt(chave) as? String
        return Alimento(
            nome = o.optString("nome"),
            kcal100 = numero("kcal"),
            prot100 = numero("prot"),
            carb100 = numero("carb"),
            gord100 = numero("gord"),
            micros100 = Nutriente.entries.fold(
                Micros(
                    numero("fibra"), numero("acucar"), numero("sodio"), numero("calcio"), numero("ferro"),
                    numero("zinco"), numero("potassio"), numero("vitc"), numero("vita"),
                ),
            ) { m, n -> n.com(m, numero(n.coluna)) },
            pedeAgua = o.optBoolean("agua"),
            porcaoG = o.optDouble("porcao_g", Double.NaN).takeIf { !it.isNaN() },
            porcaoNome = texto("porcao_nome"),
            origem = texto("origem") ?: ORIGEM_TACO,
            codigoBarras = texto("codigo"),
            categoria = texto("categoria"),
            adocado = o.optBoolean("adocado"),
            faltaSal = o.optBoolean("falta_sal"),
            incompletos = incompletosDeTexto(texto("incompletos")),
        )
    }

    fun itensParaTexto(itens: List<Pair<Alimento, Double>>): String {
        val lista = JSONArray()
        itens.forEach { (a, gramas) -> lista.put(paraJson(a).put("gramas", gramas)) }
        return lista.toString()
    }

    fun itensDeTexto(texto: String): List<Pair<Alimento, Double>> {
        val lista = JSONArray(texto)
        return (0 until lista.length()).mapNotNull { i ->
            val o = lista.optJSONObject(i) ?: return@mapNotNull null
            deJson(o) to o.optDouble("gramas", 0.0)
        }
    }
}
