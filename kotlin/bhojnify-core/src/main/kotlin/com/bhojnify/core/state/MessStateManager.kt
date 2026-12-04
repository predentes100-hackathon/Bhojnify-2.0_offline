package com.bhojnify.core.state

import com.bhojnify.core.i18n.Language
import com.bhojnify.core.model.*
import com.bhojnify.core.repository.MessRepository
import com.bhojnify.core.service.DateUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class MessStateManager(
    private val repository: MessRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
) {
    val state: StateFlow<MessState> = repository.stateFlow

    private fun generateId(): String = UUID.randomUUID().toString().take(8)

    fun setLanguage(language: Language) {
        scope.launch {
            repository.updateState { it.copy(language = language) }
        }
    }

    fun completeOwnerSetup(profile: OwnerProfile) {
        scope.launch {
            repository.updateState {
                it.copy(
                    profile = profile,
                    onboardingComplete = true,
                    role = Role.OWNER
                )
            }
        }
    }

    fun updatePolicies(policies: OwnerPolicies) {
        scope.launch {
            repository.updateState { it.copy(policies = policies) }
        }
    }

    @Deprecated("Attendance is now derived")
    fun markAttendance(
        meal: Meal,
        verified: Boolean = false,
        method: String = "Manual",
        customerId: String? = null
    ) {
        scope.launch {
            val today = DateUtils.todayString()
            val time = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("hh:mm a"))
            repository.updateState { current ->
                // Prevent duplicate: same customer + meal + date
                val alreadyMarked = current.attendance.any {
                    it.date == today && it.meal == meal && it.customerId == customerId
                }
                if (alreadyMarked) return@updateState current
                val record = AttendanceRecord(
                    id = generateId(),
                    date = today,
                    meal = meal,
                    time = time,
                    customerId = customerId,
                    verified = verified,
                    method = method
                )
                current.copy(attendance = listOf(record) + current.attendance)
            }
        }
    }

    /**
     * Mark attendance for a batch of customers for a single meal on today's date.
     * Silently skips any (customerId, meal, date) combination already recorded.
     */
    @Deprecated("Attendance is now derived")
    fun markAttendanceBatch(
        customerIds: List<String>,
        meal: Meal,
        method: String = "Manual"
    ) {
        scope.launch {
            val today = DateUtils.todayString()
            val time = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("hh:mm a"))
            repository.updateState { current ->
                val alreadyMarked = current.attendance
                    .filter { it.date == today && it.meal == meal }
                    .mapNotNull { it.customerId }
                    .toSet()
                val newRecords = customerIds
                    .filter { it !in alreadyMarked }
                    .map { cid ->
                        AttendanceRecord(
                            id = generateId(),
                            date = today,
                            meal = meal,
                            time = time,
                            customerId = cid,
                            verified = false,
                            method = method
                        )
                    }
                if (newRecords.isEmpty()) current
                else current.copy(attendance = newRecords + current.attendance)
            }
        }
    }

    /**
     * Undo attendance for a specific customer on today's date and given meal.
     */
    @Deprecated("Attendance is now derived")
    fun unmarkAttendance(customerId: String, meal: Meal) {
        scope.launch {
            val today = DateUtils.todayString()
            repository.updateState { current ->
                current.copy(
                    attendance = current.attendance.filterNot {
                        it.date == today && it.meal == meal && it.customerId == customerId
                    }
                )
            }
        }
    }

    fun addCustomer(
        name: String,
        plan: String,
        joiningDate: String,
        expiryDate: String,
        phone: String,
        paymentStatus: CustomerPaymentStatus = CustomerPaymentStatus.PAID,
        imageUri: String? = null,
        initialAmount: Double? = null,
        validityDays: Int? = null,
        maxLeaveDays: Int? = null
    ) {
        scope.launch {
            val newId = generateId()
            val newCustomer = Customer(
                id = newId,
                name = name,
                plan = plan,
                joiningDate = joiningDate,
                expiryDate = expiryDate,
                paymentStatus = paymentStatus,
                phone = phone,
                imageUri = imageUri,
                amount = initialAmount,
                validityDays = validityDays,
                maxLeaveDays = maxLeaveDays
            )
            val payment = if (paymentStatus == CustomerPaymentStatus.PAID && initialAmount != null && initialAmount > 0.0) {
                Payment(
                    id = generateId(),
                    date = joiningDate,
                    amount = initialAmount,
                    method = "Cash",
                    note = "Onboarding payment: $name",
                    customerId = newId
                )
            } else null

            repository.updateState { current ->
                current.copy(
                    customers = listOf(newCustomer) + current.customers,
                    payments = payment?.let { listOf(it) + current.payments } ?: current.payments
                )
            }
        }
    }

    fun markCustomerPaid(customerId: String, amount: Double? = null) {
        if (amount != null && (!amount.isFinite() || amount < 0.0)) return
        scope.launch {
            repository.updateState { current ->
                val customer = current.customers.find { it.id == customerId }
                    ?: return@updateState current
                val payment = amount?.let {
                    Payment(
                        id = generateId(),
                        date = DateUtils.todayString(),
                        amount = it,
                        method = "Cash",
                        note = "Marked as paid: ${customer.name}",
                        customerId = customerId
                    )
                }
                current.copy(
                    customers = current.customers.map {
                        if (it.id == customerId) it.copy(paymentStatus = CustomerPaymentStatus.PAID) else it
                    },
                    payments = payment?.let { listOf(it) + current.payments } ?: current.payments
                )
            }
        }
    }

    fun deleteCustomer(customerId: String) {
        scope.launch {
            repository.updateState { current ->
                current.copy(
                    customers = current.customers.filter { it.id != customerId }
                )
            }
        }
    }

    fun updateCustomer(customerId: String, transform: (Customer) -> Customer) {
        scope.launch {
            repository.updateState { current ->
                current.copy(
                    customers = current.customers.map {
                        if (it.id == customerId) transform(it) else it
                    }
                )
            }
        }
    }

    fun renewCustomerPlan(customerId: String, durationDays: Long = 30, amount: Double? = null, validityDays: Int? = null, maxLeaveDays: Int? = null, startDate: String? = null) {
        if (durationDays <= 0 || amount != null && (!amount.isFinite() || amount < 0.0) || validityDays != null && validityDays <= 0 || maxLeaveDays != null && maxLeaveDays < 0) return
        scope.launch {
            val today = DateUtils.todayString()
            repository.updateState { current ->
                val customer = current.customers.find { it.id == customerId }
                    ?: return@updateState current
                val cycleStart = startDate?.takeIf { DateUtils.parseDateOrNull(it) != null } ?: try {
                    val expiry = DateUtils.parseDate(customer.expiryDate)
                    val todayDate = DateUtils.parseDate(today)
                    if (expiry.isAfter(todayDate)) customer.expiryDate else today
                } catch (_: Exception) { today }
                val provisionalExpiry = DateUtils.addDays(cycleStart, durationDays)
                val leaveExtension = current.leaves
                    .filter { it.customerId == customerId && it.status != LeaveStatus.DECLINED }
                    .sumOf { leave ->
                        val leaveStart = maxOf(leave.from, cycleStart)
                        val leaveEnd = minOf(leave.to ?: today, provisionalExpiry)
                        if (leaveEnd < leaveStart) 0L else DateUtils.daysBetween(leaveStart, leaveEnd) + 1
                    }
                val newExpiry = DateUtils.addDays(provisionalExpiry, leaveExtension)
                val payment = amount?.let {
                    Payment(
                        id = generateId(),
                        date = today,
                        amount = it,
                        method = "Cash",
                        note = "Plan renewal: ${customer.name}",
                        customerId = customerId
                    )
                }
                current.copy(
                    customers = current.customers.map {
                        if (it.id == customerId) {
                             it.copy(
                                 expiryDate = newExpiry,
                                 paymentStatus = CustomerPaymentStatus.PAID,
                                 lastRenewedAt = cycleStart,
                                 validityDays = validityDays ?: it.validityDays,
                                 maxLeaveDays = maxLeaveDays ?: it.maxLeaveDays
                            )
                        } else it
                    },
                    payments = payment?.let { listOf(it) + current.payments } ?: current.payments
                )
            }
        }
    }

    fun addLeave(customerId: String, from: String, to: String?, reason: String, overrideLimit: Boolean = false) {
        scope.launch {
            repository.updateState { current ->
                val customer = current.customers.find { it.id == customerId } ?: return@updateState current
                if (from < customer.joiningDate || from > customer.expiryDate || from > DateUtils.todayString()) return@updateState current
                val newLeave = LeaveRequest(generateId(), customerId, from, to, reason, LeaveStatus.PENDING)
                if (!overrideLimit && !withinLeaveLimit(customer, current.policies, current.leaves, newLeave)) return@updateState current
                current.copy(leaves = listOf(newLeave) + current.leaves)
            }
        }
    }

    fun changeAuditPassword(password: String) {
        if (password.trim().length < 4) return
        scope.launch {
            repository.updateState { it.copy(auditPasswordHash = AuditSecurity.hashPassword(password.trim())) }
        }
    }

    fun updateLeaveStatus(requestId: String, status: LeaveStatus) {
        scope.launch {
            repository.updateState { current ->
                val leave = current.leaves.find { it.id == requestId } ?: return@updateState current
                val shouldExtend = status == LeaveStatus.APPROVED && leave.status != LeaveStatus.APPROVED
                val customerId = leave.customerId

                val updatedLeaves = current.leaves.map {
                    if (it.id == requestId) it.copy(status = status) else it
                }

                val updatedCustomers = if (shouldExtend && customerId != null) {
                    val endDate = leave.to?.takeIf { it.isNotBlank() } ?: leave.from
                    val durationDays = try {
                        val days = DateUtils.daysBetween(leave.from, endDate) + 1
                        maxOf(0L, days)
                    } catch (_: Exception) {
                        0L
                    }

                    if (durationDays > 0) {
                        current.customers.map { customer ->
                            if (customer.id == customerId) {
                                val newExpiry = try {
                                    DateUtils.addDays(customer.expiryDate, durationDays)
                                } catch (_: Exception) {
                                    customer.expiryDate
                                }
                                customer.copy(expiryDate = newExpiry)
                            } else {
                                customer
                            }
                        }
                    } else {
                        current.customers
                    }
                } else {
                    current.customers
                }

                current.copy(
                    leaves = updatedLeaves,
                    customers = updatedCustomers
                )
            }
        }
    }

    fun updateLeave(requestId: String, from: String, to: String?, reason: String, customerId: String? = null, overrideLimit: Boolean = false) {
        scope.launch {
            repository.updateState { current ->
                val existing = current.leaves.find { it.id == requestId } ?: return@updateState current
                val targetCustomerId = customerId ?: existing.customerId
                val customer = current.customers.find { it.id == targetCustomerId } ?: return@updateState current
                val replacement = existing.copy(from = from, to = to, reason = reason, customerId = targetCustomerId)
                val retained = current.leaves.filterNot { it.id == requestId }
                if (!overrideLimit && !withinLeaveLimit(customer, current.policies, retained, replacement)) return@updateState current
                current.copy(
                    leaves = listOf(replacement) + retained
                )
            }
        }
    }

    private fun withinLeaveLimit(customer: Customer, policies: OwnerPolicies, existing: List<LeaveRequest>, candidate: LeaveRequest): Boolean {
        val cycleStart = customer.lastRenewedAt ?: customer.joiningDate
        val today = DateUtils.todayString()
        fun days(leave: LeaveRequest): Long {
            if (leave.status == LeaveStatus.DECLINED || leave.customerId != customer.id) return 0
            val start = maxOf(leave.from, cycleStart)
            val end = minOf(leave.to ?: today, today)
            return if (end < start) 0 else DateUtils.daysBetween(start, end) + 1
        }
        return (existing.sumOf(::days) + days(candidate)) <= (customer.maxLeaveDays ?: policies.maxLeaveDays)
    }

    fun deleteLeave(requestId: String) {
        scope.launch {
            repository.updateState { current ->
                current.copy(leaves = current.leaves.filter { it.id != requestId })
            }
        }
    }

    fun completeLeave(requestId: String, returnDate: String) {
        scope.launch {
            repository.updateState { current ->
                val leave = current.leaves.find { it.id == requestId } ?: return@updateState current
                val customerId = leave.customerId ?: return@updateState current

                val daysMissed = maxOf(0L, DateUtils.daysBetween(leave.from, returnDate))

                val updatedLeaves = current.leaves.map {
                    if (it.id == requestId) it.copy(to = returnDate, status = LeaveStatus.APPROVED) else it
                }

                val updatedCustomers = current.customers.map { customer ->
                    if (customer.id == customerId && daysMissed > 0) {
                        val newExpiry = DateUtils.addDays(customer.expiryDate, daysMissed)
                        customer.copy(expiryDate = newExpiry)
                    } else {
                        customer
                    }
                }

                current.copy(
                    leaves = updatedLeaves,
                    customers = updatedCustomers
                )
            }
        }
    }

    fun addFeedback(dish: String, rating: Int, note: String) {
        scope.launch {
            val newFeedback = Feedback(
                id = generateId(),
                dish = dish,
                rating = rating,
                note = note,
                date = DateUtils.todayString()
            )
            repository.updateState {
                it.copy(feedback = listOf(newFeedback) + it.feedback)
            }
        }
    }

    fun addInventory(name: String, quantity: Double, unit: String, minimum: Double, category: String = "Essentials") {
        scope.launch {
            val item = InventoryItem(
                id = generateId(),
                name = name,
                quantity = quantity,
                unit = unit,
                minimum = minimum,
                category = category
            )
            repository.updateState {
                it.copy(inventory = listOf(item) + it.inventory)
            }
        }
    }

    fun removeInventory(itemId: String) {
        scope.launch {
            repository.updateState { current ->
                current.copy(inventory = current.inventory.filter { it.id != itemId })
            }
        }
    }

    fun addMenu(day: String, meal: Meal, dish: String, note: String) {
        scope.launch {
            val item = MenuItem(
                id = generateId(),
                day = day,
                meal = meal,
                dish = dish,
                note = note
            )
            repository.updateState {
                it.copy(menus = listOf(item) + it.menus)
            }
        }
    }

    fun addStaff(name: String, role: String, phone: String, salary: Double) {
        scope.launch {
            val member = StaffMember(
                id = generateId(),
                name = name,
                role = role,
                phone = phone,
                salary = salary
            )
            repository.updateState {
                it.copy(staff = listOf(member) + it.staff)
            }
        }
    }

    fun addExpense(category: String, amount: Double, note: String) {
        scope.launch {
            val expense = Expense(
                id = generateId(),
                date = DateUtils.todayString(),
                category = category,
                amount = amount,
                note = note
            )
            repository.updateState {
                val categories = if (category.isBlank() || it.expenseCategories.contains(category)) {
                    it.expenseCategories
                } else {
                    it.expenseCategories + category
                }
                it.copy(
                    expenses = listOf(expense) + it.expenses,
                    expenseCategories = categories
                )
            }
        }
    }

    fun addPayment(amount: Double, method: String, note: String, customerId: String? = null) {
        if (!amount.isFinite() || amount <= 0.0) return
        scope.launch {
            val payment = Payment(
                id = generateId(),
                date = DateUtils.todayString(),
                amount = amount,
                method = method,
                note = note,
                customerId = customerId
            )
            repository.updateState {
                it.copy(payments = listOf(payment) + it.payments)
            }
        }
    }

    fun addReminder(title: String, daysFromNow: Long, detail: String = "Inventory follow-up") {
        scope.launch {
            val today = DateUtils.todayString()
            val dueDate = DateUtils.addDays(today, maxOf(0L, daysFromNow))
            val reminder = Reminder(
                id = generateId(),
                title = title,
                detail = detail,
                dueDate = dueDate,
                createdAt = today
            )
            repository.updateState {
                it.copy(reminders = listOf(reminder) + it.reminders)
            }
        }
    }

    fun resolveReminder(reminderId: String) {
        scope.launch {
            repository.updateState { current ->
                current.copy(reminders = current.reminders.filter { it.id != reminderId })
            }
        }
    }
    fun replaceState(newState: MessState) {
        scope.launch {
            repository.updateState { com.bhojnify.core.model.StateMigrations.migrate(newState) }
        }
    }
}
