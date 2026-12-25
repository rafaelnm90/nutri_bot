package com.rafaelnm90.calorias

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/*
 * Montar uma receita (panqueca, sopa, o feijão da casa): o nome, os ingredientes buscados
 * como no resto do app com a quantidade de cada um, o peso pronto e quantas porções rende.
 * Salva, a receita vira um alimento de "Meus alimentos", com a porção.
 */
private val SALVAR_INGREDIENTES = Saver<SnapshotStateList<Pair<Alimento, Double>>, String>(
    save = { Rascunho.itensParaTexto(it) },
    restore = { texto -> mutableStateListOf<Pair<Alimento, Double>>().apply { addAll(Rascunho.itensDeTexto(texto)) } },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceitaTela(
    buscar: (String) -> List<Alimento>,
    avisoDe: (Alimento) -> String?,
    aoSalvar: (Alimento) -> Unit,
    aoVoltar: () -> Unit,
) {
    var nome by rememberSaveable { mutableStateOf("") }
    var peso by rememberSaveable { mutableStateOf("") }
    var porcoes by rememberSaveable { mutableStateOf("") }
    // A receita pela metade volta mesmo que o Android tenha fechado o app no meio.
    val ingredientes = rememberSaveable(saver = SALVAR_INGREDIENTES) { mutableStateListOf<Pair<Alimento, Double>>() }
    var procurando by remember { mutableStateOf(false) }
    var escolhido by remember { mutableStateOf<Alimento?>(null) }
    var descartando by remember { mutableStateOf(false) }

    // Voltar com ingredientes já colocados pede confirmação.
    fun sair() {
        if (ingredientes.isEmpty()) aoVoltar() else descartando = true
    }
    BackHandler { sair() }

    val pesoLido = lerNumero(peso)?.takeIf { it > 0 }
    val porcoesLidas = if (porcoes.isBlank()) 1 else lerInteiro(porcoes)?.takeIf { it >= 1 }
    val receita = if (ingredientes.isNotEmpty() && porcoesLidas != null) {
        Receita.montar(nome, ingredientes, pesoLido, porcoesLidas)
    } else {
        null
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Criar receita") },
                navigationIcon = {
                    IconButton(onClick = ::sair) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
            )
        },
    ) { margens ->
        LazyColumn(
            Modifier
                .padding(margens)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = nome,
                    onValueChange = { nome = it },
                    label = { Text("Nome da receita") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item { Text("Ingredientes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            itemsIndexed(ingredientes) { i, (a, g) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.nome, maxLines = 2)
                        Text(
                            "${paraCampo(g)} ${unidade(a)} · ${inteiro(a.kcal(g))} kcal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { ingredientes.removeAt(i) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Tirar ${a.nome}")
                    }
                }
            }
            item { OutlinedButton(onClick = { procurando = true }) { Text("+ Ingrediente") } }
            item {
                CampoNumero(
                    peso,
                    { peso = it },
                    "Peso pronto (opcional)",
                    sufixo = "g",
                    ajuda = "Pese a comida pronta, sem a panela. Sem isso, vale a soma dos ingredientes.",
                )
            }
            item {
                CampoNumero(porcoes, { porcoes = it }, "Rende quantas porções", ajuda = "Vazio: 1 (a receita toda).")
            }
            receita?.let { r ->
                val porcao = r.porcaoG ?: return@let
                item {
                    Column {
                        Text(
                            "1 porção (${paraCampo(porcao)} g):",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        LinhaValores(r, porcao)
                    }
                }
            }
            item {
                Button(
                    onClick = { receita?.let(aoSalvar) },
                    enabled = receita != null && nome.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) { Text("Salvar receita") }
            }
        }
    }

    if (procurando) {
        EscolherIngrediente(
            buscar = buscar,
            avisoDe = avisoDe,
            aoEscolher = {
                procurando = false
                escolhido = it
            },
            aoFechar = { procurando = false },
        )
    }
    escolhido?.let { a ->
        Quantidade(
            alimento = a,
            aviso = avisoDe(a),
            aoAdicionar = { gramas -> ingredientes.add(a to gramas) },
            aoFechar = { escolhido = null },
        )
    }
    if (descartando) {
        AlertDialog(
            onDismissRequest = { descartando = false },
            title = { Text("Descartar a receita?") },
            text = { Text("Os ingredientes colocados se perdem.") },
            confirmButton = { TextButton(onClick = aoVoltar) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { descartando = false }) { Text("Continuar") } },
        )
    }
}

@Composable
private fun EscolherIngrediente(
    buscar: (String) -> List<Alimento>,
    avisoDe: (Alimento) -> String?,
    aoEscolher: (Alimento) -> Unit,
    aoFechar: () -> Unit,
) {
    var termo by remember { mutableStateOf("") }
    val resultados = remember(termo) { if (termo.isBlank()) emptyList() else buscar(termo).take(30) }
    AlertDialog(
        onDismissRequest = aoFechar,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("Ingrediente") },
        text = {
            Column {
                OutlinedTextField(
                    value = termo,
                    onValueChange = { termo = it },
                    placeholder = { Text("Ex.: banana, aveia, ovo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(resultados) { a ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { aoEscolher(a) }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(a.nome, maxLines = 2)
                            avisoDe(a)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = COR_AVISO) }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = aoFechar) { Text("Cancelar") } },
    )
}
