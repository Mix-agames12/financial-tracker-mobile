package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Income
import com.mixagames666.trackerrntemp.data.Receivable
import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.util.JsCompat
import com.mixagames666.trackerrntemp.util.getToday
import com.mixagames666.trackerrntemp.util.roundMoney
import java.time.LocalDate

// Registro de cobros: lo que otros le deben al usuario y cómo se le va pagando.

object ReceivableMode {
    const val INSTALLMENTS = "installments"
    const val SPLIT = "split"
}

/** Lo que le deben en total: todo el préstamo, o en una cuenta dividida, la parte de los demás. */
val Receivable.owed: Double
    get() = if (mode == ReceivableMode.SPLIT) roundMoney(totalAmount * (people.coerceAtLeast(2) - 1) / people.coerceAtLeast(2)) else totalAmount

val Receivable.pending: Double get() = roundMoney((owed - collectedAmount).coerceAtLeast(0.0))

/** Monto del próximo cobro: una cuota; la última recoge el resto (sin centavos sueltos por redondeo). */
val Receivable.nextQuota: Double
    get() {
        val left = (installments - collectedInstallments).coerceAtLeast(1)
        return if (left == 1) pending else minOf(pending, roundMoney(owed / installments.coerceAtLeast(1)))
    }

val Receivable.isCollected: Boolean get() = status == "collected" || pending <= 0.0

data class ReceivableForm(
    val person: String,
    val detail: String,
    val mode: String,
    val totalAmount: String,
    val people: String,
    val installments: String,
    val nextDueDate: String,
)

/** Valida el formulario y arma el registro (nuevo o editado); `null` + mensaje si algo falta. */
fun buildReceivable(form: ReceivableForm, editing: Receivable?): Pair<Receivable?, String?> {
    val total = JsCompat.parseFloat(form.totalAmount.replace(',', '.'))
    if (form.person.trim().isEmpty()) return null to "Escribe a quién le prestaste o con quién dividiste"
    if (total.isNaN() || total <= 0) return null to "Ingresa un monto mayor a 0"
    val split = form.mode == ReceivableMode.SPLIT
    val people = if (split) JsCompat.parseIntOrZero(form.people) else 2
    if (split && people < 2) return null to "Una cuenta dividida necesita al menos 2 personas"
    val installments = JsCompat.parseIntOrZero(form.installments).let { if (it <= 0) 1 else it }
    val base = editing ?: Receivable()
    if (installments < base.collectedInstallments) return null to "Ya cobraste ${base.collectedInstallments} cuotas: no pueden quedar menos"
    val r = base.copy(
        person = form.person.trim(),
        detail = form.detail.trim(),
        mode = form.mode,
        totalAmount = total,
        people = people,
        installments = installments,
        nextDueDate = form.nextDueDate.ifEmpty { null },
    )
    return r.copy(status = if (r.pending <= 0) "collected" else "active") to null
}

/**
 * Registra un cobro: el monto entra como ingreso en [account] («Nombre - Banco» o «Efectivo»), sube las cuotas
 * cobradas y la fecha pactada pasa al mes siguiente; con todo cobrado queda como «collected».
 */
suspend fun collectReceivable(repos: Repos, r: Receivable, amount: Double, account: String, today: String = getToday()): Receivable {
    val paid = roundMoney(amount.coerceIn(0.0, r.pending))
    repos.income.add(
        Income(
            amount = paid,
            source = "Cobro",
            detail = "Cobro a ${r.person}" + if (r.detail.isNotEmpty()) " · ${r.detail}" else "",
            bankAccount = account,
            bankName = account.split(" - ").getOrNull(1).orEmpty(),
            date = today,
        ),
    )
    val next = r.copy(
        collectedAmount = roundMoney(r.collectedAmount + paid),
        collectedInstallments = (r.collectedInstallments + 1).coerceAtMost(r.installments),
        nextDueDate = r.nextDueDate?.let { runCatching { LocalDate.parse(it).plusMonths(1).toString() }.getOrNull() },
    )
    val done = next.copy(status = if (next.pending <= 0) "collected" else "active", nextDueDate = if (next.pending <= 0) null else next.nextDueDate)
    repos.receivables.update(done)
    return done
}
