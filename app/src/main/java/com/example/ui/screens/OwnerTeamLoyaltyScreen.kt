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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.InventoryCategory
import com.example.data.SalaryCycle
import com.example.data.StaffMember
import com.example.data.UserProfile
import com.example.data.UserRoleTier
import com.example.data.formatMillisTimeShort
import com.example.data.formatMinutesTo12Hour
import com.example.data.formatPakistaniCnic
import com.example.data.formatPkr
import com.example.data.isValidPakistaniCnic
import com.example.services.AppDownloadTarget
import com.example.ui.components.AnimatedPrimaryButton
import com.example.ui.components.BlockUserConfirmDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GrantStaffTimedAccessDialog
import com.example.ui.components.PwaDownloadAndQrModal
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmokedCard
import com.example.ui.components.StaffIdCardViewerDialog
import com.example.ui.components.StaffPhotoAvatar
import com.example.ui.components.StaffPhotoUploadTile
import com.example.ui.components.StatusPill
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.viewmodel.RestaurantViewModel

@Composable
fun OwnerStaffPayrollTab(viewModel: RestaurantViewModel) {
    var selectedSubTab by remember { mutableIntStateOf(0) }
    val subTabs = listOf("Monthly Salary", "Daily Salary", "Staff & CNIC", "Payslips")

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedSubTab,
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            contentColor = SmokedAmber,
            edgePadding = 12.dp
        ) {
            subTabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedSubTab == idx,
                    onClick = { selectedSubTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("salary_subtab_$idx")
                )
            }
        }

        when (selectedSubTab) {
            0 -> MonthlySalaryPane(viewModel)
            1 -> DailySalaryPane(viewModel)
            2 -> StaffDirectoryKycPane(viewModel)
            else -> SalaryHistoryPane(viewModel)
        }
    }
}

