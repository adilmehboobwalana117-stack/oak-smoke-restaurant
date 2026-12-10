package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DailyPayrollSummaryRow
import com.example.data.DutyAttendanceStatus
import com.example.data.MonthlyPayrollSummaryRow
import com.example.data.SalaryCycle
import com.example.data.SalaryPaymentMethod
import com.example.data.SalaryPayoutStatus
import com.example.data.StaffMember
import com.example.data.StaffSalaryPayout
import com.example.data.UserRoleTier
import com.example.data.computeDailyPayrollRow
import com.example.data.computeMonthlyPayrollRow
import com.example.data.daysInMonth
import com.example.data.formatMonthTitle
import com.example.data.formatPkr
import com.example.data.formatWorkedHoursShort
import com.example.data.todayDateKey
import com.example.services.BluetoothThermalPrinterService
import com.example.services.SalaryPrintService
import com.example.ui.components.BluetoothPrinterDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SmokedCard
import com.example.ui.components.StaffPhotoAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.viewmodel.RestaurantViewModel
import kotlinx.coroutines.launch
import java.util.Locale

data class SalaryPayRequest(
    val staff: StaffMember,
    val payCycle: SalaryCycle,
    val periodKey: String,
    val suggestedBasePkr: Long,
    val presentDays: Int,
    val halfDays: Int,
    val absentDays: Int,
    val dayOffDays: Int,
    val defaultStatus: SalaryPayoutStatus = SalaryPayoutStatus.PAID
)

