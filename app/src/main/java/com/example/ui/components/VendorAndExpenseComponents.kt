package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Storefront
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.ExpensePaymentStatus
import com.example.data.PermanentVendor
import com.example.data.VendorPaymentMethod
import com.example.data.formatPkr
import com.example.services.FinancialReportSnapshot
import com.example.services.StaffPhotoUtil
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper

data class ExpenseFormSubmission(
    val title: String,
    val category: ExpenseCategory,
    val amountPkr: Long,
    val vendorId: String,
    val vendorName: String,
    val vendorPhone: String,
    val vendorAddress: String,
    val vendorBankDetails: String,
    val invoiceNumber: String,
    val paymentMethod: VendorPaymentMethod,
    val paymentDescription: String,
    val paymentReference: String,
    val paymentStatus: ExpensePaymentStatus,
    val notes: String,
    val saveAsPermanentVendor: Boolean = false,
    val newVendorContactPerson: String = "",
    val newVendorBankName: String = "",
    val newVendorAccountTitle: String = "",
    val newVendorAccountNumber: String = "",
    val newVendorIban: String = "",
    val newVendorMobileWallet: String = ""
)

data class PermanentVendorFormSubmission(
    val vendorName: String,
    val businessCategory: ExpenseCategory,
    val contactPerson: String,
    val phone: String,
    val address: String,
    val bankName: String,
    val accountTitle: String,
    val accountNumber: String,
    val iban: String,
    val mobileWalletNumber: String,
    val defaultPaymentMethod: VendorPaymentMethod,
    val notes: String,
    val active: Boolean
)