@Composable
private fun StaffDirectoryKycPane(viewModel: RestaurantViewModel) {
    val staffList by viewModel.allStaffMembers.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    var showCreateStaff by remember { mutableStateOf(false) }
    var showStaffQrModal by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }
    var viewingIdStaff by remember { mutableStateOf<StaffMember?>(null) }
    var grantingTimeStaff by remember { mutableStateOf<StaffMember?>(null) }
    var blockingStaff by remember { mutableStateOf<StaffMember?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val totalPayroll = staffList.filter { it.active && !it.blocked }.sumOf { it.effectiveMonthlyEstimatePkr() }
            SectionHeader(
                title = "Staff Directory, CNIC & Access",
                subtitle = "Est. monthly payroll: ${formatPkr(totalPayroll)} · Timed access & public QR",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { showStaffQrModal = true },
                            border = BorderStroke(1.dp, SmokedAmber),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_staff_qr_btn")
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = "Staff App QR", tint = SmokedAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Staff QR", color = SmokedAmber)
                        }
                        if (effectiveRole == UserRoleTier.OWNER) {
                            AnimatedPrimaryButton(
                                onClick = { showCreateStaff = true },
                                pulse = true,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("add_staff_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add Staff", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }
                }
            )
        }

        if (staffList.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Badge,
                    title = "No staff accounts yet",
                    subtitle = "Create Staff IDs & Passcodes with CNIC number, Staff & CNIC photos, Monthly or Daily wage rates, and shift schedules."
                )
            }
        } else {
            items(staffList, key = { it.id }) { member ->
                val cycle = member.effectiveSalaryCycle()
                val nowMs = System.currentTimeMillis()
                val hasActiveEpochGrant = member.accessGrantUntilMillis > nowMs
                val hasDailyGrant = member.allowedStartMinutes in 0L..1439L && member.allowedEndMinutes in 0L..1439L
                val isBlockedOrInactive = member.blocked || !member.active
                SmokedCard(borderColor = if (isBlockedOrInactive) CrimsonEmber else if (hasActiveEpochGrant || hasDailyGrant) CorianderGreen else MaterialTheme.colorScheme.outline) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                StaffPhotoAvatar(
                                    fullName = member.fullName,
                                    photoBase64 = member.profilePhotoBase64,
                                    size = 46.dp
                                )
                                Column {
                                    Text("${member.fullName} · ${member.staffId}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${member.shiftSummary} (${member.scheduleDays})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (member.cnicNumber.isNotBlank()) "CNIC: ${member.cnicNumber}" else "CNIC: Not added yet",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (member.cnicNumber.isNotBlank()) CorianderGreen else CrimsonEmber
                                    )
                                }
                            }
                            StatusPill(
                                label = when {
                                    member.blocked -> "BLOCKED"
                                    !member.active -> "INACTIVE"
                                    else -> member.roleTier
                                },
                                color = if (isBlockedOrInactive) CrimsonEmber else SmokedAmber
                            )
                            if (effectiveRole == UserRoleTier.OWNER) {
                                IconButton(onClick = { editingStaff = member }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit ${member.fullName}", tint = SmokedAmber)
                                }
                            }
                        }

                        if (member.blocked && member.blockedReason.isNotBlank()) {
                            Text(
                                text = "Blocked reason: ${member.blockedReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonEmber
                            )
                        }

                        if (hasActiveEpochGrant || hasDailyGrant) {
                            val grantText = buildString {
                                if (hasActiveEpochGrant) append("Timed Access until ${formatMillisTimeShort(member.accessGrantUntilMillis)}")
                                if (hasActiveEpochGrant && hasDailyGrant) append(" · ")
                                if (hasDailyGrant) append("Daily ${formatMinutesTo12Hour(member.allowedStartMinutes)} – ${formatMinutesTo12Hour(member.allowedEndMinutes)}")
                            }
                            Surface(
                                color = CorianderGreen.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(14.dp))
                                    Text(grantText, style = MaterialTheme.typography.labelSmall, color = CorianderGreen, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (cycle == SalaryCycle.DAILY) {
                                        "Daily Wage: ${formatPkr(member.effectiveDailyRatePkr())}/day"
                                    } else {
                                        "Monthly: ${formatPkr(member.monthlySalaryPkr)} (${formatPkr(member.effectiveDailyRatePkr())}/day)"
                                    },
                                    style = MonoPriceStyle,
                                    color = SmokedAmber
                                )
                                Text(
                                    text = "Pay Mode: ${cycle.displayLabel} · Orders: ${member.ordersHandledCount} · Pts: ${member.loyaltyPoints}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = member.salaryStatus,
                                color = if (member.salaryStatus == "PAID") CorianderGreen else CrimsonEmber
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { viewingIdStaff = member },
                                border = BorderStroke(1.dp, SmokedAmber),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("view_cnic_${member.id}")
                            ) {
                                Icon(Icons.Filled.Badge, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("CNIC & Photos", color = SmokedAmber)
                            }
                            if (member.monthlySalaryPkr > 0L && member.salaryStatus != "PAID") {
                                OutlinedButton(
                                    onClick = { viewModel.payStaffSalary(member, logExpense = true) },
                                    border = BorderStroke(1.dp, CorianderGreen),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("pay_salary_${member.id}")
                                ) {
                                    Icon(Icons.Filled.Payments, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Quick Paid", color = CorianderGreen)
                                }
                            }
                        }

                        // Owner-only Timed Permission & Instant Block/Unblock controls
                        if (effectiveRole == UserRoleTier.OWNER) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { grantingTimeStaff = member },
                                    border = BorderStroke(1.dp, CorianderGreen),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("grant_time_staff_${member.id}")
                                ) {
                                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (hasActiveEpochGrant || hasDailyGrant) "Edit Time" else "Grant Time", color = CorianderGreen)
                                }
                                OutlinedButton(
                                    onClick = { blockingStaff = member },
                                    border = BorderStroke(1.dp, if (member.blocked) CorianderGreen else CrimsonEmber),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("block_staff_${member.id}")
                                ) {
                                    Icon(
                                        imageVector = if (member.blocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                        contentDescription = null,
                                        tint = if (member.blocked) CorianderGreen else CrimsonEmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (member.blocked) "Unblock" else "Block Staff",
                                        color = if (member.blocked) CorianderGreen else CrimsonEmber
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStaffQrModal) {
        PwaDownloadAndQrModal(
            onDismiss = { showStaffQrModal = false },
            onFeedback = { viewModel.showMessage(it) },
            configPublicDownloadUrl = config?.publicDownloadUrl.orEmpty(),
            canEditDownloadUrl = effectiveRole == UserRoleTier.OWNER || effectiveRole == UserRoleTier.MANAGER,
            onSaveCustomDownloadUrl = { viewModel.updatePublicDownloadUrl(it) },
            initialTarget = AppDownloadTarget.STAFF_PORTAL,
            latestVersionCode = config?.latestAppVersionCode?.toInt() ?: 0,
            latestVersionName = config?.latestAppVersionName.orEmpty()
        )
    }

    grantingTimeStaff?.let { target ->
        GrantStaffTimedAccessDialog(
            staff = target,
            onDismiss = { grantingTimeStaff = null },
            onGrant = { startMs, untilMs, dailyStart, dailyEnd, note ->
                viewModel.grantStaffTimedAccess(target, startMs, untilMs, dailyStart, dailyEnd, note)
                grantingTimeStaff = null
            },
            onRevoke = {
                viewModel.revokeStaffTimedAccess(target)
                grantingTimeStaff = null
            }
        )
    }

    blockingStaff?.let { target ->
        BlockUserConfirmDialog(
            targetName = "${target.fullName} (${target.staffId})",
            targetType = "Staff Member",
            currentlyBlocked = target.blocked,
            existingReason = target.blockedReason,
            onDismiss = { blockingStaff = null },
            onConfirm = { blocked, reason ->
                viewModel.setStaffBlocked(target, blocked, reason)
                blockingStaff = null
            }
        )
    }

    viewingIdStaff?.let { target ->
        StaffIdCardViewerDialog(staff = target, onDismiss = { viewingIdStaff = null })
    }

    if (showCreateStaff || editingStaff != null) {
        StaffEditorDialog(
            existing = editingStaff,
            onDismiss = {
                showCreateStaff = false
                editingStaff = null
            },
            onSave = { staffId, name, pass, tier, monthlySal, dailyWage, cycle, shift, days, loyalty, active, phone, vehicle, cnic, profPhoto, cnicFront, cnicBack ->
                viewModel.saveStaffMember(
                    existing = editingStaff,
                    staffId = staffId,
                    fullName = name,
                    newPasscode = pass,
                    roleTier = tier,
                    monthlySalaryPkr = monthlySal,
                    shiftSummary = shift,
                    scheduleDays = days,
                    loyaltyPoints = loyalty,
                    active = active,
                    phone = phone,
                    vehicleInfo = vehicle,
                    dailyWagePkr = dailyWage,
                    salaryCycle = cycle,
                    cnicNumber = cnic,
                    profilePhotoBase64 = profPhoto,
                    cnicFrontPhotoBase64 = cnicFront,
                    cnicBackPhotoBase64 = cnicBack
                )
                showCreateStaff = false
                editingStaff = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffEditorDialog(
    existing: StaffMember?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, UserRoleTier, Long, Long, SalaryCycle, String, String, Long, Boolean, String, String, String, String, String, String) -> Unit
) {
    var staffId by remember { mutableStateOf(existing?.staffId ?: "OS-") }
    var fullName by remember { mutableStateOf(existing?.fullName.orEmpty()) }
    var passcode by remember { mutableStateOf("") }
    var roleTier by remember { mutableStateOf(UserRoleTier.fromRaw(existing?.roleTier ?: "STAFF")) }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var cnicNumber by remember { mutableStateOf(existing?.cnicNumber.orEmpty()) }
    var profilePhotoBase64 by remember { mutableStateOf(existing?.profilePhotoBase64.orEmpty()) }
    var cnicFrontBase64 by remember { mutableStateOf(existing?.cnicFrontPhotoBase64.orEmpty()) }
    var cnicBackBase64 by remember { mutableStateOf(existing?.cnicBackPhotoBase64.orEmpty()) }
    var vehicleInfo by remember { mutableStateOf(existing?.vehicleInfo.orEmpty()) }
    var salaryCycle by remember { mutableStateOf(existing?.effectiveSalaryCycle() ?: SalaryCycle.MONTHLY) }
    var monthlySalaryText by remember { mutableStateOf((existing?.monthlySalaryPkr ?: 35000L).toString()) }
    var dailyWageText by remember {
        val initDaily = existing?.dailyWagePkr?.takeIf { it > 0L } ?: ((existing?.monthlySalaryPkr ?: 35000L) / 30L)
        mutableStateOf(initDaily.toString())
    }
    var shiftSummary by remember { mutableStateOf(existing?.shiftSummary ?: "Evening 4 PM - 12 AM") }
    var scheduleDays by remember { mutableStateOf(existing?.scheduleDays ?: "Mon - Sat") }
    var loyaltyText by remember { mutableStateOf((existing?.loyaltyPoints ?: 0L).toString()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val isNew = existing == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Staff (CNIC & Photos Required)" else "Edit Staff, CNIC & Salary") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = staffId,
                    onValueChange = { staffId = it; errorText = null },
                    label = { Text("Staff / Rider ID * (e.g. OS-102)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; errorText = null },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cnicNumber,
                    onValueChange = { cnicNumber = formatPakistaniCnic(it); errorText = null },
                    label = { Text("CNIC ID Number * (31203-1234567-1)") },
                    supportingText = {
                        Text(
                            if (isValidPakistaniCnic(cnicNumber)) "Valid 13-digit CNIC"
                            else "Enter 13 digits (auto-formatted XXXXX-XXXXXXX-X)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_cnic_input")
                )
                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it; errorText = null },
                    label = { Text(if (isNew) "Passcode * (min 4 chars)" else "New Passcode (blank to keep)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                StaffPhotoUploadTile(
                    title = "Staff Profile Photo",
                    required = isNew,
                    photoBase64 = profilePhotoBase64,
                    onPhotoChanged = { profilePhotoBase64 = it; errorText = null },
                    onError = { errorText = it },
                    testTagPrefix = "staff_profile_photo"
                )
                StaffPhotoUploadTile(
                    title = "CNIC Front Photo",
                    required = isNew,
                    photoBase64 = cnicFrontBase64,
                    onPhotoChanged = { cnicFrontBase64 = it; errorText = null },
                    onError = { errorText = it },
                    testTagPrefix = "staff_cnic_front"
                )
                StaffPhotoUploadTile(
                    title = "CNIC Back Photo",
                    required = false,
                    photoBase64 = cnicBackBase64,
                    onPhotoChanged = { cnicBackBase64 = it; errorText = null },
                    onError = { errorText = it },
                    testTagPrefix = "staff_cnic_back"
                )

                Text("Permission Tier", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(UserRoleTier.RIDER, UserRoleTier.STAFF, UserRoleTier.MANAGER, UserRoleTier.OWNER).forEach { tier ->
                        FilterChip(
                            selected = roleTier == tier,
                            onClick = { roleTier = tier },
                            label = { Text(tier.displayLabel) }
                        )
                    }
                }

                Text("Salary Type (Monthly / Daily)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SalaryCycle.entries.forEach { cycle ->
                        FilterChip(
                            selected = salaryCycle == cycle,
                            onClick = { salaryCycle = cycle },
                            label = { Text(cycle.displayLabel) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = monthlySalaryText,
                        onValueChange = {
                            val clean = it.filter(Char::isDigit)
                            monthlySalaryText = clean
                            if (salaryCycle == SalaryCycle.MONTHLY) {
                                val m = clean.toLongOrNull() ?: 0L
                                if (m > 0L) dailyWageText = (m / 30L).toString()
                            }
                        },
                        label = { Text("Monthly (PKR)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dailyWageText,
                        onValueChange = {
                            val clean = it.filter(Char::isDigit)
                            dailyWageText = clean
                            if (salaryCycle == SalaryCycle.DAILY) {
                                val d = clean.toLongOrNull() ?: 0L
                                if (d > 0L) monthlySalaryText = (d * 30L).toString()
                            }
                        },
                        label = { Text("Daily Wage (PKR)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (roleTier == UserRoleTier.RIDER) {
                    OutlinedTextField(value = vehicleInfo, onValueChange = { vehicleInfo = it }, label = { Text("Bike / Vehicle Info") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = loyaltyText, onValueChange = { loyaltyText = it.filter(Char::isDigit) }, label = { Text("Staff Loyalty Points") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = shiftSummary, onValueChange = { shiftSummary = it }, label = { Text("Shift Hours") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = scheduleDays, onValueChange = { scheduleDays = it }, label = { Text("Work Days") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Active Staff / Rider Access")
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val monthlySal = monthlySalaryText.toLongOrNull() ?: 0L
                    val dailySal = dailyWageText.toLongOrNull() ?: 0L
                    val pts = loyaltyText.toLongOrNull() ?: 0L
                    val cleanId = staffId.trim().uppercase()
                    val changedId = existing != null && !cleanId.equals(existing.staffId, ignoreCase = true)
                    when {
                        cleanId.length < 2 -> errorText = "Enter a valid ID (e.g., OS-102 or RD-101)."
                        fullName.trim().length < 2 -> errorText = "Enter the employee's full name."
                        isNew && !isValidPakistaniCnic(cnicNumber) -> errorText = "Valid 13-digit CNIC ID number is required."
                        !isNew && cnicNumber.isNotBlank() && !isValidPakistaniCnic(cnicNumber) -> errorText = "CNIC must be 13 digits (XXXXX-XXXXXXX-X)."
                        isNew && profilePhotoBase64.isBlank() -> errorText = "Upload or capture Staff Profile Photo."
                        isNew && cnicFrontBase64.isBlank() -> errorText = "Upload or capture CNIC Front Photo."
                        isNew && passcode.trim().length < 4 -> errorText = "Passcode must be at least 4 characters."
                        changedId && passcode.trim().length < 4 -> errorText = "Enter a new passcode (min 4 chars) when changing ID."
                        else -> onSave(
                            staffId, fullName, passcode, roleTier, monthlySal, dailySal, salaryCycle,
                            shiftSummary, scheduleDays, pts, active, phone, vehicleInfo,
                            cnicNumber, profilePhotoBase64, cnicFrontBase64, cnicBackBase64
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                modifier = Modifier.testTag("save_staff_confirm_btn")
            ) {
                Text("Save Staff")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerLoyaltyAndStockTab(viewModel: RestaurantViewModel) {
    val customers by viewModel.allUsers.collectAsStateWithLifecycle()
    val staffList by viewModel.allStaffMembers.collectAsStateWithLifecycle()
    val inventory by viewModel.inventoryItems.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()

    val canManageLoyalty = effectiveRole == UserRoleTier.OWNER || effectiveRole == UserRoleTier.MANAGER

    var editingCustomerLoyalty by remember { mutableStateOf<UserProfile?>(null) }
    var blockingCustomer by remember { mutableStateOf<UserProfile?>(null) }
    var editingStaffLoyalty by remember { mutableStateOf<StaffMember?>(null) }
    var showAddInventoryDialog by remember { mutableStateOf(false) }
    var customerSearch by remember { mutableStateOf("") }

    val currentLoyaltyEnabled = config?.loyaltyEnabled ?: true
    val currentEarnRate = config?.loyaltyEarnPer100Pkr ?: 1L
    val currentPointVal = config?.loyaltyPointValuePkr ?: 5L
    val currentMinOrderLoyalty = config?.minOrderForLoyaltyPkr ?: 500L
    val currentMaxRedeemPct = config?.maxLoyaltyRedeemPercent ?: 50L
    val currentStaffPtsPerOrder = config?.staffLoyaltyPerOrder ?: 2L
    val currentGlobalDiscEnabled = config?.globalDiscountEnabled ?: false
    val currentGlobalDiscPct = config?.globalDiscountPercent ?: 0L
    val currentGlobalDiscLabel = config?.globalDiscountLabel ?: "Special Offer"
    val currentPromoCode = config?.promoCode.orEmpty()
    val currentPromoPct = config?.promoDiscountPercent ?: 0L
    val currentPromoMin = config?.promoMinOrderPkr ?: 1000L

    var loyaltyEnabled by remember(currentLoyaltyEnabled) { mutableStateOf(currentLoyaltyEnabled) }
    var earnRateText by remember(currentEarnRate) { mutableStateOf(currentEarnRate.coerceAtLeast(0L).toString()) }
    var pointValueText by remember(currentPointVal) { mutableStateOf(currentPointVal.toString()) }
    var minOrderLoyaltyText by remember(currentMinOrderLoyalty) { mutableStateOf(currentMinOrderLoyalty.toString()) }
    var maxRedeemPctText by remember(currentMaxRedeemPct) { mutableStateOf(currentMaxRedeemPct.toString()) }
    var staffPtsPerOrderText by remember(currentStaffPtsPerOrder) { mutableStateOf(currentStaffPtsPerOrder.toString()) }

    var globalDiscEnabled by remember(currentGlobalDiscEnabled) { mutableStateOf(currentGlobalDiscEnabled) }
    var globalDiscPctText by remember(currentGlobalDiscPct) { mutableStateOf(currentGlobalDiscPct.toString()) }
    var globalDiscLabel by remember(currentGlobalDiscLabel) { mutableStateOf(currentGlobalDiscLabel) }
    var promoCodeText by remember(currentPromoCode) { mutableStateOf(currentPromoCode) }
    var promoPctText by remember(currentPromoPct) { mutableStateOf(currentPromoPct.toString()) }
    var promoMinOrderText by remember(currentPromoMin) { mutableStateOf(currentPromoMin.toString()) }
    var programError by remember { mutableStateOf<String?>(null) }

    val totalCustomerPts = remember(customers) { customers.sumOf { it.loyaltyPoints } }
    val totalStaffPts = remember(staffList) { staffList.sumOf { it.loyaltyPoints } }
    val filteredCustomers = remember(customers, customerSearch) {
        if (customerSearch.isBlank()) customers
        else customers.filter {
            it.displayName.contains(customerSearch, ignoreCase = true) ||
                it.email.contains(customerSearch, ignoreCase = true) ||
                it.phone.contains(customerSearch, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Owner & Manager Full Loyalty + Discount Program Control Center
        item {
            SectionHeader(
                title = "Loyalty & Discount Control Center",
                subtitle = "Full Owner & Manager control over Customer & Staff loyalty, store discounts & promo codes"
            )
        }
        item {
            val previewEarn = if (loyaltyEnabled) (earnRateText.toLongOrNull() ?: 0L).coerceIn(0L, 100L) else 0L
            val previewVal = (pointValueText.toLongOrNull() ?: currentPointVal).coerceIn(1L, 500L)
            val samplePtsOn2000 = (2000L / 100L) * previewEarn
            val sampleDiscount = samplePtsOn2000 * previewVal

            SmokedCard(borderColor = SmokedAmber.copy(alpha = 0.75f)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Customer & Staff Loyalty Program", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (loyaltyEnabled) "Active — Customers & Staff earn points automatically on completed orders" else "Paused — Earning & redemption disabled across app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                label = if (loyaltyEnabled) "ACTIVE" else "PAUSED",
                                color = if (loyaltyEnabled) CorianderGreen else CrimsonEmber
                            )
                            Switch(
                                checked = loyaltyEnabled,
                                enabled = canManageLoyalty,
                                onCheckedChange = { loyaltyEnabled = it; programError = null },
                                modifier = Modifier.testTag("loyalty_program_toggle")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = earnRateText,
                            onValueChange = { earnRateText = it.filter(Char::isDigit).take(3); programError = null },
                            enabled = loyaltyEnabled && canManageLoyalty,
                            label = { Text("Cust Pts / Rs.100") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loyalty_earn_rate_input")
                        )
                        OutlinedTextField(
                            value = pointValueText,
                            onValueChange = { pointValueText = it.filter(Char::isDigit).take(3); programError = null },
                            enabled = canManageLoyalty,
                            label = { Text("1 Pt = PKR") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loyalty_point_value_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = minOrderLoyaltyText,
                            onValueChange = { minOrderLoyaltyText = it.filter(Char::isDigit).take(5); programError = null },
                            enabled = canManageLoyalty,
                            label = { Text("Min Order (PKR)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxRedeemPctText,
                            onValueChange = { maxRedeemPctText = it.filter(Char::isDigit).take(3); programError = null },
                            enabled = canManageLoyalty,
                            label = { Text("Max Redeem %") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = staffPtsPerOrderText,
                            onValueChange = { staffPtsPerOrderText = it.filter(Char::isDigit).take(3); programError = null },
                            enabled = canManageLoyalty,
                            label = { Text("Staff Pts/Ord") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Quick Preset Chips for Point Value
                    if (canManageLoyalty) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1L, 2L, 5L, 10L, 20L).forEach { preset ->
                                FilterChip(
                                    selected = pointValueText.toLongOrNull() == preset,
                                    onClick = { pointValueText = preset.toString(); programError = null },
                                    label = { Text("1 pt = Rs. $preset") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SmokedAmber,
                                        selectedLabelColor = CharcoalDeep
                                    )
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    // Store-Wide Discount & Promo Code Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Store-Wide Auto Discount", style = MaterialTheme.typography.titleSmall, color = CorianderGreen)
                            Text(
                                text = "Automatically applies percentage discount to all customer orders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = globalDiscEnabled,
                            enabled = canManageLoyalty,
                            onCheckedChange = { globalDiscEnabled = it },
                            modifier = Modifier.testTag("global_discount_toggle")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = globalDiscPctText,
                            onValueChange = { globalDiscPctText = it.filter(Char::isDigit).take(2) },
                            enabled = globalDiscEnabled && canManageLoyalty,
                            label = { Text("Store Disc %") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.8f)
                                .testTag("global_discount_pct_input")
                        )
                        OutlinedTextField(
                            value = globalDiscLabel,
                            onValueChange = { globalDiscLabel = it.take(40) },
                            enabled = globalDiscEnabled && canManageLoyalty,
                            label = { Text("Discount Banner Label") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                    }

                    Text("Customer Promo Code (Optional)", style = MaterialTheme.typography.titleSmall, color = SmokedAmber)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = promoCodeText,
                            onValueChange = { promoCodeText = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(20) },
                            enabled = canManageLoyalty,
                            label = { Text("Promo Code (e.g. OAK10)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("promo_code_input")
                        )
                        OutlinedTextField(
                            value = promoPctText,
                            onValueChange = { promoPctText = it.filter(Char::isDigit).take(2) },
                            enabled = canManageLoyalty,
                            label = { Text("Off %") },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                        OutlinedTextField(
                            value = promoMinOrderText,
                            onValueChange = { promoMinOrderText = it.filter(Char::isDigit).take(5) },
                            enabled = canManageLoyalty,
                            label = { Text("Min PKR") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (previewEarn > 0L) {
                                    "Live Preview: Rs. 2,000 order earns $samplePtsOn2000 pts (${formatPkr(sampleDiscount)}) · Staff gets +${staffPtsPerOrderText.toLongOrNull() ?: 0} pts/order"
                                } else {
                                    "Live Preview: Loyalty paused · Existing points valued at ${formatPkr(previewVal)}/pt"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SmokedAmber
                            )
                            Text(
                                text = "Issued Balances: $totalCustomerPts guest pts (${formatPkr(totalCustomerPts * previewVal)}) · $totalStaffPts staff pts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (programError != null) {
                        Text(programError!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                    }

                    if (canManageLoyalty) {
                        Button(
                            onClick = {
                                val earn = (earnRateText.toLongOrNull() ?: 0L).coerceIn(0L, 100L)
                                val ptVal = (pointValueText.toLongOrNull() ?: 0L)
                                val minOrd = (minOrderLoyaltyText.toLongOrNull() ?: 0L).coerceIn(0L, 100000L)
                                val maxRed = (maxRedeemPctText.toLongOrNull() ?: 50L).coerceIn(5L, 100L)
                                val staffPts = (staffPtsPerOrderText.toLongOrNull() ?: 2L).coerceIn(0L, 100L)
                                val gPct = (globalDiscPctText.toLongOrNull() ?: 0L).coerceIn(0L, 80L)
                                val pPct = (promoPctText.toLongOrNull() ?: 0L).coerceIn(0L, 80L)
                                val pMin = (promoMinOrderText.toLongOrNull() ?: 0L).coerceIn(0L, 100000L)
                                when {
                                    ptVal !in 1L..500L -> programError = "Enter redemption value between Rs. 1 and Rs. 500 per point."
                                    else -> {
                                        programError = null
                                        viewModel.updateLoyaltyAndDiscountSettings(
                                            loyaltyEnabled = loyaltyEnabled,
                                            earnPer100Pkr = earn,
                                            pointValuePkr = ptVal,
                                            minOrderForLoyaltyPkr = minOrd,
                                            maxLoyaltyRedeemPercent = maxRed,
                                            staffLoyaltyPerOrder = staffPts,
                                            globalDiscountEnabled = globalDiscEnabled,
                                            globalDiscountPercent = gPct,
                                            globalDiscountLabel = globalDiscLabel,
                                            promoCode = promoCodeText,
                                            promoDiscountPercent = pPct,
                                            promoMinOrderPkr = pMin
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_loyalty_program_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                        ) {
                            Text("Save Loyalty & Discount Rules", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Customer Loyalty Balances",
                subtitle = "Grant bonus points or edit any guest's balance"
            )
        }
        item {
            OutlinedTextField(
                value = customerSearch,
                onValueChange = { customerSearch = it },
                label = { Text("Search customer by name, email or phone") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("loyalty_customer_search_input")
            )
        }
        if (filteredCustomers.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Loyalty,
                    title = "No matching customer profiles",
                    subtitle = "Signed-in Oak & Smoke customers will appear here so Owner & Manager can reward or adjust points."
                )
            }
        } else {
            items(filteredCustomers, key = { it.userId }) { user ->
                SmokedCard(borderColor = if (user.blocked) CrimsonEmber else MaterialTheme.colorScheme.outline) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(user.displayName.ifBlank { "Guest" }, style = MaterialTheme.typography.titleSmall)
                                    if (user.blocked) {
                                        StatusPill(label = "BLOCKED", color = CrimsonEmber)
                                    }
                                }
                                Text(user.email.ifBlank { user.phone }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (user.blocked && user.blockedReason.isNotBlank()) {
                                    Text(
                                        text = "Blocked: ${user.blockedReason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrimsonEmber
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${user.loyaltyPoints} pts", style = MonoPriceStyle, color = SmokedAmber)
                                Text(formatPkr(user.loyaltyPoints * currentPointVal), style = MaterialTheme.typography.labelSmall, color = CorianderGreen)
                            }
                        }
                        if (canManageLoyalty) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.editCustomerLoyalty(user, user.loyaltyPoints + 10L, "Quick +10 bonus from Management") },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("+10 pts", color = CorianderGreen, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.editCustomerLoyalty(user, user.loyaltyPoints + 50L, "VIP +50 bonus from Management") },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("+50 pts", color = CorianderGreen, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { editingCustomerLoyalty = user },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("edit_customer_loyalty_${user.userId}"),
                                    border = BorderStroke(1.dp, SmokedAmber),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("Set Exact", color = SmokedAmber, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (effectiveRole == UserRoleTier.OWNER && user.userId != viewModel.currentUserId) {
                            OutlinedButton(
                                onClick = { blockingCustomer = user },
                                border = BorderStroke(1.dp, if (user.blocked) CorianderGreen else CrimsonEmber),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("block_customer_${user.userId}")
                            ) {
                                Icon(
                                    imageVector = if (user.blocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                    contentDescription = null,
                                    tint = if (user.blocked) CorianderGreen else CrimsonEmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (user.blocked) "Unblock Customer Account" else "Block Customer Anytime",
                                    color = if (user.blocked) CorianderGreen else CrimsonEmber,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (staffList.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Staff & Rider Loyalty Rewards",
                    subtitle = "Owner & Manager control over employee & rider reward points"
                )
            }
            items(staffList, key = { "stf_loy_${it.id}" }) { staff ->
                SmokedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${staff.fullName} (${staff.staffId})", style = MaterialTheme.typography.titleSmall)
                                Text("${staff.roleTier} · ${staff.ordersHandledCount} orders handled", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${staff.loyaltyPoints} pts", style = MonoPriceStyle, color = CorianderGreen)
                        }
                        if (canManageLoyalty) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.editStaffLoyalty(staff, staff.loyaltyPoints + 25L, "Performance +25 bonus") },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("+25 Bonus", color = CorianderGreen, style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { editingStaffLoyalty = staff },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, SmokedAmber),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("Edit Points", color = SmokedAmber, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Inventory Management",
                subtitle = "${inventory.count { it.isLowStock() }} low-stock items",
                trailing = {
                    Button(
                        onClick = { showAddInventoryDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add Stock", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stock")
                    }
                }
            )
        }

        items(inventory, key = { "own_inv_${it.id}" }) { item ->
            InventoryControlCard(
                item = item,
                onAdjust = { delta -> viewModel.adjustInventory(item, delta) }
            )
        }
    }

    editingCustomerLoyalty?.let { target ->
        LoyaltyEditDialog(
            title = "Edit Customer Loyalty (${target.displayName})",
            currentPoints = target.loyaltyPoints,
            onDismiss = { editingCustomerLoyalty = null },
            onSave = { newPts, reason ->
                viewModel.editCustomerLoyalty(target, newPts, reason)
                editingCustomerLoyalty = null
            }
        )
    }

    blockingCustomer?.let { target ->
        BlockUserConfirmDialog(
            targetName = target.displayName.ifBlank { target.email.ifBlank { "Customer" } },
            targetType = "Customer",
            currentlyBlocked = target.blocked,
            existingReason = target.blockedReason,
            onDismiss = { blockingCustomer = null },
            onConfirm = { blocked, reason ->
                viewModel.setCustomerBlocked(target, blocked, reason)
                blockingCustomer = null
            }
        )
    }

    editingStaffLoyalty?.let { target ->
        LoyaltyEditDialog(
            title = "Edit Staff Loyalty (${target.fullName})",
            currentPoints = target.loyaltyPoints,
            onDismiss = { editingStaffLoyalty = null },
            onSave = { newPts, reason ->
                viewModel.editStaffLoyalty(target, newPts, reason)
                editingStaffLoyalty = null
            }
        )
    }

    if (showAddInventoryDialog) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(InventoryCategory.MEAT) }
        var qtyText by remember { mutableStateOf("20") }
        var unit by remember { mutableStateOf("kg") }
        var minText by remember { mutableStateOf("5") }
        var costText by remember { mutableStateOf("500") }

        AlertDialog(
            onDismissRequest = { showAddInventoryDialog = false },
            title = { Text("Add Inventory Item") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Ingredient / Supply Name") }, singleLine = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InventoryCategory.entries.forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.displayLabel) })
                        }
                    }
                    OutlinedTextField(value = qtyText, onValueChange = { qtyText = it.filter { c -> c.isDigit() } }, label = { Text("Initial Quantity") }, singleLine = true)
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (kg, L, pcs)") }, singleLine = true)
                    OutlinedTextField(value = minText, onValueChange = { minText = it.filter { c -> c.isDigit() } }, label = { Text("Low-Stock Alert Threshold") }, singleLine = true)
                    OutlinedTextField(value = costText, onValueChange = { costText = it.filter { c -> c.isDigit() } }, label = { Text("Unit Cost (PKR)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addInventoryItem(
                            name = name,
                            category = category,
                            quantity = qtyText.toLongOrNull() ?: 0L,
                            unit = unit,
                            minThreshold = minText.toLongOrNull() ?: 5L,
                            unitCostPkr = costText.toLongOrNull() ?: 0L
                        )
                        showAddInventoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                ) {
                    Text("Add Item")
                }
            },
            dismissButton = { TextButton(onClick = { showAddInventoryDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun LoyaltyEditDialog(
    title: String,
    currentPoints: Long,
    onDismiss: () -> Unit,
    onSave: (Long, String) -> Unit
) {
    var pointsText by remember { mutableStateOf(currentPoints.toString()) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pointsText,
                    onValueChange = { pointsText = it.filter { c -> c.isDigit() } },
                    label = { Text("New Loyalty Points Balance") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Note for User") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pts = pointsText.toLongOrNull() ?: currentPoints
                    onSave(pts, reason)
                },
                colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
            ) {
                Text("Update Points", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
