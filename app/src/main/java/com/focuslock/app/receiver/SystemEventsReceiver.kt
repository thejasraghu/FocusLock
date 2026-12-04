package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.work.WorkScheduler

/**
 * Restores scheduled state after reboot/app update, and re-aligns the midnight job after the user
 * (or the network) changes the clock or time zone. The accessibility service itself is restarted
 * automatically by Android after boot if it was enabled.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                WorkScheduler.ensureScheduled(context)
                WorkScheduler.scheduleMidnight(context)
            }
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> WorkScheduler.scheduleMidnight(context)
        }
    }
}
