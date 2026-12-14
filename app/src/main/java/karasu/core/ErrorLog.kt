package karasu.core

import android.content.Context
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Severity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The app's own record of what went wrong, kept in its private storage so it can be read, copied
 * and exported from Settings > Advanced > Error log, with no logcat or computer needed.
 *
 * Every warning and error that goes through Kermit lands here (the Drive sign-in and backup, the
 * library update, extensions, crashes caught by the global handler). Writes are synchronous, so a
 * crash is on file before the process dies. The file is capped: past [MAX_BYTES] the oldest half
 * is dropped. Tokens, keys, passwords and e-mail addresses are blanked before they are written.
 */
object ErrorLog {

    private const val MAX_BYTES = 512 * 1024
    private const val MAX_STACK_LINES = 40
    const val ENTRY_SEPARATOR = "\n\n"

    @Volatile
    private var file: File? = null
    private val lock = Any()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

    fun init(context: Context) {
        file = File(context.filesDir, "logs/errors.log").apply { parentFile?.mkdirs() }
    }

    val writer: LogWriter = object : LogWriter() {
        override fun isLoggable(tag: String, severity: Severity): Boolean = severity >= Severity.Warn

        override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
            append(severity, message, throwable)
        }
    }

    fun read(): String = synchronized(lock) {
        file?.takeIf { it.exists() }?.readText().orEmpty()
    }

    /** The entries, newest first. */
    fun entries(): List<String> =
        read().split(ENTRY_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }.asReversed()

    fun clear() = synchronized(lock) {
        file?.delete()
        Unit
    }

    private fun append(severity: Severity, message: String, throwable: Throwable?) {
        val target = file ?: return
        val entry = buildString {
            append(dateFormat.format(Date()))
            append(' ')
            append(if (severity >= Severity.Error) "ERRO" else "AVISO")
            append(" · ")
            appendLine(message)
            throwable?.let { appendStack(it) }
        }
        try {
            synchronized(lock) {
                target.appendText(redact(entry.trimEnd()) + ENTRY_SEPARATOR)
                if (target.length() > MAX_BYTES) {
                    val text = target.readText()
                    val cut = text.indexOf(ENTRY_SEPARATOR, text.length / 2)
                    target.writeText(if (cut >= 0) text.substring(cut + ENTRY_SEPARATOR.length) else "")
                }
            }
        } catch (_: Exception) {
            // The log must never be the thing that breaks the app.
        }
    }

    private fun StringBuilder.appendStack(throwable: Throwable) {
        val lines = throwable.stackTraceToString().lineSequence().filter { it.isNotBlank() }.toList()
        lines.take(MAX_STACK_LINES).forEach { appendLine(it) }
        if (lines.size > MAX_STACK_LINES) appendLine("\t… ${lines.size - MAX_STACK_LINES} more")
    }

    private val secrets = listOf(
        Regex("ya29\\.[0-9A-Za-z_\\-.]+") to "<token>",
        Regex("(?i)(bearer\\s+)[^\\s\"']+") to "$1<token>",
        Regex("(?i)((?:access|refresh|id)?_?token|authorization|password|passwd|api_?key|secret|cookie)([\"']?\\s*[:=]\\s*[\"']?)[^\\s\"'&,;}]+") to "$1$2<oculto>",
        Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}") to "<e-mail>",
    )

    internal fun redact(text: String): String =
        secrets.fold(text) { acc, (pattern, replacement) -> pattern.replace(acc, replacement) }
}