/**
 * Payment method breakdown card shown inside Owner & Manager Daily/Monthly Reports.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyExpensesPaymentMethodCard(
    snapshot: FinancialReportSnapshot,
    modifier: Modifier = Modifier
) {
    val nonZeroMethods = snapshot.expensesByPaymentMethod.filter { it.value > 0L }
    SmokedCard(
        borderColor = SmokedAmber.copy(alpha = 0.45f),
        modifier = modifier
    ) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${snapshot.period.displayLabel} · Vendor Payment Methods",
                        style = MaterialTheme.typography.titleSmall,
                        color = SmokedAmber
                    )
                }
                Text(
                    text = formatPkr(snapshot.totalExpensesPkr),
                    style = MonoPriceStyle,
                    color = CrimsonEmber
                )
            }

            if (nonZeroMethods.isEmpty()) {
                Text(
                    text = "No daily expenses recorded for ${snapshot.periodKey} yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    nonZeroMethods.forEach { (method, total) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, EmberBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(method.displayLabel, style = MaterialTheme.typography.labelMedium)
                                Text(formatPkr(total), style = MonoPriceStyle, color = SmokedAmber)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Rich Daily Expense card inside the Report Section displaying vendor details,
 * bank info, method of payment to vendor, description of payment, and settle action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseEntryReportCard(
    exp: ExpenseEntry,
    canDelete: Boolean,
    onSettleClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val payStatus = ExpensePaymentStatus.fromRaw(exp.paymentStatus)
    val payMethod = VendorPaymentMethod.fromRaw(exp.paymentMethod)
    val statusColor = when (payStatus) {
        ExpensePaymentStatus.PAID -> CorianderGreen
        ExpensePaymentStatus.CREDIT -> CrimsonEmber
        ExpensePaymentStatus.PARTIAL -> TandoorCopper
    }

    SmokedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(exp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusPill(label = payStatus.displayLabel, color = statusColor)
                        StatusPill(label = payMethod.displayLabel, color = SmokedAmber)
                        StatusPill(label = ExpenseCategory.fromRaw(exp.category).displayLabel, color = TandoorCopper)
                    }
                    Text(
                        text = "Date: ${exp.dateKey}${if (exp.invoiceNumber.isNotBlank()) " · Inv #${exp.invoiceNumber}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatPkr(exp.amountPkr), style = MonoPriceStyle, color = CrimsonEmber)
                    if (canDelete) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_expense_${exp.id}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete expense", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (exp.vendorName.isNotBlank() || exp.vendorPhone.isNotBlank() || exp.vendorAddress.isNotBlank() || exp.vendorBankDetails.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val vendorHeader = buildList {
                            if (exp.vendorName.isNotBlank()) add("Vendor: ${exp.vendorName}")
                            if (exp.vendorPhone.isNotBlank()) add(exp.vendorPhone)
                        }.joinToString(" · ")
                        if (vendorHeader.isNotBlank()) {
                            Text(vendorHeader, style = MaterialTheme.typography.bodySmall, color = SmokedAmber, fontWeight = FontWeight.SemiBold)
                        }
                        if (exp.vendorAddress.isNotBlank()) {
                            Text(
                                text = "Address: ${exp.vendorAddress}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (exp.vendorBankDetails.isNotBlank()) {
                            Text(
                                text = "Bank / Wallet: ${exp.vendorBankDetails}",
                                style = MaterialTheme.typography.bodySmall,
                                color = CorianderGreen
                            )
                        }
                    }
                }
            }

            if (exp.paymentDescription.isNotBlank() || exp.paymentReference.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (exp.paymentDescription.isNotBlank()) {
                        Text(
                            text = "Payment Description: ${exp.paymentDescription}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (exp.paymentReference.isNotBlank()) {
                        Text(
                            text = "Payment Ref / Txn ID: ${exp.paymentReference}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SmokedAmber
                        )
                    }
                }
            }

            if (exp.notes.isNotBlank()) {
                Text(
                    text = "Notes: ${exp.notes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (payStatus != ExpensePaymentStatus.PAID) {
                OutlinedButton(
                    onClick = onSettleClick,
                    border = BorderStroke(1.dp, CorianderGreen),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("mark_expense_paid_${exp.id}")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settle / Mark Vendor Bill Paid", color = CorianderGreen, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/**
 * Permanent Vendors Directory card with full Bank Details & 1-tap Copy / Pay actions.
 * Visible to both Owner and Manager in the Report Section.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermanentVendorsDirectoryCard(
    vendors: List<PermanentVendor>,
    canDelete: Boolean,
    onAddVendor: () -> Unit,
    onEditVendor: (PermanentVendor) -> Unit,
    onDeleteVendor: (PermanentVendor) -> Unit,
    onLogExpenseForVendor: (PermanentVendor) -> Unit,
    onCopyBankDetails: (PermanentVendor) -> Unit
) {
    SmokedCard(borderColor = SmokedAmber.copy(alpha = 0.65f)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Permanent Vendors & Bank Details (${vendors.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = SmokedAmber
                        )
                    }
                    Text(
                        text = "Saved suppliers with Bank Account, IBAN & EasyPaisa/JazzCash for 1-tap daily expense logging",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddVendor,
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("add_permanent_vendor_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Permanent Vendor", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Vendor", fontWeight = FontWeight.Bold)
                }
            }

            if (vendors.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No permanent vendors saved yet. Tap \"Add Vendor\" to store your regular meat, poultry, charcoal, grocery, or packaging suppliers along with their Bank Account, IBAN, and EasyPaisa/JazzCash details.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                vendors.forEach { vendor ->
                    val bankSummary = vendor.formattedBankSummary()
                    val defMethod = VendorPaymentMethod.fromRaw(vendor.defaultPaymentMethod)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (vendor.active) EmberBorder else CrimsonEmber.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("permanent_vendor_card_${vendor.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(vendor.vendorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusPill(label = ExpenseCategory.fromRaw(vendor.businessCategory).displayLabel, color = TandoorCopper)
                                        StatusPill(label = defMethod.displayLabel, color = SmokedAmber)
                                        if (!vendor.active) {
                                            StatusPill(label = "INACTIVE", color = CrimsonEmber)
                                        }
                                    }
                                }
                                Row {
                                    IconButton(
                                        onClick = { onEditVendor(vendor) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("edit_vendor_${vendor.id}")
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit ${vendor.vendorName}", tint = SmokedAmber)
                                    }
                                    if (canDelete) {
                                        IconButton(
                                            onClick = { onDeleteVendor(vendor) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("delete_vendor_${vendor.id}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${vendor.vendorName}", tint = CrimsonEmber)
                                        }
                                    }
                                }
                            }

                            val contactLine = buildList {
                                if (vendor.contactPerson.isNotBlank()) add("Contact: ${vendor.contactPerson}")
                                if (vendor.phone.isNotBlank()) add(vendor.phone)
                            }.joinToString(" · ")
                            if (contactLine.isNotBlank()) {
                                Text(contactLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                            if (vendor.address.isNotBlank()) {
                                Text(
                                    text = "Address: ${vendor.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Highlighted Bank & Mobile Wallet Details panel
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CharcoalDeep.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, CorianderGreen.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Bank & Wallet Details",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CorianderGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (bankSummary.isBlank()) {
                                        Text(
                                            text = "No bank or wallet details added yet — tap Edit to add.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        if (vendor.bankName.isNotBlank() || vendor.accountTitle.isNotBlank()) {
                                            Text(
                                                text = listOf(vendor.bankName, vendor.accountTitle).filter { it.isNotBlank() }.joinToString(" · "),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        if (vendor.accountNumber.isNotBlank()) {
                                            Text("A/C #: ${vendor.accountNumber}", style = MonoPriceStyle, color = SmokedAmber)
                                        }
                                        if (vendor.iban.isNotBlank()) {
                                            Text("IBAN: ${vendor.iban}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                        if (vendor.mobileWalletNumber.isNotBlank()) {
                                            Text("EasyPaisa / JazzCash / Raast: ${vendor.mobileWalletNumber}", style = MaterialTheme.typography.bodySmall, color = CorianderGreen)
                                        }
                                    }
                                }
                            }

                            if (vendor.notes.isNotBlank()) {
                                Text(
                                    text = "Notes: ${vendor.notes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onLogExpenseForVendor(vendor) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("pay_vendor_${vendor.id}")
                                ) {
                                    Icon(Icons.Filled.Receipt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Log Payment", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                }
                                if (bankSummary.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { onCopyBankDetails(vendor) },
                                        border = BorderStroke(1.dp, CorianderGreen),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("copy_vendor_bank_${vendor.id}")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy Bank Info", color = CorianderGreen, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Add or Edit a Permanent Vendor with complete contact, address, and Bank/Wallet details.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditPermanentVendorDialog(
    existing: PermanentVendor?,
    onDismiss: () -> Unit,
    onSave: (PermanentVendorFormSubmission) -> Unit
) {
    var vendorName by remember(existing?.id) { mutableStateOf(existing?.vendorName.orEmpty()) }
    var category by remember(existing?.id) { mutableStateOf(ExpenseCategory.fromRaw(existing?.businessCategory ?: ExpenseCategory.INGREDIENTS.name)) }
    var contactPerson by remember(existing?.id) { mutableStateOf(existing?.contactPerson.orEmpty()) }
    var phone by remember(existing?.id) { mutableStateOf(existing?.phone.orEmpty()) }
    var address by remember(existing?.id) { mutableStateOf(existing?.address.orEmpty()) }
    var bankName by remember(existing?.id) { mutableStateOf(existing?.bankName.orEmpty()) }
    var accountTitle by remember(existing?.id) { mutableStateOf(existing?.accountTitle.orEmpty()) }
    var accountNumber by remember(existing?.id) { mutableStateOf(existing?.accountNumber.orEmpty()) }
    var iban by remember(existing?.id) { mutableStateOf(existing?.iban.orEmpty()) }
    var mobileWallet by remember(existing?.id) { mutableStateOf(existing?.mobileWalletNumber.orEmpty()) }
    var defaultPaymentMethod by remember(existing?.id) {
        mutableStateOf(VendorPaymentMethod.fromRaw(existing?.defaultPaymentMethod ?: VendorPaymentMethod.BANK_TRANSFER.name))
    }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes.orEmpty()) }
    var active by remember(existing?.id) { mutableStateOf(existing?.active ?: true) }
    var errorText by remember(existing?.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Permanent Vendor" else "Edit Permanent Vendor") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1. Vendor Details", style = MaterialTheme.typography.labelLarge, color = SmokedAmber)
                OutlinedTextField(
                    value = vendorName,
                    onValueChange = { vendorName = it.take(100); errorText = null },
                    label = { Text("Vendor / Company Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = contactPerson,
                        onValueChange = { contactPerson = it.take(80) },
                        label = { Text("Contact Person") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.take(30) },
                        label = { Text("Phone / WhatsApp") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vendor_phone_input")
                    )
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(200) },
                    label = { Text("Shop / Market Address") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_address_input")
                )

                Text("Supply Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpenseCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.displayLabel) }
                        )
                    }
                }

                HorizontalDivider(color = EmberBorder, modifier = Modifier.padding(vertical = 2.dp))
                Text("2. Bank & Payment Details", style = MaterialTheme.typography.labelLarge, color = CorianderGreen)
                Text("Preferred Payment Method", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VendorPaymentMethod.entries.forEach { pm ->
                        FilterChip(
                            selected = defaultPaymentMethod == pm,
                            onClick = { defaultPaymentMethod = pm },
                            label = { Text(pm.displayLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SmokedAmber.copy(alpha = 0.25f),
                                selectedLabelColor = SmokedAmber
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it.take(80) },
                    label = { Text("Bank Name (e.g., Meezan, HBL, UBL, Alfalah)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_bank_name_input")
                )
                OutlinedTextField(
                    value = accountTitle,
                    onValueChange = { accountTitle = it.take(100) },
                    label = { Text("Bank Account Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_account_title_input")
                )
                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { accountNumber = it.take(50) },
                    label = { Text("Bank Account Number") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_account_number_input")
                )
                OutlinedTextField(
                    value = iban,
                    onValueChange = { iban = it.uppercase().take(40) },
                    label = { Text("IBAN (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_iban_input")
                )
                OutlinedTextField(
                    value = mobileWallet,
                    onValueChange = { mobileWallet = it.take(30) },
                    label = { Text("EasyPaisa / JazzCash / Raast Mobile #") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_wallet_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text("Supplier Notes / Rate Terms (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = active, onCheckedChange = { active = it })
                        Text("Active Permanent Vendor")
                    }
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (vendorName.trim().length < 2) {
                        errorText = "Enter vendor name (at least 2 characters)."
                    } else {
                        onSave(
                            PermanentVendorFormSubmission(
                                vendorName = vendorName.trim(),
                                businessCategory = category,
                                contactPerson = contactPerson.trim(),
                                phone = phone.trim(),
                                address = address.trim(),
                                bankName = bankName.trim(),
                                accountTitle = accountTitle.trim(),
                                accountNumber = accountNumber.trim(),
                                iban = iban.trim(),
                                mobileWalletNumber = mobileWallet.trim(),
                                defaultPaymentMethod = defaultPaymentMethod,
                                notes = notes.trim(),
                                active = active
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                modifier = Modifier.testTag("confirm_save_vendor_btn")
            ) {
                Text(if (existing == null) "Save Vendor" else "Update Vendor", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Full Daily Expense logging dialog with Permanent Vendor picker, auto-filled bank details,
 * method of payment to vendor, and payment description.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogDailyExpenseWithVendorDialog(
    permanentVendors: List<PermanentVendor>,
    preselectedVendor: PermanentVendor?,
    onDismiss: () -> Unit,
    onSave: (ExpenseFormSubmission) -> Unit
) {
    var selectedVendor by remember(preselectedVendor?.id) { mutableStateOf(preselectedVendor) }
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var category by remember(preselectedVendor?.id) {
        mutableStateOf(
            if (preselectedVendor != null) ExpenseCategory.fromRaw(preselectedVendor.businessCategory)
            else ExpenseCategory.INGREDIENTS
        )
    }
    var vendorName by remember(preselectedVendor?.id) { mutableStateOf(preselectedVendor?.vendorName.orEmpty()) }
    var vendorPhone by remember(preselectedVendor?.id) { mutableStateOf(preselectedVendor?.phone.orEmpty()) }
    var vendorAddress by remember(preselectedVendor?.id) { mutableStateOf(preselectedVendor?.address.orEmpty()) }
    var vendorBankDetails by remember(preselectedVendor?.id) {
        mutableStateOf(preselectedVendor?.formattedBankSummary().orEmpty())
    }
    var invoiceNumber by remember { mutableStateOf("") }
    var paymentMethod by remember(preselectedVendor?.id) {
        mutableStateOf(
            if (preselectedVendor != null) VendorPaymentMethod.fromRaw(preselectedVendor.defaultPaymentMethod)
            else VendorPaymentMethod.CASH
        )
    }
    var paymentDescription by remember { mutableStateOf("") }
    var paymentReference by remember { mutableStateOf("") }
    var paymentStatus by remember { mutableStateOf(ExpensePaymentStatus.PAID) }
    var notes by remember { mutableStateOf("") }

    var saveAsPermanentVendor by remember { mutableStateOf(false) }
    var newVendorContact by remember { mutableStateOf("") }
    var newVendorBankName by remember { mutableStateOf("") }
    var newVendorAccountTitle by remember { mutableStateOf("") }
    var newVendorAccountNumber by remember { mutableStateOf("") }
    var newVendorIban by remember { mutableStateOf("") }
    var newVendorWallet by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val activeVendors = remember(permanentVendors) { permanentVendors.filter { it.active } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Daily Expense & Vendor Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeVendors.isNotEmpty()) {
                    Text("Select Permanent Vendor (auto-fills details & bank)", style = MaterialTheme.typography.labelLarge, color = SmokedAmber)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedVendor == null,
                            onClick = {
                                selectedVendor = null
                                vendorName = ""
                                vendorPhone = ""
                                vendorAddress = ""
                                vendorBankDetails = ""
                            },
                            label = { Text("Walk-In / One-Time") }
                        )
                        activeVendors.forEach { pv ->
                            FilterChip(
                                selected = selectedVendor?.id == pv.id,
                                onClick = {
                                    selectedVendor = pv
                                    vendorName = pv.vendorName
                                    vendorPhone = pv.phone
                                    vendorAddress = pv.address
                                    vendorBankDetails = pv.formattedBankSummary()
                                    category = ExpenseCategory.fromRaw(pv.businessCategory)
                                    paymentMethod = VendorPaymentMethod.fromRaw(pv.defaultPaymentMethod)
                                    saveAsPermanentVendor = false
                                    errorText = null
                                },
                                label = { Text(pv.vendorName) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SmokedAmber.copy(alpha = 0.25f),
                                    selectedLabelColor = SmokedAmber
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100); errorText = null },
                    label = { Text("Expense Title * (e.g., Fresh Mutton 15kg)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_title_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit); errorText = null },
                    label = { Text("Amount (PKR) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_amount_input")
                )

                Text("Method of Payment to Vendor *", style = MaterialTheme.typography.labelLarge, color = SmokedAmber)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VendorPaymentMethod.entries.forEach { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = {
                                paymentMethod = pm
                                if (pm == VendorPaymentMethod.CREDIT_ACCOUNT) {
                                    paymentStatus = ExpensePaymentStatus.CREDIT
                                }
                            },
                            label = { Text(pm.displayLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SmokedAmber.copy(alpha = 0.28f),
                                selectedLabelColor = SmokedAmber
                            ),
                            modifier = Modifier.testTag("expense_method_${pm.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = paymentDescription,
                    onValueChange = { paymentDescription = it.take(240) },
                    label = { Text("Description of Payment to Vendor") },
                    placeholder = { Text("e.g., Paid via Meezan transfer for 15kg mutton bill") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_payment_desc_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = paymentReference,
                        onValueChange = { paymentReference = it.take(80) },
                        label = { Text("Txn ID / Cheque #") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("expense_payment_ref_input")
                    )
                    OutlinedTextField(
                        value = invoiceNumber,
                        onValueChange = { invoiceNumber = it.take(40) },
                        label = { Text("Invoice / Bill #") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Payment Status", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpensePaymentStatus.entries.forEach { st ->
                        FilterChip(
                            selected = paymentStatus == st,
                            onClick = { paymentStatus = st },
                            label = { Text(st.displayLabel) }
                        )
                    }
                }

                HorizontalDivider(color = EmberBorder, modifier = Modifier.padding(vertical = 2.dp))
                Text("Vendor Details", style = MaterialTheme.typography.labelLarge, color = CorianderGreen)
                OutlinedTextField(
                    value = vendorName,
                    onValueChange = { vendorName = it.take(80) },
                    label = { Text("Vendor / Supplier Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_vendor_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = vendorPhone,
                        onValueChange = { vendorPhone = it.take(30) },
                        label = { Text("Vendor Phone") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = vendorAddress,
                        onValueChange = { vendorAddress = it.take(180) },
                        label = { Text("Vendor Address") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = vendorBankDetails,
                    onValueChange = { vendorBankDetails = it.take(240) },
                    label = { Text("Vendor Bank / EasyPaisa / JazzCash Details") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_vendor_bank_input")
                )

                if (selectedVendor == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = saveAsPermanentVendor,
                            onCheckedChange = { saveAsPermanentVendor = it }
                        )
                        Text("Save this vendor as a Permanent Vendor (with bank details)", style = MaterialTheme.typography.bodySmall)
                    }
                    if (saveAsPermanentVendor) {
                        OutlinedTextField(
                            value = newVendorContact,
                            onValueChange = { newVendorContact = it.take(80) },
                            label = { Text("Contact Person") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newVendorBankName,
                                onValueChange = { newVendorBankName = it.take(80) },
                                label = { Text("Bank Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newVendorAccountTitle,
                                onValueChange = { newVendorAccountTitle = it.take(100) },
                                label = { Text("Account Title") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = newVendorAccountNumber,
                            onValueChange = { newVendorAccountNumber = it.take(50) },
                            label = { Text("Account Number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newVendorIban,
                                onValueChange = { newVendorIban = it.uppercase().take(40) },
                                label = { Text("IBAN") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newVendorWallet,
                                onValueChange = { newVendorWallet = it.take(30) },
                                label = { Text("Wallet #") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Text("Expense Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpenseCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.displayLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text("Additional Notes (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    when {
                        title.trim().length < 2 -> errorText = "Enter an expense title (at least 2 characters)."
                        amt <= 0L -> errorText = "Enter a valid amount in PKR."
                        saveAsPermanentVendor && vendorName.trim().length < 2 ->
                            errorText = "Enter a Vendor Name to save as a Permanent Vendor."
                        else -> {
                            onSave(
                                ExpenseFormSubmission(
                                    title = title.trim(),
                                    category = category,
                                    amountPkr = amt,
                                    vendorId = selectedVendor?.id.orEmpty(),
                                    vendorName = vendorName.trim(),
                                    vendorPhone = vendorPhone.trim(),
                                    vendorAddress = vendorAddress.trim(),
                                    vendorBankDetails = vendorBankDetails.trim(),
                                    invoiceNumber = invoiceNumber.trim(),
                                    paymentMethod = paymentMethod,
                                    paymentDescription = paymentDescription.trim(),
                                    paymentReference = paymentReference.trim(),
                                    paymentStatus = paymentStatus,
                                    notes = notes.trim(),
                                    saveAsPermanentVendor = saveAsPermanentVendor,
                                    newVendorContactPerson = newVendorContact.trim(),
                                    newVendorBankName = newVendorBankName.trim(),
                                    newVendorAccountTitle = newVendorAccountTitle.trim(),
                                    newVendorAccountNumber = newVendorAccountNumber.trim(),
                                    newVendorIban = newVendorIban.trim(),
                                    newVendorMobileWallet = newVendorWallet.trim()
                                )
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                modifier = Modifier.testTag("confirm_save_expense_btn")
            ) {
                Text("Save Expense", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Dialog to settle a Credit/Partial vendor expense while confirming payment method,
 * payment description, and transaction reference.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettleVendorExpenseDialog(
    expense: ExpenseEntry,
    onDismiss: () -> Unit,
    onConfirmPaid: (VendorPaymentMethod, String, String) -> Unit
) {
    val initialMethod = remember(expense.id) {
        val current = VendorPaymentMethod.fromRaw(expense.paymentMethod)
        if (current == VendorPaymentMethod.CREDIT_ACCOUNT) VendorPaymentMethod.CASH else current
    }
    var paymentMethod by remember(expense.id) { mutableStateOf(initialMethod) }
    var paymentDescription by remember(expense.id) { mutableStateOf(expense.paymentDescription) }
    var paymentReference by remember(expense.id) { mutableStateOf(expense.paymentReference) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settle Vendor Bill · ${formatPkr(expense.amountPkr)}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${expense.title}${if (expense.vendorName.isNotBlank()) " · ${expense.vendorName}" else ""}",
                    style = MaterialTheme.typography.titleSmall,
                    color = SmokedAmber
                )
                if (expense.vendorBankDetails.isNotBlank()) {
                    Text(
                        text = "Bank / Wallet: ${expense.vendorBankDetails}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CorianderGreen
                    )
                }
                Text("Payment Method Used", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VendorPaymentMethod.entries.filter { it != VendorPaymentMethod.CREDIT_ACCOUNT }.forEach { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = { paymentMethod = pm },
                            label = { Text(pm.displayLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = paymentDescription,
                    onValueChange = { paymentDescription = it.take(240) },
                    label = { Text("Description of Payment") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = paymentReference,
                    onValueChange = { paymentReference = it.take(80) },
                    label = { Text("Txn ID / Cheque # (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPaid(paymentMethod, paymentDescription.trim(), paymentReference.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep),
                modifier = Modifier.testTag("confirm_settle_vendor_btn")
            ) {
                Text("Mark Paid", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Prominent top-of-dialog Dish Picture Attachment card for Add Dish / Edit Dish.
 * Uses Play-Policy-compliant Android Photo Picker (PickVisualMedia) + Camera Preview
 * with zero storage permissions.
 */
