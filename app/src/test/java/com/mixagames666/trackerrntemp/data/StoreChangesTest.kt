package com.mixagames666.trackerrntemp.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Inicio se recarga al cambiar los datos: cada escritura en el almacén debe avisar. */
class StoreChangesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun cadaEscrituraSubeElContadorDeCambios() = runBlocking {
        val store = JsonStore(tmp.newFolder("stores"))
        val repos = Repos(store)
        val before = store.changes.value
        repos.income.add(Income(amount = 100.0, detail = "Sueldo", bankAccount = "Efectivo", date = "2026-01-01"))
        assertTrue(store.changes.value > before)
    }
}
