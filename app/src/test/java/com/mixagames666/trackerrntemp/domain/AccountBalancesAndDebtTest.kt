package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Account
import com.mixagames666.trackerrntemp.data.Aggregates
import com.mixagames666.trackerrntemp.data.CreditCard
import com.mixagames666.trackerrntemp.data.Expense
import com.mixagames666.trackerrntemp.data.Income
import com.mixagames666.trackerrntemp.data.JsonStore
import com.mixagames666.trackerrntemp.data.Loan
import com.mixagames666.trackerrntemp.data.PaymentMethod
import com.mixagames666.trackerrntemp.data.Repos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AccountBalancesAndDebtTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val repos by lazy { Repos(JsonStore(tmp.newFolder("stores"))) }
    private val aggregates by lazy { Aggregates(repos) }
    private val expenseService by lazy { ExpenseService(repos, aggregates, CardPurchases(repos)) }

    private fun debit(amount: String, account: String) =
        ExpenseForm(amountStr = amount, categoryType = "Comida", detail = "Café", paymentMethod = PaymentMethod.DEBIT, selectedDebit = account)

    @Test
    fun debitoDescuentaDeLaCuentaAunqueElBalanceGlobalEsteNegativoPorLaTarjeta() = runBlocking {
        val acc = repos.accounts.add(Account(name = "Ahorro", bankName = "B", initialBalance = 500.0))
        // La compra con tarjeta ya resta del balance global (500 − 800 < 0) pero no de la cuenta.
        repos.expenses.add(Expense(amount = 800.0, date = "2026-01-01", paymentMethod = PaymentMethod.CREDIT, cardName = "Visa"))

        val result = expenseService.save(debit("100", "Ahorro"), null, null)

        assertTrue(result is ServiceResult.Done)
        assertEquals(400.0, aggregates.getAccountBalances()[acc.id]!!, 0.001)
    }

    @Test
    fun debitoSinFondosEnLaCuentaSigueBloqueado() = runBlocking {
        repos.accounts.add(Account(name = "Ahorro", bankName = "B", initialBalance = 50.0))
        repos.accounts.add(Account(name = "Otra", bankName = "B", initialBalance = 900.0))

        val result = expenseService.save(debit("100", "Ahorro"), null, null)

        assertEquals("Saldo Insuficiente", (result as ServiceResult.Alert).title)
    }

    @Test
    fun cuentasConNombresParecidosNoSeMezclan() = runBlocking {
        val a = repos.accounts.add(Account(name = "Ahorro", bankName = "B", initialBalance = 0.0))
        val b = repos.accounts.add(Account(name = "Ahorro 2", bankName = "B", initialBalance = 0.0))
        repos.income.add(Income(amount = 100.0, bankAccount = "Ahorro 2 - B", date = "2026-01-01"))
        repos.income.add(Income(amount = 30.0, bankAccount = "Ahorro - B", date = "2026-01-01"))

        val balances = aggregates.getAccountBalances()
        assertEquals(30.0, balances[a.id]!!, 0.001)
        assertEquals(100.0, balances[b.id]!!, 0.001)
    }

    @Test
    fun renombrarUnaCuentaConservaSusMovimientos() = runBlocking {
        val acc = repos.accounts.add(Account(name = "Ahorro", bankName = "B", initialBalance = 200.0))
        repos.income.add(Income(amount = 100.0, bankAccount = "Ahorro - B", date = "2026-01-01"))
        repos.expenses.add(Expense(amount = 40.0, date = "2026-01-02", paymentMethod = PaymentMethod.DEBIT, accountName = "Ahorro"))

        repos.accounts.update(acc.copy(name = "Nómina"))
        aggregates.renameAccountReferences("Ahorro", "Nómina")

        assertEquals(260.0, aggregates.getAccountBalances()[acc.id]!!, 0.001)
    }

    @Test
    fun deudaActivaNoCuentaDosVecesLasComprasConTarjeta() {
        val card = CreditCard(id = "c1", name = "Visa", creditLimit = 1000.0, currentBalance = 500.0)
        val own = Loan(id = "l1", installments = 4, paidInstallments = 1, monthlyQuota = 100.0) // 300
        // Compra diferida: 300 siguen en la tarjeta y en su préstamo vinculado (3 cuotas de 100).
        val purchase = Loan(id = "l2", installments = 3, monthlyQuota = 100.0, cardId = "c1", cardOutstanding = 300.0)

        val debt = computeDebt(listOf(own, purchase), listOf(card))

        assertEquals(300.0, debt.loans, 0.001)
        assertEquals(500.0, debt.cards, 0.001) // 300 del préstamo vinculado + 200 de saldo sin préstamo
        assertEquals(800.0, debt.total, 0.001)
    }

    @Test
    fun deudaDeTarjetaSinPrestamosVinculados() {
        val debt = computeDebt(emptyList(), listOf(CreditCard(id = "c1", currentBalance = 250.0), CreditCard(id = "c2", currentBalance = 0.0)))
        assertEquals(250.0, debt.total, 0.001)
    }
}
