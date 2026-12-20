package com.bhojnify.core.service

import com.bhojnify.core.model.Customer
import com.bhojnify.core.model.LeaveRequest
import com.bhojnify.core.model.LeaveStatus
import com.bhojnify.core.model.OwnerPolicies

enum class LeaveError(val messageKey: String) {
    NO_CUSTOMER("leaveRequiredMessage"),
    INVALID_DATE("invalidDate"),
    END_BEFORE_START("leaveEndBeforeStart"),
    BEFORE_JOINING("leaveBeforeJoining"),
    AFTER_EXPIRY("leaveAfterExpiry"),
    IN_FUTURE("leaveInFuture"),
    LIMIT_EXCEEDED("leaveLimitExceeded")
}

/** Single source of truth for leave validation and day counting, shared by the UI and the state manager. */
object LeaveRules {
    private val ISO = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun isIsoDate(value: String?): Boolean =
        value != null && ISO.matches(value) && DateUtils.parseDateOrNull(value) != null

    /** Days an approved, closed leave should add to the customer's expiry (inclusive of both ends). */
    fun extensionDays(leave: LeaveRequest): Int {
        if (leave.status != LeaveStatus.APPROVED || leave.to == null) return 0
        if (!isIsoDate(leave.from) || !isIsoDate(leave.to)) return 0
        return maxOf(0L, DateUtils.daysBetween(leave.from, leave.to) + 1).toInt()
    }

    fun limitFor(customer: Customer, policies: OwnerPolicies): Int = customer.maxLeaveDays ?: policies.maxLeaveDays

    /** Leave days counted against the current cycle's allowance. Open-ended leaves count up to today. */
    fun countedDays(leave: LeaveRequest, customer: Customer, today: String): Long {
        if (leave.status == LeaveStatus.DECLINED || leave.customerId != customer.id) return 0
        val cycleStart = customer.lastRenewedAt ?: customer.joiningDate
        val start = maxOf(leave.from, cycleStart)
        val end = leave.to ?: today
        return if (end < start) 0 else DateUtils.daysBetween(start, end) + 1
    }

    fun usedDays(customer: Customer, leaves: List<LeaveRequest>, today: String, excludeId: String? = null): Long =
        leaves.filter { it.id != excludeId }.sumOf { countedDays(it, customer, today) }

    fun validate(
        customer: Customer?,
        candidate: LeaveRequest,
        existing: List<LeaveRequest>,
        policies: OwnerPolicies,
        today: String,
        overrideLimit: Boolean
    ): LeaveError? {
        if (customer == null) return LeaveError.NO_CUSTOMER
        if (!isIsoDate(candidate.from) || (candidate.to != null && !isIsoDate(candidate.to))) return LeaveError.INVALID_DATE
        if (candidate.to != null && candidate.to < candidate.from) return LeaveError.END_BEFORE_START
        if (candidate.from < customer.joiningDate) return LeaveError.BEFORE_JOINING
        if (candidate.from > customer.expiryDate) return LeaveError.AFTER_EXPIRY
        if (candidate.from > today) return LeaveError.IN_FUTURE
        if (!overrideLimit) {
            val used = usedDays(customer, existing, today, excludeId = candidate.id)
            if (used + countedDays(candidate.copy(customerId = customer.id), customer, today) > limitFor(customer, policies)) {
                return LeaveError.LIMIT_EXCEEDED
            }
        }
        return null
    }
}
