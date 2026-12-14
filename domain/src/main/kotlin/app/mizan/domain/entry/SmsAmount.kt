// Copyright (c) 2026 Mizan contributors
package app.mizan.domain.entry

/** A bank message whose amount was not read is stored as [NOT_READ], which no parsed amount can be. */
object SmsAmount {
    const val NOT_READ = 0L

    fun stored(parsed: Long?): Long = parsed ?: NOT_READ

    /** The one decision of whether a stored draft's amount was read. */
    fun isRead(storedMinor: Long): Boolean = storedMinor > NOT_READ
}
