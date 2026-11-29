package ru.tvoystart.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ru.tvoystart.MainActivity
import ru.tvoystart.R
import ru.tvoystart.data.NormsRepo
import ru.tvoystart.data.Store
import ru.tvoystart.widget.Widgets
import java.util.concurrent.TimeUnit

/**
 * Раз в сутки обновляет виджеты, а раз в месяц проверяет нормативы ЕВСК
 * и присылает уведомление, если они изменились. Работает, даже если приложение не открывали.
 */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val store = Store(ctx)
        val data = store.load()
        if (data.role != null && NormsRepo.isDue(data)) {
            try {
                val out = NormsRepo.monthlyCheck(store, data, NormsRepo.load(ctx, store))
                store.save(data)
                out.notification?.let { Notifier.normsChanged(ctx, it) }
            } catch (_: Exception) {
                // нет сети — повторим завтра
            }
        }
        runCatching { Widgets.updateAll(ctx) }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            Notifier.createChannel(context)
            val request = PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/**
 * Напоминание тренеру: на следующий день после окончания соревнований, если результаты внесены не у всех.
 * Работает без интернета, проверяет каждые 6 часов, уведомляет с 9:00 до 21:00, по каждому соревнованию — один раз.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val hour = java.time.LocalTime.now().hour
        if (hour < 9 || hour >= 21) return Result.success()
        val data = Store(ctx).load()
        val prefs = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val reminded = prefs.getStringSet("comp", emptySet()) ?: emptySet()
        val due = dueReminders(data, java.time.LocalDate.now(), reminded)
        due.forEach { c ->
            val missing = c.entries.count { !it.filled }
            val body = if (c.entries.isEmpty()) "«${c.name}» (${c.datesTitle}): нет заявленных спортсменов и результатов."
            else "«${c.name}» (${c.datesTitle}): нет данных у $missing из ${c.entries.size} ${ru.tvoystart.ui.screens.plural(c.entries.size, "старта", "стартов", "стартов")}."
            Notifier.show(ctx, 1000 + (c.id.hashCode() and 0xffff), "Внесите результаты соревнований", body)
        }
        if (due.isNotEmpty()) prefs.edit().putStringSet("comp", reminded + due.map { it.id }).apply()
        return Result.success()
    }

    companion object {
        /** Соревнования, о которых пора напомнить: последний день прошёл, данные не у всех, напоминания ещё не было. */
        fun dueReminders(data: ru.tvoystart.model.AppData, today: java.time.LocalDate, reminded: Set<String>) =
            if (data.role != ru.tvoystart.model.AppRole.COACH) emptyList()
            else data.competitions.filter { c -> today.isAfter(c.endDate) && !c.allFilled && c.id !in reminded }

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("reminders", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

object Notifier {
    private const val CHANNEL = "norms"

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_norms), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    fun normsChanged(context: Context, body: String) = show(context, 1, "Нормативы ЕВСК", body)

    @SuppressLint("MissingPermission") // разрешение проверяется ниже
    fun show(context: Context, id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body.lineSequence().drop(1).firstOrNull() ?: body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) {}
    }
}
