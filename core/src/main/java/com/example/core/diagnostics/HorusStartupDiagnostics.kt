package com.example.core.diagnostics

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

data class StartupWarningItem(
  val subsystem: String,
  val summary: String,
  val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Local-only HORUS startup milestone & crash diagnostic logger.
 * Persists redacted diagnostic records inside HORUS_SANDBOX/Logs/horus_startup_diagnostics.log
 * without ever writing secrets, keys, passwords, tokens, or private user file contents.
 */
object HorusStartupDiagnostics {
  private const val LOG_DIR = "HORUS_SANDBOX/Logs"
  private const val LOG_FILE = "horus_startup_diagnostics.log"
  private const val MAX_LOG_BYTES = 256 * 1024L

  private val lock = Any()
  private val handlerInstalled = AtomicBoolean(false)
  private val milestones = CopyOnWriteArrayList<String>()

  @Volatile
  var lastStage: String = "PRE_INIT"
    private set

  fun diagnosticLogFile(context: Context): File {
    val dir = File(context.applicationContext.filesDir, LOG_DIR)
    if (!dir.exists()) {
      runCatching { dir.mkdirs() }
    }
    return File(dir, LOG_FILE)
  }

  fun installUncaughtExceptionHandler(context: Context) {
    if (!handlerInstalled.compareAndSet(false, true)) return
    val appContext = context.applicationContext
    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    if (previousHandler is HorusUncaughtHandler) return

    Thread.setDefaultUncaughtExceptionHandler(
      HorusUncaughtHandler(appContext, previousHandler),
    )
    recordMilestone(
      appContext,
      "DIAGNOSTICS_READY",
      "SDK=${Build.VERSION.SDK_INT} model=${redactText(Build.MODEL ?: "unknown")}",
    )
  }

  fun recordMilestone(context: Context, stage: String, detail: String = "") {
    lastStage = stage
    val entry = formatEntry("INFO", stage, redactText(detail))
    milestones.add(entry)
    while (milestones.size > 40) {
      milestones.removeAt(0)
    }
    appendLogLine(context, entry)
  }

  fun recordSubsystemFailure(context: Context, subsystem: String, throwable: Throwable) {
    val cls = throwable::class.java.simpleName.ifBlank { "Throwable" }
    val msg = redactText(throwable.message ?: "no detail")
    val topFrame = throwable.stackTrace.firstOrNull()?.let { "${it.className}.${it.methodName}:${it.lineNumber}" } ?: "unknown"
    val entry = formatEntry(
      level = "WARN",
      stage = "SUBSYSTEM_$subsystem",
      message = "$cls: $msg @ $topFrame",
    )
    milestones.add(entry)
    appendLogLine(context, entry)
  }

  fun recordFatalException(context: Context, threadName: String, throwable: Throwable) {
    val sw = StringWriter()
    PrintWriter(sw).use { pw ->
      throwable.printStackTrace(pw)
    }
    val redactedTrace = redactText(sw.toString())
      .lineSequence()
      .take(40)
      .joinToString("\n")
    val header = formatEntry(
      level = "FATAL",
      stage = lastStage,
      message = "thread=$threadName sdk=${Build.VERSION.SDK_INT} ${throwable::class.java.name}: ${redactText(throwable.message ?: "")}",
    )
    appendLogLine(context, "$header\n$redactedTrace\n---")
  }

  fun formatRedactedError(throwable: Throwable): String {
    val cls = throwable::class.java.simpleName.ifBlank { "Error" }
    val msg = redactText(throwable.message ?: "Unexpected initialization error")
    return "$cls: $msg"
  }

  fun readRecentDiagnostics(context: Context, maxLines: Int = 60): String {
    return runCatching {
      val file = diagnosticLogFile(context)
      if (!file.exists()) {
        milestones.takeLast(maxLines).joinToString("\n")
      } else {
        file.readLines().takeLast(maxLines).joinToString("\n")
      }
    }.getOrDefault(milestones.takeLast(maxLines).joinToString("\n"))
  }

  fun redactText(input: String): String {
    if (input.isBlank()) return input
    return input
      .replace(Regex("(content|file)://[^\\s\\],)]+"), "<redacted-uri>")
      .replace(Regex("(?i)(password|passphrase|secret|token|apikey|api_key|keymaterial)\\s*[:=]\\s*[^\\s,;]+"), "$1=<redacted>")
      .replace(Regex("\\b[a-fA-F0-9]{40,}\\b"), "<redacted-hex>")
      .take(600)
  }

  private fun formatEntry(level: String, stage: String, message: String): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
    return if (message.isBlank()) {
      "[$stamp] [$level] stage=$stage"
    } else {
      "[$stamp] [$level] stage=$stage | $message"
    }
  }

  private fun appendLogLine(context: Context, line: String) {
    synchronized(lock) {
      runCatching {
        val file = diagnosticLogFile(context)
        if (file.exists() && file.length() > MAX_LOG_BYTES) {
          val tail = file.readLines().takeLast(120).joinToString("\n") + "\n"
          file.writeText(tail)
        }
        file.appendText(line + "\n")
      }
    }
  }

  private class HorusUncaughtHandler(
    private val appContext: Context,
    private val delegate: Thread.UncaughtExceptionHandler?,
  ) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, throwable: Throwable) {
      runCatching {
        recordFatalException(appContext, thread.name, throwable)
      }
      delegate?.uncaughtException(thread, throwable)
    }
  }
}
