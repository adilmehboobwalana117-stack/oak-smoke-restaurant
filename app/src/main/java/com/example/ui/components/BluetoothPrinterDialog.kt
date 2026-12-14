package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.core.content.ContextCompat
import com.example.data.OfflinePosVault
import com.example.data.PrinterPaperSize
import com.example.data.SavedThermalPrinter
import com.example.services.BluetoothThermalPrinterService
import com.example.services.PairedBluetoothPrinter
import kotlinx.coroutines.launch

/**
 * Reusable Printer & Paper Size Setup Dialog.
 * Works 100% OFFLINE:
 * - Lets users choose paper size (58mm, 76mm, 80mm thermal rolls, A5, or A4) for ALL prints
 *   (Bluetooth thermal, Wi-Fi/USB System Print, KOTs, Customer Bills, and Daily Reports).
 * - Lists paired Bluetooth ESC/POS thermal printers, saves auto-print KOT preference, and runs offline Test Print.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BluetoothPrinterDialog(
    currentPrinter: SavedThermalPrinter?,
    onSavePrinter: (SavedThermalPrinter?) -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasBtPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    var pairedDevices by remember { mutableStateOf<List<PairedBluetoothPrinter>>(emptyList()) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var selectedAddress by remember { mutableStateOf(currentPrinter?.address.orEmpty()) }
    var selectedName by remember { mutableStateOf(currentPrinter?.name.orEmpty()) }
    var selectedPaperSize by remember {
        mutableStateOf(OfflinePosVault.loadPrinterPaperSize(context))
    }
    var autoPrintKot by remember { mutableStateOf(currentPrinter?.autoPrintKot ?: false) }
    var isTesting by remember { mutableStateOf(false) }

    fun refreshPairedList() {
        BluetoothThermalPrinterService.listPairedPrinters(context)
            .onSuccess { list ->
                pairedDevices = list
                statusError = if (list.isEmpty()) {
                    "No paired Bluetooth printers found. You can still save your Paper Size below for Wi-Fi, USB & PDF printing."
                } else null
            }
            .onFailure { err ->
                statusError = err.message ?: "Unable to access Bluetooth devices."
            }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBtPermission = granted
        if (granted) refreshPairedList()
        else statusError = "Bluetooth permission denied. Allow Nearby Devices permission to connect a Bluetooth printer (Paper Size still works for Wi-Fi/USB/PDF)."
    }

    LaunchedEffect(hasBtPermission) {
        if (hasBtPermission) refreshPairedList()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Print,
                contentDescription = "Printer and Paper Size Setup",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Printer & Paper Size",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        if (hasBtPermission) refreshPairedList()
                        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    },
                    modifier = Modifier.testTag("bt_printer_refresh_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh paired Bluetooth printers")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Choose your printer paper size (applies to KOT, Bills, Reports, Wi-Fi/USB & Bluetooth thermal printers).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Paper size selector (58mm, 76mm, 80mm, A5, A4)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Printer Paper Size",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrinterPaperSize.entries.forEach { size ->
                            val isChosen = selectedPaperSize == size
                            FilterChip(
                                selected = isChosen,
                                onClick = { selectedPaperSize = size },
                                label = {
                                    Text(
                                        size.shortLabel,
                                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("bt_paper_${size.shortLabel.lowercase()}_chip")
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text(
                                "${selectedPaperSize.displayLabel} · ${selectedPaperSize.subtitle}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                if (selectedPaperSize.isThermalRoll) {
                                    "Formats receipts & KOTs for ${selectedPaperSize.widthMm}mm thermal roll (${selectedPaperSize.escPosCols} chars/line)."
                                } else {
                                    "Formats KOTs, Customer Bills & Reports as full ${selectedPaperSize.displayLabel} sheets (Bluetooth fallback: ${selectedPaperSize.thermalWidthMm}mm)."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (!hasBtPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Button(
                        onClick = { permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bt_request_perm_btn")
                    ) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Allow Bluetooth Printer Access")
                    }
                }

                // Auto-print KOT toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Print KOT on Send", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Automatically prints kitchen ticket on Bluetooth printer when staff sends an order.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoPrintKot,
                        onCheckedChange = { autoPrintKot = it },
                        modifier = Modifier.testTag("bt_auto_kot_switch")
                    )
                }

                statusError?.let { err ->
                    Text(
                        err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (pairedDevices.isNotEmpty()) {
                    Text("Paired Bluetooth Thermal Printers:", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(pairedDevices, key = { it.address }) { dev ->
                            val isSelected = dev.address.equals(selectedAddress, ignoreCase = true)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedAddress = dev.address
                                        selectedName = dev.name
                                    }
                                    .testTag("bt_device_${dev.address}"),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                                border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            dev.address,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = "Selected printer",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (selectedAddress.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val candidate = SavedThermalPrinter(
                                name = selectedName.ifBlank { "Thermal Printer" },
                                address = selectedAddress,
                                paperWidthMm = selectedPaperSize.thermalWidthMm,
                                autoPrintKot = autoPrintKot
                            )
                            isTesting = true
                            scope.launch {
                                BluetoothThermalPrinterService.printTestSlip(context, candidate)
                                    .onSuccess { onMessage("Test slip sent to ${candidate.name} (${candidate.paperWidthMm}mm)!") }
                                    .onFailure { e -> onMessage(e.message ?: "Bluetooth test print failed.") }
                                isTesting = false
                            }
                        },
                        enabled = !isTesting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bt_test_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isTesting) "Printing Test Slip..." else "Print Offline Test Slip (${selectedPaperSize.thermalWidthMm}mm)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    OfflinePosVault.savePrinterPaperSize(context, selectedPaperSize)
                    if (selectedAddress.isNotBlank()) {
                        val saved = SavedThermalPrinter(
                            name = selectedName.ifBlank { "Bluetooth Thermal Printer" },
                            address = selectedAddress,
                            paperWidthMm = selectedPaperSize.thermalWidthMm,
                            autoPrintKot = autoPrintKot
                        )
                        onSavePrinter(saved)
                        onMessage("Saved ${selectedPaperSize.displayLabel} & printer: ${saved.name}")
                    } else {
                        onSavePrinter(null)
                        onMessage("Saved printer paper size: ${selectedPaperSize.displayLabel}")
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("bt_printer_save_btn")
            ) {
                Text("Save Settings")
            }
        },
        dismissButton = {
            Row {
                if (currentPrinter != null) {
                    TextButton(
                        onClick = {
                            onSavePrinter(null)
                            onMessage("Cleared saved Bluetooth printer (kept ${selectedPaperSize.displayLabel} size).")
                            onDismiss()
                        }
                    ) { Text("Clear BT") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
