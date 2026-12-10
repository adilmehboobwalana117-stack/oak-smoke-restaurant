package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.RestaurantConfig
import com.example.data.StaffAccessDecision
import com.example.data.StaffAccessLockReason
import com.example.data.StaffMember
import com.example.data.evaluateRestaurantOpenStatus
import com.example.data.formatMillisTimeShort
import com.example.data.formatMinutesTo12Hour
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber

/**
 * Clean 12-hour Time-of-Day picker dialog returning minutes from midnight (0..1439).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimeOfDayPickerDialog(
    title: String,
    initialMinutes: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val safeInit = initialMinutes.coerceIn(0L, 1439L).toInt()
    val initHour24 = safeInit / 60
    val initMin = (safeInit % 60).let { m -> (m / 15) * 15 }
    val initIsPm = initHour24 >= 12
    val initHour12 = when {
        initHour24 == 0 -> 12
        initHour24 > 12 -> initHour24 - 12
        else -> initHour24
    }

    var hour12 by remember(initialMinutes) { mutableIntStateOf(initHour12) }
    var minute by remember(initialMinutes) { mutableIntStateOf(initMin) }
    var isPm by remember(initialMinutes) { mutableStateOf(initIsPm) }

    val selectedMinutes: Long = run {
        val h24 = when {
            isPm && hour12 == 12 -> 12
            isPm -> hour12 + 12
            !isPm && hour12 == 12 -> 0
            else -> hour12
        }
        (h24 * 60 + minute).toLong().coerceIn(0L, 1439L)
    }

    val quickPresets = listOf(
        "10:00 AM" to 600L,
        "11:00 AM" to 660L,
        "12:00 PM" to 720L,
        "5:00 PM" to 1020L,
        "11:00 PM" to 1380L,
        "11:30 PM" to 1410L,
        "12:00 AM" to 0L,
        "1:00 AM" to 60L
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AccessTime, contentDescription = null, tint = SmokedAmber)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SmokedAmber.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatMinutesTo12Hour(selectedMinutes),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = SmokedAmber,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    )
                }

                // AM / PM selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isPm,
                        onClick = { isPm = false },
                        label = { Text("AM (Morning)", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SmokedAmber,
                            selectedLabelColor = CharcoalDeep
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = isPm,
                        onClick = { isPm = true },
                        label = { Text("PM (Day / Night)", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SmokedAmber,
                            selectedLabelColor = CharcoalDeep
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Hour", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (1..12).forEach { h ->
                        FilterChip(
                            selected = hour12 == h,
                            onClick = { hour12 = h },
                            label = { Text("$h") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SmokedAmber,
                                selectedLabelColor = CharcoalDeep
                            )
                        )
                    }
                }

                Text("Minutes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0, 15, 30, 45).forEach { m ->
                        FilterChip(
                            selected = minute == m,
                            onClick = { minute = m },
                            label = { Text(":${m.toString().padStart(2, '0')}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SmokedAmber,
                                selectedLabelColor = CharcoalDeep
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = EmberBorder)
                Text("Quick Presets", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickPresets.forEach { (label, mins) ->
                        FilterChip(
                            selected = selectedMinutes == mins,
                            onClick = {
                                val h24 = (mins / 60).toInt()
                                isPm = h24 >= 12
                                hour12 = when {
                                    h24 == 0 -> 12
                                    h24 > 12 -> h24 - 12
                                    else -> h24
                                }
                                minute = (mins % 60).toInt()
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            AnimatedPrimaryButton(
                onClick = { onConfirm(selectedMinutes) },
                modifier = Modifier.testTag("time_picker_confirm_btn")
            ) {
                Text("Set Time", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Owner dialog to grant time-limited or daily-window app access permission to a Staff/Rider/Manager.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GrantStaffTimedAccessDialog(
    staff: StaffMember,
    onDismiss: () -> Unit,
    onGrant: (startMillis: Long, untilMillis: Long, allowedStartMinutes: Long, allowedEndMinutes: Long, note: String) -> Unit,
    onRevoke: () -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val hasActiveGrant = staff.accessGrantUntilMillis > now ||
        (staff.allowedStartMinutes in 0L..1439L && staff.allowedEndMinutes in 0L..1439L)

    var durationHours by remember { mutableIntStateOf(4) }
    var useDailyWindow by remember {
        mutableStateOf(staff.allowedStartMinutes in 0L..1439L && staff.allowedEndMinutes in 0L..1439L)
    }
    var dailyStartMin by remember {
        mutableLongStateOf(if (staff.allowedStartMinutes in 0L..1439L) staff.allowedStartMinutes else 720L)
    }
    var dailyEndMin by remember {
        mutableLongStateOf(if (staff.allowedEndMinutes in 0L..1439L) staff.allowedEndMinutes else 1410L)
    }
    var note by remember { mutableStateOf(staff.accessGrantedByNote) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    if (pickingStart) {
        TimeOfDayPickerDialog(
            title = "Daily Allowed Start Time",
            initialMinutes = dailyStartMin,
            onDismiss = { pickingStart = false },
            onConfirm = {
                dailyStartMin = it
                pickingStart = false
            }
        )
    }
    if (pickingEnd) {
        TimeOfDayPickerDialog(
            title = "Daily Allowed End Time",
            initialMinutes = dailyEndMin,
            onDismiss = { pickingEnd = false },
            onConfirm = {
                dailyEndMin = it
                pickingEnd = false
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Schedule, contentDescription = null, tint = SmokedAmber)
                Text("Grant Timed App Permission", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${staff.fullName} (${staff.staffId} · ${staff.roleTier})",
                    style = MaterialTheme.typography.titleSmall,
                    color = SmokedAmber,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Allow this staff member to use the app for a timed session or daily schedule — overrides automatic after-close lock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasActiveGrant) {
                    Surface(
                        color = CorianderGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CorianderGreen.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Currently Active Permission", style = MaterialTheme.typography.labelMedium, color = CorianderGreen, fontWeight = FontWeight.Bold)
                            if (staff.accessGrantUntilMillis > now) {
                                Text(
                                    "Session valid until ${formatMillisTimeShort(staff.accessGrantUntilMillis)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (staff.allowedStartMinutes in 0L..1439L && staff.allowedEndMinutes in 0L..1439L) {
                                Text(
                                    "Daily schedule: ${formatMinutesTo12Hour(staff.allowedStartMinutes)} – ${formatMinutesTo12Hour(staff.allowedEndMinutes)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                Text("Grant Session Duration (From Now)", style = MaterialTheme.typography.labelLarge, color = SmokedAmber)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        1 to "+1 Hour",
                        2 to "+2 Hours",
                        4 to "+4 Hours",
                        8 to "+8 Hours",
                        12 to "+12 Hours",
                        24 to "+24 Hours",
                        0 to "None"
                    ).forEach { (hrs, lbl) ->
                        FilterChip(
                            selected = durationHours == hrs,
                            onClick = { durationHours = hrs },
                            label = { Text(lbl) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SmokedAmber,
                                selectedLabelColor = CharcoalDeep
                            ),
                            modifier = Modifier.testTag("grant_duration_${hrs}h")
                        )
                    }
                }

                HorizontalDivider(color = EmberBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Recurring Daily Time Window", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Allow staff app access daily between chosen hours.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = useDailyWindow,
                        onCheckedChange = { useDailyWindow = it },
                        modifier = Modifier.testTag("grant_daily_window_switch")
                    )
                }

                if (useDailyWindow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pickingStart = true },
                            border = BorderStroke(1.dp, SmokedAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Start: ${formatMinutesTo12Hour(dailyStartMin)}", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { pickingEnd = true },
                            border = BorderStroke(1.dp, SmokedAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("End: ${formatMinutesTo12Hour(dailyEndMin)}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(120) },
                    label = { Text("Permission Note (Optional)") },
                    placeholder = { Text("e.g. Late night closing or morning prep") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_access_note_input")
                )

                if (hasActiveGrant) {
                    OutlinedButton(
                        onClick = onRevoke,
                        border = BorderStroke(1.dp, CrimsonEmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("revoke_timed_access_btn")
                    ) {
                        Text("Revoke All Timed Permissions", color = CrimsonEmber, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            AnimatedPrimaryButton(
                onClick = {
                    val nowMs = System.currentTimeMillis()
                    val startMs = if (durationHours > 0) nowMs else 0L
                    val untilMs = if (durationHours > 0) nowMs + durationHours * 3_600_000L else 0L
                    val dStart = if (useDailyWindow) dailyStartMin else -1L
                    val dEnd = if (useDailyWindow) dailyEndMin else -1L
                    onGrant(startMs, untilMs, dStart, dEnd, note.trim())
                },
                enabled = durationHours > 0 || useDailyWindow,
                pulse = true,
                modifier = Modifier.testTag("confirm_grant_timed_access_btn")
            ) {
                Text("Grant Permission", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Owner confirmation dialog for blocking or unblocking any Customer or Staff/Rider anytime.
 */
