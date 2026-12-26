package com.rafaelnm90.calorias

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.Base64

/*
 * As consultas do app pela internet: o Gemini (alimentos de uma foto ou
 * descrição, correção de item, sugestão de refeição, rótulo, relatório do dia e
 * exercício) e o Open Food Facts (produto pelo código de barras). Os textos
 * pedidos à IA vêm do nutri_bot do Rafael (DECISOES.md, "IA").
 */

/** Falha que a tela mostra como está: o texto já vem pronto para a pessoa. */
class ErroParaMostrar(mensagem: String) : Exception(mensagem)

/**
 * Roda um pedido e devolve a mensagem da falha, ou null se deu certo. Cancelado (o botão
 * Cancelar), o erro que a rede solta depois não vira aviso: o pedido termina como cancelado.
 */
suspend fun falhaDoPedido(bloco: suspend () -> Unit): String? =
    try {
        bloco()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        if (e is ErroParaMostrar) e.message.orEmpty() else "Algo deu errado: ${e.message}"
    }

/**
 * O texto de uma falha de conexão, sempre com o motivo técnico no fim: é por ele que um print
 * da tela mostra a causa. O endereço pode não ser alcançado mesmo com o Wi-Fi funcionando.
 */
internal fun falhaDeRede(paraQue: String, erro: IOException): String {
    val oQue = when (erro) {
        is UnknownHostException, is ConnectException, is NoRouteToHostException ->
            "Não consegui conectar $paraQue. Se a internet funciona, veja se há VPN, bloqueador de " +
                "anúncios, DNS privado ou bloqueio de dados para o app."
        is SocketTimeoutException -> "Demorou demais $paraQue. Tente de novo."
        else -> "A conexão falhou $paraQue. Tente de novo."
    }
    return "$oQue (${erro.javaClass.simpleName}: ${erro.message.orEmpty().take(150)})"
}

object Gemini {
    /**
     * Ordem de tentativa: o primeiro que responder vence. Cada um tem a sua cota grátis. Os da linha 4 vêm no
     * fim, como reserva a mais.
     */
    private val MODELOS = listOf(
        "gemini-3.8-flash",
        "gemini-3.6-flash",
        "gemini-3.5-flash-lite",
        "gemini-3-flash-preview",
        "gemini-helium",
        "gemini-4-hydrogen",
    )

    /** Quantas esperas estouradas (cada uma de até 90 s) antes de desistir. */
    private const val MAX_DEMORAS = 2

    /** Envio do pedido; o teste troca por um que imita as falhas de rede. */
    internal var enviar: (String, String, Map<String, String>) -> Resposta = ::postar

    /** [doTopo] e [doItem] são os campos a mais do exemplo, que só a foto tem. */
    private fun formatoDosItens(doTopo: String = "", doItem: String = "") = """Responda só com JSON, neste formato:
{"e_comida": true, "resposta": "",$doTopo "itens": [{"nome": "Arroz branco cozido", "gramas": 150, "kcal": 192, "proteina": 3.8, "carboidrato": 42.1, "gordura": 0.3, "fibra": 2.4, "acucar": 0, "sodio_mg": 300, "calcio_mg": 6, "ferro_mg": 0.2, "zinco_mg": 0.8, "potassio_mg": 23, "vitamina_c_mg": 0, "vitamina_a_mcg": 0, "magnesio_mg": 6, "fosforo_mg": 40, "manganes_mg": 0.5, "cobre_mg": 0.1, "selenio_mcg": 11, "vitamina_b1_mg": 0.02, "vitamina_b2_mg": 0.01, "niacina_mg": 0.6, "vitamina_b6_mg": 0.08, "folato_mcg": 5, "vitamina_b12_mcg": 0, "vitamina_d_mcg": 0, "vitamina_e_mg": 0.1, "agua_extra_ml": 0$doItem}]}
Os valores são da quantidade do item (não de 100 g). Use nomes curtos em português.
Use como referência a Tabela Brasileira de Composição de Alimentos (TACO) e, para produtos
industrializados, o rótulo comum no Brasil. Alimentos cozidos: valores do alimento cozido.
"acucar" é só o açúcar livre: o adicionado, o mel, o xarope e o de suco; fruta inteira, verdura,
leite e iogurte natural são 0. No "sodio_mg" da comida preparada, conte o sal do preparo (a TACO não conta).
Preencha todos os minerais e vitaminas, com a sua melhor estimativa; 0 só quando o alimento não tem.
REGRA DA ÁGUA: se o item for bebida alcoólica de qualquer tipo ou refrigerante (mesmo zero),
"agua_extra_ml" é igual ao volume bebido em ml (ex.: 330 ml de cerveja = 330). Para o resto, 0."""

