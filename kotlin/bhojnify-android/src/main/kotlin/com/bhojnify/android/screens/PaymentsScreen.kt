package com.bhojnify.android.screens

import com.bhojnify.android.utils.formatRupees
import com.bhojnify.android.utils.Receipt
import com.bhojnify.android.utils.ShareFiles
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import com.bhojnify.android.utils.formatRupeesCompact
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bhojnify.android.components.EmptyState
import com.bhojnify.android.components.FormField
import com.bhojnify.android.components.Header
import com.bhojnify.android.components.PrimaryButton
import com.bhojnify.android.components.SectionHeading
import com.bhojnify.android.navigation.Routes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.bhojnify.android.components.CustomerSkeletonItem
import com.bhojnify.android.components.LocalSnackbarHostState
import kotlinx.coroutines.launch
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.android.viewmodel.MessViewModel
import com.bhojnify.core.model.Customer
import com.bhojnify.core.model.Payment

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentsScreen(navController: NavController, viewModel: MessViewModel) {
    val colors = BhojnifyTheme.colors
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = LocalSnackbarHostState.current
    val haptics = LocalHapticFeedback.current

    val payments = state.payments
    val customers = state.customers

    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("UPI") }
    var note by remember { mutableStateOf("") }
    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    var showCustomerPicker by remember { mutableStateOf(false) }

    val selectedCustomer = customers.find { it.id == selectedCustomerId }
    var paymentQuery by remember { mutableStateOf("") }
    var shownPayments by remember { mutableIntStateOf(PAGE) }
    val customerNames = remember(customers) { customers.associate { it.id to it.name } }
    // Search across note, method, date, amount and the linked customer's name.
    val filteredPayments = remember(payments, paymentQuery, customerNames) {
        val q = paymentQuery.trim().lowercase()
        if (q.isEmpty()) payments else payments.filter { p ->
            listOfNotNull(p.note, p.method, p.date, p.amount.toBigDecimal().stripTrailingZeros().toPlainString(), customerNames[p.customerId])
                .any { it.lowercase().contains(q) }
        }
    }
    val receiptLabels = Receipt.Labels(
        title = viewModel.t("paymentReceipt"), receiptNo = viewModel.t("receiptNo"), date = viewModel.t("date"),
        customer = viewModel.t("customer"), plan = viewModel.t("plan"), validTill = viewModel.t("validTill"),
        method = viewModel.t("paymentMethod"), note = viewModel.t("note"), amount = viewModel.t("amount"),
        thanks = viewModel.t("receiptThanks")
    )
    var attemptedSubmit by remember { mutableStateOf(false) }
    val amountDouble = amount.toDoubleOrNull()
    val isAmountError = (amount.isNotBlank() && (amountDouble == null || amountDouble <= 0.0)) || (attemptedSubmit && (amountDouble == null || amountDouble <= 0.0))
    val isNoteError = attemptedSubmit && note.trim().isEmpty()

    val add: () -> Unit = {
        attemptedSubmit = true
        val a = amount.toDoubleOrNull()
        if (a == null || a <= 0.0 || note.trim().isEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.addPayment(a, method.trim(), note.trim(), selectedCustomerId)
            amount = ""
            note = ""
            selectedCustomerId = null
            attemptedSubmit = false
            scope.launch {
                snackbarHostState.showSnackbar(viewModel.t("paymentRecordedMessage"))
            }
        }
    }

    val isReady by viewModel.isReady.collectAsStateWithLifecycle()
    if (!isReady) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(colors.background),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "skeleton_header") {
                Header(
                    eyebrow = viewModel.t("ownerTools"),
                    title = viewModel.t("paymentLedger"),
                    subtitle = viewModel.t("paymentSubtitle")
                )
            }
            items(3) {
                CustomerSkeletonItem()
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Header(
                eyebrow = viewModel.t("ownerTools"),
                title = viewModel.t("paymentLedger"),
                subtitle = viewModel.t("paymentSubtitle"),
                actionContentDescription = viewModel.t("profile"),
                onActionClick = { navController.navigate(Routes.PROFILE) }
            )
        }

        item(key = "ledger_banner") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(21.dp))
                    .background(colors.primary)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.CheckCircle, null, tint = colors.accent, modifier = Modifier.size(30.dp))
                Column {
                    Text(text = viewModel.t("ledgerUpToDate"), color = colors.primaryForeground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(text = viewModel.t("recordsStayOnDevice"), color = colors.primaryForeground.copy(alpha = 0.76f), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        item(key = "record_payment_heading") {
            SectionHeading(title = viewModel.t("recordPayment"))
        }

        item(key = "record_payment_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                    .background(colors.card)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Optional Customer Picker Dropdown
                if (customers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = viewModel.t("chooseCustomer"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.foreground
                        )
                        Box {
                            OutlinedButton(
                                onClick = { showCustomerPicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.background,
                                    contentColor = colors.foreground
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                            ) {
                                Text(
                                    text = selectedCustomer?.name ?: viewModel.t("chooseCustomer"),
                                    color = if (selectedCustomer != null) colors.foreground else colors.mutedForeground,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showCustomerPicker,
                                onDismissRequest = { showCustomerPicker = false },
                                modifier = Modifier.background(colors.card)
                            ) {
                                DropdownMenuItem(
                                    text = { Text(viewModel.t("all"), color = colors.foreground) },
                                    onClick = {
                                        selectedCustomerId = null
                                        showCustomerPicker = false
                                    }
                                )
                                customers.forEach { cust ->
                                    DropdownMenuItem(
                                        text = { Text("${cust.name} (${cust.plan})", color = colors.foreground) },
                                        onClick = {
                                            selectedCustomerId = cust.id
                                            showCustomerPicker = false
                                            if (note.isBlank()) {
                                                note = "${cust.name} - ${cust.plan}"
                                            }
                                            val expectedAmt = cust.amount ?: when (cust.plan) {
                                                com.bhojnify.core.model.MessPlans.MONTHLY_UNLIMITED -> 3000.0
                                                com.bhojnify.core.model.MessPlans.MONTHLY_LUNCH_ONLY, com.bhojnify.core.model.MessPlans.MONTHLY_DINNER_ONLY -> 1800.0
                                                com.bhojnify.core.model.MessPlans.FIFTEEN_DAY_FLEXI -> 1600.0
                                                com.bhojnify.core.model.MessPlans.DAILY_PASS -> 100.0
                                                else -> null
                                            }
                                            if (expectedAmt != null) {
                                                amount = expectedAmt.toInt().toString()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Amount Field with Inline Validation
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = viewModel.t("amount"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.foreground
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        placeholder = { Text(viewModel.t("enterPaymentAmount"), color = colors.mutedForeground, fontSize = 14.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(13.dp),
                        isError = isAmountError,
                        supportingText = if (isAmountError) {
                            { Text(viewModel.t("enterValidAmount"), color = colors.destructive) }
                        } else null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.card,
                            unfocusedContainerColor = colors.card,
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.input,
                            focusedTextColor = colors.foreground,
                            unfocusedTextColor = colors.foreground
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Method selection with FilterChips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = viewModel.t("method"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.foreground
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("UPI", "Cash", "Card").forEach { opt ->
                            val isSel = method == opt
                            FilterChip(
                                selected = isSel,
                                onClick = { method = opt },
                                label = { Text(viewModel.localized(opt), fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                                leadingIcon = if (isSel) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                FormField(
                    label = viewModel.t("note"),
                    value = note,
                    onValueChange = { note = it },
                    placeholder = viewModel.t("enterPaymentNote"),
                    isError = isNoteError,
                    errorMessage = viewModel.t("fieldRequired")
                )

                PrimaryButton(
                    label = viewModel.t("recordPaymentButton"),
                    icon = Icons.Default.Check,
                    onClick = add
                )
            }
        }

        item(key = "past_payments_heading") {
            SectionHeading(title = viewModel.t("pastPayments"), action = if (payments.isNotEmpty()) "${filteredPayments.size}" else null)
        }

        if (payments.size > 5) {
            item(key = "payment_search") {
                OutlinedTextField(
                    value = paymentQuery,
                    onValueChange = { paymentQuery = it; shownPayments = PAGE },
                    placeholder = { Text(viewModel.t("searchPayments")) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (payments.isEmpty()) {
            item(key = "empty_state") {
                EmptyState(
                    icon = Icons.Default.Payment,
                    title = viewModel.t("noPaymentsFound"),
                    detail = viewModel.t("noPaymentsFoundDetail")
                )
            }
        } else {
            items(filteredPayments.take(shownPayments), key = { it.id }) { payment ->
                PaymentRow(
                    payment = payment,
                    localizedMethod = viewModel.localized(payment.method),
                    deleteLabel = viewModel.t("deletePayment"),
                    receiptLabel = viewModel.t("shareReceipt"),
                    customerName = customerNames[payment.customerId],
                    modifier = Modifier.animateItem(),
                    onReceipt = {
                        val file = Receipt.render(context, payment, customers.find { it.id == payment.customerId }, state.profile, receiptLabels)
                        ShareFiles.share(context, file, "image/png", viewModel.t("shareReceipt"))
                    },
                    onDelete = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.deletePayment(payment.id)
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(viewModel.t("paymentDeleted"), actionLabel = viewModel.t("undo"), duration = SnackbarDuration.Short)
                            if (result == SnackbarResult.ActionPerformed) viewModel.restorePayment(payment)
                        }
                    }
                )
            }
            if (filteredPayments.size > shownPayments) {
                item(key = "show_more_payments") {
                    TextButton(onClick = { shownPayments += PAGE }, modifier = Modifier.fillMaxWidth()) {
                        Text(viewModel.t("showMoreCount", mapOf("count" to filteredPayments.size - shownPayments)))
                    }
                }
            }
        }
    }
}

private const val PAGE = 30

@Composable
fun PaymentRow(
    payment: Payment,
    localizedMethod: String,
    deleteLabel: String = "",
    receiptLabel: String = "",
    customerName: String? = null,
    modifier: Modifier = Modifier,
    onReceipt: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val colors = BhojnifyTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .background(colors.card)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.secondary),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Receipt, null, tint = colors.primary, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(text = payment.note, color = colors.foreground, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(text = listOfNotNull(payment.date, localizedMethod, customerName).joinToString(" · "), color = colors.mutedForeground, fontSize = 11.sp)
        }
        Text(text = formatRupees(payment.amount), color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (onReceipt != null) {
            IconButton(onClick = onReceipt) {
                Icon(Icons.Default.Share, contentDescription = receiptLabel, tint = colors.primary, modifier = Modifier.size(18.dp))
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = deleteLabel, tint = colors.mutedForeground, modifier = Modifier.size(18.dp))
            }
        }
    }
}
