package com.bhojnify.android.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.bhojnify.android.components.*
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.android.viewmodel.MessViewModel
import com.bhojnify.core.model.LeaveStatus
import com.bhojnify.core.model.Meal
import com.bhojnify.core.service.AttendanceCalculator
import com.bhojnify.core.service.AttendanceStatus
import com.bhojnify.core.service.DateUtils
import java.time.LocalDate
import java.time.YearMonth

private enum class AttendanceView { DAY, MONTH }

@Composable
fun AttendanceScreen(navController: NavController, viewModel: MessViewModel) {
    val colors = BhojnifyTheme.colors
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    var selectedDate by remember { mutableStateOf(today) }
    var selectedMeal by remember { mutableStateOf(Meal.LUNCH) }
    var selectedView by remember { mutableStateOf(AttendanceView.DAY) }
    var month by remember { mutableStateOf(DateUtils.currentYearMonth()) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<AttendanceStatus?>(null) }

    val summary by remember(state.customers, state.leaves, selectedDate, selectedMeal) {
        derivedStateOf { AttendanceCalculator.summaryFor(selectedDate, selectedMeal, state.customers, state.leaves) }
    }
    val filteredRows by remember(state.customers, state.leaves, selectedDate, selectedMeal, search, statusFilter) {
        derivedStateOf {
            state.customers
                .asSequence()
                .filter { search.isBlank() || it.name.contains(search.trim(), ignoreCase = true) || it.plan.contains(search.trim(), ignoreCase = true) }
                .map { it to AttendanceCalculator.statusFor(it, selectedDate, selectedMeal, state.leaves) }
                .filter { statusFilter == null || it.second == statusFilter }
                .toList()
        }
    }
    val monthValue = remember(month) { runCatching { YearMonth.parse(month) }.getOrElse { YearMonth.now() } }
    val monthMatrix by remember(state.customers, state.leaves, month, selectedMeal) {
        derivedStateOf { AttendanceCalculator.monthMatrix(month, state.customers, state.leaves, selectedMeal) }
    }

    fun openDatePicker() {
        val date = DateUtils.parseDate(selectedDate)
        DatePickerDialog(
            context,
            { _, year, monthIndex, day ->
                selectedDate = LocalDate.of(year, monthIndex + 1, day).toString()
                month = selectedDate.take(7)
                selectedView = AttendanceView.DAY
            },
            date.year,
            date.monthValue - 1,
            date.dayOfMonth
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    val monthScroll = rememberScrollState()

    // One scrolling list for the whole screen: the controls scroll away so customers get the full height.
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "header") {
            Header(
                eyebrow = "${viewModel.t("attendanceRegister")}  •  ${viewModel.t("today")}",
                title = viewModel.t("attendance"),
                subtitle = viewModel.t("attendanceDerivedSubtitle")
            )
        }
        item(key = "view_toggle") { ViewToggle(selectedView, colors, viewModel) { selectedView = it } }
        item(key = "date_controls") {
            DateControls(
                selectedDate = selectedDate,
                today = today,
                month = monthValue,
                view = selectedView,
                colors = colors,
                viewModel = viewModel,
                onPrevious = {
                    if (selectedView == AttendanceView.DAY) selectedDate = DateUtils.addDays(selectedDate, -1)
                    else month = DateUtils.previousYearMonth(month)
                },
                onNext = {
                    if (selectedView == AttendanceView.DAY) selectedDate = DateUtils.addDays(selectedDate, 1)
                    else month = DateUtils.nextYearMonth(month)
                },
                onToday = { selectedDate = today; month = today.take(7); selectedView = AttendanceView.DAY },
                onDatePicker = ::openDatePicker,
                canGoNext = selectedView == AttendanceView.MONTH || selectedDate < today
            )
        }
        item(key = "meal_tabs") { MealTabs(selectedMeal, colors) { selectedMeal = it } }
        item(key = "summary") { SummaryGrid(summary, colors, viewModel) }

        if (selectedView == AttendanceView.DAY) {
            item(key = "search") {
                FormField(
                    label = viewModel.t("searchCustomers"),
                    value = search,
                    onValueChange = { search = it },
                    placeholder = viewModel.t("searchCustomersPlaceholder")
                )
            }
            item(key = "filters") { FilterChips(statusFilter, colors, viewModel) { statusFilter = it } }
            items(filteredRows, key = { it.first.id }) { (customer, status) ->
                DayCustomerRow(customer, status, state.leaves, selectedDate, colors, viewModel, Modifier.animateItem())
            }
            if (filteredRows.isEmpty()) {
                item(key = "empty") { EmptyState(Icons.Default.CalendarMonth, viewModel.t("noAttendanceCustomers"), viewModel.t("noAttendanceCustomersDetail")) }
            }
        } else {
            monthRegister(
                month = monthValue,
                customers = state.customers,
                matrix = monthMatrix,
                today = today,
                colors = colors,
                viewModel = viewModel,
                horizontal = monthScroll,
                onDayClick = { date -> selectedDate = date; selectedView = AttendanceView.DAY }
            )
        }
    }
}