@Composable
fun MonthlySalaryPane(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val staffList by viewModel.allStaffMembers.collectAsStateWithLifecycle()
    val selectedMonthKey by viewModel.selectedDutyMonthKey.collectAsStateWithLifecycle()
    val monthlyDutyLogs by viewModel.monthlyDutyLogs.collectAsStateWithLifecycle()
    val allPayouts by viewModel.salaryPayouts.collectAsStateWithLifecycle()
    val savedPrinter by viewModel.savedThermalPrinter.collectAsStateWithLifecycle()

    var deductAbsences by remember { mutableStateOf(true) }
    var cycleFilter by remember { mutableStateOf("ALL") }
    var payRequest by remember { mutableStateOf<SalaryPayRequest?>(null) }
    var completedSlip by remember { mutableStateOf<StaffSalaryPayout?>(null) }
    var showPrinterDialog by remember { mutableStateOf(false) }

    val activeStaff = remember(staffList, cycleFilter) {
        staffList.filter { it.active }.filter {
            when (cycleFilter) {
                "MONTHLY" -> it.effectiveSalaryCycle() == SalaryCycle.MONTHLY
                "DAILY" -> it.effectiveSalaryCycle() == SalaryCycle.DAILY
                else -> true
            }
        }
    }

    val rows: List<MonthlyPayrollSummaryRow> = remember(activeStaff, selectedMonthKey, monthlyDutyLogs, allPayouts, deductAbsences) {
        activeStaff.map { staff ->
            computeMonthlyPayrollRow(
                staff = staff,
                monthKey = selectedMonthKey,
                monthDutyLogs = monthlyDutyLogs,
                monthPayouts = allPayouts,
                deductAbsencesForMonthly = deductAbsences
            )
        }
    }

    val totalEarned = rows.sumOf { it.earnedPkr }
    val totalPaid = rows.sumOf { it.alreadyPaidPkr }
    val totalDue = rows.sumOf { it.remainingDuePkr }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SmokedCard(borderColor = SmokedAmber.copy(alpha = 0.55f)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.shiftDutyMonth(-1) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous Month", tint = SmokedAmber)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatMonthTitle(selectedMonthKey),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SmokedAmber
                            )
                            Text(
                                text = "Monthly Salary Sheet · Auto-linked to 1-Month Duty",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.shiftDutyMonth(1) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = "Next Month", tint = SmokedAmber)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricCard(label = "Earned", value = formatPkr(totalEarned), accent = SmokedAmber, icon = Icons.Filled.AccountBalanceWallet, modifier = Modifier.weight(1f))
                        KpiMetricCard(label = "Paid / Adv", value = formatPkr(totalPaid), accent = CorianderGreen, icon = Icons.Filled.Payments, modifier = Modifier.weight(1f))
                        KpiMetricCard(label = "Balance Due", value = formatPkr(totalDue), accent = CrimsonEmber, icon = Icons.Filled.ReceiptLong, modifier = Modifier.weight(1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Deduct Absences & Half Days", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Deduct per-day rate for Marked Absent & 50% for Half-Day",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = deductAbsences, onCheckedChange = { deductAbsences = it })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(selected = cycleFilter == "ALL", onClick = { cycleFilter = "ALL" }, label = { Text("All (${staffList.count { it.active }})") })
                        FilterChip(selected = cycleFilter == "MONTHLY", onClick = { cycleFilter = "MONTHLY" }, label = { Text("Monthly") })
                        FilterChip(selected = cycleFilter == "DAILY", onClick = { cycleFilter = "DAILY" }, label = { Text("Daily Wage") })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                SalaryPrintService.printMonthlyPayrollSheetPdf(context, selectedMonthKey, rows, deductAbsences)
                                    .onFailure { viewModel.showMessage(it.message ?: "PDF print failed") }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("print_monthly_salary_pdf_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Print PDF Sheet")
                        }
                        OutlinedButton(
                            onClick = {
                                val printer = savedPrinter
                                if (printer == null) {
                                    showPrinterDialog = true
                                } else {
                                    scope.launch {
                                        val lines = rows.map { r ->
                                            "${r.staff.fullName.take(14)} (${r.presentDays}P/${r.absentDays}A)" to "Due ${r.remainingDuePkr}"
                                        }
                                        BluetoothThermalPrinterService.printPayrollSummary(
                                            context = context,
                                            title = "Monthly Payroll",
                                            periodLabel = formatMonthTitle(selectedMonthKey),
                                            linesData = lines,
                                            totalEarnedPkr = totalEarned,
                                            totalPaidPkr = totalPaid,
                                            totalBalancePkr = totalDue,
                                            printerOverride = printer
                                        ).onSuccess {
                                            viewModel.showMessage("Printed Monthly Payroll on ${printer.name}!")
                                        }.onFailure {
                                            viewModel.showMessage(it.message ?: "Bluetooth print failed")
                                        }
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, CorianderGreen),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("print_monthly_salary_bt_btn")
                        ) {
                            Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Thermal", color = CorianderGreen)
                        }
                    }
                }
            }
        }

        if (rows.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "No active staff in this view",
                    subtitle = "Add Staff members in the Staff & KYC tab with their Monthly Salary or Daily Wage."
                )
            }
        } else {
            items(rows, key = { "mon_sal_${it.staff.id}" }) { row ->
                SmokedCard(
                    borderColor = if (row.remainingDuePkr == 0L && row.alreadyPaidPkr > 0L) CorianderGreen else MaterialTheme.colorScheme.outline
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                StaffPhotoAvatar(fullName = row.staff.fullName, photoBase64 = row.staff.profilePhotoBase64, size = 44.dp)
                                Column {
                                    Text("${row.staff.fullName} · ${row.staff.staffId}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    val cycleLabel = if (row.staff.effectiveSalaryCycle() == SalaryCycle.DAILY) {
                                        "Daily Wage: ${formatPkr(row.perDayRatePkr)}/day"
                                    } else {
                                        "Monthly: ${formatPkr(row.staff.monthlySalaryPkr)} (${formatPkr(row.perDayRatePkr)}/day)"
                                    }
                                    Text(cycleLabel, style = MaterialTheme.typography.bodySmall, color = SmokedAmber)
                                }
                            }
                            StatusPill(
                                label = if (row.remainingDuePkr == 0L && row.alreadyPaidPkr > 0L) "SETTLED" else "DUE",
                                color = if (row.remainingDuePkr == 0L && row.alreadyPaidPkr > 0L) CorianderGreen else CrimsonEmber
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Duty: ${row.presentDays}P · ${row.halfDays}HD · ${row.absentDays}A · ${row.dayOffDays}OFF", style = MaterialTheme.typography.labelSmall)
                                Text(formatWorkedHoursShort(row.workedMinutes), style = MaterialTheme.typography.labelSmall, color = SmokedAmber)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Earned", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatPkr(row.earnedPkr), style = MonoPriceStyle)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Paid / Adv", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatPkr(row.alreadyPaidPkr), style = MonoPriceStyle, color = CorianderGreen)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Balance Due", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    formatPkr(row.remainingDuePkr),
                                    style = MonoPriceStyle,
                                    color = if (row.remainingDuePkr > 0L) CrimsonEmber else CorianderGreen
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    payRequest = SalaryPayRequest(
                                        staff = row.staff,
                                        payCycle = SalaryCycle.MONTHLY,
                                        periodKey = selectedMonthKey,
                                        suggestedBasePkr = row.remainingDuePkr.takeIf { it > 0L } ?: row.earnedPkr.coerceAtLeast(row.staff.monthlySalaryPkr),
                                        presentDays = row.presentDays,
                                        halfDays = row.halfDays,
                                        absentDays = row.absentDays,
                                        dayOffDays = row.dayOffDays,
                                        defaultStatus = SalaryPayoutStatus.PAID
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("pay_monthly_btn_${row.staff.id}")
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pay Monthly", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    payRequest = SalaryPayRequest(
                                        staff = row.staff,
                                        payCycle = SalaryCycle.MONTHLY,
                                        periodKey = selectedMonthKey,
                                        suggestedBasePkr = row.perDayRatePkr.coerceAtLeast(1000L),
                                        presentDays = row.presentDays,
                                        halfDays = row.halfDays,
                                        absentDays = row.absentDays,
                                        dayOffDays = row.dayOffDays,
                                        defaultStatus = SalaryPayoutStatus.ADVANCE
                                    )
                                },
                                border = BorderStroke(1.dp, SmokedAmber),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Advance", color = SmokedAmber)
                            }
                        }
                    }
                }
            }
        }
    }

    payRequest?.let { req ->
        DisburseSalaryDialog(
            request = req,
            onDismiss = { payRequest = null },
            onConfirm = { base, bonus, deduct, net, method, status, notes, logExpense ->
                viewModel.disburseStaffSalary(
                    staff = req.staff,
                    payCycle = req.payCycle,
                    periodKey = req.periodKey,
                    baseAmountPkr = base,
                    presentDays = req.presentDays,
                    halfDays = req.halfDays,
                    absentDays = req.absentDays,
                    dayOffDays = req.dayOffDays,
                    bonusPkr = bonus,
                    advanceOrDeductionPkr = deduct,
                    netPaidPkr = net,
                    paymentMethod = method,
                    paymentStatus = status,
                    notes = notes,
                    alsoLogExpense = logExpense,
                    onSaved = { saved -> completedSlip = saved }
                )
                payRequest = null
            }
        )
    }

    completedSlip?.let { slip ->
        SalarySlipActionDialog(
            payout = slip,
            savedPrinter = savedPrinter,
            onPrintPdf = {
                SalaryPrintService.printIndividualPayslipPdf(context, slip)
                    .onFailure { viewModel.showMessage(it.message ?: "PDF print failed") }
            },
            onPrintThermal = {
                val pr = savedPrinter
                if (pr == null) {
                    showPrinterDialog = true
                } else {
                    scope.launch {
                        BluetoothThermalPrinterService.printSalarySlip(context, slip, pr)
                            .onSuccess { viewModel.showMessage("Printed Payslip on ${pr.name}!") }
                            .onFailure { viewModel.showMessage(it.message ?: "Bluetooth print failed") }
                    }
                }
            },
            onDismiss = { completedSlip = null }
        )
    }

    if (showPrinterDialog) {
        BluetoothPrinterDialog(
            currentPrinter = savedPrinter,
            onDismiss = { showPrinterDialog = false },
            onSavePrinter = {
                viewModel.updateThermalPrinter(it)
                showPrinterDialog = false
            },
            onMessage = { viewModel.showMessage(it) }
        )
    }
}

