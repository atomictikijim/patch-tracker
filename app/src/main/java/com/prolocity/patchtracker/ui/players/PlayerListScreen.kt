package com.prolocity.patchtracker.ui.players

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prolocity.patchtracker.data.ImportSummary
import com.prolocity.patchtracker.ui.PatchTrackerViewModel
import com.prolocity.patchtracker.ui.components.AboutAction
import com.prolocity.patchtracker.ui.components.BrandTopAppBar
import com.prolocity.patchtracker.ui.components.ConfirmDialog
import com.prolocity.patchtracker.ui.components.CsvImportResultDialog
import com.prolocity.patchtracker.ui.components.HelpAction
import com.prolocity.patchtracker.ui.components.InitialsAvatar
import com.prolocity.patchtracker.ui.components.CSV_MIME_TYPES
import com.prolocity.patchtracker.ui.components.cleanUpOrphanedAwardPhotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerListScreen(
    viewModel: PatchTrackerViewModel,
    onAddClick: () -> Unit,
    onEditClick: (Long) -> Unit
) {
    val players by viewModel.players.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var importResult by remember { mutableStateOf<ImportSummary?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
            if (text != null) viewModel.importPlayersCsv(text) { importResult = it }
        }
    }

    Scaffold(
        topBar = {
            BrandTopAppBar(
                title = "Players",
                actions = {
                    // The end-of-season reset. Only offered while there is something to clear.
                    if (players.isNotEmpty()) {
                        IconButton(onClick = { showClearAllDialog = true }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Delete all players",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = { importLauncher.launch(CSV_MIME_TYPES) }) {
                        Icon(Icons.Filled.UploadFile, contentDescription = "Import players from CSV")
                    }
                    HelpAction("Players")
                    AboutAction()
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClick) {
                Icon(Icons.Filled.Add, contentDescription = "Add player")
            }
        }
    ) { innerPadding ->
        if (players.isEmpty()) {
            Box(
                modifier = Modifier.padding(innerPadding).fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No players yet. Tap + to add your roster.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(innerPadding).fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(players, key = { it.id }) { player ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditClick(player.id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InitialsAvatar(name = player.name)
                        Text(
                            player.name,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "#${player.playerNumber}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    if (showClearAllDialog) {
        ConfirmDialog(
            title = "Delete all players?",
            text = if (players.size == 1) {
                "This deletes the player and every patch record for that player. " +
                    "Patch types and sessions stay. This cannot be undone."
            } else {
                "This deletes all ${players.size} players and every patch record for them. " +
                    "Teams lose those players. Patch types and sessions stay. This cannot be undone."
            },
            onConfirm = {
                showClearAllDialog = false
                // Wait for the delete, then remove the award photos it leaves behind: every award is
                // gone, so every photo file is now unreferenced. The DB work is on the main scope, so
                // the join keeps the scan from reading paths the clear has not removed yet.
                coroutineScope.launch {
                    viewModel.clearAllPlayers().join()
                    val referenced = viewModel.getAllAwardPhotoPaths()
                    withContext(Dispatchers.IO) { cleanUpOrphanedAwardPhotos(context, referenced) }
                }
            },
            onDismiss = { showClearAllDialog = false }
        )
    }

    importResult?.let { summary ->
        CsvImportResultDialog(
            title = "Player Import",
            noun = "player",
            summary = summary,
            onDismiss = { importResult = null }
        )
    }
}
