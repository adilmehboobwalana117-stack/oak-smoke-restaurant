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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.content.ContextCompat
import com.example.data.SavedThermalPrinter
import com.example.services.BluetoothThermalPrinterService
import com.example.services.PairedBluetoothPrinter
import kotlinx.coroutines.launch

/**
 * Reusable Offline Bluetooth ESC/POS Thermal Printer Setup Dialog.
 * Works with zero internet connection: lists Android paired Bluetooth 58mm/80mm thermal printers,
 * saves selection + auto-print KOT preference into OfflinePosVault, and runs offline Test Print.
 */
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
    var paperWidthMm by remember { mutableIntStateOf(currentPrinter?.paperWidthMm ?: 58) }
    var autoPrintKot by remember { mutableStateOf(currentPrinter?.autoPrintKot ?: false) }
    var isTesting by remember { mutableStateOf(false) }

    fun refreshPairedList() {
        BluetoothThermalPrinterService.listPairedPrinters(context)
            .onSuccess { list ->
                pairedDevices = list
                statusError = if (list.isEmpty()) {
                    "No paired Bluetooth devices found. Pair your 58mm/80mm thermal printer in Android Bluetooth Settings first."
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
        else statusError = "Bluetooth permission denied. Allow Nearby Devices permission to connect your thermal printer."
    }

    LaunchedEffect(hasBtPermission) {
        if (hasBtPermission) refreshPairedList()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Bluetooth,
                contentDescription = "Bluetooth Thermal Printer",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Offline Thermal Printer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                    "Works 100% OFFLINE (no internet needed). Select a paired 58mm or 80mm ESC/POS Bluetooth receipt printer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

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

                // Paper width selector
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Paper:", style = MaterialTheme.typography.labelLarge)
                    FilterChip(
                        selected = paperWidthMm == 58,
                        onClick = { paperWidthMm = 58 },
                        label = { Text("58mm (32 col)") },
                        modifier = Modifier.testTag("bt_paper_58_chip")
                    )
                    FilterChip(
                        selected = paperWidthMm == 80,
                        onClick = { paperWidthMm = 80 },
                        label = { Text("80mm (48 col)") },
                        modifier = Modifier.testTag("bt_paper_80_chip")
                    )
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
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (pairedDevices.isNotEmpty()) {
                    Text("Paired Bluetooth Devices:", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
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
                                paperWidthMm = paperWidthMm,
                                autoPrintKot = autoPrintKot
                            )
                            isTesting = true
                            scope.launch {
                                BluetoothThermalPrinterService.printTestSlip(context, candidate)
                                    .onSuccess { onMessage("Test slip sent to ${candidate.name}!") }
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
                        Text(if (isTesting) "Printing Test Slip..." else "Print Offline Test Slip")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedAddress.isNotBlank()) {
                        val saved = SavedThermalPrinter(
                            name = selectedName.ifBlank { "Bluetooth Thermal Printer" },
                            address = selectedAddress,
                            paperWidthMm = paperWidthMm,
                            autoPrintKot = autoPrintKot
                        )
                        onSavePrinter(saved)
                        onMessage("Saved Bluetooth printer: ${saved.name} (${saved.paperWidthMm}mm)")
                    } else {
                        onSavePrinter(null)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("bt_printer_save_btn")
            ) {
                Text("Save Printer")
            }
        },
        dismissButton = {
            Row {
                if (currentPrinter != null) {
                    TextButton(
                        onClick = {
                            onSavePrinter(null)
                            onMessage("Cleared saved Bluetooth printer.")
                            onDismiss()
                        }
                    ) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
