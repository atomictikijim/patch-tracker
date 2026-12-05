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
import com.prolocity.patchtracker.data.SessionSyncState
import com.prolocity.patchtracker.data.SyncClient
import com.prolocity.patchtracker.data.SyncGate
import com.prolocity.patchtracker.data.SyncGateState
import com.prolocity.patchtracker.data.SyncPayload
import com.prolocity.patchtracker.data.SyncResult
import com.prolocity.patchtracker.data.buildSessionBackupData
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
    var showDivisionWarning by remember { mutableStateOf(false) }
    var uploadedBefore by remember { mutableStateOf(false) }

    // Exporting carries this session's still-owed patches into the current session. That needs a
    // *different* current session to move them into — if this session is itself the current one (or
    // there's no current session), export is blocked until the user starts/sets the next session.
    val carryTarget = currentSession?.takeIf { it.id != sessionId }

    LaunchedEffect(sessionId) {
        session = viewModel.getSession(sessionId)
        pendingUpload = withContext(Dispatchers.IO) { PendingSync.has(context, sessionId) }
        uploadedBefore = withContext(Dispatchers.IO) {
            SessionSyncState.hasUploaded(context, sessionId)
        }
    }

    val sessionLines = remember(patchAwards, sessionId) {
        patchAwards.filter { it.sessionId == sessionId }
    }
    val awardCount = remember(sessionLines) { sessionLines.map { it.eventId }.distinct().size }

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
                        // Captured now, with the rest of the body: this is who the rep says they are,
                        // and the sheet labels their tab from it.
                        reporterName = settings.syncReporterName,
                        reporterPlayerNumber = settings.syncReporterPlayerNumber,
                        reporterDivisions = settings.syncReporterDivisions,
                        exportedAt = data.exportedAt
                    )
                    withContext(Dispatchers.IO) { PendingSync.save(context, sessionId, payload) }
                    pendingUpload = true
                }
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
            if (current.isFinalized) {
                Text(
                    text = "Finalized — exported and locked from further changes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Its patch lines are in the exported backup (session.json).",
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
                    when {
                        // Exporting an unfinalized session needs somewhere for its owed patches to go.
                        !current.isFinalized && carryTarget == null -> showExportBlockedDialog = true
                        // A warning, never a gate: the backup is the rep's, even with a blank division.
                        SyncPayload.undivisionedAwards(sessionLines).isEmpty() ->
                            exportLauncher.launch("PatchTracker_${current.name}_${LocalDate.now()}.zip")
                        else -> showDivisionWarning = true
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Export Backup") }

            // The League Report section shows for an open session too: the rep sends the awards
            // logged so far without exporting, and a final export still sends the final copy after.
            val syncConfigured =
                settings.syncEndpointUrl.isNotBlank() && settings.syncToken.isNotBlank()
            // Checked here, not left to the server: a bad name, number or division rejects the
            // whole upload, so the rep should hear about it before pressing Sync.
            val playerNumberProblem =
                SyncPayload.playerNumberProblem(settings.syncReporterPlayerNumber)
            val reporterNameProblem = SyncPayload.reporterNameProblem(settings.syncReporterName)
            val divisionsProblem =
                SyncPayload.divisionsProblem(settings.syncReporterDivisions)
            val syncGate = SyncGate.of(
                finalized = current.isFinalized,
                lineCount = sessionLines.size,
                uploadedBefore = uploadedBefore,
                anyUnsynced = sessionLines.any { it.syncedAt == null },
                hasPendingUpload = pendingUpload
            )
            if (syncGate != SyncGateState.HIDDEN) {
                OutlinedButton(
                    onClick = {
                        coroutineScope.launch {
                            syncing = true
                            syncMessage = null
                            val endpoint = settings.syncEndpointUrl
                            if (!current.isFinalized) {
                                // Built from the live awards at the tap: nothing has been deleted,
                                // so a retry rebuilds and a later tap includes what was added.
                                val syncId = viewModel.getOrCreateSyncId(sessionId)
                                val lines = viewModel.getSessionAwardLines(sessionId)
                                if (syncId == null) {
                                    syncMessage = "This session could not be prepared for upload."
                                    syncing = false
                                    return@launch
                                }
                                // A session the sheet has already seen must send even when every
                                // patch was removed: that empty body is how its rows are cleared.
                                if (!SyncGate.maySendOpenBody(lines.size, uploadedBefore)) {
                                    syncMessage = "Nothing to upload for this session yet."
                                    syncing = false
                                    return@launch
                                }
                                val payload = SyncPayload.build(
                                    session = current,
                                    lines = lines,
                                    syncId = syncId,
                                    appVersionName = BuildConfig.VERSION_NAME,
                                    appVersionCode = BuildConfig.VERSION_CODE,
                                    reporterName = settings.syncReporterName,
                                    reporterPlayerNumber = settings.syncReporterPlayerNumber,
                                    reporterDivisions = settings.syncReporterDivisions
                                )
                                syncMessage = when (
                                    val result = SyncClient(endpoint)
                                        .upload(payload, settings.syncToken)
                                ) {
                                    is SyncResult.Uploaded -> {
                                        // Only now does this session count as synced, so a failed
                                        // first attempt can never clear rows the sheet never held.
                                        withContext(Dispatchers.IO) {
                                            SessionSyncState.markUploaded(context, sessionId)
                                        }
                                        // The lines this body carried now count as sent, so a
                                        // repeat tap with nothing edited sends nothing. Only those
                                        // lines are marked — an award added while the request was
                                        // in flight was never sent.
                                        viewModel.markLinesSynced(lines.map { it.lineId })
                                        uploadedBefore = true
                                        buildString {
                                            append(
                                                if (result.lineCount == 1) "Uploaded 1 patch line so far."
                                                else "Uploaded ${result.lineCount} patch lines so far."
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
                            } else {
                                val payload = withContext(Dispatchers.IO) {
                                    PendingSync.load(context, sessionId)
                                }
                                if (payload == null) {
                                    syncMessage = "Nothing left to upload for this session."
                                    syncing = false
                                    return@launch
                                }
                                syncMessage = when (
                                    val result = SyncClient(endpoint)
                                        .upload(payload, settings.syncToken)
                                ) {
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
                            }
                            syncing = false
                        }
                    },
                    enabled = syncGate == SyncGateState.READY && !syncing && syncConfigured &&
                        reporterNameProblem == null && playerNumberProblem == null &&
                        divisionsProblem == null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            syncing -> "Uploading…"
                            syncGate == SyncGateState.READY -> "Sync now"
                            else -> "Nothing to sync"
                        }
                    )
                }
                Text(
                    text = when {
                        !syncConfigured ->
                            "Add the league's report URL and your token in Settings first."
                        !current.isFinalized ->
                            "Sends this session's patch lines as they stand now. Syncing doesn't " +
                                "finalize anything — exporting still locks the session and sends " +
                                "the final copy. Safe to retry: a repeat replaces this session's " +
                                "rows instead of adding a second copy."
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
                val reporterName = settings.syncReporterName
                val reporterNumber = settings.syncReporterPlayerNumber
                val reporterDivisions = settings.syncReporterDivisions
                if (reporterName.isNotBlank() || reporterNumber.isNotBlank() || reporterDivisions.isNotEmpty()) {
                    // Same label the sheet's tab gets: "Dana (#12345) · 012".
                    val nameLabel = (reporterName +
                        if (reporterNumber.isNotBlank()) " (#$reporterNumber)" else "").trim()
                    Text(
                        text = "Reporting as " +
                            listOf(nameLabel, reporterDivisions.joinToString(", "))
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                listOfNotNull(reporterNameProblem, playerNumberProblem, divisionsProblem)
                    .forEach { problem ->
                    Text(
                        text = problem,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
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
                SessionSyncState.clear(context, sessionId)
                pendingUpload = false
                showDeleteDialog = false
                onBack()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showDivisionWarning) {
        ConfirmDialog(
            title = "Export this session?",
            text = buildString {
                val missing = SyncPayload.undivisionedAwards(sessionLines)
                append(
                    if (missing.size == 1) "1 award has no division"
                    else "${missing.size} awards have no division"
                )
                append(". Exporting finalizes and locks this session, so this is the last chance to add one.\n\n")
                missing.forEach { append("• ").append(it).append('\n') }
            },
            confirmLabel = "Export anyway",
            onConfirm = {
                showDivisionWarning = false
                session?.let { current ->
                    exportLauncher.launch("PatchTracker_${current.name}_${LocalDate.now()}.zip")
                }
            },
            onDismiss = { showDivisionWarning = false }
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