    private val FORMATO_ITENS = formatoDosItens()

    private val FORMATO_DA_FOTO = formatoDosItens(
        doTopo = " \"balanca_g\": 0, \"recipiente_g\": 0, \"observacao\": \"\",",
        doItem = ", \"na_balanca\": true",
    )

    /** Só na foto e na descrição: na correção de um item, os outros já estão na lista. */
    private const val REGRA_DO_PREPARO =
        """Óleo, azeite, manteiga, molho e açúcar do preparo ou servidos junto, quando o alimento não os
traz no valor (arroz, feijão, salada, café): itens à parte, com uma quantidade comum (ex.: "Óleo
do preparo", 5 g), para a pessoa tirar o que não teve. Nos fritos, o valor já inclui o óleo."""

    /** Só na foto: tudo o que aparece nela conta, principalmente o visor de uma balança. */
    private const val REGRA_DA_BALANCA =
        """Antes de estimar, olhe a foto inteira: a comida, o recipiente, os talheres, os copos, as
embalagens, os rótulos, a mesa e, principalmente, se há uma balança com o visor à vista. O número de
um visor legível é o peso de verdade e vale mais que o seu olho.
Junto de "itens", devolva:
"balanca_g": o número do visor em gramas (converta kg), só o número; 0 se não houver balança legível;
"recipiente_g": se o prato, a tigela ou o copo está em cima da balança e o número parece incluir o
peso dele, o peso estimado do recipiente vazio; se a balança foi zerada com ele, 0;
"observacao": uma frase curta sobre o que da foto você usou (ex.: "A balança marca 532 g; tirei 380 g
do prato").
Em cada item, "na_balanca": true se ele está sobre a balança (o óleo e os molhos do preparo também) e
false se está fora dela. Sem balança na foto, true em todos. Com balança, as gramas dos itens sobre
ela somam "balanca_g" menos "recipiente_g"."""

    private const val TEXTO_SIMPLES =
        "Responda em texto simples, sem markdown e sem asteriscos, com linhas curtas e alguns emojis."

    suspend fun estimarFoto(chave: String, jpeg: ByteArray): RespostaIa = LeitorIa.ler(
        pedir(
            chave,
            """Você é um nutricionista experiente, de olho clínico, ajudando a preencher um diário alimentar no Brasil.
Veja qual destes cenários se aplica à foto:

CENÁRIO 1, prato ou alimento visível (refeição, bebida, suplemento): identifique cada alimento separadamente.
Para os gramas, analise a textura e use as bordas do prato, copos, talheres ou mãos visíveis como régua.
Não chute valores genéricos.

CENÁRIO 2, embalagem com tabela nutricional visível: leia os valores da tabela ao pé da letra, para a porção indicada.

CENÁRIO 3, não é comida (ou é só um código de barras): "e_comida": false, "itens": [] e, em "resposta",
um comentário curto e amigável.

$REGRA_DA_BALANCA

$REGRA_DO_PREPARO

$FORMATO_DA_FOTO""",
            jpeg,
            json = true,
        )
    )

    suspend fun estimarTexto(chave: String, descricao: String): RespostaIa = LeitorIa.ler(
        pedir(
            chave,
            """Você é um nutricionista experiente ajudando a preencher um diário alimentar no Brasil.
A pessoa escreveu: "${aspas(descricao)}"

Se ela conta o que comeu ou bebeu, liste cada alimento separadamente, com as quantidades que ela disse;
sem quantidade, use uma porção comum.
Se a mensagem não for sobre comida: "e_comida": false, "itens": [] e uma resposta curta e amigável em "resposta".

$REGRA_DO_PREPARO

$FORMATO_ITENS""",
            null,
            json = true,
        )
    )

    /** Corrige um item da revisão pelo que a pessoa escreveu ("não foi pão de queijo, foi pão de leite"). */
    suspend fun corrigirItem(chave: String, item: ItemEstimado, correcao: String): RespostaIa =
        LeitorIa.ler(pedir(chave, textoCorrecao(item, correcao), null, json = true))

