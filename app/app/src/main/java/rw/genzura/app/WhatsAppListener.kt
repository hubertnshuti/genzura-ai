package rw.genzura.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/**
 * Optional automatic protection. When the user allows notification access, Android shows Genzura
 * the notifications of WhatsApp. We only look for links in them, check each link on the phone and
 * show a warning if it looks like a scam. Nothing is stored except the checked link in History.
 */
class WhatsAppListener : NotificationListenerService() {

    private val whatsAppPackages = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val alreadyChecked = mutableSetOf<String>()       // used by the worker only
    private val worker = Executors.newSingleThreadExecutor()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in whatsAppPackages) return
        if (!Storage.isProtectionOn(this)) return

        val extras = sbn.notification.extras
        val text = StringBuilder()
        text.append(extras.getCharSequence(Notification.EXTRA_TEXT) ?: "").append(' ')
        text.append(extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: "").append(' ')
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { text.append(it).append(' ') }

        worker.execute { checkAll(text.toString()) }
    }

    private fun checkAll(text: String) {
        for (link in LinkChecker.findLinks(this, text)) {
            if (!alreadyChecked.add(link)) continue
            val result = LinkChecker.check(this, link, source = "WhatsApp") ?: continue
            Storage.addToHistory(this, result)
            if (result.isScam) Notifier.warn(this, result)
        }
        if (alreadyChecked.size > 500) alreadyChecked.clear()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        fun isAllowed(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun component(context: Context) = ComponentName(context, WhatsAppListener::class.java)
    }
}

/** Shows Genzura's own warning notifications. */
object Notifier {
    private const val CHANNEL = "genzura_warnings"

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun warn(context: Context, result: CheckResult) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, t("Scam link warnings", "Imiburo kuri linki z'abatekamutwe"), NotificationManager.IMPORTANCE_HIGH)
        )
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_URL, result.url)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, result.url.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFDA5420.toInt())
            .setContentTitle(t("Possible scam link (${result.riskPercent}% risk)", "Linki ishobora kuba iy'abatekamutwe (ibyago ${result.riskPercent}%)"))
            .setContentText(t("${result.host} looks like a phishing link. Do not open it or enter your PIN.", "${result.host} isa n'iy'abatekamutwe. Ntuyifungure kandi ntutange PIN yawe."))
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    t(
                        "${result.host} looks like a phishing link (${result.riskPercent}% risk). " +
                            "Do not open it, and never share your MoMo PIN or bank password.",
                        "${result.host} isa n'iy'abatekamutwe (ibyago ${result.riskPercent}%). " +
                            "Ntuyifungure, kandi ntugatange PIN ya MoMo cyangwa ijambobanga rya banki."
                    )
                )
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(result.url.hashCode(), notification)
        } catch (e: SecurityException) {
            // permission was removed by the user
        }
    }
}
