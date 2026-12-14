package com.mixagames666.trackerrntemp.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.mixagames666.trackerrntemp.MainActivity
import com.mixagames666.trackerrntemp.R
import com.mixagames666.trackerrntemp.data.Repos
import com.mixagames666.trackerrntemp.domain.getUpcomingPayments
import com.mixagames666.trackerrntemp.domain.reminderTimes
import com.mixagames666.trackerrntemp.ui.navigation.QuickAction
import com.mixagames666.trackerrntemp.util.Time
import com.mixagames666.trackerrntemp.util.formatCurrency
import com.mixagames666.trackerrntemp.util.formatDate
import com.mixagames666.trackerrntemp.util.formatPercentLocalized
import com.mixagames666.trackerrntemp.util.jsDate
import com.mixagames666.trackerrntemp.util.orZero
import com.mixagames666.trackerrntemp.util.toLocalDateStr
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

// Port de src/hooks/useNotifications.ts (+ localNotifications.ts)

private const val CHANNEL_ID = "payments"
private const val REMINDER_KIND = "payment-reminder"
private const val REMINDER_HOUR = 9
private const val REMINDER_HORIZON_DAYS = 60
private const val MAX_SCHEDULED = 50

/** Recordatorios de pagos próximos y alerta de presupuesto, como notificaciones locales. */
class PaymentNotifications(private val context: Context, private val repos: Repos) {

    // Ejecuta las llamadas una detrás de otra para que dos reprogramaciones no se intercalen.
    private val queue = Mutex()

    /** En Android 13+ el canal debe existir antes de pedir el permiso para que se muestre el diálogo. */
    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_HIGH).apply {
            vibrationPattern = longArrayOf(0, 250, 250, 250)
            enableVibration(true)
            enableLights(true)
            lightColor = Color.parseColor("#6366f1")
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** `getPermissionsAsync().status === 'granted'` */
    fun hasPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Reprograma los recordatorios de pagos próximos: préstamos, tarjetas y gastos recurrentes. */
    suspend fun schedulePaymentReminders() = queue.withLock {
        if (!hasPermission()) return@withLock

        val work = WorkManager.getInstance(context)
        work.cancelAllWorkByTag(REMINDER_KIND)

        val payments = getUpcomingPayments(repos, REMINDER_HORIZON_DAYS).filter { it.daysLeft >= 0 }
        var count = 0
        val now = Time.now()
        for (payment in payments) for ((date, daysBefore) in reminderTimes(payment.dueDate, payment.reminderDays, now, REMINDER_HOUR)) {
            if (count >= MAX_SCHEDULED) break
            val delay = date.atZone(Time.zone()).toInstant().toEpochMilli() - Time.nowMillis()
            val whenText = when (daysBefore) {
                0 -> "Hoy"
                1 -> "Mañana"
                else -> "En $daysBefore días"
            }
            val name = "$REMINDER_KIND-${payment.id}-$daysBefore"
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delay.coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .addTag(REMINDER_KIND)
                .setInputData(
                    Data.Builder()
                        .putString(ReminderWorker.KEY_TITLE, if (daysBefore == 0) "Hoy vence un pago" else "Pago próximo")
                        .putString(
                            ReminderWorker.KEY_BODY,
                            "$whenText vence ${payment.title}: ${formatCurrency(payment.amount)} (${formatDate(payment.dueDate)}).",
                        )
                        .putString(ReminderWorker.KEY_ID, name)
                        .putString(ReminderWorker.KEY_TARGET, payment.id)
                        .build(),
                )
                .build()
            work.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
            count++
        }
    }

    /** Avisa una sola vez por mes y nivel cuando el gasto del mes llega al 90 % del límite de gastos mensual o lo supera. */
    suspend fun checkBudgetAlert() = queue.withLock {
        val settings = repos.settings.get()
        val goal = settings.monthlyGoal.orZero()
        if (goal <= 0 || !hasPermission()) return@withLock

        val now = Time.today()
        val start = toLocalDateStr(jsDate(now.year, now.monthValue - 1, 1))
        val end = toLocalDateStr(jsDate(now.year, now.monthValue, 0))
        val expenses = repos.expenses.getByDateRange(start, end)
        val totalSpent = expenses.fold(0.0) { sum, e -> sum + e.amount.orZero() }

        val level = if (totalSpent > goal) "over" else if (totalSpent >= goal * 0.9) "near" else null
        if (level == null) return@withLock
        val marker = "${start.substring(0, 7)}:$level"
        if (settings.lastBudgetAlert == marker) return@withLock

        showNotification(
            context = context,
            id = "budget-$marker",
            title = if (level == "over") "¡Superaste tu límite de gastos!" else "Cerca de tu límite de gastos",
            body = if (level == "over") {
                "Llevas ${formatCurrency(totalSpent)} gastados este mes y superaste tu límite mensual de ${formatCurrency(goal)}."
            } else {
                "Has usado el ${formatPercentLocalized(totalSpent / goal)} de tu límite de gastos mensual (${formatCurrency(goal)})."
            },
        )
        repos.settings.save { it.copy(lastBudgetAlert = marker) }
    }

    companion object {
        /**
         * Publica una notificación en el canal de pagos (también la usa el Worker de recordatorios). Con [paymentId]
         * («loan-…», «card-…», «recurring-…»), tocarla abre el detalle de ese pago.
         */
        @Suppress("MissingPermission")
        fun showNotification(context: Context, id: String, title: String, body: String, paymentId: String? = null) {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (paymentId != null) intent.putExtra(QuickAction.EXTRA, QuickAction.PAYMENT_PREFIX + paymentId)
            // Un requestCode por notificación: con uno fijo, FLAG_UPDATE_CURRENT dejaría a todas abriendo el último pago.
            val open = PendingIntent.getActivity(
                context, id.hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setColor(Color.parseColor("#6366f1"))
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVibrate(longArrayOf(0, 250, 250, 250))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            manager.notify(id.hashCode(), notification)
        }
    }
}
