package com.bhojnify.core.service

import com.bhojnify.core.model.Customer
import com.bhojnify.core.model.LeaveRequest
import com.bhojnify.core.model.LeaveStatus
import com.bhojnify.core.model.Meal
import java.time.YearMonth

enum class AttendanceStatus { PRESENT, ON_LEAVE, NOT_ACTIVE, NOT_IN_PLAN }

data class AttendanceSummary(val counts: Map<AttendanceStatus, Int>) {
    val present: Int get() = counts[AttendanceStatus.PRESENT] ?: 0
    val onLeave: Int get() = counts[AttendanceStatus.ON_LEAVE] ?: 0
    val notActive: Int get() = counts[AttendanceStatus.NOT_ACTIVE] ?: 0
    val notInPlan: Int get() = counts[AttendanceStatus.NOT_IN_PLAN] ?: 0
    // Customers whose plan doesn't include this meal (lunch-only at dinner) aren't expected, so they must not drag the rate down.
    val totalActive: Int get() = present + onLeave
    val attendancePercent: Int get() = if (totalActive == 0) 0 else present * 100 / totalActive
}

object AttendanceCalculator {
    fun statusFor(customer: Customer, date: String, meal: Meal, leaves: List<LeaveRequest>, today: String = DateUtils.todayString()): AttendanceStatus {
        if (date < customer.joiningDate || date > customer.expiryDate || date > today) return AttendanceStatus.NOT_ACTIVE
        if ((customer.plan == com.bhojnify.core.model.MessPlans.MONTHLY_LUNCH_ONLY && meal == Meal.DINNER) ||
            (customer.plan == com.bhojnify.core.model.MessPlans.MONTHLY_DINNER_ONLY && meal == Meal.LUNCH)) return AttendanceStatus.NOT_IN_PLAN
        val covered = leaves.any { leave ->
            leave.customerId == customer.id && leave.status != LeaveStatus.DECLINED && date >= leave.from && date <= (leave.to ?: today)
        }
        return if (covered) AttendanceStatus.ON_LEAVE else AttendanceStatus.PRESENT
    }

    fun summaryFor(date: String, meal: Meal, customers: List<Customer>, leaves: List<LeaveRequest>): AttendanceSummary =
        AttendanceSummary(customers.groupingBy { statusFor(it, date, meal, leaves) }.eachCount())

    fun monthMatrix(yearMonth: String, customers: List<Customer>, leaves: List<LeaveRequest>, meal: Meal): Map<String, Map<String, AttendanceStatus>> {
        val month = YearMonth.parse(yearMonth.take(7))
        return customers.associate { customer ->
            customer.id to (1..month.lengthOfMonth()).associate { day ->
                val date = month.atDay(day).toString() to statusFor(customer, month.atDay(day).toString(), meal, leaves)
                date
            }
        }
    }

    fun monthMatrix(yearMonth: String, customers: List<Customer>, leaves: List<LeaveRequest>): Map<String, Map<String, AttendanceStatus>> =
        monthMatrix(yearMonth, customers, leaves, Meal.LUNCH)
}

fun statusFor(customer: Customer, date: String, meal: Meal, leaves: List<LeaveRequest>, today: String = DateUtils.todayString()) =
    AttendanceCalculator.statusFor(customer, date, meal, leaves, today)

fun summaryFor(date: String, meal: Meal, customers: List<Customer>, leaves: List<LeaveRequest>) =
    AttendanceCalculator.summaryFor(date, meal, customers, leaves)

fun monthMatrix(yearMonth: String, customers: List<Customer>, leaves: List<LeaveRequest>, meal: Meal) =
    AttendanceCalculator.monthMatrix(yearMonth, customers, leaves, meal)

fun monthMatrix(yearMonth: String, customers: List<Customer>, leaves: List<LeaveRequest>) =
    AttendanceCalculator.monthMatrix(yearMonth, customers, leaves)