@Composable
fun DailySalaryPane(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val staffList by viewModel.allStaffMembers.collectAsStateWithLifecycle()
    val selectedMonthKey by viewModel.selectedDutyMonthKey.collectAsStateWithLifecycle()
    val monthlyDutyLogs by viewModel.monthlyDutyLogs.collectAsStateWithLifecycle()
    val allPayouts by viewModel.salaryPayouts.collectAsStateWithLifecycle()
    val savedPrinter by viewModel.savedThermalPrinter.collectAsStateWithLifecycle()

    val today = remember { todayDateKey() }
    val maxDay = remember(selectedMonthKey) { daysInMonth(selectedMonthKey) }
    var selectedDay by remember(selectedMonthKey) {
        val defaultD = if (today.startsWith(selectedMonthKey)) today.takeLast(2).toIntOrNull() ?: 1 else 1
        mutableIntStateOf(defaultD.coerceIn(1, maxDay))
    }
    val selectedDateKey = remember(selectedMonthKey, selectedDay) {
        String.format(Locale.US, "%s-%02d", selectedMonthKey, selectedDay)
    }

    var cycleFilter by remember { mutableStateOf("ALL") }
    var payRequest by remember { mutableStateOf<SalaryPayRequest?>(null) }
    var completedSlip by remember { mutableStateOf<StaffSalaryPayout?>(null) }
    var showPrinterDialog by remember { mutableStateOf(false) }

    val activeStaff = remember(staffList, cycleFilter) {
        staffList.filter { it.active }.filter {
            when (cycleFilter) {
                "DAILY" -> it.effectiveSalaryCycle() == SalaryCycle.DAILY
                "MONTHLY" -> it.effectiveSalaryCycle() == SalaryCycle.MONTHLY
                else -> true
            }
        }
    }

    val rows: List<DailyPayrollSummaryRow> = remember(activeStaff, selectedDateKey, monthlyDutyLogs, allPayouts) {
        activeStaff.map { staff ->
            computeDailyPayrollRow(staff, selectedDateKey, monthlyDutyLogs, allPayouts)
        }
    }

    val totalDueToday = rows.sumOf { it.suggestedPayPkr }
    val totalPaidToday = rows.sumOf { it.paidTodayPkr }
    val totalRemToday = rows.sumOf { it.remainingTodayPkr }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SmokedCard(borderColor = CorianderGreen.copy(alpha = 0.55f)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (selectedDay > 1) selectedDay -= 1 else viewModel.shiftDutyMonth(-1)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous Day", tint = SmokedAmber)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = selectedDateKey,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = CorianderGreen
                            )
                            Text(
                                text = "Daily Wage & Cash Payout Register",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                if (selectedDay < maxDay) selectedDay += 1 else viewModel.shiftDutyMonth(1)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = "Next Day", tint = SmokedAmber)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricCard(label = "Due Today", value = formatPkr(totalDueToday), accent = SmokedAmber, icon = Icons.Filled.AccountBalanceWallet, modifier = Modifier.weight(1f))
                        KpiMetricCard(label = "Paid Today", value = formatPkr(totalPaidToday), accent = CorianderGreen, icon = Icons.Filled.Payments, modifier = Modifier.weight(1f))
                        KpiMetricCard(label = "Remaining", value = formatPkr(totalRemToday), accent = CrimsonEmber, icon = Icons.Filled.ReceiptLong, modifier = Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(selected = cycleFilter == "ALL", onClick = { cycleFilter = "ALL" }, label = { Text("All Staff") })
                        FilterChip(selected = cycleFilter == "DAILY", onClick = { cycleFilter = "DAILY" }, label = { Text("Daily Wage") })
                        FilterChip(selected = cycleFilter == "MONTHLY", onClick = { cycleFilter = "MONTHLY" }, label = { Text("Monthly") })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                SalaryPrintService.printDailySalarySheetPdf(context, selectedDateKey, rows)
                                    .onFailure { viewModel.showMessage(it.message ?: "PDF print failed") }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("print_daily_salary_pdf_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Print Daily PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                val printer = savedPrinter
                                if (printer == null) {
                                    showPrinterDialog = true
                                } else {
                                    scope.launch {
                                        val lines = rows.map { r ->
                                            val tag = r.dutyLog?.let { DutyAttendanceStatus.fromRaw(it.status).shortCode } ?: "-"
                                            "${r.staff.fullName.take(15)} ($tag)" to formatPkr(r.paidTodayPkr.takeIf { it > 0L } ?: r.suggestedPayPkr)
                                        }
                                        BluetoothThermalPrinterService.printPayrollSummary(
                                            context = context,
                                            title = "Daily Wage Sheet",
                                            periodLabel = selectedDateKey,
                                            linesData = lines,
                                            totalEarnedPkr = totalDueToday,
                                            totalPaidPkr = totalPaidToday,
                                            totalBalancePkr = totalRemToday,
                                            printerOverride = printer
                                        ).onSuccess {
                                            viewModel.showMessage("Printed Daily Wage Sheet on ${printer.name}!")
                                        }.onFailure {
                                            viewModel.showMessage(it.message ?: "Bluetooth print failed")
                                        }
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, CorianderGreen),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("print_daily_salary_bt_btn")
                        ) {
                            Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Thermal", color = CorianderGreen)
                        }
                    }
                }
            }
        }

        items(rows, key = { "day_sal_${it.staff.id}" }) { row ->
            val dutyStatus = row.dutyLog?.let { DutyAttendanceStatus.fromRaw(it.status) }
            val dutyColor = when (dutyStatus) {
                DutyAttendanceStatus.PRESENT, DutyAttendanceStatus.LATE -> CorianderGreen
                DutyAttendanceStatus.HALF_DAY -> SmokedAmber
                DutyAttendanceStatus.ABSENT -> CrimsonEmber
                DutyAttendanceStatus.DAY_OFF -> MaterialTheme.colorScheme.secondary
                null -> MaterialTheme.colorScheme.outline
            }
            val paidDone = row.paidTodayPkr > 0L && row.remainingTodayPkr == 0L

            SmokedCard(borderColor = if (paidDone) CorianderGreen else MaterialTheme.colorScheme.outline) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            StaffPhotoAvatar(fullName = row.staff.fullName, photoBase64 = row.staff.profilePhotoBase64, size = 42.dp)
                            Column {
                                Text("${row.staff.fullName} · ${row.staff.staffId}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Rate: ${formatPkr(row.dailyRatePkr)}/day · ${row.staff.effectiveSalaryCycle().displayLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SmokedAmber
                                )
                            }
                        }
                        StatusPill(
                            label = dutyStatus?.displayLabel ?: "Not Marked",
                            color = dutyColor
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(
                                text = "Today Due: ${formatPkr(row.suggestedPayPkr)}",
                                style = MonoPriceStyle,
                                color = SmokedAmber
                            )
                            if (row.paidTodayPkr > 0L) {
                                Text(
                                    text = "Paid Today: ${formatPkr(row.paidTodayPkr)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CorianderGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val pCount = if (dutyStatus == DutyAttendanceStatus.PRESENT || dutyStatus == DutyAttendanceStatus.LATE || dutyStatus == null) 1 else 0
                                val hCount = if (dutyStatus == DutyAttendanceStatus.HALF_DAY) 1 else 0
                                val aCount = if (dutyStatus == DutyAttendanceStatus.ABSENT) 1 else 0
                                val oCount = if (dutyStatus == DutyAttendanceStatus.DAY_OFF) 1 else 0
                                payRequest = SalaryPayRequest(
                                    staff = row.staff,
                                    payCycle = SalaryCycle.DAILY,
                                    periodKey = selectedDateKey,
                                    suggestedBasePkr = row.remainingTodayPkr.takeIf { it > 0L } ?: row.dailyRatePkr,
                                    presentDays = pCount,
                                    halfDays = hCount,
                                    absentDays = aCount,
                                    dayOffDays = oCount,
                                    defaultStatus = SalaryPayoutStatus.PAID
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (paidDone) SmokedAmber else CorianderGreen,
                                contentColor = CharcoalDeep
                            ),
                            modifier = Modifier.testTag("pay_daily_btn_${row.staff.id}")
                        ) {
                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (paidDone) "Pay Extra" else "Pay Daily", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    payRequest?.let { req ->
        DisburseSalaryDialog(
            request = req,
            onDismiss = { payRequest = null },
            onConfirm = { base, bonus, deduct, net, method, status, notes, logExpense ->
                viewModel.disburseStaffSalary(
                    staff = req.staff,
                    payCycle = req.payCycle,
                    periodKey = req.periodKey,
                    baseAmountPkr = base,
                    presentDays = req.presentDays,
                    halfDays = req.halfDays,
                    absentDays = req.absentDays,
                    dayOffDays = req.dayOffDays,
                    bonusPkr = bonus,
                    advanceOrDeductionPkr = deduct,
                    netPaidPkr = net,
                    paymentMethod = method,
                    paymentStatus = status,
                    notes = notes,
                    alsoLogExpense = logExpense,
                    onSaved = { saved -> completedSlip = saved }
                )
                payRequest = null
            }
        )
    }

    completedSlip?.let { slip ->
        SalarySlipActionDialog(
            payout = slip,
            savedPrinter = savedPrinter,
            onPrintPdf = {
                SalaryPrintService.printIndividualPayslipPdf(context, slip)
                    .onFailure { viewModel.showMessage(it.message ?: "PDF print failed") }
            },
            onPrintThermal = {
                val pr = savedPrinter
                if (pr == null) {
                    showPrinterDialog = true
                } else {
                    scope.launch {
                        BluetoothThermalPrinterService.printSalarySlip(context, slip, pr)
                            .onSuccess { viewModel.showMessage("Printed Payslip on ${pr.name}!") }
                            .onFailure { viewModel.showMessage(it.message ?: "Bluetooth print failed") }
                    }
                }
            },
            onDismiss = { completedSlip = null }
        )
    }

    if (showPrinterDialog) {
        BluetoothPrinterDialog(
            currentPrinter = savedPrinter,
            onDismiss = { showPrinterDialog = false },
            onSavePrinter = {
                viewModel.updateThermalPrinter(it)
                showPrinterDialog = false
            },
            onMessage = { viewModel.showMessage(it) }
        )
    }
}

@Composable
fun SalaryHistoryPane(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val payouts by viewModel.salaryPayouts.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val savedPrinter by viewModel.savedThermalPrinter.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf("ALL") }
    var showPrinterDialog by remember { mutableStateOf(false) }

    val filtered = remember(payouts, filter) {
        when (filter) {
            "MONTHLY" -> payouts.filter { it.payCycle == SalaryCycle.MONTHLY.name }
            "DAILY" -> payouts.filter { it.payCycle == SalaryCycle.DAILY.name }
            "ADVANCE" -> payouts.filter { it.paymentStatus == SalaryPayoutStatus.ADVANCE.name }
            else -> payouts
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(selected = filter == "ALL", onClick = { filter = "ALL" }, label = { Text("All (${payouts.size})") })
                FilterChip(selected = filter == "MONTHLY", onClick = { filter = "MONTHLY" }, label = { Text("Monthly") })
                FilterChip(selected = filter == "DAILY", onClick = { filter = "DAILY" }, label = { Text("Daily") })
                FilterChip(selected = filter == "ADVANCE", onClick = { filter = "ADVANCE" }, label = { Text("Advances") })
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.ReceiptLong,
                    title = "No salary payslips yet",
                    subtitle = "Disburse Daily or Monthly salaries to generate printable payslips and automatic payroll history."
                )
            }
        } else {
            items(filtered, key = { it.id }) { slip ->
                SmokedCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${slip.staffName} (${slip.staffId})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${SalaryCycle.fromRaw(slip.payCycle).displayLabel} · Period ${slip.periodKey} · Paid ${slip.dateKey}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = SalaryPayoutStatus.fromRaw(slip.paymentStatus).displayLabel,
                                color = if (slip.paymentStatus == SalaryPayoutStatus.ADVANCE.name) SmokedAmber else CorianderGreen
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "Net Paid: ${formatPkr(slip.netPaidPkr)}",
                                style = MonoPriceStyle,
                                color = CorianderGreen
                            )
                            Text(
                                SalaryPaymentMethod.fromRaw(slip.paymentMethod).displayLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = SmokedAmber
                            )
                        }

                        if (slip.bonusPkr > 0L || slip.advanceOrDeductionPkr > 0L || slip.notes.isNotBlank()) {
                            val details = buildList {
                                add("Base ${formatPkr(slip.baseAmountPkr)}")
                                if (slip.bonusPkr > 0L) add("+Bonus ${formatPkr(slip.bonusPkr)}")
                                if (slip.advanceOrDeductionPkr > 0L) add("-Deduct ${formatPkr(slip.advanceOrDeductionPkr)}")
                                if (slip.notes.isNotBlank()) add(slip.notes)
                            }.joinToString(" · ")
                            Text(details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    SalaryPrintService.printIndividualPayslipPdf(context, slip)
                                        .onFailure { viewModel.showMessage(it.message ?: "PDF print failed") }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF Slip")
                            }
                            OutlinedButton(
                                onClick = {
                                    val pr = savedPrinter
                                    if (pr == null) {
                                        showPrinterDialog = true
                                    } else {
                                        scope.launch {
                                            BluetoothThermalPrinterService.printSalarySlip(context, slip, pr)
                                                .onSuccess { viewModel.showMessage("Printed Slip on ${pr.name}!") }
                                                .onFailure { viewModel.showMessage(it.message ?: "Thermal print failed") }
                                        }
                                    }
                                },
                                border = BorderStroke(1.dp, CorianderGreen),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Thermal", color = CorianderGreen)
                            }
                            if (effectiveRole == UserRoleTier.OWNER) {
                                IconButton(onClick = { viewModel.deleteSalaryPayout(slip.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Slip", tint = CrimsonEmber)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPrinterDialog) {
        BluetoothPrinterDialog(
            currentPrinter = savedPrinter,
            onDismiss = { showPrinterDialog = false },
            onSavePrinter = {
                viewModel.updateThermalPrinter(it)
                showPrinterDialog = false
            },
            onMessage = { viewModel.showMessage(it) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisburseSalaryDialog(
    request: SalaryPayRequest,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long, Long, Long, SalaryPaymentMethod, SalaryPayoutStatus, String, Boolean) -> Unit
) {
    var baseText by remember { mutableStateOf(request.suggestedBasePkr.coerceAtLeast(0L).toString()) }
    var bonusText by remember { mutableStateOf("0") }
    var deductText by remember { mutableStateOf("0") }
    var method by remember { mutableStateOf(SalaryPaymentMethod.CASH) }
    var status by remember { mutableStateOf(request.defaultStatus) }
    var notes by remember { mutableStateOf("") }
    var logExpense by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val baseVal = baseText.toLongOrNull() ?: 0L
    val bonusVal = bonusText.toLongOrNull() ?: 0L
    val deductVal = deductText.toLongOrNull() ?: 0L
    val netPayable = (baseVal + bonusVal - deductVal).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (request.payCycle == SalaryCycle.DAILY) "Pay Daily Wage · ${request.staff.fullName}"
                else "Pay Monthly Salary · ${request.staff.fullName}"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Period: ${request.periodKey} · Attendance: ${request.presentDays}P / ${request.halfDays}HD / ${request.absentDays}A / ${request.dayOffDays}OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = SmokedAmber
                )
                OutlinedTextField(
                    value = baseText,
                    onValueChange = { baseText = it.filter(Char::isDigit); errorMsg = null },
                    label = { Text("Base Amount (PKR)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bonusText,
                        onValueChange = { bonusText = it.filter(Char::isDigit) },
                        label = { Text("Bonus (+)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = deductText,
                        onValueChange = { deductText = it.filter(Char::isDigit) },
                        label = { Text("Adv/Deduct (-)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CorianderGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CorianderGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Net Payable", fontWeight = FontWeight.Bold)
                        Text(formatPkr(netPayable), style = MonoPriceStyle, color = CorianderGreen)
                    }
                }

                Text("Payment Status", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SalaryPayoutStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.displayLabel) }
                        )
                    }
                }

                Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SalaryPaymentMethod.entries.forEach { pm ->
                        FilterChip(
                            selected = method == pm,
                            onClick = { method = pm },
                            label = { Text(pm.displayLabel) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(250) },
                    label = { Text("Notes / Remarks (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = logExpense, onCheckedChange = { logExpense = it })
                    Text("Auto-log in Daily & Monthly Salary Expenses", style = MaterialTheme.typography.bodySmall)
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (netPayable <= 0L) {
                        errorMsg = "Net payable amount must be greater than Rs. 0."
                    } else {
                        onConfirm(baseVal, bonusVal, deductVal, netPayable, method, status, notes, logExpense)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep),
                modifier = Modifier.testTag("confirm_disburse_salary_btn")
            ) {
                Text("Pay ${formatPkr(netPayable)}", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SalarySlipActionDialog(
    payout: StaffSalaryPayout,
    savedPrinter: com.example.data.SavedThermalPrinter?,
    onPrintPdf: () -> Unit,
    onPrintThermal: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Salary Paid · Print Slip") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${payout.staffName} (${payout.staffId})", fontWeight = FontWeight.Bold)
                Text("Period: ${payout.periodKey} · ${SalaryCycle.fromRaw(payout.payCycle).displayLabel}")
                Text("Net Paid: ${formatPkr(payout.netPaidPkr)}", style = MonoPriceStyle, color = CorianderGreen)
                HorizontalDivider()
                Button(
                    onClick = onPrintPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Print Official Payslip (PDF / Wi-Fi / USB)")
                }
                OutlinedButton(
                    onClick = onPrintThermal,
                    border = BorderStroke(1.dp, CorianderGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (savedPrinter != null) "Print Thermal Slip (${savedPrinter.name})" else "Connect Bluetooth Thermal Printer",
                        color = CorianderGreen
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = SmokedAmber) }
        }
    )
}
