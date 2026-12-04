package com.focuslock.app.domain

import java.time.LocalDate

data class DayTotal(val date: LocalDate, val totalMs: Long)

data class AppUsageRow(
    val packageName: String,
    val label: String,
    val usedMs: Long,
    val limitMs: Long?,
) {
    val fraction: Float
        get() = if (limitMs == null || limitMs <= 0L) 0f else (usedMs.toFloat() / limitMs.toFloat())
    val isOverLimit: Boolean get() = limitMs != null && usedMs >= limitMs
    val remainingMs: Long get() = if (limitMs == null) 0L else (limitMs - usedMs).coerceAtLeast(0L)
}

enum class BlockReason { DAILY_LIMIT, FOCUS_MODE }

/** The result of asking "may this app be used right now?". */
data class Evaluation(
    val packageName: String,
    val reason: BlockReason?,
    val usedMs: Long,
    val limitMs: Long?,
    val overrideUntil: Long?,
    val focusEndsAt: Long?,
    /** How long until this decision could change (limit reached, override ends, focus ends, midnight). */
    val recheckInMs: Long?,
) {
    val isBlocked: Boolean get() = reason != null
    val remainingMs: Long? get() = limitMs?.let { (it - usedMs).coerceAtLeast(0L) }

    companion object {
        fun allowed(packageName: String) = Evaluation(packageName, null, 0L, null, null, null, null)
    }
}

data class OverrideStatus(
    val enabled: Boolean,
    val usedToday: Int,
    val maxPerDay: Int,
    val minutes: Int,
    val requireConfirmation: Boolean,
    /** True when Focus Mode forbids overrides for this block. */
    val blockedByFocusPolicy: Boolean,
) {
    val remaining: Int get() = (maxPerDay - usedToday).coerceAtLeast(0)
    val canOverride: Boolean get() = enabled && !blockedByFocusPolicy && remaining > 0
}
