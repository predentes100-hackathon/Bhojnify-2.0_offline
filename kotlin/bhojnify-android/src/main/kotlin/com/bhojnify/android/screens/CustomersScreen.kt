package com.bhojnify.android.screens

import com.bhojnify.core.model.ExpiryInfo

import coil.request.ImageRequest
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.bhojnify.android.components.*
import kotlinx.coroutines.launch
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.bhojnify.android.components.CustomerSkeletonItem
import com.bhojnify.android.components.LocalSnackbarHostState
import com.bhojnify.android.navigation.Routes
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.android.viewmodel.MessViewModel
import com.bhojnify.core.model.Customer
import com.bhojnify.core.model.CustomerPaymentStatus
import com.bhojnify.core.model.MessPlans
import com.bhojnify.core.service.DateUtils
import com.bhojnify.core.service.RenewalRules
import androidx.compose.animation.animateContentSize
import com.bhojnify.android.utils.PhotoStorage

enum class CustomerFilter { ALL, ACTIVE, EXPIRING, EXPIRED, UNPAID }
enum class CustomerSortBy { NAME, JOINING_DATE_NEWEST, JOINING_DATE_OLDEST, EXPIRY_DATE_EARLIEST, EXPIRY_DATE_LATEST }
enum class CustomerViewMode { LIST, REGISTER }
enum class WhatsAppTemplate { NEW_REGISTRATION, REMAINING_DAYS, PLAN_EXPIRED }

