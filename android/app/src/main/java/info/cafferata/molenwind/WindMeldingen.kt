package info.cafferata.molenwind

import android.Manifest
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
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Meldingen voor de molenaar: windomslag (30 min vooraf) en harde wind (1 uur vooraf) bij "mijn molen".
 * Lokale meldingen die de app zelf inplant (geen server). Elk uur ververst WorkManager de verwachting.
 * Eén melding per gebeurtenis: de naam bevat het uur van de gebeurtenis, dus nooit twee keer dezelfde.
 */
object WindMeldingen {
    private const val PREFS = "molenwind"
    const val KEY_AAN = "meldingenAan"
    private const val KANAAL = "wind"
    private const val TAG = "windmelding"
    private const val PERIODIEK = "windcheck"
    private const val OMSLAG_VOORAF = 30L * 60
    private const val STORM_VOORAF = 60L * 60

    fun aan(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AAN, false)

    fun zetAan(context: Context, aan: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AAN, aan).apply()
        val wm = WorkManager.getInstance(context)
        if (aan) {
            maakKanaal(context)
            val werk = PeriodicWorkRequestBuilder<WindCheckWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(PERIODIEK, ExistingPeriodicWorkPolicy.KEEP, werk)
        } else {
            wm.cancelUniqueWork(PERIODIEK)
            wm.cancelAllWorkByTag(TAG)
        }
    }

    fun magMelden(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun maakKanaal(context: Context) {
        val kanaal = NotificationChannel(KANAAL, context.getString(R.string.kanaal_naam), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = context.getString(R.string.kanaal_uitleg) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(kanaal)
    }

    /** Plan (of werk bij) de meldingen op basis van de verwachting. */
    fun plan(context: Context, molen: Molen, nu: WindMoment, verwachting: List<WindMoment>) {
        if (!aan(context)) return
        val wm = WorkManager.getInstance(context)
        val komend = verwachting.filter { it.tijd.isAfter(Instant.now()) }.take(24)
        val tijd = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
        val gewenst = mutableMapOf<String, Triple<String, String, Instant>>()

        komend.firstOrNull { Kompas.verschil(it.richting, nu.richting) > 45 }?.let { o ->
            gewenst["omslag-${o.tijd.epochSecond}"] = Triple(
                context.getString(R.string.melding_omslag_titel, molen.naam),
                context.getString(R.string.melding_omslag_tekst, tijd.format(o.tijd), o.windstreek, nu.windstreek),
                o.tijd.minusSeconds(OMSLAG_VOORAF),
            )
        }
        komend.firstOrNull { Maalweer.oordeel(it) == Maalweer.STILZETTEN }?.let { s ->
            gewenst["storm-${s.tijd.epochSecond}"] = Triple(
                context.getString(R.string.melding_storm_titel, molen.naam),
                context.getString(R.string.melding_storm_tekst, tijd.format(s.tijd), s.beaufort, s.stotenBeaufort),
                s.tijd.minusSeconds(STORM_VOORAF),
            )
        }

        // Verouderde (niet meer verwachte) meldingen intrekken; nog niet afgegeven ervan blijft staan (KEEP).
        val bestaand = runCatching { wm.getWorkInfosByTag(TAG).get() }.getOrDefault(emptyList())
        for (info in bestaand) {
            val naam = info.tags.firstOrNull { it.startsWith("omslag-") || it.startsWith("storm-") } ?: continue
            if (naam !in gewenst && !info.state.isFinished) wm.cancelUniqueWork(naam)
        }
        for ((naam, g) in gewenst) {
            val wacht = maxOf(5L, g.third.epochSecond - Instant.now().epochSecond)
            val werk = OneTimeWorkRequestBuilder<MeldingWorker>()
                .setInitialDelay(wacht, TimeUnit.SECONDS)
                .setInputData(workDataOf("id" to naam, "titel" to g.first, "tekst" to g.second))
                .addTag(TAG).addTag(naam)
                .build()
            wm.enqueueUniqueWork(naam, ExistingWorkPolicy.KEEP, werk)
        }
    }

    internal fun toon(context: Context, id: String, titel: String, tekst: String) {
        if (!magMelden(context)) return
        maakKanaal(context)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val melding = NotificationCompat.Builder(context, KANAAL)
            .setSmallIcon(R.drawable.ic_melding)
            .setContentTitle(titel)
            .setContentText(tekst)
            .setStyle(NotificationCompat.BigTextStyle().bigText(tekst))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id.hashCode(), melding)
        } catch (_: SecurityException) {
        }
    }
}

/** Elk uur: verwachting voor "mijn molen" ophalen en de meldingen bijwerken. */
class WindCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!WindMeldingen.aan(ctx)) return Result.success()
        val molen = MolenStore.van(ctx).mijnMolen ?: return Result.success()
        return try {
            val r = withContext(Dispatchers.IO) { WindService.haal(molen.lat, molen.lon) }
            WindMeldingen.plan(ctx, molen, r.nu, r.verwachting)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

/** Toont één ingeplande melding op het waarschuwingsmoment. */
class MeldingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (WindMeldingen.aan(applicationContext)) {
            WindMeldingen.toon(
                applicationContext,
                inputData.getString("id") ?: return Result.success(),
                inputData.getString("titel").orEmpty(),
                inputData.getString("tekst").orEmpty(),
            )
        }
        return Result.success()
    }
}
