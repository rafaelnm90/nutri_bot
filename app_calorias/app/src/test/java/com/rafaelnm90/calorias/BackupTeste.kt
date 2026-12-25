package com.rafaelnm90.calorias

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/*
 * A chave do Gemini fica fora do backup do Google. As regras do backup são arquivos XML que
 * nenhum teste de regra alcança: este confere os arquivos como estão no app.
 */
class BackupTeste {
    @Test
    fun aChaveDoGeminiFicaForaDoBackupDoGoogle() {
        val manifesto = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifesto.contains("android:fullBackupContent=\"@xml/regras_backup\""))
        assertTrue(manifesto.contains("android:dataExtractionRules=\"@xml/regras_de_extracao\""))
        for (arquivo in listOf("regras_backup", "regras_de_extracao")) {
            val regras = File("src/main/res/xml/$arquivo.xml").readText()
            assertTrue(arquivo, regras.contains("<exclude domain=\"sharedpref\" path=\"segredos.xml\" />"))
        }
        val ajustes = File("src/main/java/com/rafaelnm90/calorias/Ajustes.kt").readText()
        // Só o arquivo à parte grava a chave.
        val gravam = Regex("""(\w+)\.edit\(\)\.putString\("chave_gemini""").findAll(ajustes)
        assertEquals(setOf("segredos"), gravam.map { it.groupValues[1] }.toSet())
        assertFalse(ajustes.contains("\n            .putString(\"chave_gemini\""))
    }
}
