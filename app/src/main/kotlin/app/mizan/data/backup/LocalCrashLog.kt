// Copyright (c) 2026 Mizan contributors
package app.mizan.data.backup

import java.io.File
import java.io.FileOutputStream
import java.time.Instant

/** Local diagnostics deliberately exclude exception messages and user-entered values. */
object LocalCrashLog {
    fun sanitized(error: Throwable): String =
        buildString {
            appendLine(Instant.now())
            generateSequence(error) { it.cause }.take(8).forEach { cause ->
                appendLine(cause.javaClass.name)
                cause.stackTrace.take(40).forEach { appendLine("  at $it") }
            }
        }

    fun write(
        directory: File,
        error: Throwable,
    ) {
        synchronized(this) {
            check(directory.exists() || directory.mkdirs()) { "Could not create local log directory." }
            val destination = File(directory, "crash.log")
            FileOutputStream(destination, true).use { stream ->
                stream.write(sanitized(error).toByteArray(Charsets.UTF_8))
                stream.fd.sync()
            }
            if (destination.length() > MAX_LOG_BYTES) {
                val bytes = destination.readBytes()
                val tail = String(bytes, bytes.size - MAX_LOG_BYTES.toInt(), MAX_LOG_BYTES.toInt(), Charsets.UTF_8)
                // Start at the next whole entry so rotation never leaves half of one.
                val next = ENTRY_START.find(tail)?.range?.first ?: tail.length
                FileOutputStream(destination, false).use { stream ->
                    stream.write(tail.substring(next).toByteArray(Charsets.UTF_8))
                    stream.fd.sync()
                }
            }
        }
    }

    fun export(
        directory: File,
        destination: File,
        version: String,
    ): File {
        destination.parentFile?.mkdirs()
        val file = File(directory, "crash.log")
        destination.writeText("Mizan $version\n" + if (file.exists()) file.readText() else "No local crash events.\n")
        return destination
    }

    const val MAX_LOG_BYTES = 64 * 1024L
    private val ENTRY_START = Regex("(?m)^\\d{4}-\\d{2}-\\d{2}T")
}
