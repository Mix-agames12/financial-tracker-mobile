package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Account
import com.mixagames666.trackerrntemp.data.Aggregates
import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.JsonStore
import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.data.TaxesConfig
import com.mixagames666.trackerrntemp.ui.screens.expenses.establishmentSuggestions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Recargo propio del pago y establecimiento en ExpenseService.save. */
class ExpenseServiceTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var repos: Repos
    private lateinit var service: ExpenseService

    @Before
    fun setUp() {
        repos = Repos(JsonStore(tmp.newFolder("stores")))
        service = ExpenseService(repos, Aggregates(repos), CardPurchases(repos))
        runBlocking { repos.accounts.add(Account(name = "Caja", initialBalance = 100.0)) }
    }

    private fun form(extra: String = "", amount: String = "50") = ExpenseForm(
        amountStr = amount, categoryType = "Salud", detail = "Consulta", selectedDebit = "Caja",
        dateStr = "2026-01-10", establishment = "  Clínica Sol ", extraChargeStr = extra,
    )

    @Test
    fun recargoPropioCreaUnaFilaHijaYSeDescuentaDeLaCuenta() = runBlocking {
        assertTrue(service.save(form("5"), null, null) is ServiceResult.Done)

        val all = repos.expenses.getAll()
        val parent = all.single { it.parentExpenseId == null }
        val tax = all.single { it.parentExpenseId != null }
        assertEquals("Clínica Sol", parent.establishment)
        assertEquals(parent.id, tax.parentExpenseId)
        assertEquals("Consulta$TAX_DETAIL_SUFFIX", tax.detail)
        assertEquals(5.0, tax.amount, 0.0)
    }

    @Test
    fun conImpuestosGlobalesSeSumaEnUnaSolaFila() = runBlocking {
        val config = TaxesConfig(enabled = true, comisionRate = 10.0, applyTo = listOf("Gastos:Salud"))
        service.save(form("2"), null, config)

        val taxes = repos.expenses.getAll().filter { it.parentExpenseId != null }
        assertEquals(1, taxes.size)
        assertEquals(7.0, taxes[0].amount, 0.0) // 10 % de 50 + 2 de recargo
    }

    @Test
    fun elRecargoCuentaParaElSaldoDisponible() = runBlocking {
        val r = service.save(form("5", amount = "98"), null, null)
        assertEquals("Saldo Insuficiente", (r as ServiceResult.Alert).title)
        assertTrue(repos.expenses.getAll().isEmpty())
    }

    @Test
    fun recargoInvalidoSeRechazaYAlEditarSeIgnora() = runBlocking {
        assertTrue(service.save(form("abc"), null, null) is ServiceResult.Alert)

        service.save(form(), null, null)
        val id = repos.expenses.getAll().single().id
        service.save(form("5"), id, null)
        assertEquals(1, repos.expenses.getAll().size)
    }

    @Test
    fun sinEstablecimientoQuedaNulo() = runBlocking {
        service.save(form().copy(establishment = " "), null, null)
        assertNull(repos.expenses.getAll().single().establishment)
    }

    @Test
    fun sugerenciasPorFrecuenciaYRecienciaSinRepetir() {
        val e = { name: String?, date: String -> Expense(date = date, establishment = name) }
        val list = establishmentSuggestions(
            listOf(e("Farmacia", "2026-01-01"), e("Súper", "2026-01-02"), e("súper", "2026-01-03"), e("Clínica", "2026-01-05"), e(null, "2026-01-06")),
        )
        assertEquals(listOf("súper", "Clínica", "Farmacia"), list)
    }
}
