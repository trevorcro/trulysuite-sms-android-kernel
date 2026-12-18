package org.unifiedhub.truly_sms

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import java.io.File

/**
 * Things shared to the app by text (the user asked, 2026-10-27: "When
 * sharing in android, truly one should appear, same with sms app and
 * spamblocker"): Android's share sheet hands [SmsShareActivity] words, or
 * pictures, videos and sound (ACTION_SEND / ACTION_SEND_MULTIPLE). Each file
 * is copied into the app's cache here, while the sharing app's permission to
 * read it lasts, and the app's own screen is opened with [ACTION] and the
 * words and the copies' paths; Dart asks who to send it to (truly_sms's
 * SmsOpenings) and opens that conversation with it all in, unsent.
 */
object SmsShare {
    private const val TAG = "SmsShare"
    const val CHANNEL = "trulysuite/sms_share"
    const val ACTION = "org.unifiedhub.truly_sms.SHARE"
    private const val EXTRA_TEXT = "truly.share.text"
    private const val EXTRA_PATHS = "truly.share.paths"
    private const val EXTRA_MIMES = "truly.share.mimes"
    private const val EXTRA_LEFT_OUT = "truly.share.leftOut"

    /** Larger than any text could carry: left out, not copied. */
    private const val MAX_BYTES = 100L * 1024 * 1024

    /** The app's own screen, opened with what [came] shared; null when nothing came. */
    fun onward(context: Context, came: Intent): Intent? {
        val subject = came.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        var text = came.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (subject.isNotEmpty() && !text.contains(subject)) {
            text = if (text.isEmpty()) subject else "$subject\n$text"
        }
        val uris = streams(came)
        val folder = File(context.cacheDir, "sms_shared").apply { mkdirs() }
        tidy(folder)
        val paths = ArrayList<String>()
        val mimes = ArrayList<String>()
        var leftOut = 0
        uris.forEachIndexed { i, uri ->
            val copied = copy(context, uri, came.type, folder, i)
            if (copied == null) {
                leftOut++
            } else {
                paths.add(copied.first)
                mimes.add(copied.second)
            }
        }
        if (text.isEmpty() && paths.isEmpty() && leftOut == 0) return null
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setPackage(context.packageName)
        return launch
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setAction(ACTION)
            .putExtra(EXTRA_TEXT, text)
            .putStringArrayListExtra(EXTRA_PATHS, paths)
            .putStringArrayListExtra(EXTRA_MIMES, mimes)
            .putExtra(EXTRA_LEFT_OUT, leftOut)
    }

    /**
     * What [intent] shared, for Dart (text, paths, mimes, leftOut), or null
     * when it is no share. Taken once: the intent is made a plain opening,
     * so a second look (a rotation, Recents) shares nothing again.
     */
    fun take(intent: Intent?): Map<String, Any?>? {
        if (intent == null || intent.action != ACTION) return null
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
        val shared = mapOf(
            "text" to intent.getStringExtra(EXTRA_TEXT).orEmpty(),
            "paths" to (intent.getStringArrayListExtra(EXTRA_PATHS) ?: arrayListOf<String>()),
            "mimes" to (intent.getStringArrayListExtra(EXTRA_MIMES) ?: arrayListOf<String>()),
            "leftOut" to intent.getIntExtra(EXTRA_LEFT_OUT, 0),
        )
        intent.action = Intent.ACTION_MAIN
        intent.removeExtra(EXTRA_TEXT)
        intent.removeExtra(EXTRA_PATHS)
        intent.removeExtra(EXTRA_MIMES)
        intent.removeExtra(EXTRA_LEFT_OUT)
        return shared
    }

    /** The files [came] shares: EXTRA_STREAM (one or a list), else its ClipData. */
    private fun streams(came: Intent): List<Uri> {
        val found = LinkedHashSet<Uri>()
        try {
            if (came.action == Intent.ACTION_SEND_MULTIPLE) {
                val list: List<Uri>? = if (Build.VERSION.SDK_INT >= 33) {
                    came.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    came.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                }
                list?.let { found.addAll(it) }
            } else {
                val one: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                    came.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    came.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                one?.let { found.add(it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "streams: $e")
        }
        if (found.isEmpty()) {
            came.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { found.add(it) }
            }
        }
        return found.toList()
    }

    /** [uri] copied into [folder]: its path and type, or null when it could not be read. */
    private fun copy(context: Context, uri: Uri, sharedType: String?, folder: File, i: Int): Pair<String, String>? {
        return try {
            val resolver = context.contentResolver
            var name: String? = null
            var size = -1L
            if (uri.scheme == "content") {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use {
                        if (it.moveToFirst()) {
                            val n = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val s = it.getColumnIndex(OpenableColumns.SIZE)
                            if (n >= 0) name = it.getString(n)
                            if (s >= 0 && !it.isNull(s)) size = it.getLong(s)
                        }
                    }
            }
            if (size > MAX_BYTES) return null
            val fileName = (name ?: uri.lastPathSegment ?: "shared")
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .takeLast(80)
            var mime = resolver.getType(uri)
            if (mime.isNullOrEmpty() || mime == "application/octet-stream") {
                val ext = fileName.substringAfterLast('.', "").lowercase()
                mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    ?: sharedType?.takeIf { !it.contains('*') }
                    ?: "application/octet-stream"
            }
            val copy = File(folder, "${System.currentTimeMillis()}-$i-$fileName")
            val input = resolver.openInputStream(uri) ?: return null
            input.use { from -> copy.outputStream().use { to -> from.copyTo(to) } }
            if (copy.length() > MAX_BYTES) {
                copy.delete()
                return null
            }
            Pair(copy.absolutePath, mime)
        } catch (e: Exception) {
            Log.w(TAG, "copy $uri: $e")
            null
        }
    }

    /** Copies from earlier shares, gone after a day. */
    private fun tidy(folder: File) {
        val dayAgo = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        folder.listFiles()?.forEach { if (it.lastModified() < dayAgo) it.delete() }
    }
}

/**
 * Android's share sheet's door into the app (ACTION_SEND and
 * ACTION_SEND_MULTIPLE, truly_sms's manifest): copies what came
 * ([SmsShare.onward]) off the main thread, opens the app's own screen with
 * it, and is gone. No window of its own. Switched off with
 * [SmsLinkActivity] while the app gives way to another of ours
 * ([SmsLinkSwitch]).
 */
class SmsShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val came = intent
        if (came == null) {
            finish()
            return
        }
        val context = applicationContext
        Thread {
            val onward = try {
                SmsShare.onward(context, came)
            } catch (e: Exception) {
                Log.w("SmsShare", "share: $e")
                null
            }
            runOnUiThread {
                try {
                    if (onward != null) startActivity(onward)
                } catch (e: Exception) {
                    Log.w("SmsShare", "open: $e")
                } finally {
                    finish()
                }
            }
        }.start()
    }
}