    /** O pedido da correção de um item, à parte para o teste conferir o texto. */
    fun textoCorrecao(item: ItemEstimado, correcao: String): String =
        """Você é um nutricionista experiente ajudando a preencher um diário alimentar no Brasil.
Um item foi estimado assim: ${item.nome}, ${item.gramas.toInt()} g, ${item.kcal.toInt()} kcal.
A pessoa corrigiu: "${aspas(correcao)}"

Entenda a troca de alimento ou o ajuste de quantidade (ex.: "não foi pão de queijo e sim pão de leite",
"não foi 80 g e sim 100 g", "eram 2 pedaços", "foi frito e não assado") e devolva o item corrigido, com gramas,
calorias e nutrientes recalculados. Se a correção pedir mais de um item, devolva todos.
Se a correção não falar de quantidade, mantenha os ${item.gramas.toInt()} g (somando, se virarem vários itens).
Não acrescente óleo nem acompanhamentos que a correção não pediu: os outros itens do prato já estão na lista.

$FORMATO_ITENS"""

    /**
     * [evitar]: o que a pessoa tirou da alimentação na jornada de hábitos
     * (Jornada.evitarNaSugestao). Vazio, o pedido fica sem a linha do que evitar.
     */
    suspend fun sugerirRefeicao(
        chave: String,
        alvo: AlvoRefeicao,
        objetivo: Objetivo,
        consumido: String,
        evitar: List<String> = emptyList(),
        situacao: String = "",
    ): String = pedir(chave, textoSugestao(alvo, objetivo, consumido, evitar, situacao), null, json = false)

    /** O pedido da sugestão de refeição, à parte para o teste conferir o texto. */
    fun textoSugestao(
        alvo: AlvoRefeicao,
        objetivo: Objetivo,
        consumido: String,
        evitar: List<String> = emptyList(),
        situacao: String = "",
    ): String {
        val meta = when (objetivo) {
            Objetivo.PERDER -> "garantir o déficit calórico para emagrecer"
            Objetivo.GANHAR -> "atingir o superávit calórico para ganhar massa muscular"
            Objetivo.MANTER -> "manter o peso atual"
        }
        val eliminados = if (evitar.isEmpty()) {
            ""
        } else {
            "A pessoa tirou da alimentação: ${evitar.joinToString("; ") { aspas(it) }}. " +
                "Não sugira nada disso, nem como bebida ou acompanhamento.\n"
        }
        return """Você é um nutricionista experiente.
A pessoa tem cerca de ${alvo.kcal} kcal para o ${alvo.periodo}, com o objetivo de $meta.
Até agora, hoje, ela consumiu: $consumido.
${if (situacao.isEmpty()) "" else "$situacao\n"}Atue de forma compensatória: se notar excesso de gordura, sugira opções magras; se faltar proteína,
fibras ou vitamina C, priorize alimentos ricos nelas.
${eliminados}
Sugira 3 opções de refeição saudáveis, práticas e do dia a dia no Brasil, cuja soma fique perto de ${alvo.kcal} kcal.
Para cada uma, dê as porções em gramas ou medidas caseiras, o total de calorias e uma frase de por que ela
equilibra o dia. Seja encorajador.
$TEXTO_SIMPLES"""
    }

    /** Análise dos ingredientes da embalagem, no estilo do app Desrotulando. */
    suspend fun lerRotulo(chave: String, jpeg: ByteArray): String = pedir(
        chave,
        """Você é um nutricionista rigoroso analisando rótulos no estilo do aplicativo Desrotulando.
A pessoa está no mercado em Minas Gerais e precisa de uma análise direta e completa. Sem saudações.

Responda exatamente nesta estrutura:

🔍 Raio-X dos ingredientes
(Cada ingrediente da embalagem numa linha: ✅ para os naturais e inofensivos, ❌ para os ultraprocessados,
aditivos ou prejudiciais, com o motivo em até 3 palavras nos ❌.)

📊 Avaliação geral
(Um selo: 🟢 Excelente, 🟡 Bom, 🟠 Atenção ou 🔴 Ruim/Ultraprocessado, e uma frase sobre o impacto na saúde.)

🛒 Alternativas mais saudáveis
(Opções mais limpas do mesmo produto, com marcas reais:
💰 Custo-benefício: marca acessível e fácil de achar.
⭐ Premium: marca de melhor qualidade, independente do preço.)

Se a foto não mostrar ingredientes de um produto, diga isso em uma frase.
$TEXTO_SIMPLES""",
        jpeg,
        json = false,
    )

