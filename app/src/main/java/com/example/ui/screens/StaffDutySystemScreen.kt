package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DutyAttendanceStatus
import com.example.data.SalaryCycle
import com.example.data.StaffDutyLog
import com.example.data.StaffMember
import com.example.data.StaffShiftType
import com.example.data.UserRoleTier
import com.example.data.computeMonthlyPayrollRow
import com.example.data.currentTimeHHmm
import com.example.data.daysInMonth
import com.example.data.formatMonthTitle
import com.example.data.formatPkr
import com.example.data.formatWorkedHoursShort
import com.example.data.todayDateKey
import com.example.services.DutySheetPrintService
import com.example.services.SalaryPrintService
import com.example.viewmodel.RestaurantViewModel
import java.util.Locale

/**
 * Dedicated Staff Duty, Shift, Day-Off & Absentee System with full 1-Month Attendance Page.
 * - Staff & Riders: Clock IN / Clock OUT with Shift selector + view their own 1-Month Attendance Sheet.
 * - Owner & Manager: Daily Roster (1-tap IN, OUT, ABSENT, DAY OFF + Shift selector) AND full 31-day
 *   1-Month Attendance Register Page with month switcher, tap-to-edit day cell, monthly KPI totals,
 *   and 1-tap offline Print / PDF export.
 */