@Composable
fun DishPictureAttachmentCard(
    photoBase64: String,
    fallbackImageKey: String,
    onPhotoChanged: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasCustomPhoto = photoBase64.isNotBlank()
    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = StaffPhotoUtil.compressUriToHdBase64(context, uri)
            if (encoded != null) {
                onPhotoChanged(encoded)
            } else {
                onError("Could not process selected dish photo in HD. Please try another picture.")
            }
        }
    }

    val fullResCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            val encoded = StaffPhotoUtil.compressUriToHdBase64(context, uri)
            if (encoded != null) {
                onPhotoChanged(encoded)
            } else {
                onError("Could not save HD dish photo from camera.")
            }
        }
        pendingCameraUri = null
    }

    val fallbackCameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val encoded = StaffPhotoUtil.compressBitmapToHdBase64(bitmap)
            if (encoded != null) {
                onPhotoChanged(encoded)
            } else {
                onError("Could not capture dish photo from camera.")
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (hasCustomPhoto) CorianderGreen.copy(alpha = 0.75f) else SmokedAmber.copy(alpha = 0.75f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Attach HD Dish Picture",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (hasCustomPhoto) CorianderGreen else SmokedAmber,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(
                    label = if (hasCustomPhoto) "HD Photo Attached" else "HD · Tap to Attach",
                    color = if (hasCustomPhoto) CorianderGreen else SmokedAmber
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                DishPhotoImage(
                    fallbackImageKey = fallbackImageKey,
                    photoBase64 = photoBase64,
                    contentDescription = "Dish picture preview",
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dish_photo_gallery_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Gallery (HD)", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        val tempUri = StaffPhotoUtil.createTempCameraImageUri(context)
                        if (tempUri != null) {
                            pendingCameraUri = tempUri
                            fullResCameraLauncher.launch(tempUri)
                        } else {
                            fallbackCameraPreviewLauncher.launch(null)
                        }
                    },
                    border = BorderStroke(1.dp, SmokedAmber),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dish_photo_camera_btn")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Camera (HD)", color = SmokedAmber)
                }
            }

            if (hasCustomPhoto) {
                TextButton(
                    onClick = { onPhotoChanged("") },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("dish_photo_remove_btn")
                ) {
                    Text("Remove Attached Picture (Use Default Style)", color = CrimsonEmber, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
