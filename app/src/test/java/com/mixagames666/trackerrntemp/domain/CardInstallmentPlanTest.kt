package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Loan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardInstallmentPlanTest {
    private fun item(quota: Double, installments: Int, paid: Int, next: String?, status: String = "active") =
        Loan(installments = installments, paidInstallments = paid, monthlyQuota = quota, nextPaymentDate = next, status = status).let {
            CardPurchaseItem(it, null, "x", loanRemainingDebt(it), status == "paid")
        }

    @Test
    fun sumsQuotasAndFindsLastInstallment() {
        val plan = cardInstallmentPlan(
            listOf(
                item(100.0, 6, 1, "2026-12-15"), // 5 cuotas restantes: última en 2027-04-15
                item(50.0, 12, 0, "2027-01-15"), // 12 restantes: última en 2027-12-15
                item(30.0, 3, 3, "", "paid"),
            ),
        )
        assertEquals(150.0, plan.monthlyTotal, 0.001)
        assertEquals("2027-12-15", plan.lastPaymentDate)
    }

    @Test
    fun noPendingPurchases() {
        val plan = cardInstallmentPlan(listOf(item(30.0, 3, 3, "", "paid")))
        assertEquals(0.0, plan.monthlyTotal, 0.001)
        assertNull(plan.lastPaymentDate)
    }
}