@Composable
fun BlockUserConfirmDialog(
    targetName: String,
    targetType: String,
    currentlyBlocked: Boolean,
    existingReason: String,
    onDismiss: () -> Unit,
    onConfirm: (blocked: Boolean, reason: String) -> Unit
) {
    var reason by remember(existingReason) { mutableStateOf(existingReason) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (currentlyBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                    contentDescription = null,
                    tint = if (currentlyBlocked) CorianderGreen else CrimsonEmber
                )
                Text(
                    if (currentlyBlocked) "Unblock $targetType?" else "Block $targetType?",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (currentlyBlocked) {
                        "Restore full Oak & Smoke app access for $targetName?"
                    } else {
                        "Blocking $targetName takes effect immediately across all devices. They will not be able to use the app or place/manage orders until you unblock them."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!currentlyBlocked) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(140) },
                        label = { Text("Reason (Optional, shown to user)") },
                        placeholder = {
                            Text(
                                if (targetType.equals("Customer", ignoreCase = true)) "e.g. Repeated fake COD orders"
                                else "e.g. Access suspended by Owner"
                            )
                        },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("block_reason_input")
                    )
                }
            }
        },
        confirmButton = {
            AnimatedPrimaryButton(
                onClick = { onConfirm(!currentlyBlocked, if (currentlyBlocked) "" else reason.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (currentlyBlocked) CorianderGreen else CrimsonEmber,
                    contentColor = CharcoalDeep
                ),
                modifier = Modifier.testTag("confirm_block_toggle_btn")
            ) {
                Text(
                    if (currentlyBlocked) "Unblock Now" else "Block Now",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Full-screen lock displayed immediately when the Owner blocks a Customer account.
 */
@Composable
fun AccountBlockedScreen(
    headline: String,
    detail: String,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        SmokedCard(borderColor = CrimsonEmber) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(CrimsonEmber.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Block,
                        contentDescription = "Account blocked",
                        tint = CrimsonEmber,
                        modifier = Modifier.size(40.dp)
                    )
                }
                StatusPill(label = "ACCESS BLOCKED", color = CrimsonEmber)
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                HorizontalDivider(color = EmberBorder)
                Text(
                    text = "If you believe this is a mistake, please contact Oak & Smoke Restaurant Hasilpur management.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = onSignOut,
                    border = BorderStroke(1.dp, CrimsonEmber),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("blocked_account_sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CrimsonEmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out", color = CrimsonEmber, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Real-time Staff/Rider/Manager App Lock Screen enforced automatically 1 hour after restaurant close,
 * when Owner Time Permission is required, or when the Owner blocks a staff account.
 */
@Composable
fun StaffAppLockedScreen(
    decision: StaffAccessDecision,
    config: RestaurantConfig?,
    onSwitchToCustomerMenu: () -> Unit,
    onSignOut: () -> Unit
) {
    val openStatus = remember(config) { evaluateRestaurantOpenStatus(config) }
    val badgeColor = if (decision.reason == StaffAccessLockReason.STAFF_BLOCKED) CrimsonEmber else SmokedAmber
    val badgeText = when (decision.reason) {
        StaffAccessLockReason.STAFF_BLOCKED -> "STAFF BLOCKED"
        StaffAccessLockReason.OWNER_PERMISSION_REQUIRED -> "OWNER TIME PERMISSION NEEDED"
        StaffAccessLockReason.AUTO_LOCKED_AFTER_CLOSE -> "AUTO-LOCKED AFTER HOURS"
        else -> "STAFF LOCKED"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        SmokedCard(borderColor = badgeColor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(badgeColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (decision.reason == StaffAccessLockReason.STAFF_BLOCKED) Icons.Filled.Block else Icons.Filled.LockClock,
                        contentDescription = "Staff App Locked",
                        tint = badgeColor,
                        modifier = Modifier.size(38.dp)
                    )
                }

                StatusPill(label = badgeText, color = badgeColor)

                Text(
                    text = decision.headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = decision.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Restaurant Schedule",
                            style = MaterialTheme.typography.labelLarge,
                            color = SmokedAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Open Hours: ${openStatus.hoursLabel}",
                            style = MonoPriceStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Auto-Lock Time: ${openStatus.autoLockTimeLabel} (${config?.staffAutoLockGraceMinutes ?: 60L} min after close)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Ask the Restaurant Owner to grant you Timed App Permission from Owner → Team → Staff & CNIC. Your screen unlocks automatically in real time as soon as permission is granted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (decision.reason != StaffAccessLockReason.STAFF_BLOCKED) {
                    AnimatedPrimaryButton(
                        onClick = onSwitchToCustomerMenu,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("staff_locked_browse_menu_btn")
                    ) {
                        Icon(Icons.Filled.RestaurantMenu, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Customer Menu", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    border = BorderStroke(1.dp, EmberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("staff_locked_sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }
}