    suspend fun relatorioDoDia(
        chave: String,
        objetivo: Objetivo,
        metaKcal: Int,
        total: Macros,
        aguaMl: Int,
        metaAguaMl: Int,
        exercicioKcal: Int,
        proteinaComTeto: Boolean,
        hora: Int?,
    ): String = pedir(
        chave,
        textoRelatorio(objetivo, metaKcal, total, aguaMl, metaAguaMl, exercicioKcal, proteinaComTeto, hora),
        null,
        json = false,
    )

    /** O pedido do relatório do dia, à parte para o teste conferir o texto. */
    fun textoRelatorio(
        objetivo: Objetivo,
        metaKcal: Int,
        total: Macros,
        aguaMl: Int,
        metaAguaMl: Int,
        exercicioKcal: Int,
        proteinaComTeto: Boolean = false,
        /** A hora de agora, só no relatório do dia de hoje: antes das 20h o dia ainda não fechou. */
        hora: Int? = null,
    ): String {
        val faixa = Calculos.faixaKcal(metaKcal)
        val proteina = Calculos.faixaProt(Calculos.metaMacros(metaKcal))
        // No modo seguro da jornada (inclui doença nos rins), proteína tem teto.
        val alvoProteina = if (proteinaComTeto) {
            "de ${proteina.min.toInt()} a ${proteina.max.toInt()} g, sem passar disso por causa da saúde"
        } else {
            "pelo menos ${proteina.min.toInt()} g"
        }
        val pelaMetade = hora != null && hora < 20
        val pedidoDoDia = if (pelaMetade) {
            "Agora são ${hora}h e o dia ainda não acabou: faça um balanço parcial, sem cobrar o que ainda dá " +
                "tempo de comer e beber, e diga o que falta."
        } else {
            "Avalie o dia do seu paciente."
        }
        val abertura = if (pelaMetade) "Comece com um cumprimento curto." else "Comece com um cumprimento de fim de dia."
        // Antes das 20h não há o que julgar: o saldo e a conversa de amanhã ficam para o dia fechado.
        val fecho = if (pelaMetade) {
            "Diga quanto ainda falta (ou quanto já passou) da meta de calorias, quanto falta de proteína e de " +
                "água, e dê um conselho para o resto do dia. Evite jargões."
        } else {
            "Avalie o saldo de calorias (se cumpriu o déficit ou superávit planejado), se a proteína foi " +
                "suficiente para manter a massa magra, o equilíbrio dos outros macros e a hidratação. Termine com " +
                "um conselho prático ou uma palavra de motivação para amanhã. Evite jargões."
        }
        return """Aja como um nutricionista clínico analítico e encorajador. $pedidoDoDia

DADOS DO DIA:
- Objetivo: ${objetivo.titulo}
- Meta de calorias: $metaKcal kcal (faixa de ${faixa.min.toInt()} a ${faixa.max.toInt()} kcal)
- Consumo: ${total.kcal.toInt()} kcal
- Proteínas ${total.prot.toInt()} g (meta: $alvoProteina), carboidratos ${total.carb.toInt()} g, gorduras ${total.gord.toInt()} g
- Água: $aguaMl ml de uma meta de $metaAguaMl ml
- Exercícios: $exercicioKcal kcal gastas. A meta de calorias já conta a atividade física da pessoa:
  não desconte o exercício do consumo de novo.

$abertura $fecho
$TEXTO_SIMPLES"""
    }

    suspend fun estimarExercicio(chave: String, descricao: String, pesoKg: Double): Pair<Exercicio?, String> {
        val peso = if (pesoKg > 0) pesoKg.toInt() else 70
        return LeitorIa.lerExercicio(
            pedir(
                chave,
                """Você é um personal trainer e nutricionista experiente.
A pessoa escreveu: "${aspas(descricao)}"

Se é um exercício físico: "e_exercicio": true, a descrição curta, a duração em minutos (sem duração dita,
30) e as calorias gastas por uma pessoa de $peso kg. Referência para 70 kg (ajuste ao peso):
caminhada leve ~4 kcal/min, corrida moderada ~10, musculação ~6, ciclismo moderado ~8, natação ~9, HIIT ~12.
Se não é exercício: "e_exercicio": false, minutos e kcal 0, e uma resposta curta e amigável em "resposta".

Responda só com JSON:
{"e_exercicio": true, "descricao": "Corrida em ritmo moderado", "minutos": 30, "kcal": 300, "resposta": ""}""",
                null,
                json = true,
            )
        )
    }

