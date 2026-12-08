package com.personalvault.app.core.platform

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import java.nio.CharBuffer

/**
 * Copies sensitive or non-sensitive values to the system clipboard and clears secrets after a timeout.
 */
interface ClipboardController {
    fun copySecret(label: String, secret: CharArray, clearAfterSeconds: Long)
    fun copyText(label: String, text: String, clearAfterSeconds: Long? = null)
    fun clear()
}

class AndroidClipboardController(
    context: Context
) : ClipboardController {

    private val clipboardManager =
        context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingClearRunnable: Runnable? = null

    override fun copySecret(label: String, secret: CharArray, clearAfterSeconds: Long) {
        try {
            val clip = ClipData.newPlainText(label, CharBuffer.wrap(secret))
            markSensitive(clip)
            setPrimaryClipAndScheduleClear(clip, clearAfterSeconds)
        } finally {
            secret.fill('\u0000')
        }
    }

    override fun copyText(label: String, text: String, clearAfterSeconds: Long?) {
        val clip = ClipData.newPlainText(label, text)
        setPrimaryClipAndScheduleClear(clip, clearAfterSeconds)
    }

    @Synchronized
    override fun clear() {
        pendingClearRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingClearRunnable = null
        mainHandler.post {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboardManager.clearPrimaryClip()
            } else {
                clipboardManager.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
    }

    @Synchronized
    private fun setPrimaryClipAndScheduleClear(clip: ClipData, clearAfterSeconds: Long?) {
        pendingClearRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingClearRunnable = null

        clipboardManager.setPrimaryClip(clip)

        if (clearAfterSeconds != null && clearAfterSeconds > 0L) {
            val runnable = Runnable { clear() }
            pendingClearRunnable = runnable
            mainHandler.postDelayed(runnable, clearAfterSeconds * 1_000L)
        }
    }

    private fun markSensitive(clip: ClipData) {
        val extras = PersistableBundle().apply {
            val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ClipDescription.EXTRA_IS_SENSITIVE
            } else {
                "android.content.extra.IS_SENSITIVE"
            }
            putBoolean(key, true)
        }
        clip.description.extras = extras
    }
}
