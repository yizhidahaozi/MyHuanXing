package com.myhuanxing.app.manager.log

import android.content.Context
import android.content.SharedPreferences
import com.myhuanxing.app.data.KEY_RUN_LOG_ENABLED
import com.myhuanxing.app.data.SHARED_PREFS_FILE
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Optional, local-only diagnostic run log.
 *
 * Off by default. Nothing is ever uploaded or sent over the network — entries are appended to a
 * plain file in the app's private storage and can be cleared by the user at any time. It exists
 * to answer "what actually happened on this device" for compatibility problems that cannot be
 * reproduced off-device (su/appops results, test-provider creation, engine start/stop, update
 * checks). Entries may contain the target coordinate, so treat the log as sensitive.
 *
 * Deliberately dependency-light: it reads the same SharedPreferences file the repository uses,
 * but does not depend on the repository (avoiding init-order cycles) or on Xposed.
 */
object RunLog {
    enum class Level(val short: String) { INFO("I"), WARN("W"), ERROR("E") }

    private const val LOG_FILE = "run_log.txt"
    private const val MAX_LINES = 600
    private const val TRIM_TO = 400

    private val lock = Any()
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    private var file: File? = null
    private var lineCount = 0

    @Volatile
    private var enabled = false

    /** Call once from Application.onCreate before any log() calls. */
    fun init(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            appContext = app
            prefs = app.getSharedPreferences(SHARED_PREFS_FILE, Context.MODE_PRIVATE)
            enabled = prefs!!.getBoolean(KEY_RUN_LOG_ENABLED, false)
            file = File(app.filesDir, LOG_FILE)
            lineCount = if (file!!.exists()) runCatching { file!!.readLines().size }.getOrDefault(0) else 0
        }
    }

    fun isEnabled(): Boolean = enabled

    fun setEnabled(value: Boolean) {
        // Record the transition itself regardless of the previous state.
        appendLine("I/RunLog  ${if (value) "logging enabled" else "logging disabled"}")
        synchronized(lock) {
            enabled = value
            prefs?.edit()?.putBoolean(KEY_RUN_LOG_ENABLED, value)?.apply()
        }
    }

    fun i(tag: String, message: String) = log(Level.INFO, tag, message)
    fun w(tag: String, message: String) = log(Level.WARN, tag, message)
    fun e(tag: String, message: String) = log(Level.ERROR, tag, message)

    private fun log(level: Level, tag: String, message: String) {
        if (!enabled) return
        appendLine("${level.short}/$tag  $message")
    }

    /** Appends one pre-formatted entry and keeps the file bounded. Caller handles gating. */
    private fun appendLine(body: String) {
        val target = file ?: return
        val line = "${timeFormat.format(Date())} $body"
        synchronized(lock) {
            runCatching {
                target.appendText(line + "\n")
                lineCount++
                if (lineCount > MAX_LINES) {
                    val keep = target.readLines().takeLast(TRIM_TO)
                    target.writeText(keep.joinToString("\n", postfix = "\n"))
                    lineCount = keep.size
                }
            }
        }
    }

    /** Full log text, newest last. Safe to call with logging on or off. */
    fun readAll(): String = synchronized(lock) {
        val target = file ?: return emptyLine()
        if (!target.exists()) return emptyLine()
        runCatching { target.readText() }.getOrDefault(emptyLine())
    }

    fun clear() {
        synchronized(lock) {
            file?.let { runCatching { it.writeText("") } }
            lineCount = 0
        }
        log(Level.INFO, "RunLog", "log cleared")
    }

    private fun emptyLine(): String = ""
}