    private fun aspas(texto: String) = texto.replace("\"", "'")

    /** Manda o pedido ao primeiro modelo que responder e devolve o texto da resposta. */
    private suspend fun pedir(chave: String, texto: String, jpeg: ByteArray?, json: Boolean): String =
        withContext(Dispatchers.IO) {
            if (chave.isBlank()) {
                throw ErroParaMostrar("Falta a chave do Gemini. Cadastre em Ajustes.")
            }
            val partes = JSONArray().put(JSONObject().put("text", texto))
            if (jpeg != null) {
                partes.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            // O Base64 do Java: o do Android não roda nos testes das regras.
                            .put("data", Base64.getEncoder().encodeToString(jpeg)),
                    )
                )
            }
            val pedido = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", partes)))
            // Sem temperature: os modelos novos ignoram e o Google avisa que os próximos podem recusar.
            if (json) pedido.put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
            val corpo = pedido.toString()

            var ultimoErro = "nenhum modelo respondeu"
            var esperaCota: String? = null
            var cotaDoDia = false
            // Um 5xx, uma demora ou uma resposta vazia passam: aí não se promete só amanhã.
            var passageiro = false
            var demoras = 0
            var fila = MODELOS
            while (fila.isNotEmpty()) {
                val modelo = fila.first()
                fila = fila.drop(1)
                // Cancelado na tela: não gasta a cota nos modelos seguintes.
                ensureActive()
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelo:generateContent"
                val resposta = try {
                    enviar(url, corpo, mapOf("x-goog-api-key" to chave.trim()))
                } catch (e: SocketTimeoutException) {
                    // Só a resposta demorada chega aqui (ver conectar): o próximo modelo pode responder.
                    ultimoErro = "demora no $modelo"
                    passageiro = true
                    if (++demoras == MAX_DEMORAS) break
                    // Depois de uma demora, o leve vem antes: responde mais rápido.
                    fila = fila.sortedBy { !it.endsWith("flash-lite") }
                    continue
                } catch (e: IOException) {
                    throw ErroParaMostrar(falhaDeRede("para falar com o Gemini", e))
                }
                when {
                    resposta.codigo == 200 -> {
                        val textoIa = textoDaResposta(resposta.corpo)
                        if (textoIa.isNotBlank()) return@withContext textoIa.trim()
                        ultimoErro = "resposta vazia"
                        passageiro = true
                    }
                    resposta.codigo == 400 && "API key" in resposta.corpo ->
                        throw ErroParaMostrar("O Gemini recusou a chave. Confira a chave em Ajustes.")
                    resposta.codigo == 401 -> throw ErroParaMostrar(
                        "O Gemini não aceitou a chave. Confira a chave em Ajustes (uma chave nova pode levar 1 " +
                            "minuto para valer).",
                    )
                    resposta.codigo == 403 ->
                        throw ErroParaMostrar("A chave do Gemini não tem permissão. Confira a chave em Ajustes.")
                    // Modelo que não existe (404), sem cota (429) ou fora do ar (5xx): tenta o próximo.
                    else -> {
                        ultimoErro = "erro ${resposta.codigo} no $modelo"
                        if (resposta.codigo >= 500) passageiro = true
                        if (resposta.codigo == 429) {
                            // A cota do dia também manda retryDelay, mas só volta de madrugada.
                            if ("PerDay" in resposta.corpo) {
                                cotaDoDia = true
                            } else {
                                esperaCota = Regex("\"retryDelay\"\\s*:\\s*\"(\\d+)").find(resposta.corpo)?.groupValues?.get(1)
                            }
                        }
                    }
                }
            }
            if (esperaCota != null) {
                throw ErroParaMostrar("A cota grátis do Gemini acabou por agora. Ela volta em $esperaCota segundos: tente de novo depois.")
            }
            if (cotaDoDia && !passageiro) {
                throw ErroParaMostrar("A cota grátis de hoje do Gemini acabou. Ela volta de madrugada.")
            }
            throw ErroParaMostrar("O Gemini não respondeu agora ($ultimoErro). Tente daqui a pouco.")
        }

    /**
     * A orientação que a câmera grava na foto (EXIF, de 1 a 8): quantos graus girar e se precisa
     * desespelhar. Sem girar, a foto tirada em pé chega deitada ao Gemini, e o rótulo, de lado.
     */
    fun orientacaoExif(valor: Int): Pair<Int, Boolean> = when (valor) {
        2 -> 0 to true
        3 -> 180 to false
        4 -> 180 to true
        5 -> 90 to true
        6 -> 90 to false
        7 -> 270 to true
        8 -> 270 to false
        else -> 0 to false
    }

    /** Junta o texto das partes da primeira resposta, sem as partes de raciocínio. */
    private fun textoDaResposta(json: String): String {
        val partes = JSONObject(json)
            .optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val texto = StringBuilder()
        for (i in 0 until partes.length()) {
            val parte = partes.optJSONObject(i) ?: continue
            if (parte.optBoolean("thought", false)) continue
            texto.append(parte.optString("text"))
        }
        return texto.toString()
    }
}