@Composable
fun StaffDutySystemScreen(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val allStaff by viewModel.allStaffMembers.collectAsStateWithLifecycle()
    val ownStaff by viewModel.ownStaffRecord.collectAsStateWithLifecycle()
    val selectedMonthKey by viewModel.selectedDutyMonthKey.collectAsStateWithLifecycle()
    val monthlyLogs by viewModel.monthlyDutyLogs.collectAsStateWithLifecycle()
    val salaryPayouts by viewModel.salaryPayouts.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val isManagerOrOwner = effectiveRole == UserRoleTier.OWNER || effectiveRole == UserRoleTier.MANAGER
    val today = remember { todayDateKey() }

    // 0 = Daily Roster / Today, 1 = 1-Month Sheet Page
    var selectedSubTab by remember { mutableIntStateOf(if (isManagerOrOwner) 0 else 1) }
    var selectedDateDay by remember(selectedMonthKey) {
        val todayDay = if (today.startsWith(selectedMonthKey)) today.takeLast(2).toIntOrNull() ?: 1 else 1
        mutableIntStateOf(todayDay)
    }
    var selectedStaffFilterId by remember { mutableStateOf("ALL") }
    var editingCell by remember { mutableStateOf<Triple<StaffMember, String, StaffDutyLog?>?>(null) }

    val selectedDateKey = remember(selectedMonthKey, selectedDateDay) {
        String.format(Locale.US, "%s-%02d", selectedMonthKey, selectedDateDay)
    }
    val totalDaysInMonth = remember(selectedMonthKey) { daysInMonth(selectedMonthKey) }
    val logsByStaffAndDate = remember(monthlyLogs) {
        monthlyLogs.associateBy { "${it.staffDocId}|${it.dateKey}" }
    }

    // Dialog for editing a specific Staff + Day cell
    editingCell?.let { (staff, dateKey, existingLog) ->
        DutyCellEditorDialog(
            staff = staff,
            dateKey = dateKey,
            existing = existingLog,
            onSave = { shift, status, inTime, outTime, notes ->
                viewModel.saveStaffDutyLog(staff, dateKey, shift, status, inTime, outTime, notes)
                editingCell = null
            },
            onDelete = existingLog?.let { log ->
                {
                    viewModel.deleteStaffDutyLog(log.id)
                    editingCell = null
                }
            },
            onDismiss = { editingCell = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Banner & Month Switcher
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Staff Duty & 1-Month Sheet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isManagerOrOwner) "Mark IN / OUT / ABSENT / DAY OFF & Shifts"
                                else "Clock IN / OUT & View Your Monthly Attendance",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val staffForPrint = if (isManagerOrOwner) allStaff else listOfNotNull(ownStaff)
                                DutySheetPrintService.printMonthlyDutyRegister(
                                    context = context,
                                    monthKey = selectedMonthKey,
                                    staffList = staffForPrint,
                                    dutyLogs = monthlyLogs
                                ).onSuccess {
                                    viewModel.showMessage("Opening 1-Month Duty Sheet printer (${formatMonthTitle(selectedMonthKey)})")
                                }.onFailure { err ->
                                    viewModel.showMessage(err.message ?: "Unable to print duty sheet.")
                                }
                            },
                            modifier = Modifier.testTag("duty_print_month_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Print 1-Month Duty Sheet", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Print 1M")
                        }
                    }

                    // Month Switcher Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.shiftDutyMonth(-1) },
                            modifier = Modifier.testTag("duty_prev_month_btn")
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Month")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                formatMonthTitle(selectedMonthKey),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "$totalDaysInMonth Days · ${monthlyLogs.size} Log Entries",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { viewModel.shiftDutyMonth(1) },
                            modifier = Modifier.testTag("duty_next_month_btn")
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next Month")
                        }
                    }

                    // Sub-view toggle for Manager/Owner
                    if (isManagerOrOwner) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedSubTab == 0,
                                onClick = { selectedSubTab = 0 },
                                label = { Text("Daily Roster (In/Out/Absent)") },
                                modifier = Modifier.testTag("duty_tab_daily")
                            )
                            FilterChip(
                                selected = selectedSubTab == 1,
                                onClick = { selectedSubTab = 1 },
                                label = { Text("1-Month Sheet Page") },
                                modifier = Modifier.testTag("duty_tab_monthly")
                            )
                        }
                    }
                }
            }
        }

        // Staff / Rider Self Clock-In / Clock-Out Card (also shown to Owner/Manager if they have a staff profile)
        if (!isManagerOrOwner || ownStaff != null) {
            item {
                val myDocId = ownStaff?.id ?: "uid_${viewModel.currentUserId}"
                val todayLog = monthlyLogs.firstOrNull { it.dateKey == today && (it.staffDocId == myDocId || it.linkedUid == viewModel.currentUserId) }
                var chosenShift by remember(todayLog?.shiftType) {
                    mutableStateOf(
                        if (todayLog != null) StaffShiftType.fromRaw(todayLog.shiftType) else StaffShiftType.EVENING
                    )
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.AccessTime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("My Today's Duty ($today)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            if (todayLog != null) {
                                val st = DutyAttendanceStatus.fromRaw(todayLog.status)
                                DutyStatusPill(st)
                            }
                        }

                        if (todayLog != null) {
                            val inTxt = todayLog.clockInTime.ifBlank { "—" }
                            val outTxt = todayLog.clockOutTime.ifBlank { "On Duty" }
                            val worked = if (todayLog.workedMinutes > 0L) " · ${formatWorkedHoursShort(todayLog.workedMinutes)}" else ""
                            Text(
                                "Shift: ${StaffShiftType.fromRaw(todayLog.shiftType).displayLabel} | IN: $inTxt | OUT: $outTxt$worked",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(StaffShiftType.entries) { sh ->
                                FilterChip(
                                    selected = chosenShift == sh,
                                    onClick = { chosenShift = sh },
                                    label = { Text(sh.displayLabel) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { viewModel.clockInOwnDuty(chosenShift) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("duty_self_clock_in_btn")
                            ) {
                                Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clock IN", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.clockOutOwnDuty() },
                                enabled = !isBusy && todayLog?.clockInTime?.isNotBlank() == true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("duty_self_clock_out_btn")
                            ) {
                                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clock OUT")
                            }
                        }
                    }
                }
            }
        }

        // Staff / Rider Own Monthly & Daily Salary Summary & Printable Payslips
        if (!isManagerOrOwner && ownStaff != null) {
            item {
                val staffRec = ownStaff!!
                val myRow = remember(staffRec, selectedMonthKey, monthlyLogs, salaryPayouts) {
                    computeMonthlyPayrollRow(staffRec, selectedMonthKey, monthlyLogs, salaryPayouts, deductAbsencesForMonthly = true)
                }
                val myRecentSlips = remember(salaryPayouts, selectedMonthKey) {
                    salaryPayouts.filter { it.monthKey == selectedMonthKey }.take(5)
                }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "My Salary (${formatMonthTitle(selectedMonthKey)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (staffRec.effectiveSalaryCycle() == SalaryCycle.DAILY) {
                                "Daily Wage: ${formatPkr(myRow.perDayRatePkr)}/day · Earned: ${formatPkr(myRow.earnedPkr)} · Paid: ${formatPkr(myRow.alreadyPaidPkr)} · Due: ${formatPkr(myRow.remainingDuePkr)}"
                            } else {
                                "Monthly: ${formatPkr(staffRec.monthlySalaryPkr)} · Earned: ${formatPkr(myRow.earnedPkr)} · Paid: ${formatPkr(myRow.alreadyPaidPkr)} · Due: ${formatPkr(myRow.remainingDuePkr)}"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (myRecentSlips.isNotEmpty()) {
                            HorizontalDivider()
                            myRecentSlips.forEach { slip ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${SalaryCycle.fromRaw(slip.payCycle).displayLabel} · ${slip.periodKey}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Paid ${formatPkr(slip.netPaidPkr)} on ${slip.dateKey}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            SalaryPrintService.printIndividualPayslipPdf(context, slip)
                                                .onFailure { viewModel.showMessage(it.message ?: "Unable to print slip") }
                                        }
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = "Print Payslip", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Slip")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // MANAGER / OWNER DAILY ROSTER TAB
        if (isManagerOrOwner && selectedSubTab == 0) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (selectedDateDay > 1) selectedDateDay-- },
                            enabled = selectedDateDay > 1
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Day")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Roster Date: $selectedDateKey", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Tap IN / OUT / ABSENT / DAY OFF per staff member", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = { if (selectedDateDay < totalDaysInMonth) selectedDateDay++ },
                            enabled = selectedDateDay < totalDaysInMonth
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next Day")
                        }
                    }
                }
            }

            if (allStaff.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Text(
                            "No staff members registered yet. Add Staff or Riders in the Staff & Salaries tab to track daily duty and shifts.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                items(allStaff, key = { it.id }) { staff ->
                    val dayLog = logsByStaffAndDate["${staff.id}|$selectedDateKey"]
                    var rowShift by remember(staff.id, dayLog?.shiftType) {
                        mutableStateOf(
                            if (dayLog != null) StaffShiftType.fromRaw(dayLog.shiftType) else StaffShiftType.EVENING
                        )
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${staff.fullName} (${staff.staffId})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${staff.roleTier} · ${staff.shiftSummary.ifBlank { "Regular Shift" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (dayLog != null) {
                                    DutyStatusPill(DutyAttendanceStatus.fromRaw(dayLog.status))
                                } else {
                                    Text("Not Marked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            if (dayLog != null && (dayLog.clockInTime.isNotBlank() || dayLog.clockOutTime.isNotBlank())) {
                                Text(
                                    "IN: ${dayLog.clockInTime.ifBlank { "—" }}  |  OUT: ${dayLog.clockOutTime.ifBlank { "On Duty" }}  |  Worked: ${formatWorkedHoursShort(dayLog.workedMinutes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            // Shift chips
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(StaffShiftType.entries) { sh ->
                                    FilterChip(
                                        selected = rowShift == sh,
                                        onClick = { rowShift = sh },
                                        label = { Text(sh.displayLabel, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            // Quick 1-tap IN / OUT / ABSENT / DAY OFF buttons
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { viewModel.quickMarkStaffDuty(staff, selectedDateKey, "IN", rowShift, dayLog) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("duty_mark_in_${staff.staffId}")
                                ) {
                                    Text("IN", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.quickMarkStaffDuty(staff, selectedDateKey, "OUT", rowShift, dayLog) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("duty_mark_out_${staff.staffId}")
                                ) {
                                    Text("OUT", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.quickMarkStaffDuty(staff, selectedDateKey, "ABSENT", rowShift, dayLog) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("duty_mark_absent_${staff.staffId}")
                                ) {
                                    Text("ABSENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.quickMarkStaffDuty(staff, selectedDateKey, "DAY_OFF", rowShift, dayLog) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("duty_mark_off_${staff.staffId}")
                                ) {
                                    Text("OFF", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                            TextButton(
                                onClick = { editingCell = Triple(staff, selectedDateKey, dayLog) },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Edit Exact Shift / Time / Notes", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // 1-MONTH ATTENDANCE SHEET PAGE (for Owner/Manager on tab 1, and always visible for Staff/Rider)
        if (!isManagerOrOwner || selectedSubTab == 1) {
            if (isManagerOrOwner && allStaff.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedStaffFilterId == "ALL",
                                onClick = { selectedStaffFilterId = "ALL" },
                                label = { Text("All Staff (${allStaff.size})") }
                            )
                        }
                        items(allStaff, key = { "flt_${it.id}" }) { s ->
                            FilterChip(
                                selected = selectedStaffFilterId == s.id,
                                onClick = { selectedStaffFilterId = s.id },
                                label = { Text(s.fullName.take(16)) }
                            )
                        }
                    }
                }
            }

            // Legend Pill
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DutyStatusPill(DutyAttendanceStatus.PRESENT)
                    DutyStatusPill(DutyAttendanceStatus.LATE)
                    DutyStatusPill(DutyAttendanceStatus.ABSENT)
                    DutyStatusPill(DutyAttendanceStatus.DAY_OFF)
                }
            }

            val staffRows: List<StaffMember> = if (isManagerOrOwner) {
                if (selectedStaffFilterId == "ALL") allStaff else allStaff.filter { it.id == selectedStaffFilterId }
            } else {
                listOf(
                    ownStaff ?: StaffMember(
                        id = "uid_${viewModel.currentUserId}",
                        staffId = viewModel.roleGrant.value?.staffId ?: "STAFF",
                        fullName = viewModel.userDisplayName.ifBlank { "My Attendance" },
                        roleTier = effectiveRole.name,
                        linkedUid = viewModel.currentUserId
                    )
                )
            }

            if (staffRows.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Text(
                            "No staff members available for this 1-month sheet.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                items(staffRows, key = { "sheet_${it.id}" }) { member ->
                    val memberLogs = monthlyLogs.filter {
                        it.staffDocId == member.id || (member.linkedUid.isNotBlank() && it.linkedUid == member.linkedUid)
                    }
                    val logByDate = memberLogs.associateBy { it.dateKey }
                    val presentDays = memberLogs.count {
                        it.status == DutyAttendanceStatus.PRESENT.name ||
                            it.status == DutyAttendanceStatus.LATE.name ||
                            it.status == DutyAttendanceStatus.HALF_DAY.name
                    }
                    val absentDays = memberLogs.count { it.status == DutyAttendanceStatus.ABSENT.name }
                    val offDays = memberLogs.count { it.status == DutyAttendanceStatus.DAY_OFF.name }
                    val totalMins = memberLogs.sumOf { it.workedMinutes }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${member.fullName} (${member.staffId})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Present: $presentDays  ·  Absent: $absentDays  ·  Day Off: $offDays  ·  Hours: ${formatWorkedHoursShort(totalMins)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Full 1-Month scrollable 1..31 calendar strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (day in 1..totalDaysInMonth) {
                                    val dk = String.format(Locale.US, "%s-%02d", selectedMonthKey, day)
                                    val log = logByDate[dk]
                                    val status = log?.let { DutyAttendanceStatus.fromRaw(it.status) }
                                    val bgColor = when (status) {
                                        DutyAttendanceStatus.PRESENT -> Color(0xFF1F5E38)
                                        DutyAttendanceStatus.LATE, DutyAttendanceStatus.HALF_DAY -> Color(0xFF8C5300)
                                        DutyAttendanceStatus.ABSENT -> Color(0xFF8E1B16)
                                        DutyAttendanceStatus.DAY_OFF -> Color(0xFF2F4378)
                                        null -> MaterialTheme.colorScheme.surface
                                    }
                                    val fgColor = if (status != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

                                    Column(
                                        modifier = Modifier
                                            .width(46.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(bgColor)
                                            .clickable(enabled = isManagerOrOwner) {
                                                editingCell = Triple(member, dk, log)
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            "$day",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fgColor.copy(alpha = 0.85f)
                                        )
                                        Text(
                                            status?.shortCode ?: "—",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = fgColor,
                                            textAlign = TextAlign.Center
                                        )
                                        if (log != null && log.clockInTime.isNotBlank()) {
                                            Text(
                                                log.clockInTime.take(5),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = fgColor.copy(alpha = 0.8f),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            if (isManagerOrOwner) {
                                Text(
                                    "Tip: Tap any day box (1–$totalDaysInMonth) to edit Shift, Clock In/Out, Absent, or Day Off.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DutyStatusPill(status: DutyAttendanceStatus) {
    val bg = when (status) {
        DutyAttendanceStatus.PRESENT -> Color(0xFF1F5E38)
        DutyAttendanceStatus.LATE, DutyAttendanceStatus.HALF_DAY -> Color(0xFF8C5300)
        DutyAttendanceStatus.ABSENT -> Color(0xFF8E1B16)
        DutyAttendanceStatus.DAY_OFF -> Color(0xFF2F4378)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            "${status.shortCode} · ${status.displayLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DutyCellEditorDialog(
    staff: StaffMember,
    dateKey: String,
    existing: StaffDutyLog?,
    onSave: (StaffShiftType, DutyAttendanceStatus, String, String, String) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var shift by remember { mutableStateOf(existing?.let { StaffShiftType.fromRaw(it.shiftType) } ?: StaffShiftType.EVENING) }
    var status by remember { mutableStateOf(existing?.let { DutyAttendanceStatus.fromRaw(it.status) } ?: DutyAttendanceStatus.PRESENT) }
    var inTime by remember { mutableStateOf(existing?.clockInTime?.ifBlank { currentTimeHHmm() } ?: currentTimeHHmm()) }
    var outTime by remember { mutableStateOf(existing?.clockOutTime.orEmpty()) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                when (status) {
                    DutyAttendanceStatus.ABSENT -> Icons.Default.EventBusy
                    DutyAttendanceStatus.DAY_OFF -> Icons.Default.Weekend
                    else -> Icons.Default.Schedule
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("${staff.fullName} · $dateKey", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Attendance Status:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DutyAttendanceStatus.entries) { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.displayLabel) }
                        )
                    }
                }
                Text("Shift:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StaffShiftType.entries) { sh ->
                        FilterChip(
                            selected = shift == sh,
                            onClick = { shift = sh },
                            label = { Text(sh.displayLabel) }
                        )
                    }
                }
                if (status != DutyAttendanceStatus.ABSENT && status != DutyAttendanceStatus.DAY_OFF) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = inTime,
                            onValueChange = { inTime = it.take(10) },
                            label = { Text("Clock IN (HH:mm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = outTime,
                            onValueChange = { outTime = it.take(10) },
                            label = { Text("Clock OUT (HH:mm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(240) },
                    label = { Text("Manager / Duty Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(shift, status, inTime, outTime, notes) },
                modifier = Modifier.testTag("duty_dialog_save_btn")
            ) {
                Text("Save Duty")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Clear", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
