package com.bhojnify.core.state

import com.bhojnify.core.i18n.Language
import com.bhojnify.core.model.*
import com.bhojnify.core.repository.MessRepository
import com.bhojnify.core.service.DateUtils
import com.bhojnify.core.service.LeaveRules
import com.bhojnify.core.service.RenewalRules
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

    // Full UUID: 8 hex chars (32 bits) gives real collision odds after a few years of payments.
    fun generateId(): String = UUID.randomUUID().toString()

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
                // Payments stay (they are revenue history); leaves would be orphaned and are removed.
                current.copy(
                    customers = current.customers.filter { it.id != customerId },
                    leaves = current.leaves.filter { it.customerId != customerId }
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

    fun renewCustomerPlan(customerId: String, durationDays: Long = 30, amount: Double? = null, validityDays: Int? = null, maxLeaveDays: Int? = null, startDate: String? = null, paymentId: String = generateId()) {
        if (durationDays <= 0 || amount != null && (!amount.isFinite() || amount < 0.0) || validityDays != null && validityDays <= 0 || maxLeaveDays != null && maxLeaveDays < 0) return
        scope.launch {
            val today = DateUtils.todayString()
            repository.updateState { current ->
                val customer = current.customers.find { it.id == customerId }
                    ?: return@updateState current
                val cycleStart = startDate ?: RenewalRules.defaultStart(customer, today)
                // A back-dated start is allowed and uses up the days already passed; reject only invalid
                // dates, starts before joining, or renewals that would already be expired.
                if (RenewalRules.validate(customer, cycleStart, durationDays, today) != null) return@updateState current
                // Leave extensions are applied when a leave is approved/completed; adding them again here double-counted.
                val newExpiry = RenewalRules.preview(cycleStart, durationDays, today).newExpiry
                val payment = amount?.takeIf { it > 0.0 }?.let {
                    Payment(
                        id = paymentId,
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
                val customer = current.customers.find { it.id == customerId }
                val newLeave = LeaveRequest(generateId(), customerId, from, to, reason, LeaveStatus.PENDING)
                if (LeaveRules.validate(customer, newLeave, current.leaves, current.policies, DateUtils.todayString(), overrideLimit) != null) return@updateState current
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
                reconcileLeave(current, leave, leave.copy(status = status))
            }
        }
    }

    fun updateLeave(requestId: String, from: String, to: String?, reason: String, customerId: String? = null, overrideLimit: Boolean = false) {
        scope.launch {
            repository.updateState { current ->
                val existing = current.leaves.find { it.id == requestId } ?: return@updateState current
                val targetCustomerId = customerId ?: existing.customerId
                val customer = current.customers.find { it.id == targetCustomerId }
                val replacement = existing.copy(from = from, to = to, reason = reason, customerId = targetCustomerId)
                if (LeaveRules.validate(customer, replacement, current.leaves, current.policies, DateUtils.todayString(), overrideLimit) != null) return@updateState current
                reconcileLeave(current, existing, replacement)
            }
        }
    }

    /**
     * Replaces [old] with [updated] (null = delete) and moves the customer's expiry by the difference between
     * the extension the leave should give now and the extension it already gave. This is what keeps
     * approve → complete, decline-after-approve, edit and delete from double-counting or leaking days.
     */
    private fun reconcileLeave(state: MessState, old: LeaveRequest, updated: LeaveRequest?): MessState {
        val target = updated?.let { LeaveRules.extensionDays(it) } ?: 0
        var customers = state.customers
        fun shift(customerId: String?, days: Int) {
            if (customerId == null || days == 0) return
            customers = customers.map {
                if (it.id == customerId) it.copy(expiryDate = DateUtils.addDays(it.expiryDate, days.toLong())) else it
            }
        }
        if (updated == null || old.customerId == updated.customerId) {
            shift(old.customerId, target - old.appliedExtensionDays)
        } else {
            shift(old.customerId, -old.appliedExtensionDays)
            shift(updated.customerId, target)
        }
        val leaves = if (updated == null) state.leaves.filter { it.id != old.id }
        else state.leaves.map { if (it.id == old.id) updated.copy(appliedExtensionDays = target) else it }
        return state.copy(customers = customers, leaves = leaves)
    }

    fun deleteLeave(requestId: String) {
        scope.launch {
            repository.updateState { current ->
                val leave = current.leaves.find { it.id == requestId } ?: return@updateState current
                reconcileLeave(current, leave, null)
            }
        }
    }

    /** Restores a leave removed by [deleteLeave] (undo), re-applying its extension. */
    fun restoreLeave(leave: LeaveRequest) {
        scope.launch {
            repository.updateState { current ->
                if (current.leaves.any { it.id == leave.id } || current.customers.none { it.id == leave.customerId }) return@updateState current
                val placeholder = leave.copy(status = LeaveStatus.PENDING, appliedExtensionDays = 0)
                reconcileLeave(current.copy(leaves = listOf(placeholder) + current.leaves), placeholder, leave)
            }
        }
    }

    /**
     * Closes a leave. [returnDate] is the first day the customer eats again, so the leave's last day is
     * returnDate - 1. Rejected when the return date is not after the start.
     */
    fun completeLeave(requestId: String, returnDate: String) {
        if (!LeaveRules.isIsoDate(returnDate)) return
        scope.launch {
            repository.updateState { current ->
                val leave = current.leaves.find { it.id == requestId } ?: return@updateState current
                if (returnDate <= leave.from) return@updateState current
                reconcileLeave(current, leave, leave.copy(to = DateUtils.addDays(returnDate, -1), status = LeaveStatus.APPROVED))
            }
        }
    }

    fun deletePayment(paymentId: String) {
        scope.launch {
            repository.updateState { current -> current.copy(payments = current.payments.filter { it.id != paymentId }) }
        }
    }

    fun restorePayment(payment: Payment) {
        scope.launch {
            repository.updateState { current ->
                if (current.payments.any { it.id == payment.id }) current
                else current.copy(payments = (listOf(payment) + current.payments).sortedByDescending { it.date })
            }
        }
    }

    /** Undo for a renewal: put the customer back exactly as before and drop the payment the renewal recorded. */
    fun undoRenewal(previous: Customer, paymentId: String) {
        scope.launch {
            repository.updateState { current ->
                current.copy(
                    customers = current.customers.map { if (it.id == previous.id) previous else it },
                    payments = current.payments.filter { it.id != paymentId }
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
    // ---- Edit / delete / undo for the simple lists. Restore re-inserts the exact item removed, at the top. ----

    private fun <T> List<T>.replaceById(item: T, id: (T) -> String): List<T> = map { if (id(it) == id(item)) item else it }
    private fun <T> List<T>.restore(item: T, id: (T) -> String): List<T> = if (any { id(it) == id(item) }) this else listOf(item) + this

    private fun mutate(transform: (MessState) -> MessState) {
        scope.launch { repository.updateState(transform) }
    }

    fun updateExpense(expense: Expense) {
        if (!expense.amount.isFinite() || expense.amount <= 0.0) return
        mutate { s ->
            s.copy(
                expenses = s.expenses.replaceById(expense) { it.id },
                expenseCategories = if (expense.category.isBlank() || expense.category in s.expenseCategories) s.expenseCategories else s.expenseCategories + expense.category
            )
        }
    }
    fun deleteExpense(id: String) = mutate { s -> s.copy(expenses = s.expenses.filter { it.id != id }) }
    fun restoreExpense(expense: Expense) = mutate { s -> s.copy(expenses = s.expenses.restore(expense) { it.id }.sortedByDescending { it.date }) }

    fun updateInventory(item: InventoryItem) {
        if (!item.quantity.isFinite() || item.quantity < 0.0 || !item.minimum.isFinite() || item.minimum < 0.0) return
        mutate { s -> s.copy(inventory = s.inventory.replaceById(item) { it.id }) }
    }
    /** Quick +/- stock adjustment; never goes below zero. */
    fun adjustInventory(id: String, delta: Double) {
        if (!delta.isFinite()) return
        mutate { s -> s.copy(inventory = s.inventory.map { if (it.id == id) it.copy(quantity = maxOf(0.0, it.quantity + delta)) else it }) }
    }
    fun restoreInventory(item: InventoryItem) = mutate { s -> s.copy(inventory = s.inventory.restore(item) { it.id }) }

    fun updateStaff(member: StaffMember) {
        if (!member.salary.isFinite() || member.salary < 0.0) return
        mutate { s -> s.copy(staff = s.staff.replaceById(member) { it.id }) }
    }
    fun deleteStaff(id: String) = mutate { s -> s.copy(staff = s.staff.filter { it.id != id }) }
    fun restoreStaff(member: StaffMember) = mutate { s -> s.copy(staff = s.staff.restore(member) { it.id }) }

    fun updateMenu(item: MenuItem) = mutate { s -> s.copy(menus = s.menus.replaceById(item) { it.id }) }
    fun deleteMenu(id: String) = mutate { s -> s.copy(menus = s.menus.filter { it.id != id }) }
    fun restoreMenu(item: MenuItem) = mutate { s -> s.copy(menus = s.menus.restore(item) { it.id }) }

    fun restoreReminder(reminder: Reminder) = mutate { s -> s.copy(reminders = s.reminders.restore(reminder) { it.id }) }

    fun replaceState(newState: MessState) {
        scope.launch {
            repository.updateState { com.bhojnify.core.model.StateMigrations.migrate(newState) }
        }
    }
}