object OpenFoodFacts {
    // Só álcool e refrigerante: "en:carbonated-drinks" inclui água com gás.
    private val CATEGORIAS_QUE_PEDEM_AGUA = listOf("en:alcoholic-beverages", "en:sodas")

    /** [alimento] nulo: a base conhece o produto, mas não as calorias dele; [nome] preenche o formulário. */
    data class Produto(val alimento: Alimento?, val nome: String)

    /** O produto pelo código de barras, com valores de 100 g, ou null se a base não o tem. */
    suspend fun buscar(codigo: String): Produto? = withContext(Dispatchers.IO) {
        val url = "https://world.openfoodfacts.org/api/v2/product/$codigo.json" +
            "?fields=product_name,product_name_pt,brands,nutriments,serving_size,serving_quantity,categories_tags"
        val resposta = try {
            obter(url)
        } catch (e: IOException) {
            throw ErroParaMostrar(falhaDeRede("para buscar o código de barras", e))
        }
        if (resposta.codigo == 404) return@withContext null
        if (resposta.codigo != 200) {
            throw ErroParaMostrar("O Open Food Facts não respondeu (erro ${resposta.codigo}). Tente de novo.")
        }
        val alimento = lerProduto(codigo, resposta.corpo)
        if (alimento != null) Produto(alimento, alimento.nome) else lerNome(resposta.corpo)?.let { Produto(null, it) }
    }

    /** O nome com a marca, quando a base tem o produto. */
    fun lerNome(json: String): String? {
        val raiz = JSONObject(json)
        if (raiz.optInt("status", 0) != 1) return null
        val produto = raiz.optJSONObject("product") ?: return null
        val nome = produto.texto("product_name_pt").ifBlank { produto.texto("product_name") }
        if (nome.isBlank()) return null
        return nomeComMarca(nome, produto.texto("brands"))
    }

    /**
     * O nome com a marca. A marca escrita na frente ("Italac Leite Integral") escondia o leite da
     * conta do açúcar: quando o que sobra começa por leite, iogurte, queijo ou creme de leite, ela vai
     * para o fim.
     */
    private fun nomeComMarca(nome: String, marcas: String): String {
        val lista = marcas.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val marca = lista.firstOrNull() ?: return nome
        var resto = nome.trim()
        val naFrente = mutableListOf<String>()
        while (true) {
            val achada = lista.firstNotNullOfOrNull { m ->
                Regex("^" + Regex.escape(m) + """(?=[\s,:\-–—])""", RegexOption.IGNORE_CASE).find(resto)
            } ?: break
            naFrente += achada.value
            resto = resto.substring(achada.value.length).trimStart(' ', ',', ':', '-', '–', '—')
        }
        if (naFrente.isNotEmpty() && Acucar.comecaNatural(resto)) {
            return "${resto.replaceFirstChar { it.uppercase() }} (${naFrente.joinToString(" ")})"
        }
        return if (nome.contains(marca, ignoreCase = true)) nome else "$nome ($marca)"
    }

