package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.JsonStore
import com.mixagames666.trackerrntemp.data.Repos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReceivablesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun form(mode: String = ReceivableMode.INSTALLMENTS, total: String = "100", people: String = "2", inst: String = "3", due: String = "2026-12-20") =
        ReceivableForm("Ana", "", mode, total, people, inst, due)

    @Test
    fun splitOwesOthersShareAndValidates() {
        val r = buildReceivable(form(ReceivableMode.SPLIT, total = "120", people = "3", inst = "1"), null).first!!
        assertEquals(80.0, r.owed, 0.0) // pagué 120 entre 3: me deben 2 × 40
        assertEquals(80.0, r.nextQuota, 0.0)
        assertNotNull(buildReceivable(form(ReceivableMode.SPLIT, people = "1"), null).second)
        assertNull(buildReceivable(form(total = "0"), null).first)
    }

    @Test
    fun collectingInstallmentsAddsIncomeAndClosesOnLastOne() = runBlocking {
        val repos = Repos(JsonStore(tmp.newFolder("stores")))
        var r = repos.receivables.add(buildReceivable(form(), null).first!!)
        assertEquals(33.33, r.nextQuota, 0.0)
        r = collectReceivable(repos, r, r.nextQuota, "Efectivo", "2026-12-20")
        assertEquals("2027-01-20", r.nextDueDate)
        r = collectReceivable(repos, r, r.nextQuota, "Efectivo", "2027-01-20")
        assertEquals(33.34, r.nextQuota, 0.0) // la última recoge el redondeo
        r = collectReceivable(repos, r, r.nextQuota, "Caja - Banco", "2027-02-20")
        assertTrue(r.isCollected)
        assertNull(r.nextDueDate)
        val incomes = repos.income.getAll()
        assertEquals(100.0, incomes.sumOf { it.amount }, 1e-9)
        assertEquals("Banco", incomes.last().bankName)
    }
}
