package com.prolocity.patchtracker.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.prolocity.patchtracker.data.formatCents
import com.prolocity.patchtracker.data.isValidPriceText
import com.prolocity.patchtracker.data.parsePriceCents
import java.io.File

@Composable
fun PatchTypeFormDialog(
    title: String,
    initialName: String = "",
    initialImagePath: String? = null,
    initialUnitCostCents: Int? = null,
    // A seeded (built-in APA) patch keeps its name: the catalog refills itself by name on every
    // launch, so a rename would make the original name insert as a duplicate. Its price and photo
    // stay editable.
    isNameLocked: Boolean = false,
    onSave: (name: String, imagePath: String?, unitCostCents: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var imagePath by remember { mutableStateOf(initialImagePath) }
    // Edited as dollars and cents text, kept as integer cents from the moment it is saved.
    var priceText by remember {
        mutableStateOf(initialUnitCostCents?.let { formatCents(it).removePrefix("$") } ?: "")
    }
    var pendingPath by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) imagePath = pendingPath
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Patch name") },
                    singleLine = true,
                    enabled = !isNameLocked,
                    supportingText = if (isNameLocked) {
                        { Text("Standard APA patches keep their names - renaming one would duplicate it.") }
                    } else null
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Price per patch") },
                    placeholder = { Text("5.00") },
                    leadingIcon = { Text("$") },
                    singleLine = true,
                    isError = !isValidPriceText(priceText),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = {
                        Text(
                            if (isValidPriceText(priceText)) "Optional - blank means no price set yet."
                            else "Enter an amount like 5.00."
                        )
                    }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val currentPath = imagePath
                    if (!currentPath.isNullOrBlank()) {
                        AsyncImage(
                            model = File(currentPath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        )
                    } else {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier.size(56.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                        }
                    }
                    Column {
                        TextButton(onClick = {
                            val file = createPatchTypePhotoFile(context)
                            pendingPath = file.absolutePath
                            cameraLauncher.launch(patchPhotoUriFor(context, file))
                        }) { Text(if (imagePath == null) "Take Photo" else "Retake Photo") }
                        if (imagePath != null) {
                            TextButton(onClick = { imagePath = null }) { Text("Remove Photo") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        if (isNameLocked) initialName else name.trim(),
                        imagePath,
                        parsePriceCents(priceText)
                    )
                },
                enabled = name.isNotBlank() && isValidPriceText(priceText)
            ) { Text("Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
