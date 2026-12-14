package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.formatPkr
import com.example.services.EndDayWhatsAppService
import com.example.services.FinancialReportSnapshot
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber

/**
 * Prominent End-of-Day Closing Action Card shown in Owner/Manager Reports and Offline Reports.
 * Pressing "End Day" opens [EndDayClosingDialog] to confirm & send the complete Daily Report
 * directly to the Owner's WhatsApp.
 */
@Composable
fun EndDayClosingCard(
    dailyReport: FinancialReportSnapshot,
    savedOwnerWhatsApp: String,
    onOpenEndDayDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    SmokedCard(
        borderColor = CorianderGreen.copy(alpha = 0.65f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Default.NightlightRound,
                        contentDescription = null,
                        tint = CorianderGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            "End Day & WhatsApp Owner Report",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CorianderGreen
                        )
                        Text(
                            if (savedOwnerWhatsApp.isNotBlank()) {
                                "Owner WhatsApp: $savedOwnerWhatsApp"
                            } else {
                                "Tap End Day to enter Owner WhatsApp & send ${dailyReport.periodKey} report"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Sales", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatPkr(dailyReport.grossSalesPkr), style = MonoPriceStyle, color = SmokedAmber)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatPkr(dailyReport.totalExpensesPkr), style = MonoPriceStyle, color = CrimsonEmber)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Net Profit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatPkr(dailyReport.netProfitPkr),
                            style = MonoPriceStyle,
                            color = if (dailyReport.netProfitPkr >= 0L) CorianderGreen else CrimsonEmber
                        )
                    }
                }
            }

            Button(
                onClick = onOpenEndDayDialog,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CorianderGreen,
                    contentColor = CharcoalDeep
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("end_day_open_btn")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("End Day & Send Report on Owner WhatsApp", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Confirmation dialog for End Day:
 * - Shows live Daily Sales, Daily Expenses, and Net Profit
 * - Lets Owner/Manager confirm or enter Owner's WhatsApp number (auto-formats 03xx -> +923xx)
 * - Optionally closes online orders for the night and/or prints the Daily Summary in the chosen paper size
 * - Sends the formatted Daily Report directly to the Owner's WhatsApp chat
 */
@Composable
fun EndDayClosingDialog(
    dailyReport: FinancialReportSnapshot,
    initialOwnerWhatsApp: String,
    canEditOwnerConfigNumber: Boolean,
    showCloseStoreToggle: Boolean,
    defaultAutoPrint: Boolean,
    onConfirmEndDay: (
        ownerWhatsApp: String,
        closeStoreOrders: Boolean,
        alsoPrintSummary: Boolean,
        closingNotes: String
    ) -> Unit,
    onSharePdfReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val isLockedByOwner = !canEditOwnerConfigNumber && initialOwnerWhatsApp.isNotBlank()
    var ownerPhoneInput by remember { mutableStateOf(initialOwnerWhatsApp) }
    var closeStoreOrders by remember { mutableStateOf(false) }
    var alsoPrintSummary by remember { mutableStateOf(defaultAutoPrint) }
    var closingNotes by remember { mutableStateOf("") }
    var phoneError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.NightlightRound,
                contentDescription = "End Day Report",
                tint = CorianderGreen
            )
        },
        title = {
            Text(
                "End Day — Send to Owner WhatsApp",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "Daily Closing Summary · ${dailyReport.periodKey}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SmokedAmber
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Delivered Orders", style = MaterialTheme.typography.bodySmall)
                            Text("${dailyReport.deliveredOrderCount}", style = MonoPriceStyle)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Gross Sales", style = MaterialTheme.typography.bodySmall)
                            Text(formatPkr(dailyReport.grossSalesPkr), style = MonoPriceStyle, color = SmokedAmber)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Daily Expenses (${dailyReport.filteredExpenses.size})", style = MaterialTheme.typography.bodySmall)
                            Text(formatPkr(dailyReport.totalExpensesPkr), style = MonoPriceStyle, color = CrimsonEmber)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("NET PROFIT", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(
                                formatPkr(dailyReport.netProfitPkr),
                                style = MonoPriceStyle,
                                color = if (dailyReport.netProfitPkr >= 0L) CorianderGreen else CrimsonEmber
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = ownerPhoneInput,
                    onValueChange = {
                        ownerPhoneInput = it.take(24)
                        phoneError = null
                    },
                    enabled = !isLockedByOwner,
                    label = { Text("Owner WhatsApp Number") },
                    placeholder = { Text("e.g. 03001234567 or +923001234567") },
                    supportingText = {
                        Text(
                            phoneError ?: if (isLockedByOwner) {
                                "Locked to Owner's official WhatsApp number."
                            } else {
                                "Saved automatically for one-tap End Day reports."
                            },
                            color = if (phoneError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    isError = phoneError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("end_day_owner_whatsapp_input")
                )

                OutlinedTextField(
                    value = closingNotes,
                    onValueChange = { closingNotes = it.take(200) },
                    label = { Text("Closing Cash / Shift Note (Optional)") },
                    placeholder = { Text("e.g. Cash counter tallied, locker sealed") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("end_day_closing_notes_input")
                )

                if (showCloseStoreToggle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pause Restaurant Orders", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Mark store CLOSED for customers until tomorrow.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = closeStoreOrders,
                            onCheckedChange = { closeStoreOrders = it },
                            modifier = Modifier.testTag("end_day_close_store_switch")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Also Print Daily Report", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Opens printer in your saved paper size after WhatsApp.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = alsoPrintSummary,
                        onCheckedChange = { alsoPrintSummary = it },
                        modifier = Modifier.testTag("end_day_print_switch")
                    )
                }

                OutlinedButton(
                    onClick = onSharePdfReport,
                    border = BorderStroke(1.dp, SmokedAmber),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("end_day_share_pdf_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Or Share Full PDF File", color = SmokedAmber)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = EndDayWhatsAppService.normalizeWhatsAppPhone(ownerPhoneInput)
                    if (normalized.isBlank()) {
                        phoneError = "Enter a valid WhatsApp number (e.g. 03001234567)"
                        return@Button
                    }
                    onConfirmEndDay(
                        ownerPhoneInput.trim(),
                        closeStoreOrders,
                        alsoPrintSummary,
                        closingNotes.trim()
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CorianderGreen,
                    contentColor = CharcoalDeep
                ),
                modifier = Modifier.testTag("end_day_confirm_send_whatsapp_btn")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send on WhatsApp", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
