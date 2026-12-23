package org.unifiedhub.truly_sms

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.flutter.embedding.engine.plugins.FlutterPlugin

/**
 * truly_sms on Android (the user asked, 2026-10-22: "GROUP PACKAGES BASED ON
 * WHAT GOOGLE PLAY STORE ALLOWS"): what makes an app able to be the phone's
 * default SMS app is this package's manifest alone, the SMS permissions and
 * the SMS role's parts (texts and picture messages arriving, quick replies,
 * texts our other apps ask it to send). Their code is truly_telephony's
 * (SmsStore.kt, MmsStore.kt, AutoReplies.kt), shared there with call
 * blocking; the channels too. So this plugin is here for its manifest, for
 * [SmsLinkActivity], and to check at start whether that door shows
 * ([SmsLinkSwitch], 2026-10-26). What is shared to the app "by text" comes
 * through truly_share_receive since 2026-12-18 (the manifest gives its
 * ShareReceiveActivity the MIME types; this plugin's `trulysuite/sms_share`
 * channel and SmsShareActivity were its first copy).
 */
class TrulySmsPlugin : FlutterPlugin {
    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        SmsLinkSwitch.update(binding.applicationContext)
        SmsLinkSwitch.tellOthers(binding.applicationContext)
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {}
}

/**
 * The SMS role's own door: Android offers the default SMS app only to an app
 * with an activity for SENDTO sms:/smsto:/mms:/mmsto:. A plugin cannot put
 * intent filters on the app's launcher activity, so this one has them and
 * hands each intent on, as it came, to the app's own screen, where
 * truly_telephony's PhoneChannel reads it (actionOf). No window of its own.
 * truly_dialer's DialLinkActivity is the phone role's (DIAL, tel:).
 */
class SmsLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val came = intent
        val onward = (packageManager.getLaunchIntentForPackage(packageName) ?: Intent().setPackage(packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply {
                action = came?.action
                data = came?.data
                came?.extras?.let { putExtras(it) }
            }
        try {
            startActivity(onward)
        } finally {
            finish()
        }
    }
}
