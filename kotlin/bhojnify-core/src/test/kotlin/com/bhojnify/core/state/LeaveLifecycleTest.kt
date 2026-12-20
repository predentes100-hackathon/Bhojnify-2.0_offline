package com.bhojnify.core.state

import com.bhojnify.core.model.AuditSecurity
import com.bhojnify.core.model.isActiveOn
import com.bhojnify.core.model.LeaveRequest
import com.bhojnify.core.model.LeaveStatus
import com.bhojnify.core.model.MessState
import com.bhojnify.core.model.StateMigrations
import com.bhojnify.core.repository.InMemoryMessRepository
import com.bhojnify.core.repository.JsonFileMessRepository
import com.bhojnify.core.service.AttendanceSummary
import com.bhojnify.core.service.AttendanceStatus
import com.bhojnify.core.service.DateUtils
import com.bhojnify.core.service.LeaveError
import com.bhojnify.core.service.LeaveRules
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LeaveLifecycleTest {
    private lateinit var manager: MessStateManager
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val expiry = "2026-10-31"

    @BeforeEach
    fun setup() {
        manager = MessStateManager(InMemoryMessRepository(), scope)
        manager.addCustomer("Asha", "Monthly", "2026-09-01", expiry, "9000000000")
    }

    private val customer get() = manager.state.value.customers.first()
    private val leave get() = manager.state.value.leaves.first()

    private fun addLeave(from: String, to: String?) {
        manager.addLeave(customer.id, from, to, "trip", overrideLimit = true)
    }

    @Test
    fun `approving an open leave and then completing it extends once`() {
        addLeave("2026-10-01", null)
        manager.updateLeaveStatus(leave.id, LeaveStatus.APPROVED)
        assertEquals(expiry, customer.expiryDate, "open leave has no known length yet")
        manager.completeLeave(leave.id, "2026-10-06") // away Oct 1..5
        assertEquals("2026-11-05", customer.expiryDate)
    }

    @Test
    fun `approving a closed leave and then completing it does not double extend`() {
        addLeave("2026-10-01", "2026-10-05")
        manager.updateLeaveStatus(leave.id, LeaveStatus.APPROVED)
        assertEquals("2026-11-05", customer.expiryDate)
        manager.completeLeave(leave.id, "2026-10-06")
        assertEquals("2026-11-05", customer.expiryDate)
    }

    @Test
    fun `declining an approved leave rolls the extension back`() {
        addLeave("2026-10-01", "2026-10-05")
        manager.updateLeaveStatus(leave.id, LeaveStatus.APPROVED)
        manager.updateLeaveStatus(leave.id, LeaveStatus.DECLINED)
        assertEquals(expiry, customer.expiryDate)
    }

    @Test
    fun `editing an approved leave adjusts by the difference`() {
        addLeave("2026-10-01", "2026-10-05")
        manager.updateLeaveStatus(leave.id, LeaveStatus.APPROVED)
        manager.updateLeave(leave.id, "2026-10-01", "2026-10-02", "shorter", overrideLimit = true)
        assertEquals("2026-11-02", customer.expiryDate)
    }

    @Test
    fun `deleting an approved leave rolls back and undo restores`() {
        addLeave("2026-10-01", "2026-10-05")
        manager.updateLeaveStatus(leave.id, LeaveStatus.APPROVED)
        val snapshot = leave
        manager.deleteLeave(snapshot.id)
        assertEquals(expiry, customer.expiryDate)
        manager.restoreLeave(snapshot)
        assertEquals("2026-11-05", customer.expiryDate)
        assertEquals(5, leave.appliedExtensionDays)
    }

    @Test
    fun `return date on or before start is rejected`() {
        addLeave("2026-10-01", null)
        manager.completeLeave(leave.id, "2026-10-01")
        assertEquals(null, leave.to)
        assertEquals(expiry, customer.expiryDate)
    }

    @Test
    fun `renewal does not add leave days a second time`() {
        addLeave("2026-10-01", "2026-10-05")
        manager.updateLeaveStatus(leave.id, LeaveStatus.APPROVED) // expiry -> 2026-11-05
        val today = DateUtils.todayString()
        manager.renewCustomerPlan(customer.id, durationDays = 30, startDate = today)
        assertEquals(DateUtils.addDays(today, 30), customer.expiryDate)
    }

    @Test
    fun `undo renewal restores customer and removes the renewal payment`() {
        val before = customer
        manager.renewCustomerPlan(customer.id, durationDays = 30, amount = 1500.0, paymentId = "renewal-1")
        assertEquals(1, manager.state.value.payments.count { it.id == "renewal-1" })
        manager.undoRenewal(before, "renewal-1")
        assertEquals(before, customer)
        assertTrue(manager.state.value.payments.none { it.id == "renewal-1" })
    }

    @Test
    fun `deleting a customer removes their leaves`() {
        addLeave("2026-10-01", "2026-10-05")
        manager.deleteCustomer(customer.id)
        assertTrue(manager.state.value.leaves.isEmpty())
    }

    @Test
    fun `leave limit counts the full requested range, including future days`() {
        val today = DateUtils.todayString()
        val c = customer.copy(joiningDate = DateUtils.addDays(today, -5), expiryDate = DateUtils.addDays(today, 30))
        val longLeave = LeaveRequest("x", c.id, today, DateUtils.addDays(today, 20))
        val error = LeaveRules.validate(c, longLeave, emptyList(), manager.state.value.policies, today, overrideLimit = false)
        assertEquals(LeaveError.LIMIT_EXCEEDED, error)
    }

    @Test
    fun `editing a leave does not count its own old days against the limit`() {
        val today = DateUtils.todayString()
        val c = customer.copy(joiningDate = DateUtils.addDays(today, -20), expiryDate = DateUtils.addDays(today, 20))
        val existing = LeaveRequest("x", c.id, DateUtils.addDays(today, -9), today) // 10 days = the limit
        val edited = existing.copy(from = DateUtils.addDays(today, -8))
        assertEquals(null, LeaveRules.validate(c, edited, listOf(existing), manager.state.value.policies, today, overrideLimit = false))
    }

    @Test
    fun `invalid leave input is reported, not silently dropped`() {
        val today = DateUtils.todayString()
        val c = customer.copy(joiningDate = "2026-01-01", expiryDate = DateUtils.addDays(today, 10))
        val p = manager.state.value.policies
        assertEquals(LeaveError.INVALID_DATE, LeaveRules.validate(c, LeaveRequest("a", c.id, "2026-1-5"), emptyList(), p, today, true))
        assertEquals(LeaveError.END_BEFORE_START, LeaveRules.validate(c, LeaveRequest("a", c.id, today, DateUtils.addDays(today, -1)), emptyList(), p, today, true))
        assertEquals(LeaveError.IN_FUTURE, LeaveRules.validate(c, LeaveRequest("a", c.id, DateUtils.addDays(today, 1)), emptyList(), p, today, true))
        assertEquals(LeaveError.BEFORE_JOINING, LeaveRules.validate(c, LeaveRequest("a", c.id, "2025-12-31"), emptyList(), p, today, true))
    }

    @Test
    fun `v1 state migration marks approved closed leaves as already applied`() {
        val v1 = MessState(schemaVersion = 1, leaves = listOf(LeaveRequest("l", "c", "2026-10-01", "2026-10-05", status = LeaveStatus.APPROVED)))
        assertEquals(5, StateMigrations.migrate(v1).leaves.first().appliedExtensionDays)
    }

    @Test
    fun `attendance rate ignores customers whose plan excludes the meal`() {
        val summary = AttendanceSummary(mapOf(AttendanceStatus.PRESENT to 5, AttendanceStatus.NOT_IN_PLAN to 5))
        assertEquals(100, summary.attendancePercent)
    }

    @Test
    fun `audit log stays bounded and the retained chain verifies`(@TempDir dir: File) = runBlocking {
        val repo = JsonFileMessRepository(File(dir, "state.json"))
        repeat(AuditSecurity.MAX_ENTRIES + 25) { i -> repo.updateState { it.copy(credits = i + 1000) } }
        val log = repo.stateFlow.value.auditLog
        assertEquals(AuditSecurity.MAX_ENTRIES, log.size)
        assertTrue(AuditSecurity.verifyChain(log))
        assertTrue(File(dir, "state.json").length() < 500_000, "state file should not balloon")
    }

    @Test
    fun `back-dated renewal uses up the days already passed`() {
        val today = DateUtils.todayString()
        val start = DateUtils.addDays(today, -10)
        manager.renewCustomerPlan(customer.id, durationDays = 30, startDate = start)
        assertEquals(DateUtils.addDays(start, 30), customer.expiryDate)
        assertEquals(20, com.bhojnify.core.service.RenewalRules.preview(start, 30, today).daysLeft)
        assertEquals(start, customer.lastRenewedAt)
    }

    @Test
    fun `default start keeps the unused days of a running plan`() {
        val today = DateUtils.todayString()
        val running = customer.copy(expiryDate = DateUtils.addDays(today, 5))
        assertEquals(running.expiryDate, com.bhojnify.core.service.RenewalRules.defaultStart(running, today))
        val expired = customer.copy(expiryDate = DateUtils.addDays(today, -3))
        assertEquals(today, com.bhojnify.core.service.RenewalRules.defaultStart(expired, today))
    }

    @Test
    fun `renewal that would already be expired, or starts before joining, is rejected`() {
        val today = DateUtils.todayString()
        val before = customer
        manager.renewCustomerPlan(customer.id, durationDays = 30, startDate = DateUtils.addDays(today, -40), amount = 500.0)
        assertEquals(before, customer)
        assertTrue(manager.state.value.payments.none { it.amount == 500.0 }, "no payment recorded for a rejected renewal")
        manager.renewCustomerPlan(customer.id, durationDays = 30, startDate = "2026-08-01")
        assertEquals(before, customer)
    }

    @Test
    fun `active means joined and not past expiry`() {
        val today = DateUtils.todayString()
        val c = customer.copy(joiningDate = DateUtils.addDays(today, -1), expiryDate = today)
        assertTrue(c.isActiveOn(today), "expiry day itself is still active")
        kotlin.test.assertFalse(c.copy(expiryDate = DateUtils.addDays(today, -1)).isActiveOn(today))
        kotlin.test.assertFalse(c.copy(joiningDate = DateUtils.addDays(today, 1)).isActiveOn(today))
    }
}
