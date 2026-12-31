package io.github.realmrlogan.treehouse

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import io.github.realmrlogan.treehouse.device.SelfSetup
import io.github.realmrlogan.treehouse.device.SelfSetup.Problem
import kotlin.concurrent.thread

private const val CHANNEL = "setup"
private const val CODE = "code"
private const val STATUS = 1
private const val QUESTION = 2

/**
 * Takes the pairing code in a notification, because Android closes the page with the code as soon as it is left. Then it
 * runs the setup, with the result in the notification again.
 */
class SetupService : Service() {
    private val setup get() = treehouse.selfSetup

    override fun onBind(intent: Intent) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val status = notification(getString(R.string.pair_running)).build()
        startForeground(STATUS, status, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        if (setup.state == SelfSetup.State.Running) return START_NOT_STICKY
        cancel(this)
        val typed = intent?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(CODE)
        val code = typed?.filter(Char::isDigit)?.toString().orEmpty()
        setup.state = SelfSetup.State.Running
        thread {
            val problem = if (code.length == 6) setup.run(code) else Problem.WRONG_CODE
            mainExecutor.execute { finish(problem) }
        }
        return START_NOT_STICKY
    }

    /** Android allows this for three minutes, which only a hanging connection could reach. */
    override fun onTimeout(startId: Int) = finish(Problem.NO_CONNECTION)

    private fun finish(problem: Problem?) {
        // After a timeout, the answer can still arrive.
        if (setup.state != SelfSetup.State.Running) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        setup.state = if (problem == null) SelfSetup.State.Idle else SelfSetup.State.Failed(problem)
        if (problem == null) {
            // Android lets the app in control of the device come to the front by itself, but the notifications can cover it.
            startActivity(treehouseIntent())
            sayDone()
        } else {
            ask(this, getString(problem.text))
        }
        stopSelf()
    }

    private fun sayDone() {
        val open = PendingIntent.getActivity(this, 0, treehouseIntent(), PendingIntent.FLAG_IMMUTABLE)
        val done = notification(getString(R.string.pair_done)).setContentIntent(open).setAutoCancel(true).setOngoing(false)
        manager(this).notify(QUESTION, done.build())
    }

    private fun treehouseIntent() = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    companion object {
        /** Shows the notification that takes the code. */
        fun ask(context: Context, text: String = context.getString(R.string.pair_notification)) {
            val field = RemoteInput.Builder(CODE).setLabel(context.getString(R.string.pair_code)).build()
            // Mutable, because Android adds the code to it.
            val answer = PendingIntent.getForegroundService(
                context, 0, Intent(context, SetupService::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val icon = Icon.createWithResource(context, R.drawable.icon)
            val action = Notification.Action.Builder(icon, context.getString(R.string.pair_enter), answer)
                .addRemoteInput(field)
                .build()
            manager(context).notify(QUESTION, context.notification(text).addAction(action).build())
        }

        fun cancel(context: Context) = manager(context).cancel(QUESTION)

        private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

        private fun Context.notification(text: String): Notification.Builder {
            manager(this).createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.pair_channel), NotificationManager.IMPORTANCE_HIGH),
            )
            return Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle(getString(R.string.pair_title))
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setOngoing(true)
        }
    }
}

/** What to do about it, for the notification. It stands on top of Android's page, where the next code appears. */
private val Problem.text get() = when (this) {
    Problem.WRONG_CODE -> R.string.pair_wrong
    Problem.NO_CODE_OPEN -> R.string.pair_no_code
    Problem.NO_CONNECTION -> R.string.pair_no_connection
    Problem.ACCOUNTS -> R.string.pair_accounts
    Problem.REFUSED -> R.string.pair_refused
}
