package com.bhojnify.android.screens

import com.bhojnify.android.utils.formatRupees
import com.bhojnify.android.utils.formatRupeesCompact
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.bhojnify.android.components.*
import com.bhojnify.android.navigation.Routes
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.android.viewmodel.MessViewModel
import com.bhojnify.core.i18n.Language
import com.bhojnify.core.service.DateUtils
import com.bhojnify.core.model.isActiveOn
import java.time.LocalDate

@Composable
fun HomeScreen(navController: NavController, viewModel: MessViewModel) {
    val colors = BhojnifyTheme.colors
    val homeScope = androidx.compose.runtime.rememberCoroutineScope()
    val homeSnackbar = LocalSnackbarHostState.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    val profile = state.profile
    val inventory = state.inventory
    val expenses = state.expenses
    val payments = state.payments
    val reminders = state.reminders
    val customers = state.customers

    val todayLabel by viewModel.today.collectAsStateWithLifecycle()
    val currentDate = todayLabel
    val currentYearMonth = todayLabel.take(7)

    val lowStock = remember(inventory) { inventory.filter { it.quantity <= it.minimum } }
    val revenue = remember(payments, currentYearMonth) {
        payments.filter { it.date.startsWith(currentYearMonth) }.sumOf { it.amount }
    }
    val spend = remember(expenses, currentYearMonth) {
        expenses.filter { it.date.startsWith(currentYearMonth) }.sumOf { it.amount }
    }
    val dueReminders = remember(reminders, currentDate) { reminders.filter { it.dueDate <= currentDate } }

    val todaySummaries = remember(customers, state.leaves, todayLabel) {
        listOf(com.bhojnify.core.model.Meal.LUNCH, com.bhojnify.core.model.Meal.DINNER).map { meal ->
            com.bhojnify.core.service.AttendanceCalculator.summaryFor(todayLabel, meal, customers, state.leaves)
        }
    }
    val todayMealsCount = todaySummaries.sumOf { it.present }
    // Active = joined on/before today and not past expiry (previously ignored future joiners and used the wall clock, not `today`).
    val activeCustomerCount = remember(customers, todayLabel) {
        customers.count { it.isActiveOn(todayLabel) }
    }
    // Expected meals respect lunch-only / dinner-only plans instead of assuming 2 per customer.
    val todayAttendanceRate = todaySummaries.sumOf { it.totalActive }.let { expected ->
        if (expected > 0) todayMealsCount * 100 / expected else 0
    }

    val expiringCustomers = remember(customers, todayLabel) { reactToCustomers(customers, todayLabel) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Header(
            eyebrow = "${viewModel.t("ownerWorkspace")}  •  $todayLabel",
            title = viewModel.t("goodMorning", mapOf("name" to (profile.name.ifEmpty { viewModel.t("owner") }))),
            subtitle = profile.messName.ifEmpty { viewModel.t("herePulse") },
            actionContentDescription = viewModel.t("profile"),
            onActionClick = { navController.navigate(Routes.PROFILE) }
        )

        // Nudge the owner when their data has no recent off-phone copy.
        val homeContext = androidx.compose.ui.platform.LocalContext.current
        val lastBackup by com.bhojnify.android.utils.AutoBackup.lastBackup(homeContext).collectAsStateWithLifecycle()
        val backupDays = lastBackup?.let { java.util.concurrent.TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it) }
        androidx.compose.animation.AnimatedVisibility(visible = customers.isNotEmpty() && (backupDays == null || backupDays >= 7)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.destructive)
                    .tappable { navController.navigate(Routes.PROFILE) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Backup, null, tint = colors.destructiveForeground, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(viewModel.t("backupNeededTitle"), color = colors.destructiveForeground, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (backupDays == null) viewModel.t("backupNever") else viewModel.t("backupDaysAgo", mapOf("days" to backupDays)),
                        color = colors.destructiveForeground.copy(alpha = 0.85f), fontSize = 12.sp
                    )
                }
                Icon(Icons.Default.ChevronRight, null, tint = colors.destructiveForeground, modifier = Modifier.size(18.dp))
            }
        }

        if (expiringCustomers.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.accent)
                    .border(1.dp, colors.accentForeground, RoundedCornerShape(20.dp))
                    .clickable { navController.navigate(Routes.CUSTOMERS) }
                    .padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentForeground),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Timer, null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${viewModel.t("expiryAlerts")} (${expiringCustomers.size})",
                            color = colors.accentForeground,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = viewModel.t("membersExpiringBanner", mapOf("count" to expiringCustomers.size, "plural" to if (expiringCustomers.size == 1) "" else "s")),
                            color = colors.accentForeground.copy(alpha = 0.85f),
                            fontSize = 12.sp
                        )
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = colors.accentForeground, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (dueReminders.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, colors.accent, RoundedCornerShape(20.dp))
                    .background(colors.accent)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentForeground),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Notifications, null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = viewModel.t("dueReminders"),
                            color = colors.accentForeground,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = viewModel.t("followUpsNeedAttention", mapOf("count" to dueReminders.size, "plural" to if (dueReminders.size == 1) "" else "s")),
                            color = colors.accentForeground.copy(alpha = 0.78f),
                            fontSize = 12.sp
                        )
                    }
                }

                dueReminders.forEach { reminder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = reminder.title, color = colors.accentForeground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(text = "${reminder.detail} · ${reminder.dueDate}", color = colors.accentForeground.copy(alpha = 0.78f), fontSize = 11.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentForeground)
                                .tappable {
                                    viewModel.resolveReminder(reminder.id)
                                    homeScope.offerUndo(homeSnackbar, viewModel.t("reminderResolved"), viewModel.t("undo")) { viewModel.restoreReminder(reminder) }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(text = viewModel.t("resolve"), color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Owner Hero
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.foreground)
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = viewModel.t("todayAtGlance"), color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                Text(text = viewModel.t("keepKitchenMoving"), color = colors.card, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text(text = viewModel.t("operationsSteady"), color = colors.card.copy(alpha = 0.75f), fontSize = 12.sp)
            }
            Icon(Icons.Default.Restaurant, null, tint = colors.accent, modifier = Modifier.size(46.dp))
        }

        // Stats Row - 4 columns on wide/expanded screen, 2x2 on compact
        val isWide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
        if (isWide) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = viewModel.t("mealsServed"),
                    value = "$todayMealsCount",
                    detail = viewModel.t("rateToday", mapOf("rate" to todayAttendanceRate)),
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate(Routes.ATTENDANCE) }
                )
                StatCard(
                    label = viewModel.t("revenue"),
                    value = formatRupeesCompact(revenue),
                    detail = viewModel.t("thisMonth"),
                    tone = BadgeTone.AMBER,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = viewModel.t("expenses"),
                    value = formatRupeesCompact(spend),
                    detail = viewModel.t("thisMonth"),
                    tone = BadgeTone.RED,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = viewModel.t("activeMembers"),
                    value = "$activeCustomerCount",
                    detail = viewModel.t("totalCount", mapOf("count" to customers.size)),
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = viewModel.t("mealsServed"),
                    value = "$todayMealsCount",
                    detail = viewModel.t("rateToday", mapOf("rate" to todayAttendanceRate)),
                    modifier = Modifier.weight(1f),
                    onClick = { navController.navigate(Routes.ATTENDANCE) }
                )
                StatCard(
                    label = viewModel.t("revenue"),
                    value = formatRupeesCompact(revenue),
                    detail = viewModel.t("thisMonth"),
                    tone = BadgeTone.AMBER,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = viewModel.t("expenses"),
                    value = formatRupeesCompact(spend),
                    detail = viewModel.t("thisMonth"),
                    tone = BadgeTone.RED,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = viewModel.t("activeMembers"),
                    value = "$activeCustomerCount",
                    detail = viewModel.t("totalCount", mapOf("count" to customers.size)),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Actions: Top two tasks with one-tap thumb-friendly buttons
        SectionHeading(title = viewModel.t("quickActions"))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PrimaryButton(
                label = viewModel.t("markAttendance"),
                icon = Icons.Default.CheckCircle,
                modifier = Modifier.weight(1f),
                onClick = { navController.navigate(Routes.ATTENDANCE) }
            )
            PrimaryButton(
                label = viewModel.t("recordPayment"),
                icon = Icons.Default.Payment,
                secondary = true,
                modifier = Modifier.weight(1f),
                onClick = { navController.navigate(Routes.PAYMENTS) }
            )
        }

        SectionHeading(title = viewModel.t("runMessAction"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconTile(Icons.Default.People, viewModel.t("customers"), onClick = { navController.navigate(Routes.CUSTOMERS) }, modifier = Modifier.weight(1f))
            IconTile(Icons.Default.RestaurantMenu, viewModel.t("menuPlan"), onClick = { navController.navigate(Routes.MENU) }, modifier = Modifier.weight(1f))
            IconTile(Icons.Default.DateRange, viewModel.t("leaves"), onClick = { navController.navigate(Routes.LEAVE) }, modifier = Modifier.weight(1f))
            IconTile(Icons.Default.ReceiptLong, viewModel.t("expenses"), onClick = { navController.navigate(Routes.EXPENSES) }, modifier = Modifier.weight(1f))
        }

        PrimaryButton(label = viewModel.t("openAdminPanel"), icon = Icons.Default.GridOn, onClick = { navController.navigate(Routes.ADMIN) })

        SectionHeading(
            title = viewModel.t("needsAttention"),
            action = if (lowStock.size > 5) viewModel.t("viewAll") else null,
            onActionClick = { navController.navigate(Routes.INVENTORY) }
        )
        if (lowStock.isEmpty()) {
            EmptyState(
                icon = Icons.Default.CheckCircle,
                title = viewModel.t("allStockHealthy"),
                detail = viewModel.t("allClearHealthy")
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(19.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(19.dp))
                    .background(colors.card)
                    .padding(horizontal = 14.dp)
            ) {
                val displayItems = lowStock.take(5)
                displayItems.forEachIndexed { index, item ->
                    RowItem(
                        icon = Icons.Default.Warning,
                        title = item.name,
                        detail = "${item.quantity} / ${item.minimum} ${item.unit}",
                        destructive = true,
                        onClick = { navController.navigate(Routes.INVENTORY) }
                    )
                    if (index < displayItems.size - 1) {
                        HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

// Temporary calculation logic port for UI
private fun reactToCustomers(customers: List<com.bhojnify.core.model.Customer>, today: String): List<Pair<com.bhojnify.core.model.Customer, com.bhojnify.core.model.ExpiryInfo>> {
    return customers.map {
        it to DateUtils.getExpiryInfo(it.expiryDate, today)
    }.filter { it.second.isExpiringSoon || it.second.isExpired }
}
