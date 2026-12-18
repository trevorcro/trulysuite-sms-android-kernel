package org.unifiedhub.truly_sms

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.PluginRegistry

/**
 * truly_sms on Android (the user asked, 2026-10-22: "GROUP PACKAGES BASED ON
 * WHAT GOOGLE PLAY STORE ALLOWS"): what makes an app able to be the phone's
 * default SMS app is this package's manifest alone, the SMS permissions and
 * the SMS role's parts (texts and picture messages arriving, quick replies,
 * texts our other apps ask it to send). Their code is truly_telephony's
 * (SmsStore.kt, MmsStore.kt, AutoReplies.kt), shared there with call
 * blocking; the channels too. So this plugin is here for its manifest, for
 * [SmsLinkActivity], to check at start whether that door shows
 * ([SmsLinkSwitch], 2026-10-26), and for what is shared to the app
 * ([SmsShareActivity], 2026-10-27) on `trulysuite/sms_share`:
 *
 *     pending -> what the app was opened to share ([SmsShare.take]), once
 *     shared(map) -> (to Dart) the app, already running, was shared to
 */
class TrulySmsPlugin : FlutterPlugin, ActivityAware, PluginRegistry.NewIntentListener {
    private var channel: MethodChannel? = null
    private var activity: ActivityPluginBinding? = null

    /** What the app was opened to share, until Dart asks. */
    private var pending: Map<String, Any?>? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        SmsLinkSwitch.update(binding.applicationContext)
        SmsLinkSwitch.tellOthers(binding.applicationContext)
        channel = MethodChannel(binding.binaryMessenger, SmsShare.CHANNEL).also {
            it.setMethodCallHandler { call, result ->
                when (call.method) {
                    "pending" -> {
                        result.success(pending)
                        pending = null
                    }
                    else -> result.notImplemented()
                }
            }
        }
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel?.setMethodCallHandler(null)
        channel = null
    }

    override fun onAttachedToActivity(binding: ActivityPluginBinding) {
        attach(binding)
        SmsShare.take(binding.activity.intent)?.let { pending = it }
    }

    // A rotation: the same intent, already taken.
    override fun onReattachedToActivityForConfigChanges(binding: ActivityPluginBinding) = attach(binding)

    override fun onDetachedFromActivityForConfigChanges() = detach()

    override fun onDetachedFromActivity() = detach()

    private fun attach(binding: ActivityPluginBinding) {
        activity = binding
        binding.addOnNewIntentListener(this)
    }

    private fun detach() {
        activity?.removeOnNewIntentListener(this)
        activity = null
    }

    override fun onNewIntent(intent: Intent): Boolean {
        val shared = SmsShare.take(intent) ?: return false
        channel?.invokeMethod("shared", shared)
        return false
    }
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
