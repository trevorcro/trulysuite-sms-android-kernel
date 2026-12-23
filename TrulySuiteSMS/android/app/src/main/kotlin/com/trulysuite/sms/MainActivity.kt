package com.trulysuite.sms

import io.flutter.embedding.android.FlutterActivity

/**
 * Truly Suite SMS's screen. Opened by another of our apps with
 * "truly.requestRole" = "sms" (Spam Shield + Voicemail recommends it, one
 * tap, for texting missed callers automatically), it asks
 * Android to make it the default SMS app: truly_telephony's plugin does that
 * now for every app with truly_sms (2026-10-22), so nothing of its own here.
 */
class MainActivity : FlutterActivity()
