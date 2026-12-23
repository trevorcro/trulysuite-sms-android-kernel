package org.unifiedhub.truly_sms

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.util.Log

/**
 * Stepping aside for another of our texting apps (the user asked,
 * 2026-10-26: "if truly suite sms standalone app is the default sms app then
 * make the voicemail app not appear when you go to share something via
 * sms"). Android lists every app with a SENDTO sms: activity when something
 * is sent "by text", so an app with truly_sms is offered there even while
 * another is the texting app. An app names, in its manifest's
 * <application>, the texting apps it gives way to:
 *
 *     <meta-data android:name="org.unifiedhub.truly_sms.deferTo"
 *         android:value="com.trulysuite.sms" />
 *
 * While one of them is the default SMS app (and this app is not), this app's
 * [SmsLinkActivity] is switched off, so it is not offered; otherwise it is
 * on. Its share door, truly_share_receive's ShareReceiveActivity (Android's
 * share sheet; truly_sms's own SmsShareActivity until 2026-12-18), goes with
 * it (the user asked, 2026-10-27). An app without the meta-data is never touched (Truly Suite SMS).
 *
 * Android offers to make an app the default SMS app only while that activity
 * is on, so truly_telephony switches it back on before asking for the role
 * (PhoneChannel's requestRole, the plugin's askForSmsRole); the next check
 * puts it right again if the user said no.
 *
 * Checked when the app starts (the plugin), and when the texting app changes:
 * Android tells only the old and the new default app
 * (ACTION_DEFAULT_SMS_PACKAGE_CHANGED), so each of our apps that hears it
 * tells our others ([ACTION_CHANGED], only to apps signed with our key, which
 * hold com.trulysuite.permission.SEND_AUTO_REPLY from truly_sms_request).
 * What is shown is read again from the phone each time, never taken from the
 * message, so a stray broadcast changes nothing.
 */
object SmsLinkSwitch {
    private const val TAG = "SmsLinkSwitch"
    const val DEFER_TO = "org.unifiedhub.truly_sms.deferTo"
    const val ACTION_CHANGED = "com.trulysuite.action.SMS_DEFAULT_CHANGED"
    private const val OURS_ONLY = "com.trulysuite.permission.SEND_AUTO_REPLY"
    private const val SHARE_DOOR = "org.unifiedhub.truly_share_receive.ShareReceiveActivity"

    /** Our apps with truly_sms, told when the texting app changes (the manifest's <queries> names them). */
    // Spam Shield + Voicemail is no texting app since the split (the user
    // asked, 2026-11-16): Truly Suite SMS is our only one now.
    private val ourTextingApps = listOf("com.trulysuite.sms")

    /** Shows or hides this app's "text with" door, as the texting app now in use says. */
    fun update(context: Context) {
        val deferTo = deferTo(context)
        if (deferTo.isEmpty()) return
        val texting = try {
            Telephony.Sms.getDefaultSmsPackage(context)
        } catch (e: Exception) {
            null
        }
        val hide = texting != null && texting != context.packageName && texting in deferTo
        setShown(context, !hide)
    }

    /** Tells our other texting apps to check again. */
    fun tellOthers(context: Context) {
        for (app in ourTextingApps) {
            if (app == context.packageName) continue
            try {
                context.sendBroadcast(Intent(ACTION_CHANGED).setPackage(app), OURS_ONLY)
            } catch (e: Exception) {
                Log.w(TAG, "tell $app: $e")
            }
        }
    }

    private fun setShown(context: Context, shown: Boolean) {
        setShown(context, ComponentName(context, SmsLinkActivity::class.java), shown)
        // The share door, truly_share_receive's (named, not linked: another
        // plugin's class). In Truly Suite SMS it takes only "by text" kinds.
        setShown(context, ComponentName(context.packageName, SHARE_DOOR), shown)
    }

    private fun setShown(context: Context, door: ComponentName, shown: Boolean) {
        val wanted = if (shown) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        val pm = context.packageManager
        try {
            if (pm.getComponentEnabledSetting(door) != wanted) {
                pm.setComponentEnabledSetting(door, wanted, PackageManager.DONT_KILL_APP)
            }
        } catch (e: Exception) {
            Log.w(TAG, "set: $e")
        }
    }

    private fun deferTo(context: Context): Set<String> = try {
        @Suppress("DEPRECATION")
        context.packageManager
            .getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
            .metaData?.getString(DEFER_TO)
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
            .orEmpty()
    } catch (e: Exception) {
        emptySet()
    }
}

/**
 * The texting app changed: Android's word to the old and the new default app,
 * or one of our apps passing it on ([SmsLinkSwitch.ACTION_CHANGED]).
 */
class SmsDefaultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Telephony.Sms.Intents.ACTION_DEFAULT_SMS_PACKAGE_CHANGED -> {
                SmsLinkSwitch.update(context)
                SmsLinkSwitch.tellOthers(context)
            }
            SmsLinkSwitch.ACTION_CHANGED -> SmsLinkSwitch.update(context)
        }
    }
}
