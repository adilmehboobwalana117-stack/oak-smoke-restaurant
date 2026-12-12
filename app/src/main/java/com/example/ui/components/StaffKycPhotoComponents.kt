package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.StaffMember
import com.example.services.StaffPhotoUtil
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.SmokedAmber

@Composable
fun StaffPhotoAvatar(
    fullName: String,
    photoBase64: String,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier
) {
    val bmp = remember(photoBase64) { StaffPhotoUtil.decodeBase64ToImageBitmap(photoBase64) }
    val initials = remember(fullName) {
        fullName.trim().split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "OS" }
    }
    Surface(
        shape = CircleShape,
        color = SmokedAmber.copy(alpha = 0.16f),
        border = BorderStroke(1.5.dp, if (bmp != null) CorianderGreen else SmokedAmber.copy(alpha = 0.6f)),
        modifier = modifier.size(size)
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "$fullName photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = SmokedAmber
                )
            }
        }
    }
}

/**
 * Play-Policy-compliant photo selector using Android Photo Picker (PickVisualMedia)
 * and Camera Preview (TakePicturePreview) — zero storage permissions required.
 */
@Composable
fun StaffPhotoUploadTile(
    title: String,
    required: Boolean,
    photoBase64: String,
    onPhotoChanged: (String) -> Unit,
    onError: (String) -> Unit,
    testTagPrefix: String,
    highDefinition: Boolean = false
) {
    val context = LocalContext.current
    val previewBmp = remember(photoBase64) { StaffPhotoUtil.decodeBase64ToImageBitmap(photoBase64) }
    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = if (highDefinition) {
                StaffPhotoUtil.compressUriToHdBase64(context, uri)
            } else {
                StaffPhotoUtil.compressUriToBase64(context, uri)
            }
            if (encoded != null) {
                onPhotoChanged(encoded)
            } else {
                onError("Could not process selected photo. Try another image.")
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
                onError("Could not compress HD camera photo.")
            }
        }
        pendingCameraUri = null
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val encoded = if (highDefinition) {
                StaffPhotoUtil.compressBitmapToHdBase64(bitmap)
            } else {
                StaffPhotoUtil.compressBitmapToBase64(bitmap)
            }
            if (encoded != null) {
                onPhotoChanged(encoded)
            } else {
                onError("Could not compress camera photo.")
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                previewBmp != null -> CorianderGreen.copy(alpha = 0.7f)
                required -> SmokedAmber.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.outline
            }
        ),
        modifier = Modifier.fillMaxWidth()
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
                    text = if (required) "$title *" else "$title (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (previewBmp != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Uploaded",
                            tint = CorianderGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Uploaded", style = MaterialTheme.typography.labelSmall, color = CorianderGreen)
                    }
                } else if (required) {
                    Text("Required", style = MaterialTheme.typography.labelSmall, color = CrimsonEmber)
                }
            }

            if (previewBmp != null) {
                Image(
                    bitmap = previewBmp,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_gallery_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Gallery")
                }
                OutlinedButton(
                    onClick = {
                        if (highDefinition) {
                            val tempUri = StaffPhotoUtil.createTempCameraImageUri(context)
                            if (tempUri != null) {
                                pendingCameraUri = tempUri
                                fullResCameraLauncher.launch(tempUri)
                            } else {
                                cameraLauncher.launch(null)
                            }
                        } else {
                            cameraLauncher.launch(null)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_camera_btn")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (highDefinition) "Camera (HD)" else "Camera")
                }
            }
        }
    }
}

@Composable
fun StaffIdCardViewerDialog(
    staff: StaffMember,
    onDismiss: () -> Unit
) {
    val profileBmp = remember(staff.profilePhotoBase64) { StaffPhotoUtil.decodeBase64ToImageBitmap(staff.profilePhotoBase64) }
    val frontBmp = remember(staff.cnicFrontPhotoBase64) { StaffPhotoUtil.decodeBase64ToImageBitmap(staff.cnicFrontPhotoBase64) }
    val backBmp = remember(staff.cnicBackPhotoBase64) { StaffPhotoUtil.decodeBase64ToImageBitmap(staff.cnicBackPhotoBase64) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Badge, contentDescription = null, tint = SmokedAmber)
                Text("${staff.fullName} · ID & CNIC")
            }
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
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Staff ID: ${staff.staffId} (${staff.roleTier})", fontWeight = FontWeight.Bold)
                        Text(
                            text = "CNIC Number: ${staff.cnicNumber.ifBlank { "Not added yet" }}",
                            color = if (staff.cnicNumber.isNotBlank()) CorianderGreen else CrimsonEmber,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (staff.phone.isNotBlank()) {
                            Text("Phone: ${staff.phone}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Text("Staff Profile Photo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                if (profileBmp != null) {
                    Image(
                        bitmap = profileBmp,
                        contentDescription = "Staff Profile Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Text("No profile photo uploaded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Text("CNIC Front Photo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                if (frontBmp != null) {
                    Image(
                        bitmap = frontBmp,
                        contentDescription = "CNIC Front Photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else {
                    Text("No CNIC front photo uploaded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (backBmp != null) {
                    Text("CNIC Back Photo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Image(
                        bitmap = backBmp,
                        contentDescription = "CNIC Back Photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = SmokedAmber) }
        }
    )
}
