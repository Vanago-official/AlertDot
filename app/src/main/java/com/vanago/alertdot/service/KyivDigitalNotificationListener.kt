package com.vanago.alertdot.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.vanago.alertdot.app
import com.vanago.alertdot.domain.IncomingMessage

/** Reads alert notifications of the Київ Цифровий app (air raid, drone danger, all clear). */
class KyivDigitalNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != KYIV_DIGITAL_PACKAGE) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val message = extract(sbn) ?: return
        app.notificationSource.submit(message)
    }

    private fun extract(sbn: StatusBarNotification): IncomingMessage? {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()
        if (title.isBlank() && text.isBlank()) return null
        return IncomingMessage(title, text, sbn.postTime, sbn.packageName)
    }

    companion object {
        const val KYIV_DIGITAL_PACKAGE = "com.kyivdigital"
    }
}