@Composable
private fun ViewToggle(selected: AttendanceView, colors: com.bhojnify.android.theme.BhojnifyColors, viewModel: MessViewModel, onSelect: (AttendanceView) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card).border(1.dp, colors.border, RoundedCornerShape(14.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AttendanceView.entries.forEach { view ->
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(if (selected == view) colors.primary else Color.Transparent)
                    .clickable { onSelect(view) },
                contentAlignment = Alignment.Center
            ) { Text(if (view == AttendanceView.DAY) viewModel.t("dayView") else viewModel.t("monthView"), color = if (selected == view) colors.primaryForeground else colors.foreground, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun DateControls(
    selectedDate: String,
    today: String,
    month: YearMonth,
    view: AttendanceView,
    colors: com.bhojnify.android.theme.BhojnifyColors,
    viewModel: MessViewModel,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onDatePicker: () -> Unit,
    canGoNext: Boolean
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        SmallIconButton(Icons.Default.ChevronLeft, viewModel.t("previousDay"), colors) { onPrevious() }
        Column(Modifier.weight(1f).clickable { onDatePicker() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (view == AttendanceView.DAY) DateUtils.formatDateFull(selectedDate) else DateUtils.formatYearMonth(month.toString()), color = colors.foreground, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (view == AttendanceView.DAY) Text(viewModel.t("tapToChooseDate"), color = colors.mutedForeground, fontSize = 11.sp)
        }
        SmallIconButton(Icons.Default.ChevronRight, viewModel.t("nextDay"), colors, enabled = canGoNext) { onNext() }
        Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(colors.secondary).clickable { onToday() }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Today, null, tint = colors.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SmallIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, colors: com.bhojnify.android.theme.BhojnifyColors, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(if (enabled) colors.card else colors.muted.copy(alpha = .4f)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = if (enabled) colors.foreground else colors.mutedForeground)
    }
}

@Composable
private fun MealTabs(selected: Meal, colors: com.bhojnify.android.theme.BhojnifyColors, onSelect: (Meal) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Meal.LUNCH, Meal.DINNER).forEach { meal ->
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(if (selected == meal) colors.primary else Color.Transparent).clickable { onSelect(meal) }, contentAlignment = Alignment.Center) {
                Text(meal.displayName, color = if (selected == meal) colors.primaryForeground else colors.foreground, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SummaryGrid(summary: com.bhojnify.core.service.AttendanceSummary, colors: com.bhojnify.android.theme.BhojnifyColors, viewModel: MessViewModel) {
    // A single compact row (was a 2x2 grid of 112dp cards that took half the screen).
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SummaryTile(viewModel.t("present"), summary.present.toString(), colors.primary, colors.primaryForeground, Modifier.weight(1f))
        SummaryTile(viewModel.t("onLeave"), summary.onLeave.toString(), colors.accent, colors.accentForeground, Modifier.weight(1f))
        SummaryTile(viewModel.t("totalActive"), summary.totalActive.toString(), colors.muted, colors.foreground, Modifier.weight(1f))
        SummaryTile(viewModel.t("attendanceRate"), "${summary.attendancePercent}%", colors.secondary, colors.primary, Modifier.weight(1f))
    }
}

@Composable
private fun SummaryTile(label: String, value: String, bg: Color, fg: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = value,
            transitionSpec = {
                (androidx.compose.animation.slideInVertically { it / 2 } + androidx.compose.animation.fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutVertically { -it / 2 } + androidx.compose.animation.fadeOut())
            },
            label = "summary_value"
        ) { v -> Text(v, color = fg, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        Text(label, color = fg.copy(alpha = 0.8f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FilterChips(selected: AttendanceStatus?, colors: com.bhojnify.android.theme.BhojnifyColors, viewModel: MessViewModel, onSelect: (AttendanceStatus?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(null to viewModel.t("all"), AttendanceStatus.PRESENT to viewModel.t("present"), AttendanceStatus.ON_LEAVE to viewModel.t("onLeave"), AttendanceStatus.NOT_ACTIVE to viewModel.t("notActive")).forEach { (status, label) ->
            Box(Modifier.heightIn(min = 44.dp).clickable { onSelect(status) }, contentAlignment = Alignment.Center) { Badge(label, if (selected == status) BadgeTone.GREEN else BadgeTone.GRAY) }
        }
    }
}

@Composable
private fun DayCustomerRow(customer: com.bhojnify.core.model.Customer, status: AttendanceStatus, leaves: List<com.bhojnify.core.model.LeaveRequest>, date: String, colors: com.bhojnify.android.theme.BhojnifyColors, viewModel: MessViewModel, modifier: Modifier = Modifier) {
    val leave = leaves.firstOrNull { it.customerId == customer.id && it.status != LeaveStatus.DECLINED && date >= it.from && date <= (it.to ?: viewModel.today.value) }
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.card).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(colors.secondary), contentAlignment = Alignment.Center) { Text(customer.name.take(1).uppercase(), color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(customer.name, color = colors.foreground, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(customer.plan, color = colors.mutedForeground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (leave != null) Text("${DateUtils.formatDate(leave.from)} - ${DateUtils.formatDate(leave.to ?: viewModel.today.value)}", color = colors.mutedForeground, fontSize = 11.sp)
        }
        Badge(statusLabel(status, viewModel), statusTone(status))
    }
}

private fun statusLabel(status: AttendanceStatus, viewModel: MessViewModel) = when (status) {
    AttendanceStatus.PRESENT -> viewModel.t("present")
    AttendanceStatus.ON_LEAVE -> viewModel.t("onLeave")
    AttendanceStatus.NOT_ACTIVE -> viewModel.t("notActive")
    AttendanceStatus.NOT_IN_PLAN -> viewModel.t("notInPlan")
}

private fun statusTone(status: AttendanceStatus) = when (status) {
    AttendanceStatus.PRESENT -> BadgeTone.GREEN
    AttendanceStatus.ON_LEAVE -> BadgeTone.AMBER
    else -> BadgeTone.GRAY
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun androidx.compose.foundation.lazy.LazyListScope.monthRegister(
    month: YearMonth,
    customers: List<com.bhojnify.core.model.Customer>,
    matrix: Map<String, Map<String, AttendanceStatus>>,
    today: String,
    colors: com.bhojnify.android.theme.BhojnifyColors,
    viewModel: MessViewModel,
    horizontal: androidx.compose.foundation.ScrollState,
    onDayClick: (String) -> Unit
) {
    val cellWidth = 42.dp
    // Day header stays pinned while scrolling down through customers.
    stickyHeader(key = "month_header") {
        Row(Modifier.fillMaxWidth().background(colors.background).padding(vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(viewModel.t("customer"), color = colors.foreground, fontWeight = FontWeight.Bold, modifier = Modifier.width(116.dp).padding(start = 10.dp))
                Row(Modifier.horizontalScroll(horizontal)) {
                    (1..month.lengthOfMonth()).forEach { day ->
                        val date = month.atDay(day).toString()
                        Column(Modifier.width(cellWidth).clickable { onDayClick(date) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(day.toString(), color = if (date == today) colors.primary else colors.foreground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(month.atDay(day).dayOfWeek.name.take(1), color = colors.mutedForeground, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
    items(customers, key = { "month_${it.id}" }) { customer ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.card).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(customer.name, color = colors.foreground, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(116.dp).padding(start = 10.dp))
            // Same ScrollState as the header: swiping any row scrolls every row and the day numbers together.
            Row(Modifier.horizontalScroll(horizontal)) {
                val values = matrix[customer.id].orEmpty()
                (1..month.lengthOfMonth()).forEach { day ->
                    val date = month.atDay(day).toString()
                    MonthCell(values[date], date == today, cellWidth, colors)
                }
            }
        }
    }
}

@Composable
private fun MonthCell(status: AttendanceStatus?, isToday: Boolean, width: androidx.compose.ui.unit.Dp, colors: com.bhojnify.android.theme.BhojnifyColors) {
    val (label, color) = when (status) {
        AttendanceStatus.PRESENT -> "●" to colors.primary
        AttendanceStatus.ON_LEAVE -> "L" to colors.accent
        AttendanceStatus.NOT_ACTIVE -> "–" to colors.mutedForeground
        AttendanceStatus.NOT_IN_PLAN -> "–" to colors.mutedForeground
        null -> "–" to colors.mutedForeground
    }
    Box(Modifier.width(width).height(36.dp).padding(3.dp).clip(RoundedCornerShape(8.dp)).background(if (isToday) colors.secondary else Color.Transparent), contentAlignment = Alignment.Center) {
        Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
