package com.bhojnify.core.service

import com.bhojnify.core.model.Customer

enum class RenewalError(val messageKey: String) {
    INVALID_DATE("invalidDate"),
    BEFORE_JOINING("renewalBeforeJoining"),
    ALREADY_EXPIRED("renewalAlreadyExpired")
}

/**
 * One place for renewal date maths, used by the renew dialog (live preview) and the state manager.
 * A renewal runs from its start date for `durationDays`, so a back-dated start uses up the days that
 * have already passed: start 10 Dec + 30 days, renewed on 20 Dec, leaves 20 days.
 */
object RenewalRules {
    data class Preview(val startDate: String, val newExpiry: String, val daysLeft: Long)

    /** Suggested start: continue from the current expiry while the plan is still running (keeps unused days), else today. */
    fun defaultStart(customer: Customer, today: String): String =
        if (LeaveRules.isIsoDate(customer.expiryDate) && customer.expiryDate > today) customer.expiryDate else today

    fun preview(startDate: String, durationDays: Long, today: String): Preview {
        val newExpiry = DateUtils.addDays(startDate, durationDays)
        return Preview(startDate, newExpiry, DateUtils.daysBetween(today, newExpiry).coerceAtLeast(0))
    }

    fun validate(customer: Customer, startDate: String, durationDays: Long, today: String): RenewalError? = when {
        !LeaveRules.isIsoDate(startDate) -> RenewalError.INVALID_DATE
        startDate < customer.joiningDate -> RenewalError.BEFORE_JOINING
        DateUtils.addDays(startDate, durationDays) < today -> RenewalError.ALREADY_EXPIRED
        else -> null
    }
}
