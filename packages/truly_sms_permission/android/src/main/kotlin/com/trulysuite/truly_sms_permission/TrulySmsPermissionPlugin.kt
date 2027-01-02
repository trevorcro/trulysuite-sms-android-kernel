package com.trulysuite.truly_sms_permission

import io.flutter.embedding.engine.plugins.FlutterPlugin

/**
 * Nothing to do: truly_sms_permission is a plugin only so its manifest's
 * READ_SMS and SEND_SMS reach the app that depends on it. Asking is
 * truly_permissions' (TrulyAccess.sms), from Dart.
 */
class TrulySmsPermissionPlugin : FlutterPlugin {
    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {}

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {}
}
