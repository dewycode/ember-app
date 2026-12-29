package com.example.data.model

import java.util.Date

/**
 * Pure-Kotlin timestamp value replacing com.google.firebase.Timestamp so WILLGUARD
 * has zero runtime dependency on Firebase while keeping identical date/millis semantics.
 */
data class LocalTimestamp(
    val seconds: Long,
    val nanoseconds: Int = 0
) : Comparable<LocalTimestamp> {
    constructor(date: Date) : this(
        seconds = Math.floorDiv(date.time, 1000L),
        nanoseconds = (Math.floorMod(date.time, 1000L) * 1_000_000L).toInt()
    )

    fun toDate(): Date {
        val millis = seconds * 1000L + (nanoseconds / 1_000_000L)
        return Date(millis)
    }

    override fun compareTo(other: LocalTimestamp): Int {
        val cmp = seconds.compareTo(other.seconds)
        return if (cmp != 0) cmp else nanoseconds.compareTo(other.nanoseconds)
    }

    companion object {
        fun now(): LocalTimestamp = LocalTimestamp(Date())
    }
}