private fun isValidDate(dateStr: String): Boolean {
    val trimmed = dateStr.trim()
    return trimmed.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && DateUtils.parseDateOrNull(trimmed) != null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CustomersScreen(navController: NavController, viewModel: MessViewModel) {
    val colors = BhojnifyTheme.colors
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = LocalSnackbarHostState.current
    val haptics = LocalHapticFeedback.current
    var customerToDelete by remember { mutableStateOf<Customer?>(null) }

    val customers = state.customers
    val todayStr by viewModel.today.collectAsStateWithLifecycle()

    // Search & Filter & Sort State
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(CustomerFilter.ALL) }
    var sortBy by remember { mutableStateOf(CustomerSortBy.EXPIRY_DATE_EARLIEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    var viewMode by rememberSaveable { mutableStateOf(CustomerViewMode.LIST) }

    // Add Customer Dialog State
    var showAddDialog by remember { mutableStateOf(false) }
    var formSubmitted by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var selectedPlan by remember { mutableStateOf(MessPlans.ALL.first()) }
    var customPlan by remember { mutableStateOf("") }
    var joiningDate by remember { mutableStateOf(todayStr) }
    var expiryDate by remember { mutableStateOf(DateUtils.addDays(todayStr, 30)) }
    var phone by remember { mutableStateOf("") }
    var paymentStatus by remember { mutableStateOf(CustomerPaymentStatus.PAID) }
    var initialAmount by remember { mutableStateOf("") }
    var validityDays by remember { mutableStateOf(state.policies.maxPlanValidityDays.toString()) }
    var maxLeaveDays by remember { mutableStateOf(state.policies.maxLeaveDays.toString()) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

    // Customer Detail Dialog State
    var selectedCustomerForDetails by remember { mutableStateOf<Customer?>(null) }
    // Edit Customer Dialog State
    var customerToEdit by remember { mutableStateOf<Customer?>(null) }
    var editName by remember { mutableStateOf("") }
    var editPhone by remember { mutableStateOf("") }
    var editPlan by remember { mutableStateOf("") }
    var editJoiningDate by remember { mutableStateOf("") }
    var editExpiryDate by remember { mutableStateOf("") }
    var editPaymentStatus by remember { mutableStateOf(CustomerPaymentStatus.PAID) }
    var markPaidAmount by remember { mutableStateOf("") }
    var showMarkPaidDialog by remember { mutableStateOf<Customer?>(null) }
    var renewCustomer by remember { mutableStateOf<Customer?>(null) }
    var renewalDuration by remember { mutableStateOf("30") }
    var renewalValidity by remember { mutableStateOf("") }
    var renewalMaxLeave by remember { mutableStateOf("") }
    var renewalAmount by remember { mutableStateOf("") }
    var renewalStartDate by remember { mutableStateOf(todayStr) }

    // WhatsApp Template Dialog State
    var showWhatsAppTemplateDialog by remember { mutableStateOf<Customer?>(null) }

    // Image Picker Launcher
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImageUri = uri
        }
    }

    val plans = MessPlans.ALL

    val onPlanSelect = { plan: String ->
        selectedPlan = plan
        val days = when {
            plan.contains("15-Day") -> 15L
            plan.contains("Daily") -> 1L
            else -> 30L
        }
        val baseDate = if (isValidDate(joiningDate)) joiningDate.trim() else todayStr
        expiryDate = DateUtils.addDays(baseDate, days)
    }

    val handleCreateCustomer = {
        formSubmitted = true
        val finalPlan = if (selectedPlan == "Custom Plan") customPlan.trim() else selectedPlan
        val cleanJoining = joiningDate.trim()
        val cleanExpiry = expiryDate.trim()
        val cleanPhone = phone.trim()
        val cleanName = name.trim()
        val validity = validityDays.toIntOrNull()
        val maxLeave = maxLeaveDays.toIntOrNull()

        if (cleanName.isEmpty() || finalPlan.isEmpty() || cleanJoining.isEmpty() || cleanExpiry.isEmpty() || cleanPhone.isEmpty()) {
            Toast.makeText(context, viewModel.t("customerRequiredMessage"), Toast.LENGTH_SHORT).show()
        } else if (!isValidDate(cleanJoining) || !isValidDate(cleanExpiry)) {
            Toast.makeText(context, viewModel.t("invalidDate"), Toast.LENGTH_SHORT).show()
        } else if (validity == null || validity <= 0 || maxLeave == null || maxLeave < 0) {
            Toast.makeText(context, viewModel.t("invalidNumber"), Toast.LENGTH_SHORT).show()
        } else if (initialAmount.isNotBlank() && (initialAmount.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } == null)) {
            Toast.makeText(context, viewModel.t("invalidAmount"), Toast.LENGTH_SHORT).show()
        } else if (DateUtils.parseDate(cleanExpiry).isBefore(DateUtils.parseDate(cleanJoining))) {
            Toast.makeText(context, viewModel.t("expiryBeforeJoining"), Toast.LENGTH_SHORT).show()
        } else if (DateUtils.parseDate(cleanExpiry).isAfter(DateUtils.parseDate(DateUtils.addDays(cleanJoining, validity.toLong())))) {
            Toast.makeText(context, viewModel.t("validityExceeded"), Toast.LENGTH_SHORT).show()
        } else {
            viewModel.addCustomer(
                name = cleanName,
                plan = finalPlan,
                joiningDate = cleanJoining,
                expiryDate = cleanExpiry,
                phone = cleanPhone,
                paymentStatus = paymentStatus,
                imageUri = selectedImageUri?.let { PhotoStorage.copyToAppStorage(context, it) },
                initialAmount = initialAmount.toDoubleOrNull()
                ,validityDays = validity
                ,maxLeaveDays = maxLeave
            )
            name = ""
            selectedPlan = plans.first()
            customPlan = ""
            joiningDate = todayStr
            expiryDate = DateUtils.addDays(todayStr, 30)
            phone = ""
            paymentStatus = CustomerPaymentStatus.PAID
            initialAmount = ""
            validityDays = state.policies.maxPlanValidityDays.toString()
            maxLeaveDays = state.policies.maxLeaveDays.toString()
            selectedImageUri = null
            showAddDialog = false
            formSubmitted = false
            Toast.makeText(context, viewModel.t("customerRegisteredSuccess"), Toast.LENGTH_SHORT).show()
        }
    }

    // WhatsApp Message Template Generators
    fun generateNewRegistrationMessage(customer: Customer, viewModel: MessViewModel): String {
        val messName = state.profile.messName.ifEmpty { viewModel.t("yourMess") }
        val plan = customer.plan
        val joiningDate = customer.joiningDate
        val expiryDate = customer.expiryDate
        val validityDays = customer.validityDays ?: state.policies.maxPlanValidityDays
        return buildString {
            append("Hello ${customer.name}!\n\n")
            append("Welcome to ${messName}! 🍛\n\n")
            append("Your meal plan has been registered:\n")
            append("📋 Plan: $plan\n")
            append("📅 Joining Date: $joiningDate\n")
            append("📅 Expiry Date: $expiryDate\n")
            append("⏱ Validity: $validityDays days\n\n")
            append("Your payment status: ${viewModel.localized(customer.paymentStatus.displayName)}\n\n")
            append("Thank you for choosing us! For any queries, feel free to contact us.\n")
            append("Team $messName")
        }
    }

    fun generateRemainingDaysMessage(customer: Customer, viewModel: MessViewModel): String {
        val today = todayStr
        val info = DateUtils.getExpiryInfo(customer.expiryDate, today)
        val daysRemaining = info.daysRemaining
        val messName = state.profile.messName.ifEmpty { viewModel.t("yourMess") }
        val plan = customer.plan
        val expiryDate = customer.expiryDate
        val statusText = when {
            info.isExpired -> viewModel.t("expired")
            daysRemaining == 0L -> viewModel.t("expiresToday")
            info.isExpiringSoon -> viewModel.t("expiresInDays", mapOf("days" to daysRemaining))
            else -> viewModel.t("daysLeft", mapOf("days" to daysRemaining))
        }
        return buildString {
            append("Hello ${customer.name}!\n\n")
            append("📋 Plan: $plan\n")
            append("📅 Expiry Date: $expiryDate\n")
            append("📊 Status: $statusText\n\n")
            append("This is a reminder from $messName about your meal plan subscription.\n")
            append("Please renew your plan before expiry to continue uninterrupted meals.\n\n")
            append("For renewal or queries, contact us.\n")
            append("Team $messName")
        }
    }

    fun generatePlanExpiredMessage(customer: Customer, viewModel: MessViewModel): String {
        val messName = state.profile.messName.ifEmpty { viewModel.t("yourMess") }
        val plan = customer.plan
        val expiryDate = customer.expiryDate
        val today = todayStr
        val info = DateUtils.getExpiryInfo(customer.expiryDate, today)
        val daysOverdue = (-info.daysRemaining).coerceAtLeast(0)
        return buildString {
            append("Hello ${customer.name}!\n\n")
            append("⚠️ URGENT: Your meal plan has expired!\n\n")
            append("📋 Plan: $plan\n")
            append("📅 Expired on: $expiryDate\n")
            append("📆 Days overdue: $daysOverdue\n\n")
            append("Your meal services have been paused. To resume, please renew your plan immediately.\n\n")
            append("Contact $messName for renewal options and payment.\n\n")
            append("Team $messName")
        }
    }

    // Precompute ExpiryInfo once per customer and remember
    val customerExpiryMap = remember(customers, todayStr) {
        customers.associate { it.id to DateUtils.getExpiryInfo(it.expiryDate, todayStr) }
    }

    val (activeCount, expiringCount, expiredCount, unpaidCount) = remember(customers, customerExpiryMap) {
        var act = 0
        var expSoon = 0
        var exp = 0
        var unp = 0
        for (c in customers) {
            val info = customerExpiryMap[c.id]
            if (info?.status == com.bhojnify.core.model.ExpiryStatus.ACTIVE) act++
            if (info?.isExpiringSoon == true) expSoon++
            if (info?.isExpired == true) exp++
            if (c.paymentStatus == CustomerPaymentStatus.UNPAID) unp++
        }
        listOf(act, expSoon, exp, unp)
    }

    val filteredCustomers = remember(customers, customerExpiryMap, searchQuery, activeFilter, sortBy) {
        val q = searchQuery.trim().lowercase()
        customers.filter { customer ->
            val matchesSearch = if (q.isEmpty()) true else {
                customer.name.lowercase().contains(q) ||
                customer.phone.lowercase().contains(q) ||
                customer.plan.lowercase().contains(q)
            }

            val info = customerExpiryMap[customer.id]
            val matchesTab = when (activeFilter) {
                CustomerFilter.ACTIVE -> info?.status == com.bhojnify.core.model.ExpiryStatus.ACTIVE
                CustomerFilter.EXPIRING -> info?.isExpiringSoon == true
                CustomerFilter.EXPIRED -> info?.isExpired == true
                CustomerFilter.UNPAID -> customer.paymentStatus == CustomerPaymentStatus.UNPAID
                CustomerFilter.ALL -> true
            }

            matchesSearch && matchesTab
        }.let { matching ->
            when (sortBy) {
                CustomerSortBy.NAME -> matching.sortedBy { it.name.lowercase() }
                CustomerSortBy.JOINING_DATE_NEWEST -> matching.sortedWith(
                    compareByDescending<Customer> { sortableDateKey(it.joiningDate) }
                        .thenBy { it.name.lowercase() }
                )
                CustomerSortBy.JOINING_DATE_OLDEST -> matching.sortedWith(
                    compareBy<Customer> { sortableDateKey(it.joiningDate) }
                        .thenBy { it.name.lowercase() }
                )
                CustomerSortBy.EXPIRY_DATE_EARLIEST -> matching.sortedWith(
                    compareBy<Customer> { sortableDateKey(it.expiryDate) }
                        .thenBy { it.name.lowercase() }
                )
                CustomerSortBy.EXPIRY_DATE_LATEST -> matching.sortedWith(
                    compareByDescending<Customer> { sortableDateKey(it.expiryDate) }
                        .thenBy { it.name.lowercase() }
                )
            }
        }
    }

    val isReady by viewModel.isReady.collectAsStateWithLifecycle()
    if (!isReady) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(colors.background),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "skeleton_header") {
                Header(
                    eyebrow = viewModel.t("ownerTools"),
                    title = viewModel.t("customers"),
                    subtitle = viewModel.t("customerListSubtitle")
                )
            }
            items(3) {
                CustomerSkeletonItem()
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Header(
                    eyebrow = viewModel.t("ownerTools"),
                    title = viewModel.t("customers"),
                    subtitle = viewModel.t("customerListSubtitle"),
                    actionContentDescription = viewModel.t("profile"),
                    onActionClick = { navController.navigate(Routes.PROFILE) }
                )
            }

            item(key = "add_btn") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(viewModel.t("customerOperations"), color = colors.foreground, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(viewModel.t("customerOperationsDetail"), color = colors.mutedForeground, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            name = ""
                            selectedPlan = plans.first()
                            customPlan = ""
                            joiningDate = todayStr
                            expiryDate = DateUtils.addDays(todayStr, 30)
                            phone = ""
                            paymentStatus = CustomerPaymentStatus.PAID
                            initialAmount = ""
                            selectedImageUri = null
                            formSubmitted = false
                            showAddDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.primaryForeground
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = viewModel.t("newCustomer"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            item(key = "view_mode_toggle") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                        .background(colors.card)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Card List Mode Tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (viewMode == CustomerViewMode.LIST) colors.primary else Color.Transparent)
                            .clickable { viewMode = CustomerViewMode.LIST }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ViewStream,
                                contentDescription = null,
                                tint = if (viewMode == CustomerViewMode.LIST) colors.primaryForeground else colors.mutedForeground,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = viewModel.t("listView"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == CustomerViewMode.LIST) colors.primaryForeground else colors.foreground
                            )
                        }
                    }

                    // Register / Ledger Mode Tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (viewMode == CustomerViewMode.REGISTER) colors.primary else Color.Transparent)
                            .clickable { viewMode = CustomerViewMode.REGISTER }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = if (viewMode == CustomerViewMode.REGISTER) colors.primaryForeground else colors.mutedForeground,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = viewModel.t("registerMode"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == CustomerViewMode.REGISTER) colors.primaryForeground else colors.foreground
                            )
                        }
                    }
                }
            }

            item(key = "stats_grid") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, if (activeFilter == CustomerFilter.ALL) colors.primary else colors.border, RoundedCornerShape(14.dp))
                            .background(if (activeFilter == CustomerFilter.ALL) colors.primary else colors.card)
                            .clickable { activeFilter = CustomerFilter.ALL }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                Icons.Default.People,
                                null,
                                tint = if (activeFilter == CustomerFilter.ALL) colors.accent else colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${customers.size}",
                                color = if (activeFilter == CustomerFilter.ALL) colors.primaryForeground else colors.foreground,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = viewModel.t("all"),
                                color = if (activeFilter == CustomerFilter.ALL) colors.primaryForeground else colors.mutedForeground,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, if (activeFilter == CustomerFilter.ACTIVE) colors.primary else colors.border, RoundedCornerShape(14.dp))
                            .background(if (activeFilter == CustomerFilter.ACTIVE) colors.secondary else colors.card)
                            .clickable { activeFilter = CustomerFilter.ACTIVE }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(Icons.Default.VerifiedUser, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Text(text = "$activeCount", color = colors.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(text = viewModel.t("active"), color = colors.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, if (activeFilter == CustomerFilter.EXPIRING) colors.accentForeground else colors.border, RoundedCornerShape(14.dp))
                            .background(if (activeFilter == CustomerFilter.EXPIRING) colors.accent else colors.card)
                            .clickable { activeFilter = CustomerFilter.EXPIRING }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                Icons.Default.Timer,
                                null,
                                tint = if (activeFilter == CustomerFilter.EXPIRING) colors.accentForeground else colors.mutedForeground,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "$expiringCount",
                                color = if (activeFilter == CustomerFilter.EXPIRING) colors.accentForeground else colors.foreground,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = viewModel.t("expiringSoon"),
                                color = if (activeFilter == CustomerFilter.EXPIRING) colors.accentForeground else colors.mutedForeground,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, if (activeFilter == CustomerFilter.EXPIRED) colors.destructive else colors.border, RoundedCornerShape(14.dp))
                            .background(if (activeFilter == CustomerFilter.EXPIRED) colors.destructive else colors.card)
                            .clickable { activeFilter = CustomerFilter.EXPIRED }
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                Icons.Default.Warning,
                                null,
                                tint = if (activeFilter == CustomerFilter.EXPIRED) colors.destructiveForeground else colors.destructive,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "$expiredCount",
                                color = if (activeFilter == CustomerFilter.EXPIRED) colors.destructiveForeground else colors.destructive,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = viewModel.t("expired"),
                                color = if (activeFilter == CustomerFilter.EXPIRED) colors.destructiveForeground else colors.mutedForeground,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Sticky Header: Search, Sort and Filter Tabs
            stickyHeader(key = "search_and_filters") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Live Search Bar with Clear action
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(viewModel.t("searchCustomers"), color = colors.mutedForeground, fontSize = 14.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = colors.mutedForeground) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = viewModel.t("clearSearch"), tint = colors.mutedForeground)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.card,
                            unfocusedContainerColor = colors.card,
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.border,
                            focusedTextColor = colors.foreground,
                            unfocusedTextColor = colors.foreground
                        )
                    )

                    // Date-wise sorting
                    Box {
                        OutlinedButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.card,
                                contentColor = colors.foreground
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(sortLabel(sortBy), modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            modifier = Modifier.background(colors.card)
                        ) {
                            CustomerSortBy.values().forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = sortLabel(option),
                                            color = if (sortBy == option) colors.primary else colors.foreground,
                                            fontWeight = if (sortBy == option) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        sortBy = option
                                        showSortMenu = false
                                    },
                                    leadingIcon = if (sortBy == option) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = colors.primary) }
                                    } else null
                                )
                            }
                        }
                    }

                    // Filter Tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CustomerFilter.values().forEach { filter ->
                            val isSelected = activeFilter == filter
                            val count = when (filter) {
                                CustomerFilter.ALL -> customers.size
                                CustomerFilter.ACTIVE -> activeCount
                                CustomerFilter.EXPIRING -> expiringCount
                                CustomerFilter.EXPIRED -> expiredCount
                                CustomerFilter.UNPAID -> unpaidCount
                            }
                            val label = when (filter) {
                                CustomerFilter.ALL -> viewModel.t("all")
                                CustomerFilter.ACTIVE -> viewModel.t("active")
                                CustomerFilter.EXPIRING -> viewModel.t("expiringSoon")
                                CustomerFilter.EXPIRED -> viewModel.t("expired")
                                CustomerFilter.UNPAID -> viewModel.t("unpaid")
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, if (isSelected) colors.primary else colors.border, RoundedCornerShape(12.dp))
                                    .background(if (isSelected) colors.primary else colors.card)
                                    .clickable { activeFilter = filter }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) colors.primaryForeground else colors.foreground,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) colors.accent else colors.secondary)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "$count",
                                            color = if (isSelected) colors.accentForeground else colors.primary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (filteredCustomers.isEmpty()) {
                item(key = "empty_state") {
                    if (searchQuery.isNotEmpty()) {
                        EmptyState(
                            icon = Icons.Default.Search,
                            title = viewModel.t("noSearchResults"),
                            detail = viewModel.t("noSearchResultsDetail")
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Default.Groups,
                            title = viewModel.t("noCustomers"),
                            detail = viewModel.t("noCustomersDetail")
                        )
                    }
                }
            } else if (viewMode == CustomerViewMode.LIST) {
                items(filteredCustomers, key = { it.id }) { customer ->
                    val info = customerExpiryMap[customer.id] ?: DateUtils.getExpiryInfo(customer.expiryDate, todayStr)
                    val daysRemaining = info.daysRemaining
                    val isExpired = info.isExpired
                    val isExpiringSoon = info.isExpiringSoon

                    val tone = when {
                        isExpired -> BadgeTone.RED
                        isExpiringSoon -> BadgeTone.AMBER
                        else -> BadgeTone.GREEN
                    }
                    val label = when {
                        isExpired -> viewModel.t("expired")
                        daysRemaining == 0L -> viewModel.t("expiresToday")
                        isExpiringSoon -> viewModel.t("expiresInDays", mapOf("days" to daysRemaining))
                        else -> viewModel.t("daysLeft", mapOf("days" to daysRemaining))
                    }

                    CustomerRow(
                        customer = customer,
                        expiryInfo = info,
                        label = label,
                        tone = tone,
                        localizedPaymentStatus = viewModel.localized(customer.paymentStatus.displayName),
                        callLabel = viewModel.t("callCustomer"),
                        whatsAppLabel = viewModel.t("whatsappCustomer"),
                        renewLabel = viewModel.t("renewPlan"),
                        onCustomerClick = { selectedCustomerForDetails = customer },
                        onCallClick = {
                            try {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                context.startActivity(intent)
                            } catch (e: ActivityNotFoundException) {
                                Toast.makeText(context, "No app found to handle phone calls", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Unable to place call", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onWhatsAppClick = {
                            showWhatsAppTemplateDialog = customer
                        },
                        onRenewClick = {
                            renewCustomer = customer
                            renewalValidity = (customer.validityDays ?: state.policies.maxPlanValidityDays).toString()
                            renewalMaxLeave = (customer.maxLeaveDays ?: state.policies.maxLeaveDays).toString()
                            renewalDuration = minOf(30, renewalValidity.toIntOrNull() ?: 30).toString()
                            renewalAmount = ""
                            renewalStartDate = RenewalRules.defaultStart(customer, todayStr)
                        }
                    )
                }
            } else {
                item(key = "customer_register_view") {
                    CustomerRegisterView(
                        customers = filteredCustomers,
                        customerExpiryMap = customerExpiryMap,
                        todayStr = todayStr,
                        onCustomerClick = { selectedCustomerForDetails = it },
                        onCallClick = { customer ->
                            try {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                context.startActivity(intent)
                            } catch (e: ActivityNotFoundException) {
                                Toast.makeText(context, "No app found to handle phone calls", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Unable to place call", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onWhatsAppClick = { customer ->
                            showWhatsAppTemplateDialog = customer
                        },
                        onEditClick = { customer ->
                            editName = customer.name
                            editPhone = customer.phone
                            editPlan = customer.plan
                            editJoiningDate = customer.joiningDate
                            editExpiryDate = customer.expiryDate
                            editPaymentStatus = customer.paymentStatus
                            customerToEdit = customer
                        },
                        t = { viewModel.t(it) }
                    )
                }
            }
        }
    }
    // ADD CUSTOMER DIALOG
    if (showAddDialog) {
        Dialog(onDismissRequest = { showAddDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.card,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = viewModel.t("addNewCustomer"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.foreground
                        )
                        IconButton(onClick = { showAddDialog = false }) {
                            Icon(Icons.Default.Close, "Close", tint = colors.mutedForeground)
                        }
                    }

                    // Photo Picker in Dialog
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .border(2.dp, if (selectedImageUri != null) colors.primary else colors.border, CircleShape)
                                .background(colors.secondary)
                                .clickable { galleryLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selectedImageUri != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(selectedImageUri)
                                        .crossfade(true)
                                        .size(240)
                                        .build(),
                                    contentDescription = "Customer Photo",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(Icons.Default.AddAPhoto, "Add Photo", tint = colors.primary, modifier = Modifier.size(32.dp))
                            }
                        }

                        Button(
                            onClick = { galleryLauncher.launch("image/*") },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.primary),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (selectedImageUri != null) viewModel.t("changePhoto") else viewModel.t("addCustomerPhoto"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    FormField(
                        label = viewModel.t("customerName"),
                        value = name,
                        onValueChange = { name = it },
                        placeholder = viewModel.t("enterCustomerName"),
                        isError = formSubmitted && name.trim().isEmpty(),
                        errorMessage = viewModel.t("fieldRequired")
                    )

                    Text(text = viewModel.t("selectPlan"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        plans.forEach { plan ->
                            val isSelected = selectedPlan == plan
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, if (isSelected) colors.primary else colors.border, RoundedCornerShape(12.dp))
                                    .background(if (isSelected) colors.secondary else colors.background)
                                    .clickable { onPlanSelect(plan) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        null,
                                        tint = if (isSelected) colors.primary else colors.mutedForeground,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(text = plan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (isSelected) colors.primary else colors.foreground)
                                }
                            }
                        }
                    }

                    if (selectedPlan == "Custom Plan") {
                        FormField(
                            label = viewModel.t("planName"),
                            value = customPlan,
                            onValueChange = { customPlan = it },
                            placeholder = viewModel.t("enterPlanName"),
                            isError = formSubmitted && selectedPlan == "Custom Plan" && customPlan.trim().isEmpty(),
                            errorMessage = viewModel.t("fieldRequired")
                        )
                    }

                    DateField(label = viewModel.t("joiningDate"), value = joiningDate, onValueChange = { joiningDate = it; onPlanSelect(selectedPlan) }, confirmLabel = viewModel.t("confirm"), cancelLabel = viewModel.t("cancel"))
                    DateField(label = viewModel.t("expiryDate"), value = expiryDate, onValueChange = { expiryDate = it }, confirmLabel = viewModel.t("confirm"), cancelLabel = viewModel.t("cancel"))
                    FormField(label = viewModel.t("maxPlanValidity"), value = validityDays, onValueChange = { validityDays = it }, placeholder = "40", keyboardType = KeyboardType.Number)
                    FormField(label = viewModel.t("maxLeave"), value = maxLeaveDays, onValueChange = { maxLeaveDays = it }, placeholder = "10", keyboardType = KeyboardType.Number)
                    FormField(
                        label = viewModel.t("customerPhone"),
                        value = phone,
                        onValueChange = { phone = it },
                        placeholder = viewModel.t("enterCustomerPhone"),
                        keyboardType = KeyboardType.Phone,
                        isError = formSubmitted && phone.trim().isEmpty(),
                        errorMessage = viewModel.t("fieldRequired")
                    )
                    FormField(label = viewModel.t("onboardingPayment"), value = initialAmount, onValueChange = { initialAmount = it }, placeholder = viewModel.t("optionalAmount"), keyboardType = KeyboardType.Number)

                    Text(text = viewModel.t("paymentStatus"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomerPaymentStatus.values().forEach { status ->
                            val isSelected = paymentStatus == status
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .border(1.dp, if (isSelected) colors.primary else colors.border, RoundedCornerShape(12.dp))
                                    .background(if (isSelected) colors.secondary else colors.background)
                                    .clickable { paymentStatus = status },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = viewModel.localized(status.displayName), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showAddDialog = false },
                            modifier = Modifier.weight(1f).height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.foreground),
                            shape = RoundedCornerShape(13.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text(text = viewModel.t("cancel"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = handleCreateCustomer,
                            modifier = Modifier.weight(2f).height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = viewModel.t("addToCustomers"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // CUSTOMER DETAILS DIALOG
    selectedCustomerForDetails?.let { customer ->
        Dialog(onDismissRequest = { selectedCustomerForDetails = null }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.card,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = viewModel.t("customerDetails"),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.foreground
                        )
                        IconButton(onClick = { selectedCustomerForDetails = null }) {
                            Icon(Icons.Default.Close, "Close", tint = colors.mutedForeground)
                        }
                    }

                    // Avatar & Name
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CustomerAvatar(
                            imageUri = customer.imageUri,
                            name = customer.name,
                            size = 80.dp
                        )

                        Text(
                            text = customer.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.foreground
                        )
                        Text(
                            text = customer.phone,
                            fontSize = 13.sp,
                            color = colors.mutedForeground
                        )
                    }

                    // Direct Action Buttons (Call & WhatsApp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                    context.startActivity(intent)
                                } catch (e: ActivityNotFoundException) {
                                    Toast.makeText(context, "No app found to handle phone calls", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Unable to place call", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f).height(42.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.primary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Call, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = viewModel.t("callCustomer"), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                showWhatsAppTemplateDialog = customer
                            },
                            modifier = Modifier.weight(1f).height(42.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE8F5E9), contentColor = Color(0xFF2E7D32)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Chat, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = viewModel.t("whatsappCustomer"), fontWeight = FontWeight.Bold)
                        }
                    }

                    // Subscription details card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                            .background(colors.background)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(text = viewModel.t("subscriptionDetails"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.foreground)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(text = "${viewModel.t("planName")}:", fontSize = 12.sp, color = colors.mutedForeground)
                            Text(text = customer.plan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "${viewModel.t("paymentStatus")}:", fontSize = 12.sp, color = colors.mutedForeground)
                            Badge(
                                label = viewModel.localized(customer.paymentStatus.displayName),
                                tone = if (customer.paymentStatus == CustomerPaymentStatus.PAID) BadgeTone.GREEN else BadgeTone.AMBER
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(text = "${viewModel.t("joiningDate")}:", fontSize = 12.sp, color = colors.mutedForeground)
                            Text(text = customer.joiningDate, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(text = "${viewModel.t("expiryDate")}:", fontSize = 12.sp, color = colors.mutedForeground)
                            Text(text = customer.expiryDate, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                        }
                    }

                    // Renew & Delete Action Buttons
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                editName = customer.name
                                editPhone = customer.phone
                                editPlan = customer.plan
                                editJoiningDate = customer.joiningDate
                                editExpiryDate = customer.expiryDate
                                editPaymentStatus = customer.paymentStatus
                                customerToEdit = customer
                                selectedCustomerForDetails = null
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.foreground),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Default.Edit, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = viewModel.t("editInfo"), fontWeight = FontWeight.Bold)
                        }

                        if (customer.paymentStatus == CustomerPaymentStatus.UNPAID) {
                            Button(
                                onClick = {
                                    markPaidAmount = ""
                                    showMarkPaidDialog = customer
                                    selectedCustomerForDetails = null
                                },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground),
                                shape = RoundedCornerShape(13.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = viewModel.t("markAsPaid"), fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = {
                                renewCustomer = customer
                                renewalValidity = (customer.validityDays ?: state.policies.maxPlanValidityDays).toString()
                                renewalMaxLeave = (customer.maxLeaveDays ?: state.policies.maxLeaveDays).toString()
                                renewalDuration = minOf(30, renewalValidity.toIntOrNull() ?: 30).toString()
                                renewalAmount = ""
                                renewalStartDate = RenewalRules.defaultStart(customer, todayStr)
                                selectedCustomerForDetails = null
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = viewModel.t("renewPlan"), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                customerToDelete = customer
                                selectedCustomerForDetails = null
                            },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.destructive, contentColor = colors.destructiveForeground),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Default.Delete, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = viewModel.t("deleteCustomer"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // EDIT CUSTOMER DIALOG
    customerToEdit?.let { original ->
        Dialog(onDismissRequest = { customerToEdit = null }) {
            Surface(shape = RoundedCornerShape(22.dp), color = colors.card, modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
                Column(modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(viewModel.t("editCustomer"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                        IconButton(onClick = { customerToEdit = null }) { Icon(Icons.Default.Close, "Close", tint = colors.mutedForeground) }
                    }
                    FormField(label = viewModel.t("customerName"), value = editName, onValueChange = { editName = it }, placeholder = viewModel.t("customerName"))
                    FormField(label = viewModel.t("customerPhone"), value = editPhone, onValueChange = { editPhone = it }, placeholder = viewModel.t("enterCustomerPhone"), keyboardType = KeyboardType.Phone)
                    FormField(label = viewModel.t("planName"), value = editPlan, onValueChange = { editPlan = it }, placeholder = viewModel.t("planName"))
                    DateField(label = viewModel.t("joiningDate"), value = editJoiningDate, onValueChange = { editJoiningDate = it }, confirmLabel = viewModel.t("confirm"), cancelLabel = viewModel.t("cancel"))
                    DateField(label = viewModel.t("expiryDate"), value = editExpiryDate, onValueChange = { editExpiryDate = it }, confirmLabel = viewModel.t("confirm"), cancelLabel = viewModel.t("cancel"))
                    Text(viewModel.t("paymentStatus"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomerPaymentStatus.values().forEach { status ->
                            val isSel = editPaymentStatus == status
                            Box(modifier = Modifier.weight(1f).height(44.dp).border(1.dp, if (isSel) colors.primary else colors.border, RoundedCornerShape(12.dp)).background(if (isSel) colors.secondary else colors.background).clickable { editPaymentStatus = status }, contentAlignment = Alignment.Center) {
                                Text(text = viewModel.localized(status.displayName), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { customerToEdit = null }, modifier = Modifier.weight(1f).height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.foreground), shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(viewModel.t("cancel"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                        Button(
                            onClick = {
                                val cleanName = editName.trim()
                                val cleanPhone = editPhone.trim()
                                val cleanPlan = editPlan.trim()
                                val cleanJoining = editJoiningDate.trim()
                                val cleanExpiry = editExpiryDate.trim()

                                if (cleanName.isBlank() || cleanPhone.isBlank()) {
                                    Toast.makeText(context, viewModel.t("namePhoneRequired"), Toast.LENGTH_SHORT).show()
                                } else if (!isValidDate(cleanJoining) || !isValidDate(cleanExpiry)) {
                                    Toast.makeText(context, viewModel.t("invalidDate"), Toast.LENGTH_SHORT).show()
                                } else if (DateUtils.parseDate(cleanExpiry).isBefore(DateUtils.parseDate(cleanJoining))) {
                                    Toast.makeText(context, viewModel.t("expiryBeforeJoining"), Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.updateCustomer(original.id) {
                                        it.copy(
                                            name = cleanName,
                                            phone = cleanPhone,
                                            plan = cleanPlan,
                                            joiningDate = cleanJoining,
                                            expiryDate = cleanExpiry,
                                            paymentStatus = editPaymentStatus
                                        )
                                    }
                                    Toast.makeText(context, viewModel.t("customerUpdated"), Toast.LENGTH_SHORT).show()
                                    customerToEdit = null
                                }
                            },
                            modifier = Modifier.weight(2f).height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground), shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(viewModel.t("saveChanges"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }


    if (customerToDelete != null) {
        val toDel = customerToDelete!!
        AlertDialog(
            onDismissRequest = { customerToDelete = null },
            title = { Text(viewModel.t("deleteCustomer"), fontWeight = FontWeight.Bold) },
            text = {
                Text("${viewModel.t("deleteCustomerConfirm")} (${toDel.name})\n\n${viewModel.t("deleteCustomerConfirmDetail")}")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        PhotoStorage.delete(context, toDel.imageUri)
                        viewModel.deleteCustomer(toDel.id)
                        scope.launch {
                            snackbarHostState.showSnackbar(viewModel.t("customerRemoved"))
                        }
                        customerToDelete = null
                    }
                ) {
                    Text(viewModel.t("delete"), color = colors.destructive, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { customerToDelete = null }) {
                    Text(viewModel.t("cancel"), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // MARK AS PAID DIALOG
    showMarkPaidDialog?.let { customer ->
        Dialog(onDismissRequest = { showMarkPaidDialog = null }) {
            Surface(shape = RoundedCornerShape(22.dp), color = colors.card, modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(viewModel.t("markAsPaidCustomer", mapOf("name" to customer.name)), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.foreground)
                    FormField(label = viewModel.t("amountReceived"), value = markPaidAmount, onValueChange = { markPaidAmount = it }, placeholder = viewModel.t("enterAmount"), keyboardType = KeyboardType.Number)
                    Text(viewModel.t("leaveBlankMarkPaid"), color = colors.mutedForeground, fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { showMarkPaidDialog = null }, modifier = Modifier.weight(1f).height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.foreground), shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(viewModel.t("cancel"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                        Button(
                            onClick = {
                                val text = markPaidAmount.trim()
                                val value = text.toDoubleOrNull()
                                // Blank = mark paid without a payment entry. Anything else must be a real amount, not silently dropped.
                                if (text.isNotEmpty() && (value == null || !value.isFinite() || value <= 0.0)) {
                                    Toast.makeText(context, viewModel.t("invalidAmount"), Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.markCustomerPaid(customer.id, value)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    Toast.makeText(context, viewModel.t("markedPaid"), Toast.LENGTH_SHORT).show()
                                    markPaidAmount = ""
                                    showMarkPaidDialog = null
                                }
                            },
                            modifier = Modifier.weight(2f).height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground), shape = RoundedCornerShape(13.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(viewModel.t("confirmPaid"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    renewCustomer?.let { customer ->
        Dialog(onDismissRequest = { renewCustomer = null }) {
            Surface(shape = RoundedCornerShape(22.dp), color = colors.card, modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(viewModel.t("renewPlan"), color = colors.foreground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(viewModel.t("renewCustomerPrompt", mapOf("name" to customer.name)), color = colors.mutedForeground, fontSize = 12.sp)
                    FormField(viewModel.t("renewalDuration"), renewalDuration, { renewalDuration = it }, "30", KeyboardType.Number)
                    DateField(label = viewModel.t("renewalStartDate"), value = renewalStartDate, onValueChange = { renewalStartDate = it }, confirmLabel = viewModel.t("confirm"), cancelLabel = viewModel.t("cancel"))
                    // Live result so the owner sees exactly what a back-dated or early renewal does.
                    val previewDuration = renewalDuration.toLongOrNull()?.takeIf { it > 0 }
                    if (previewDuration != null && isValidDate(renewalStartDate)) {
                        val preview = RenewalRules.preview(renewalStartDate.trim(), previewDuration, todayStr)
                        val problem = RenewalRules.validate(customer, renewalStartDate.trim(), previewDuration, todayStr)
                        val usedDays = DateUtils.daysBetween(renewalStartDate.trim(), todayStr)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (problem != null) colors.destructive.copy(alpha = 0.12f) else colors.secondary)
                                .animateContentSize().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                if (problem != null) viewModel.t(problem.messageKey)
                                else viewModel.t("renewalPreview", mapOf("date" to DateUtils.formatDate(preview.newExpiry, state.language), "days" to preview.daysLeft)),
                                color = if (problem != null) colors.destructive else colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold
                            )
                            if (problem == null && usedDays > 0) {
                                Text(viewModel.t("renewalPastStart", mapOf("days" to usedDays)), color = colors.mutedForeground, fontSize = 12.sp)
                            }
                        }
                    }
                    FormField(viewModel.t("maxPlanValidity"), renewalValidity, { renewalValidity = it }, "40", KeyboardType.Number)
                    FormField(viewModel.t("maxLeave"), renewalMaxLeave, { renewalMaxLeave = it }, "10", KeyboardType.Number)
                    FormField(viewModel.t("optionalAmount"), renewalAmount, { renewalAmount = it }, viewModel.t("optionalAmount"), KeyboardType.Number)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { renewCustomer = null }, Modifier.weight(1f).height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.foreground), shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(viewModel.t("cancel"), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                        Button(onClick = {
                            val duration = renewalDuration.toLongOrNull()
                            val validity = renewalValidity.toIntOrNull()
                            val leaveDays = renewalMaxLeave.toIntOrNull()
                            val amountText = renewalAmount.trim()
                            val amountValue = amountText.toDoubleOrNull()
                            if (duration == null || validity == null || leaveDays == null || duration <= 0 || duration > validity || leaveDays < 0 || !isValidDate(renewalStartDate)) {
                                Toast.makeText(context, viewModel.t("renewalInvalid"), Toast.LENGTH_SHORT).show()
                            } else if (amountText.isNotEmpty() && (amountValue == null || !amountValue.isFinite() || amountValue < 0.0)) {
                                Toast.makeText(context, viewModel.t("invalidAmount"), Toast.LENGTH_SHORT).show()
                            } else if (RenewalRules.validate(customer, renewalStartDate.trim(), duration, todayStr) != null) {
                                Toast.makeText(context, viewModel.t(RenewalRules.validate(customer, renewalStartDate.trim(), duration, todayStr)!!.messageKey), Toast.LENGTH_LONG).show()
                            } else {
                                val previous = customer
                                val paymentId = viewModel.renewCustomerPlan(customer.id, duration, renewalAmount.toDoubleOrNull(), validity, leaveDays, renewalStartDate.trim())
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                renewCustomer = null
                                scope.launch {
                                    val result = snackbarHostState.showSnackbar(message = viewModel.t("planRenewedFor", mapOf("name" to customer.name)), actionLabel = viewModel.t("undo"), duration = SnackbarDuration.Short)
                                    if (result == SnackbarResult.ActionPerformed) {
                                        // Undo must also drop the renewal payment, or revenue stays inflated.
                                        viewModel.undoRenewal(previous, paymentId)
                                        snackbarHostState.showSnackbar(viewModel.t("planRenewalUndone"))
                                    }
                                }
                            }
                        }, Modifier.weight(2f).height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground), shape = RoundedCornerShape(13.dp)) { Text(viewModel.t("renewPlan"), fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }

    // WhatsApp Template Selection Dialog
    showWhatsAppTemplateDialog?.let { customer ->
        Dialog(onDismissRequest = { showWhatsAppTemplateDialog = null }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.card,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = viewModel.t("whatsappSelectTemplate"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.foreground
                    )
                    Text(
                        text = "${customer.name} • ${customer.phone}",
                        fontSize = 13.sp,
                        color = colors.mutedForeground
                    )
                    HorizontalDivider(color = colors.border)
                    
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // New Registration Template
                        TemplateOption(
                            title = viewModel.t("whatsappNewRegistration"),
                            subtitle = viewModel.t("welcomeMessageDetails"),
                            icon = Icons.Default.PersonAdd,
                            onClick = {
                                sendWhatsAppMessage(
                                    customer = customer,
                                    message = generateNewRegistrationMessage(customer, viewModel),
                                    context = context
                                )
                                showWhatsAppTemplateDialog = null
                            }
                        )
                        
                        // Remaining Days Template
                        TemplateOption(
                            title = viewModel.t("whatsappRemainingDays"),
                            subtitle = viewModel.t("currentStatusDetails"),
                            icon = Icons.Default.Schedule,
                            onClick = {
                                sendWhatsAppMessage(
                                    customer = customer,
                                    message = generateRemainingDaysMessage(customer, viewModel),
                                    context = context
                                )
                                showWhatsAppTemplateDialog = null
                            }
                        )
                        
                        // Plan Expired Template
                        TemplateOption(
                            title = viewModel.t("whatsappPlanExpired"),
                            subtitle = viewModel.t("urgentRenewalDetails"),
                            icon = Icons.Default.Warning,
                            onClick = {
                                sendWhatsAppMessage(
                                    customer = customer,
                                    message = generatePlanExpiredMessage(customer, viewModel),
                                    context = context
                                )
                                showWhatsAppTemplateDialog = null
                            }
                        )
                    }
                }
            }
        }
    }
}

private fun sendWhatsAppMessage(customer: Customer, message: String, context: android.content.Context) {
    try {
        val cleanPhone = customer.phone.replace(Regex("[^0-9]"), "").let {
            if (it.length == 10) "91$it" else it
        }
        val encodedMessage = Uri.encode(message)
        val url = "https://wa.me/$cleanPhone?text=$encodedMessage"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "WhatsApp is not installed", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to open WhatsApp", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun TemplateOption(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BhojnifyTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.background)
            .clickable { onClick() }
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.secondary),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = colors.primary, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = colors.foreground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = colors.mutedForeground,
                    fontSize = 12.sp
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                null,
                tint = colors.mutedForeground,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun sortableDateKey(dateStr: String): String {
    return if (dateStr.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) dateStr else "0000-00-00"
}

private fun sortLabel(sortBy: CustomerSortBy): String {
    return when (sortBy) {
        CustomerSortBy.NAME -> "Sort by Name (A-Z)"
        CustomerSortBy.JOINING_DATE_NEWEST -> "Joining Date: Newest First"
        CustomerSortBy.JOINING_DATE_OLDEST -> "Joining Date: Oldest First"
        CustomerSortBy.EXPIRY_DATE_EARLIEST -> "Expiry Date: Earliest First"
        CustomerSortBy.EXPIRY_DATE_LATEST -> "Expiry Date: Latest First"
    }
}

@Composable
fun CustomerAvatar(
    imageUri: String?,
    name: String,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val colors = BhojnifyTheme.colors
    val context = LocalContext.current
    val initials = remember(name) {
        name.split(" ").mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString("").uppercase()
    }

    if (!imageUri.isNullOrEmpty()) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(PhotoStorage.resolve(context, imageUri))
                .crossfade(true)
                .size((size.value * 3).toInt())
                .build(),
            contentDescription = name,
            modifier = modifier
                .size(size)
                .clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(colors.secondary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = colors.primary,
                fontSize = if (size > 50.dp) 22.sp else 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun CustomerRow(
    customer: Customer,
    expiryInfo: ExpiryInfo,
    label: String,
    tone: BadgeTone,
    localizedPaymentStatus: String,
    callLabel: String,
    whatsAppLabel: String,
    renewLabel: String,
    onCustomerClick: () -> Unit,
    onCallClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
    onRenewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = BhojnifyTheme.colors
    val rowDescription = remember(customer, expiryInfo, localizedPaymentStatus) {
        "${customer.name}, ${customer.plan}, $label, $localizedPaymentStatus, phone ${customer.phone}"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .background(colors.card)
            .semantics(mergeDescendants = true) {
                contentDescription = rowDescription
            }
            .clickable { onCustomerClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header row with avatar and basic info
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CustomerAvatar(imageUri = customer.imageUri, name = customer.name, size = 48.dp)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = customer.name,
                        color = colors.foreground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        Icons.Default.ChevronRight,
                        null,
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Badge(label = label, tone = tone)
                    Badge(
                        label = localizedPaymentStatus,
                        tone = if (customer.paymentStatus == CustomerPaymentStatus.PAID) BadgeTone.GREEN else BadgeTone.AMBER
                    )
                }
            }
        }

        // Meta row (Plan and Dates)
        HorizontalDivider(color = colors.border, thickness = 0.5.dp)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Restaurant, null, tint = colors.mutedForeground, modifier = Modifier.size(13.dp))
                Text(text = customer.plan, color = colors.foreground, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.CalendarToday, null, tint = colors.mutedForeground, modifier = Modifier.size(13.dp))
                Text(text = "${customer.joiningDate} → ${customer.expiryDate}", color = colors.mutedForeground, fontSize = 12.sp)
            }
        }

        // Card Quick Action Buttons
        HorizontalDivider(color = colors.border, thickness = 0.5.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Call Button
            Button(
                onClick = onCallClick,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.primary),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.Call, null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = callLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            // WhatsApp Button
            Button(
                onClick = onWhatsAppClick,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE8F5E9), contentColor = Color(0xFF2E7D32)),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.Chat, null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = whatsAppLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            // Renew Button
            Button(
                onClick = onRenewClick,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.primaryForeground),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.Refresh, null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = renewLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
