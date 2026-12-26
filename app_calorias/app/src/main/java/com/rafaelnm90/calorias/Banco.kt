package com.rafaelnm90.calorias

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * Tudo o que o app guarda no celular (banco SQLite "calorias.db"): o diário,
 * os alimentos criados ou lidos pelo código de barras, a água, os jejuns, os
 * exercícios, o peso e a meta de cada dia.
 * Nada vai para servidor. As telas leem por aqui e redesenham quando "versao" muda.
 */

data class Jejum(val id: Long, val inicio: Long, val fim: Long?)

class Banco private constructor(contexto: Context) :
    SQLiteOpenHelper(contexto, "calorias.db", null, 6) {

    private val _versao = MutableStateFlow(0)

    /** Muda a cada gravação; as telas releem o que mostram quando ela muda. */
    val versao: StateFlow<Int> = _versao

    private fun mudou() {
        _versao.value = _versao.value + 1
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE registros (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                dia TEXT NOT NULL,
                refeicao TEXT NOT NULL,
                nome TEXT NOT NULL,
                gramas REAL NOT NULL,
                kcal100 REAL NOT NULL,
                prot100 REAL NOT NULL,
                carb100 REAL NOT NULL,
                gord100 REAL NOT NULL,
                $COLUNAS_MICROS,
                origem TEXT NOT NULL,
                criado_em INTEGER NOT NULL,
                $COLUNA_ADOCADO,
                $COLUNA_FALTA_SAL,
                $COLUNA_INCOMPLETOS)"""
        )
        db.execSQL("CREATE INDEX registros_dia ON registros(dia)")
        db.execSQL(
            """CREATE TABLE meus_alimentos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nome TEXT NOT NULL,
                kcal100 REAL NOT NULL,
                prot100 REAL NOT NULL,
                carb100 REAL NOT NULL,
                gord100 REAL NOT NULL,
                $COLUNAS_MICROS,
                porcao_g REAL,
                porcao_nome TEXT,
                codigo_barras TEXT,
                origem TEXT NOT NULL,
                nomes_antigos TEXT,
                $COLUNA_ADOCADO,
                $COLUNA_FALTA_SAL,
                $COLUNA_INCOMPLETOS)"""
        )
        db.execSQL("CREATE TABLE agua (dia TEXT PRIMARY KEY, ml INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE jejum (id INTEGER PRIMARY KEY AUTOINCREMENT, inicio INTEGER NOT NULL, fim INTEGER)")
        db.execSQL("CREATE TABLE peso (dia TEXT PRIMARY KEY, kg REAL NOT NULL)")
        db.execSQL(
            """CREATE TABLE exercicios (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                dia TEXT NOT NULL,
                descricao TEXT NOT NULL,
                minutos INTEGER NOT NULL,
                kcal INTEGER NOT NULL)"""
        )
        criarMetas(db)
        criarSalvas(db)
    }

    /** As refeições salvas: uma linha por item, juntadas pelo nome. */
    private fun criarSalvas(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS salvas (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                salva TEXT NOT NULL,
                gramas REAL NOT NULL,
                nome TEXT NOT NULL,
                kcal100 REAL NOT NULL,
                prot100 REAL NOT NULL,
                carb100 REAL NOT NULL,
                gord100 REAL NOT NULL,
                $COLUNAS_MICROS,
                origem TEXT NOT NULL,
                $COLUNA_ADOCADO,
                $COLUNA_FALTA_SAL,
                $COLUNA_INCOMPLETOS)"""
        )
    }

    private fun criarMetas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS metas (dia TEXT PRIMARY KEY, kcal INTEGER NOT NULL, agua INTEGER)")
    }

    // Cada versão só acrescenta: o diário que já existe fica como está.
    override fun onUpgrade(db: SQLiteDatabase, antiga: Int, nova: Int) {
        if (antiga < 2) criarMetas(db)
        // A tabela de metas já existia sem a água; antes dela, o criarMetas acima já a fez com a coluna.
        if (antiga in 2..4) db.execSQL("ALTER TABLE metas ADD COLUMN agua INTEGER")
        if (antiga < 3) criarSalvas(db)
        if (antiga < 4) {
            db.execSQL("ALTER TABLE meus_alimentos ADD COLUMN nomes_antigos TEXT")
            // Antes da versão 3 não havia "salvas": o criarSalvas acima já a fez com a coluna.
            val tabelas = listOfNotNull("registros", "meus_alimentos", "salvas".takeIf { antiga >= 3 })
            tabelas.forEach {
                db.execSQL("ALTER TABLE $it ADD COLUMN $COLUNA_ADOCADO")
                db.execSQL("ALTER TABLE $it ADD COLUMN $COLUNA_FALTA_SAL")
            }
        }
        if (antiga < 6) {
            // Antes da versão 3 não havia "salvas": o criarSalvas acima já a fez com as colunas.
            val tabelas = listOfNotNull("registros", "meus_alimentos", "salvas".takeIf { antiga >= 3 })
            tabelas.forEach { tabela ->
                Nutriente.entries.forEach {
                    db.execSQL("ALTER TABLE $tabela ADD COLUMN ${it.coluna} REAL NOT NULL DEFAULT 0")
                }
                db.execSQL("ALTER TABLE $tabela ADD COLUMN $COLUNA_INCOMPLETOS")
            }
        }
    }

    // --- Diário ---

    fun registrosDoDia(dia: String): List<Registro> =
        readableDatabase.rawQuery(
            "SELECT * FROM registros WHERE dia = ? ORDER BY criado_em",
            arrayOf(dia),
        ).use { c -> buildList { while (c.moveToNext()) add(c.registro()) } }

    /**
     * Os registros dos dias de [inicio] a [fim] (yyyy-MM-dd, os dois inclusive), por dia e na
     * ordem em que foram lançados. A jornada de hábitos reconta a etapa inteira com eles.
     */
    fun registrosEntre(inicio: String, fim: String): List<Registro> =
        readableDatabase.rawQuery(
            // O dia é texto yyyy-MM-dd: a ordem do texto é a das datas, e o índice registros_dia vale.
            "SELECT * FROM registros WHERE dia BETWEEN ? AND ? ORDER BY dia, criado_em",
            arrayOf(inicio, fim),
        ).use { c -> buildList { while (c.moveToNext()) add(c.registro()) } }

    /** Devolve o número do registro, para poder desfazer. */
    fun adicionar(dia: String, refeicao: Refeicao, alimento: Alimento, gramas: Double): Long {
        val id = writableDatabase.insert("registros", null, ContentValues().apply {
            put("dia", dia)
            put("refeicao", refeicao.name)
            put("gramas", gramas)
            putAlimento(alimento)
            put("criado_em", System.currentTimeMillis())
        })
        mudou()
        return id
    }

    /** Lança vários de uma vez (repetir ontem, refeição salva): tudo ou nada. */
    fun adicionarVarios(dia: String, refeicao: Refeicao, itens: List<Pair<Alimento, Double>>): List<Long> {
        val db = writableDatabase
        val ids = mutableListOf<Long>()
        db.beginTransaction()
        try {
            val agora = System.currentTimeMillis()
            itens.forEachIndexed { i, (alimento, gramas) ->
                ids += db.insertOrThrow("registros", null, ContentValues().apply {
                    put("dia", dia)
                    put("refeicao", refeicao.name)
                    put("gramas", gramas)
                    putAlimento(alimento)
                    // Um milissegundo a mais por item mantém a ordem.
                    put("criado_em", agora + i)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        mudou()
        return ids
    }

    // --- Refeições salvas ---

    fun refeicoesSalvas(): List<RefeicaoSalva> =
        readableDatabase.rawQuery("SELECT * FROM salvas ORDER BY salva, id", null).use { c ->
            val porNome = LinkedHashMap<String, MutableList<Pair<Alimento, Double>>>()
            while (c.moveToNext()) {
                porNome.getOrPut(c.texto("salva")) { mutableListOf() }.add(c.alimento() to c.real("gramas"))
            }
            porNome.map { RefeicaoSalva(it.key, it.value) }
        }

    /** Salva com o nome; uma salva com o mesmo nome é trocada. */
    fun salvarRefeicao(nome: String, itens: List<Pair<Alimento, Double>>) {
        if (itens.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("salvas", "salva = ?", arrayOf(nome))
            for ((alimento, gramas) in itens) {
                db.insertOrThrow("salvas", null, ContentValues().apply {
                    put("salva", nome)
                    put("gramas", gramas)
                    putAlimento(alimento)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        mudou()
    }

    fun apagarRefeicaoSalva(nome: String) {
        writableDatabase.delete("salvas", "salva = ?", arrayOf(nome))
        mudou()
    }

    fun mudarGramas(id: Long, gramas: Double) {
        writableDatabase.update(
            "registros",
            ContentValues().apply { put("gramas", gramas) },
            "id = ?",
            arrayOf(id.toString()),
        )
        mudou()
    }

    fun mudarRefeicao(id: Long, refeicao: Refeicao) {
        writableDatabase.update(
            "registros",
            ContentValues().apply { put("refeicao", refeicao.name) },
            "id = ?",
            arrayOf(id.toString()),
        )
        mudou()
    }

    fun apagarRegistro(id: Long) {
        writableDatabase.delete("registros", "id = ?", arrayOf(id.toString()))
        mudou()
    }

    /**
     * Os últimos alimentos usados, sem repetir nome, com a quantidade da última
     * vez como porção sugerida. É a lista que aparece antes de digitar a busca.
     */
    fun recentes(limite: Int = 40): List<Alimento> =
        readableDatabase.rawQuery(
            // No SQLite, as colunas soltas vêm da mesma linha do MAX(criado_em).
            """SELECT *, MAX(criado_em) AS ultimo
               FROM registros GROUP BY nome ORDER BY ultimo DESC LIMIT ?""",
            arrayOf(limite.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(c.alimento().copy(porcaoG = c.real("gramas")))
            }
        }

    // --- Meus alimentos (criados à mão ou lidos pelo código de barras) ---

    fun meusAlimentos(): List<MeuAlimento> =
        readableDatabase.rawQuery("SELECT * FROM meus_alimentos ORDER BY nome", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(MeuAlimento(c.long("id"), c.meuAlimento(), nomesDe(c.textoOuNulo("nomes_antigos"))))
                }
            }
        }

    fun porCodigo(codigo: String): Alimento? =
        readableDatabase.rawQuery(
            "SELECT * FROM meus_alimentos WHERE codigo_barras = ? ORDER BY id DESC LIMIT 1",
            arrayOf(codigo),
        ).use { c -> if (c.moveToNext()) c.meuAlimento() else null }

    /**
     * Grava o alimento; troca o [trocaId] (correção) ou o do mesmo código de barras, guardando os
     * nomes que o trocado teve. Tudo numa transação: falhando a gravação, o antigo fica.
     */
    fun salvarMeuAlimento(a: Alimento, trocaId: Long? = null) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val antigos = LinkedHashSet<String>()
            fun tirar(coluna: String, valor: String) {
                db.rawQuery("SELECT nome, nomes_antigos FROM meus_alimentos WHERE $coluna = ?", arrayOf(valor)).use { c ->
                    while (c.moveToNext()) {
                        antigos += c.texto("nome")
                        antigos += nomesDe(c.textoOuNulo("nomes_antigos"))
                    }
                }
                db.delete("meus_alimentos", "$coluna = ?", arrayOf(valor))
            }
            if (trocaId != null) tirar("id", trocaId.toString())
            if (a.codigoBarras != null) tirar("codigo_barras", a.codigoBarras)
            antigos -= a.nome
            val gravou = db.insert("meus_alimentos", null, ContentValues().apply {
                putAlimento(a)
                put("porcao_g", a.porcaoG)
                put("porcao_nome", a.porcaoNome)
                put("codigo_barras", a.codigoBarras)
                put("nomes_antigos", antigos.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.replace('\n', ' ') })
            })
            if (gravou != -1L) db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        mudou()
    }

    fun apagarMeuAlimento(id: Long) {
        writableDatabase.delete("meus_alimentos", "id = ?", arrayOf(id.toString()))
        mudou()
    }

    // --- Água ---

    fun aguaMl(dia: String): Int =
        readableDatabase.rawQuery("SELECT ml FROM agua WHERE dia = ?", arrayOf(dia)).use { c ->
            if (c.moveToNext()) c.getInt(0) else 0
        }

    /** A água de cada dia do período, para a etapa da água da jornada. */
    fun aguaEntre(inicio: String, fim: String): Map<String, Int> =
        readableDatabase.rawQuery("SELECT dia, ml FROM agua WHERE dia BETWEEN ? AND ?", arrayOf(inicio, fim))
            .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) } }

    fun somarAgua(dia: String, ml: Int) {
        val total = (aguaMl(dia) + ml).coerceAtLeast(0)
        writableDatabase.insertWithOnConflict(
            "agua",
            null,
            ContentValues().apply {
                put("dia", dia)
                put("ml", total)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        mudou()
    }

    // --- Jejum ---

    /** O jejum em andamento (sem fim), ou null se a pessoa está na janela de comer. */
    fun jejumAtual(): Jejum? =
        readableDatabase.rawQuery("SELECT * FROM jejum WHERE fim IS NULL ORDER BY id DESC LIMIT 1", null)
            .use { c -> if (c.moveToNext()) c.jejum() else null }

    fun ultimoJejumEncerrado(): Jejum? =
        readableDatabase.rawQuery("SELECT * FROM jejum WHERE fim IS NOT NULL ORDER BY fim DESC LIMIT 1", null)
            .use { c -> if (c.moveToNext()) c.jejum() else null }

    fun iniciarJejum(inicio: Long = System.currentTimeMillis()) {
        if (jejumAtual() != null) return
        writableDatabase.insert("jejum", null, ContentValues().apply { put("inicio", inicio) })
        mudou()
    }

    fun encerrarJejum(fim: Long = System.currentTimeMillis()) {
        writableDatabase.update(
            "jejum",
            ContentValues().apply { put("fim", fim) },
            "fim IS NULL",
            null,
        )
        mudou()
    }

    fun mudarInicioDoJejum(inicio: Long) {
        writableDatabase.update(
            "jejum",
            ContentValues().apply { put("inicio", inicio) },
            "fim IS NULL",
            null,
        )
        mudou()
    }

    // --- Exercícios ---

    fun exerciciosDoDia(dia: String): List<Exercicio> = exerciciosEntre(dia, dia)

    fun exerciciosEntre(inicio: String, fim: String): List<Exercicio> =
        readableDatabase.rawQuery(
            "SELECT * FROM exercicios WHERE dia BETWEEN ? AND ? ORDER BY dia, id",
            arrayOf(inicio, fim),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Exercicio(
                            id = c.long("id"),
                            dia = c.texto("dia"),
                            descricao = c.texto("descricao"),
                            minutos = c.getInt(c.getColumnIndexOrThrow("minutos")),
                            kcal = c.getInt(c.getColumnIndexOrThrow("kcal")),
                        )
                    )
                }
            }
        }

    fun adicionarExercicio(dia: String, e: Exercicio) {
        writableDatabase.insert("exercicios", null, ContentValues().apply {
            put("dia", dia)
            put("descricao", e.descricao)
            put("minutos", e.minutos)
            put("kcal", e.kcal)
        })
        mudou()
    }

    fun apagarExercicio(id: Long) {
        writableDatabase.delete("exercicios", "id = ?", arrayOf(id.toString()))
        mudou()
    }

    // --- A meta de cada dia ---

    /**
     * As metas que valeram no dia (calorias e água sem as bebidas), para o resumo da semana e a
     * jornada compararem cada dia com a dele. Não muda nada na tela: por isso não avisa as telas.
     */
    fun anotarMeta(dia: String, kcal: Int, aguaMl: Int) {
        writableDatabase.insertWithOnConflict(
            "metas",
            null,
            ContentValues().apply {
                put("dia", dia)
                put("kcal", kcal)
                put("agua", aguaMl)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun metasEntre(inicio: String, fim: String): Map<String, Int> =
        readableDatabase.rawQuery("SELECT dia, kcal FROM metas WHERE dia BETWEEN ? AND ?", arrayOf(inicio, fim))
            .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) } }

    /** A meta de água anotada em cada dia; os de antes dela ficam de fora. */
    fun metasAguaEntre(inicio: String, fim: String): Map<String, Int> =
        readableDatabase.rawQuery(
            "SELECT dia, agua FROM metas WHERE dia BETWEEN ? AND ? AND agua IS NOT NULL",
            arrayOf(inicio, fim),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) } }

    // --- Peso ---

    /** Pesos registrados, do mais antigo ao mais novo: (dia, kg). */
    fun pesos(): List<Pair<String, Double>> =
        readableDatabase.rawQuery("SELECT dia, kg FROM peso ORDER BY dia", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getDouble(1)) }
        }

    fun salvarPeso(dia: String, kg: Double) {
        writableDatabase.insertWithOnConflict(
            "peso",
            null,
            ContentValues().apply {
                put("dia", dia)
                put("kg", kg)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        mudou()
    }

    fun apagarPeso(dia: String) {
        writableDatabase.delete("peso", "dia = ?", arrayOf(dia))
        mudou()
    }

    // --- Cópia de segurança (ver Copia.kt) ---

    fun exportar(): Map<String, Linhas> = TABELAS_DA_COPIA.associateWith { tabela ->
        readableDatabase.rawQuery("SELECT * FROM $tabela", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        (0 until c.columnCount).associate { i ->
                            c.getColumnName(i) to when (c.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> null
                                Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                                Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                                else -> c.getString(i)
                            }
                        }
                    )
                }
            }
        }
    }

    /** Troca o que há no app pela cópia; se alguma linha não entrar, nada muda. */
    fun restaurar(tabelas: Map<String, Linhas>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (tabela in TABELAS_DA_COPIA) {
                db.delete(tabela, null, null)
                val colunas = db.rawQuery("SELECT * FROM $tabela LIMIT 0", null).use { it.columnNames.toSet() }
                for (linha in tabelas[tabela].orEmpty()) {
                    val valores = ContentValues()
                    for ((coluna, v) in linha) {
                        if (coluna !in colunas) continue
                        when (v) {
                            null -> valores.putNull(coluna)
                            is Long -> valores.put(coluna, v)
                            is Double -> valores.put(coluna, v)
                            else -> valores.put(coluna, v.toString())
                        }
                    }
                    db.insertOrThrow(tabela, null, valores)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        mudou()
    }

    // --- Leitura das linhas ---

    private fun Cursor.texto(coluna: String): String = getString(getColumnIndexOrThrow(coluna))
    private fun Cursor.real(coluna: String): Double = getDouble(getColumnIndexOrThrow(coluna))
    private fun Cursor.long(coluna: String): Long = getLong(getColumnIndexOrThrow(coluna))

    private fun Cursor.realOuNulo(coluna: String): Double? {
        val i = getColumnIndexOrThrow(coluna)
        return if (isNull(i)) null else getDouble(i)
    }

    private fun Cursor.textoOuNulo(coluna: String): String? {
        val i = getColumnIndexOrThrow(coluna)
        return if (isNull(i)) null else getString(i)
    }

    private fun Cursor.registro() = Registro(
        id = long("id"),
        dia = texto("dia"),
        refeicao = Refeicao.valueOf(texto("refeicao")),
        alimento = alimento(),
        gramas = real("gramas"),
    )

    private fun Cursor.alimento() = Alimento(
        nome = texto("nome"),
        kcal100 = real("kcal100"),
        prot100 = real("prot100"),
        carb100 = real("carb100"),
        gord100 = real("gord100"),
        micros100 = Nutriente.entries.fold(
            Micros(
                fibra = real("fibra100"),
                acucar = real("acucar100"),
                sodio = real("sodio100"),
                calcio = real("calcio100"),
                ferro = real("ferro100"),
                zinco = real("zinco100"),
                potassio = real("potassio100"),
                vitaminaC = real("vitc100"),
                vitaminaA = real("vita100"),
            ),
        ) { m, n -> n.com(m, real(n.coluna)) },
        pedeAgua = getInt(getColumnIndexOrThrow("pede_agua")) == 1,
        origem = texto("origem"),
        adocado = getInt(getColumnIndexOrThrow("adocado")) == 1,
        faltaSal = getInt(getColumnIndexOrThrow("falta_sal")) == 1,
        incompletos = incompletosDeTexto(textoOuNulo("incompletos")),
    )

    private fun ContentValues.putAlimento(a: Alimento) {
        put("nome", a.nome)
        put("kcal100", a.kcal100)
        put("prot100", a.prot100)
        put("carb100", a.carb100)
        put("gord100", a.gord100)
        put("fibra100", a.micros100.fibra)
        put("acucar100", a.micros100.acucar)
        put("sodio100", a.micros100.sodio)
        put("calcio100", a.micros100.calcio)
        put("ferro100", a.micros100.ferro)
        put("zinco100", a.micros100.zinco)
        put("potassio100", a.micros100.potassio)
        put("vitc100", a.micros100.vitaminaC)
        put("vita100", a.micros100.vitaminaA)
        Nutriente.entries.forEach { put(it.coluna, it.ler(a.micros100)) }
        put("pede_agua", if (a.pedeAgua) 1 else 0)
        put("origem", a.origem)
        put("adocado", if (a.adocado) 1 else 0)
        put("falta_sal", if (a.faltaSal) 1 else 0)
        put("incompletos", incompletosEmTexto(a.incompletos))
    }

    private fun nomesDe(texto: String?): List<String> = texto?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    private fun Cursor.meuAlimento() = alimento().copy(
        porcaoG = realOuNulo("porcao_g"),
        porcaoNome = textoOuNulo("porcao_nome"),
        codigoBarras = textoOuNulo("codigo_barras"),
    )

    private fun Cursor.jejum(): Jejum {
        val iFim = getColumnIndexOrThrow("fim")
        return Jejum(
            id = long("id"),
            inicio = long("inicio"),
            fim = if (isNull(iFim)) null else getLong(iFim),
        )
    }

    companion object {

        /** Valores de 100 g além dos macros, e se a bebida pede água extra. */
        private val COLUNAS_MICROS = """fibra100 REAL NOT NULL DEFAULT 0,
                acucar100 REAL NOT NULL DEFAULT 0,
                sodio100 REAL NOT NULL DEFAULT 0,
                calcio100 REAL NOT NULL DEFAULT 0,
                ferro100 REAL NOT NULL DEFAULT 0,
                zinco100 REAL NOT NULL DEFAULT 0,
                potassio100 REAL NOT NULL DEFAULT 0,
                vitc100 REAL NOT NULL DEFAULT 0,
                vita100 REAL NOT NULL DEFAULT 0,
                ${Nutriente.entries.joinToString(", ") { "${it.coluna} REAL NOT NULL DEFAULT 0" }},
                pede_agua INTEGER NOT NULL DEFAULT 0"""

        /** Receita feita com açúcar, mel ou parecidos (ver Jornada.adoca). */
        private const val COLUNA_ADOCADO = "adocado INTEGER NOT NULL DEFAULT 0"

        /** Receita sem o sal do preparo (ver Sodio.receitaSemSal). */
        private const val COLUNA_FALTA_SAL = "falta_sal INTEGER NOT NULL DEFAULT 0"

        /** Os nutrientes incompletos de uma receita (ver Alimento.incompletos). */
        private const val COLUNA_INCOMPLETOS = "incompletos TEXT NOT NULL DEFAULT ''"

        @Volatile
        private var unico: Banco? = null

        fun de(contexto: Context): Banco =
            unico ?: synchronized(this) {
                unico ?: Banco(contexto.applicationContext).also { unico = it }
            }
    }
}
