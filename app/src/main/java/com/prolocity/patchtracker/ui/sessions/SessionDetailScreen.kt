package com.prolocity.patchtracker.ui.sessions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prolocity.patchtracker.BuildConfig
import com.prolocity.patchtracker.PatchTrackerApplication
import com.prolocity.patchtracker.data.PendingSync
import com.prolocity.patchtracker.data.Session
import com.prolocity.patchtracker.data.SyncClient
import com.prolocity.patchtracker.data.SyncPayload
import com.prolocity.patchtracker.data.SyncResult
import com.prolocity.patchtracker.data.buildSessionBackupData
import com.prolocity.patchtracker.data.buildSessionCsv
import com.prolocity.patchtracker.data.formatCents
import com.prolocity.patchtracker.data.summarizeSessionCost
import com.prolocity.patchtracker.data.writeSessionBackup
import com.prolocity.patchtracker.ui.PatchTrackerViewModel
import com.prolocity.patchtracker.ui.components.BrandTopAppBar
import com.prolocity.patchtracker.ui.components.ConfirmDialog
import com.prolocity.patchtracker.ui.components.SaveButton
import com.prolocity.patchtracker.ui.components.SessionFormDialog
import com.prolocity.patchtracker.ui.components.cleanUpOrphanedAwardPhotos
import com.prolocity.patchtracker.ui.components.formatted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    viewModel: PatchTrackerViewModel,
    sessionId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val settings = remember { (context.applicationContext as PatchTrackerApplication).settings }
    val patchAwards by viewModel.patchAwards.collectAsStateWithLifecycle()
    val currentSession by viewModel.currentSession.collectAsStateWithLifecycle()

    var session by remember { mutableStateOf<Session?>(null) }
    var pendingUpload by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCantDeleteCurrentDialog by remember { mutableStateOf(false) }
    var showMustFinalizeDialog by remember { mutableStateOf(false) }
    var showExportBlockedDialog by remember { mutableStateOf(false) }

    // Exporting carries this session's still-owed patches into the current session. That needs a
    // *different* current session to move them into — if this session is itself the current one (or
    // there's no current session), export is blocked until the user starts/sets the next session.
    val carryTarget = currentSession?.takeIf { it.id != sessionId }

    LaunchedEffect(sessionId) {
        session = viewModel.getSession(sessionId)
        pendingUpload = withContext(Dispatchers.IO) { PendingSync.has(context, sessionId) }
    }

    val sessionLines = remember(patchAwards, sessionId) {
        patchAwards.filter { it.sessionId == sessionId }
    }
    val awardCount = remember(sessionLines) { sessionLines.map { it.eventId }.distinct().size }
    val cost = remember(sessionLines) { summarizeSessionCost(sessionLines) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val current = session
        if (uri == null || current == null) return@rememberLauncherForActivityResult
        val target = carryTarget
        val wasFinalized = current.isFinalized
        coroutineScope.launch {
            val lines = viewModel.getSessionAwardLines(sessionId)
            val data = buildSessionBackupData(current, lines)
            context.contentResolver.openOutputStream(uri)?.use { writeSessionBackup(it, data) }
            // Backup holds the full record (owed + awarded); now clear the awarded ones and carry the
            // owed ones into the current session, then lock this session. Joining the launched Job
            // (rather than just firing it) matters here - the cleanup right after must see the DB
            // state as it is *after* finalize's deletes, not before.
            if (target != null) {
                viewModel.finalizeSessionCarryingOwed(sessionId, target.id).join()
            } else {
                viewModel.markSessionFinalized(sessionId).join()
            }
            session = current.copy(isFinalized = true)
            val referenced = viewModel.getAllAwardPhotoPaths()
            withContext(Dispatchers.IO) { cleanUpOrphanedAwardPhotos(context, referenced) }

            // Keep the league upload body for when the rep taps Sync now. It has to be built here:
            // finalizing has just deleted this session's awarded lines, so `lines` is the last
            // complete copy. Only the first finalize writes it — re-exporting an already-finalized
            // session would otherwise overwrite a pending upload with the few carried-over lines
            // that remain.
            if (!wasFinalized) {
                val syncId = viewModel.getOrCreateSyncId(sessionId)
                if (syncId != null) {
                    val payload = SyncPayload.build(
                        session = current,
                        lines = lines,
                        syncId = syncId,
                        appVersionName = BuildConfig.VERSION_NAME,
                        appVersionCode = BuildConfig.VERSION_CODE,
                        exportedAt = data.exportedAt
                    )
                    withContext(Dispatchers.IO) { PendingSync.save(context, sessionId, payload) }
                    pendingUpload = true
                }
            }
        }
    }

    // Costs the session's current lines. Only offered before finalizing: finalizing deletes the
    // awarded lines this report is built from, which is why every backup also carries report.csv.
    val reportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val current = session
        if (uri == null || current == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val lines = viewModel.getSessionAwardLines(sessionId)
            val csv = buildSessionCsv(buildSessionBackupData(current, lines))
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }
        }
    }

    Scaffold(
        topBar = {
            BrandTopAppBar(
                title = session?.name ?: "Session",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (session?.isFinalized != true) {
                        IconButton(onClick = { showRenameDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Rename")
                        }
                    }
                    IconButton(onClick = {
                        when {
                            session?.isCurrent == true -> showCantDeleteCurrentDialog = true
                            session?.isFinalized != true -> showMustFinalizeDialog = true
                            else -> showDeleteDialog = true
                        }
                    }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
            )
        }
    ) { innerPadding ->
        val current = session ?: return@Scaffold

        Column(
            modifier = Modifier.padding(innerPadding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Created ${current.createdDate.formatted()}", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (awardCount == 1) "1 patch award entry" else "$awardCount patch award entries",
                style = MaterialTheme.typography.bodyMedium
            )
            if (sessionLines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val issuedLabel = if (cost.issuedCount == 1) "1 patch" else "${cost.issuedCount} patches"
                    Text(
                        text = "Issued $issuedLabel · ${formatCents(cost.issuedCostCents)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (cost.unpricedIssuedCount > 0) {
                        Text(
                            text = if (cost.unpricedIssuedCount == 1) {
                                "1 issued patch has no price set and is left out of the total — set prices in Patch Types."
                            } else {
                                "${cost.unpricedIssuedCount} issued patches have no price set and are left out of the total — set prices in Patch Types."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (cost.owedCount > 0) {
                        Text(
                            text = if (cost.owedCount == 1) {
                                "1 patch still owed — not counted until it is handed over."
                            } else {
                                "${cost.owedCount} patches still owed — not counted until they are handed over."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (cost.raffleCount > 0) {
                        Text(
                            text = if (cost.raffleCount == 1) {
                                "1 raffle entry — no patch, no cost."
                            } else {
                                "${cost.raffleCount} raffle entries — no patch, no cost."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (current.isFinalized) {
                Text(
                    text = "Finalized — exported and locked from further changes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Its patch lines and cost totals are in the exported backup (report.csv).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!current.isCurrent && !current.isFinalized) {
                SaveButton(
                    label = "Set as Current",
                    enabled = true,
                    onClick = { viewModel.setCurrentSession(sessionId) }
                )
            }

            if (!current.isFinalized) {
                Text(
                    text = "Exporting locks this session. Patches still owed carry over to the current " +
                        "session; patches already awarded are cleared.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = {
                    if (current.isFinalized || carryTarget != null) {
                        exportLauncher.launch("PatchTracker_${current.name}_${LocalDate.now()}.zip")
                    } else {
                        showExportBlockedDialog = true
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Export Backup") }

            OutlinedButton(
                onClick = { reportLauncher.launch("PatchTracker_${current.name}_report.csv") },
                enabled = !current.isFinalized && sessionLines.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Export Cost Report (CSV)") }

            if (current.isFinalized) {
                val syncConfigured =
                    settings.syncEndpointUrl.isNotBlank() && settings.syncToken.isNotBlank()
                OutlinedButton(
                    onClick = {
                        coroutineScope.launch {
                            syncing = true
                            syncMessage = null
                            val payload = withContext(Dispatchers.IO) {
                                PendingSync.load(context, sessionId)
                            }
                            if (payload == null) {
                                syncMessage = "Nothing left to upload for this session."
                                syncing = false
                                return@launch
                            }
                            val result = SyncClient(settings.syncEndpointUrl)
                                .upload(payload, settings.syncToken)
                            syncMessage = when (result) {
                                is SyncResult.Uploaded -> {
                                    withContext(Dispatchers.IO) {
                                        PendingSync.clear(context, sessionId)
                                    }
                                    pendingUpload = false
                                    buildString {
                                        append(
                                            if (result.lineCount == 1) "Uploaded 1 patch line."
                                            else "Uploaded ${result.lineCount} patch lines."
                                        )
                                        if (result.unpriced.isNotEmpty()) {
                                            append(" No price set yet for: ")
                                            append(result.unpriced.joinToString(", "))
                                            append('.')
                                        }
                                    }
                                }
                                is SyncResult.Rejected ->
                                    "The league report rejected this upload (${result.error})."
                                is SyncResult.Unreachable ->
                                    "Couldn't reach the league report: ${result.message}"
                            }
                            syncing = false
                        }
                    },
                    enabled = pendingUpload && !syncing && syncConfigured,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            syncing -> "Uploading…"
                            pendingUpload -> "Sync now"
                            else -> "Nothing to sync"
                        }
                    )
                }
                Text(
                    text = when {
                        !syncConfigured ->
                            "Add the league's report URL and your token in Settings first."
                        pendingUpload ->
                            "Sends this session's patch lines to the league report. Safe to retry — " +
                                "a repeat replaces this session instead of adding a second copy."
                        // Also covers a session finalized before sync existed, which has no pending
                        // body — so this must not claim it was uploaded.
                        else -> "Nothing left to send for this session: it has already been uploaded, " +
                            "or it was finalized before reporting was set up."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                syncMessage?.let { message ->
                    Text(text = message, style = MaterialTheme.typography.bodyMedium)
                }
            }

            OutlinedButton(
                onClick = { showClearDialog = true },
                enabled = awardCount > 0,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Clear Patches for This Session") }
        }
    }

    if (showRenameDialog) {
        session?.let { current ->
            SessionFormDialog(
                title = "Rename Session",
                initialName = current.name,
                onSave = { name ->
                    if (name.isNotBlank()) {
                        viewModel.renameSession(current, name)
                        session = current.copy(name = name)
                    }
                    showRenameDialog = false
                },
                onDismiss = { showRenameDialog = false }
            )
        }
    }

    if (showClearDialog) {
        ConfirmDialog(
            title = "Clear this session's patches?",
            text = "This deletes every patch award entry in this session. Export a backup first if you want to keep a copy. This cannot be undone.",
            onConfirm = {
                viewModel.clearSessionAwards(sessionId)
                showClearDialog = false
            },
            onDismiss = { showClearDialog = false }
        )
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = "Delete session?",
            text = "This deletes the session and any remaining patch award entries in it. This cannot be undone.",
            onConfirm = {
                session?.let { viewModel.deleteSession(it) }
                PendingSync.clear(context, sessionId)
                pendingUpload = false
                showDeleteDialog = false
                onBack()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showExportBlockedDialog) {
        ConfirmDialog(
            title = "Start the next session first",
            text = "This is the current session, so there's nowhere to carry its still-owed patches. " +
                "Start a new session (or set another as current) first, then export this one.",
            confirmLabel = "OK",
            onConfirm = { showExportBlockedDialog = false },
            onDismiss = { showExportBlockedDialog = false }
        )
    }

    if (showMustFinalizeDialog) {
        ConfirmDialog(
            title = "Export this session first",
            text = "A session must be exported (finalizing it) before it can be deleted.",
            confirmLabel = "OK",
            onConfirm = { showMustFinalizeDialog = false },
            onDismiss = { showMustFinalizeDialog = false }
        )
    }

    if (showCantDeleteCurrentDialog) {
        ConfirmDialog(
            title = "Can't delete the current session",
            text = "Set a different session as current first, then delete this one.",
            confirmLabel = "OK",
            onConfirm = { showCantDeleteCurrentDialog = false },
            onDismiss = { showCantDeleteCurrentDialog = false }
        )
    }
}
