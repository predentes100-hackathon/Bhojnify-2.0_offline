package com.bhojnify.core.service

import com.bhojnify.core.model.*
import kotlin.test.*
import org.junit.jupiter.api.Test

class AttendanceCalculatorTest {
    private fun customer(plan: String = MessPlans.MONTHLY_UNLIMITED) = Customer("c", "Test", plan, "2026-01-01", "2026-12-31", phone = "1")
    private fun leave(status: LeaveStatus = LeaveStatus.PENDING, to: String? = "2026-05-03") = LeaveRequest("l", "c", "2026-05-02", to, status = status)

    @Test fun activeIsPresent() = assertEquals(AttendanceStatus.PRESENT, statusFor(customer(), "2026-05-01", Meal.LUNCH, emptyList(), "2026-05-10"))
    @Test fun expiredIsInactive() = assertEquals(AttendanceStatus.NOT_ACTIVE, statusFor(customer(), "2027-01-01", Meal.LUNCH, emptyList(), "2027-01-02"))
    @Test fun beforeJoiningIsInactive() = assertEquals(AttendanceStatus.NOT_ACTIVE, statusFor(customer(), "2025-12-31", Meal.LUNCH, emptyList(), "2026-01-01"))
    @Test fun futureIsInactive() = assertEquals(AttendanceStatus.NOT_ACTIVE, statusFor(customer(), "2026-06-01", Meal.LUNCH, emptyList(), "2026-05-01"))
    @Test fun leaveCoversDate() = assertEquals(AttendanceStatus.ON_LEAVE, statusFor(customer(), "2026-05-02", Meal.LUNCH, listOf(leave()), "2026-05-10"))
    @Test fun ongoingLeaveCoversThroughToday() = assertEquals(AttendanceStatus.ON_LEAVE, statusFor(customer(), "2026-05-10", Meal.LUNCH, listOf(leave(to = null)), "2026-05-10"))
    @Test fun declinedLeaveIgnored() = assertEquals(AttendanceStatus.PRESENT, statusFor(customer(), "2026-05-02", Meal.LUNCH, listOf(leave(LeaveStatus.DECLINED)), "2026-05-10"))
    @Test fun lunchOnlyExcludesDinner() = assertEquals(AttendanceStatus.NOT_IN_PLAN, statusFor(customer(MessPlans.MONTHLY_LUNCH_ONLY), "2026-05-01", Meal.DINNER, emptyList(), "2026-05-10"))
    @Test fun dinnerOnlyExcludesLunch() = assertEquals(AttendanceStatus.NOT_IN_PLAN, statusFor(customer(MessPlans.MONTHLY_DINNER_ONLY), "2026-05-01", Meal.LUNCH, emptyList(), "2026-05-10"))
}