    fun lerProduto(codigo: String, json: String): Alimento? {
        val raiz = JSONObject(json)
        if (raiz.optInt("status", 0) != 1) return null
        val produto = raiz.optJSONObject("product") ?: return null
        val n = produto.optJSONObject("nutriments") ?: return null
        var kcal = n.optDouble("energy-kcal_100g", Double.NaN)
        if (kcal.isNaN()) {
            // Só a energia em kJ: 1 kcal = 4,184 kJ.
            val kj = n.optDouble("energy_100g", Double.NaN)
            if (kj.isNaN()) return null
            kcal = kj / 4.184
        }
        val nome = produto.texto("product_name_pt").ifBlank { produto.texto("product_name") }
            .ifBlank { "Produto $codigo" }
        val porcao = produto.optDouble("serving_quantity", Double.NaN)
        // Sódio 0 na base é informado; sem o campo, ele é desconhecido.
        val sodioG = n.optDouble("sodium_100g", Double.NaN)
        val categorias = produto.optJSONArray("categories_tags")
        val bebidaQuePedeAgua = categorias != null &&
            (0 until categorias.length()).any { categorias.optString(it) in CATEGORIAS_QUE_PEDEM_AGUA }
        return Alimento(
            nome = nomeComMarca(nome, produto.texto("brands")),
            kcal100 = kcal,
            prot100 = n.zeroSeFaltar("proteins_100g"),
            carb100 = n.zeroSeFaltar("carbohydrates_100g"),
            gord100 = n.zeroSeFaltar("fat_100g"),
            // A base guarda minerais e vitaminas em gramas.
            micros100 = Nutriente.entries.fold(
                Micros(
                    fibra = n.zeroSeFaltar("fiber_100g"),
                    acucar = n.zeroSeFaltar("sugars_100g"),
                    sodio = if (sodioG.isNaN() || sodioG < 0) 0.0 else zeroInformado(sodioG * 1000),
                    calcio = n.zeroSeFaltar("calcium_100g") * 1000,
                    ferro = n.zeroSeFaltar("iron_100g") * 1000,
                    zinco = n.zeroSeFaltar("zinc_100g") * 1000,
                    potassio = n.zeroSeFaltar("potassium_100g") * 1000,
                    vitaminaC = n.zeroSeFaltar("vitamin-c_100g") * 1000,
                    vitaminaA = n.zeroSeFaltar("vitamin-a_100g") * 1_000_000,
                ),
            ) { m, x ->
                val g = n.optDouble("${x.chaveOff}_100g", Double.NaN)
                x.com(m, if (g.isNaN() || g < 0) 0.0 else zeroInformado(g * x.fatorOff))
            },
            pedeAgua = bebidaQuePedeAgua || Bebidas.pedeAgua(nome),
            porcaoG = porcao.takeIf { !it.isNaN() && it > 0 },
            porcaoNome = produto.texto("serving_size").ifBlank { null },
            origem = ORIGEM_OFF,
            codigoBarras = codigo,
        )
    }

    private fun JSONObject.zeroSeFaltar(chave: String): Double {
        val v = optDouble(chave, 0.0)
        return if (v.isNaN() || v < 0) 0.0 else v
    }
}

internal class Resposta(val codigo: Int, val corpo: String)

private fun abrir(url: String): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 90_000
        setRequestProperty("User-Agent", "Calorias-app/1.0 (app pessoal)")
    }

private fun ler(conexao: HttpURLConnection): Resposta {
    val codigo = conexao.responseCode
    val fluxo = if (codigo in 200..299) conexao.inputStream else conexao.errorStream
    val corpo = fluxo?.bufferedReader()?.use { it.readText() } ?: ""
    conexao.disconnect()
    return Resposta(codigo, corpo)
}

/**
 * Abre a ligação antes do pedido. Tempo estourado aqui é a rede que não respondeu, e não um
 * modelo lento: vira ConnectException, que não passa para outro modelo nem dobra a espera.
 */
internal fun conectar(conexao: HttpURLConnection) {
    try {
        conexao.connect()
    } catch (e: SocketTimeoutException) {
        throw ConnectException("sem resposta ao conectar: ${e.message}")
    }
}

private fun obter(url: String): Resposta = ler(abrir(url).also { conectar(it) })

private fun postar(url: String, corpo: String, cabecalhos: Map<String, String>): Resposta {
    val conexao = abrir(url)
    conexao.requestMethod = "POST"
    conexao.doOutput = true
    conexao.setRequestProperty("Content-Type", "application/json; charset=utf-8")
    cabecalhos.forEach { (k, v) -> conexao.setRequestProperty(k, v) }
    conectar(conexao)
    conexao.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
    return ler(conexao)
}
