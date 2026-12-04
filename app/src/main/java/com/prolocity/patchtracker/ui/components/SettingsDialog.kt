package com.prolocity.patchtracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.prolocity.patchtracker.PatchTrackerApplication
import com.prolocity.patchtracker.data.PullResult
import com.prolocity.patchtracker.data.RestorePlan
import com.prolocity.patchtracker.data.RestoredIdentity
import com.prolocity.patchtracker.data.SyncClient
import com.prolocity.patchtracker.data.SyncPayload
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// A top-bar Settings button, following the AboutAction/HelpAction convention. Scoped to the
// Patches screen only (not every screen, unlike Help/About) since this setting is specifically
// about patch-award-photo storage, not global app configuration.
@Composable
fun SettingsAction() {
    var show by remember { mutableStateOf(false) }
    IconButton(onClick = { show = true }) {
        Icon(Icons.Filled.Settings, contentDescription = "Settings")
    }
    if (show) {
        SettingsDialog(onDismiss = { show = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as PatchTrackerApplication }
    val settings = remember { app.settings }
    val scope = rememberCoroutineScope()
    val sdCardDir = remember { availableSdCardDir(context) }
    var restoring by remember { mutableStateOf(false) }
    var restoreMessage by remember { mutableStateOf<String?>(null) }
    var useSdCard by remember { mutableStateOf(settings.useSdCardForAwardPhotos) }
    var syncEndpoint by remember { mutableStateOf(settings.syncEndpointUrl) }
    var syncToken by remember { mutableStateOf(settings.syncToken) }
    var syncReporterName by remember { mutableStateOf(settings.syncReporterName) }
    var syncReporterPlayerNumber by remember { mutableStateOf(settings.syncReporterPlayerNumber) }
    var syncReporterDivisions by remember {
        mutableStateOf(settings.syncReporterDivisions.joinToString(", "))
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Scaffold(
                topBar = {
                    BrandTopAppBar(
                        title = "Settings",
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "Close settings")
                            }
                        }
                    )
                }
            ) { padding ->
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = "Patch Award Photos", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Store new award photos on SD card")
                            Text(
                                text = if (sdCardDir != null) {
                                    val freeGb = sdCardDir.usableSpace / (1024.0 * 1024.0 * 1024.0)
                                    "SD card detected — %.1f GB free".format(freeGb)
                                } else {
                                    "No SD card detected on this device"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useSdCard,
                            enabled = sdCardDir != null,
                            onCheckedChange = { checked ->
                                useSdCard = checked
                                settings.useSdCardForAwardPhotos = checked
                            }
                        )
                    }
                    Text(
                        text = "Existing photos are not moved when this changes — only new photos taken " +
                            "or edited after toggling this go to the new location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "League Reporting",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    OutlinedTextField(
                        value = syncEndpoint,
                        onValueChange = {
                            syncEndpoint = it
                            settings.syncEndpointUrl = it
                        },
                        label = { Text("Report URL") },
                        placeholder = { Text("https://script.google.com/macros/s/…/exec") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = syncToken,
                        onValueChange = {
                            syncToken = it
                            settings.syncToken = it
                        },
                        label = { Text("This device's token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Both come from the league owner. The token identifies this phone to the " +
                            "league report — one per rep, never a shared one. Leave these blank to keep " +
                            "everything on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = syncReporterPlayerNumber,
                        onValueChange = { entered ->
                            val digits = entered.filter(Char::isDigit).take(5)
                            syncReporterPlayerNumber = digits
                            settings.syncReporterPlayerNumber = digits
                        },
                        label = { Text("Your player number") },
                        placeholder = { Text("12345") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = syncReporterName,
                        onValueChange = {
                            syncReporterName = it
                            settings.syncReporterName = it
                        },
                        label = { Text("Your name on the report") },
                        placeholder = { Text("Dana") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = syncReporterDivisions,
                        onValueChange = { entered ->
                            val cleaned = entered.filter { it.isDigit() || it == ',' || it == ' ' }.take(60)
                            syncReporterDivisions = cleaned
                            settings.syncReporterDivisions = cleaned
                                .split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        },
                        label = { Text("Your divisions") },
                        placeholder = { Text("012, 034") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Your player number, name and divisions tell the league report which " +
                            "rep this phone is reporting for, so your patches land on your own tab " +
                            "(like \"Dana (#12345) · 012, 034\"). Reps are players too, so that " +
                            "5-digit number is the one identity the league can rely on. List up to 10 " +
                            "divisions, separated by commas; if you list exactly one it fills in awards " +
                            "logged without one, and with several an award logged without a division " +
                            "stays division-less rather than being guessed. Leave the name blank to use " +
                            "the one the league owner set for your token.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                restoring = true
                                restoreMessage = null
                                val outcome = restore(app)
                                outcome.identity?.let { identity ->
                                    if (identity.name.isNotBlank() && syncReporterName.isBlank()) {
                                        syncReporterName = identity.name
                                        settings.syncReporterName = identity.name
                                    }
                                    if (identity.playerNumber.isNotBlank() &&
                                        syncReporterPlayerNumber.isBlank()
                                    ) {
                                        syncReporterPlayerNumber = identity.playerNumber
                                        settings.syncReporterPlayerNumber = identity.playerNumber
                                    }
                                    if (identity.divisions.isNotEmpty() &&
                                        settings.syncReporterDivisions.isEmpty() &&
                                        SyncPayload.divisionsProblem(identity.divisions) == null
                                    ) {
                                        val joined = identity.divisions.joinToString(", ")
                                        syncReporterDivisions = joined
                                        settings.syncReporterDivisions = identity.divisions
                                    }
                                }
                                restoreMessage = outcome.message
                                restoring = false
                            }
                        },
                        enabled = !restoring &&
                            settings.syncEndpointUrl.isNotBlank() && settings.syncToken.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (restoring) "Restoring…" else "Restore from the league report"
                        )
                    }
                    restoreMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/** What a restore did: the message to show, and the identity to fill into blank fields. */
private data class RestoreOutcome(
    val message: String,
    val identity: RestoredIdentity? = null
)

// Pulls and rebuilds what the sheet holds for this phone's token. Only what was last uploaded
// can come back, and only into blank identity fields — the rep's typing always wins.
private suspend fun restore(app: PatchTrackerApplication): RestoreOutcome {
    val settings = app.settings
    return when (val pull = SyncClient(settings.syncEndpointUrl).pull(settings.syncToken)) {
        is PullResult.ReportTooOld -> RestoreOutcome(
            "The league report is older than this app — ask the owner to update the deployment."
        )
        is PullResult.Rejected -> when (pull.error) {
            "unknown_token" -> RestoreOutcome(
                "The league report didn't recognize this phone's token. " +
                    "A replacement phone needs the owner to run reissueRepToken for you."
            )
            else -> RestoreOutcome(
                "The league report rejected this: ${pull.error}" +
                    (pull.detail?.let { " — $it" } ?: "")
            )
        }
        is PullResult.Unreachable -> RestoreOutcome(
            "Couldn't reach the league report: ${pull.message}"
        )
        is PullResult.Ok -> {
            val existing = app.repository.sessions.first().mapNotNull { it.syncId }.toSet()
            val plan = RestorePlan.of(pull.json, existing)
                ?: return RestoreOutcome("The league report's answer could not be read.")
            if (plan.sessions.isEmpty()) {
                // The identity comes back even when every session is already here, so a fully
                // restored phone does not keep blank fields.
                val message = if (plan.skipped > 0) {
                    "Nothing new to restore: " +
                        (if (plan.skipped == 1) "1 session was"
                        else "${plan.skipped} sessions were") +
                        " already on this phone."
                } else {
                    "Nothing to restore: the league report has no sessions for this token. " +
                        "If this is a replacement phone, the owner must run reissueRepToken " +
                        "for you first."
                }
                return RestoreOutcome(message, plan.identity)
            }
            app.repository.restoreSessions(plan)
            val sessions = plan.sessions.size
            val awards = plan.sessions.sumOf { session -> session.awards.size }
            val lines = plan.sessions.sumOf { session -> session.awards.sumOf { it.lines.size } }
            val message = buildString {
                append("Restored ")
                append(if (sessions == 1) "1 session" else "$sessions sessions")
                append(", ")
                append(if (awards == 1) "1 award" else "$awards awards")
                append(", ")
                append(if (lines == 1) "1 patch line" else "$lines patch lines")
                append('.')
                if (plan.skipped > 0) {
                    append(' ')
                    append(
                        if (plan.skipped == 1) "1 session was"
                        else "${plan.skipped} sessions were"
                    )
                    append(" already on this phone.")
                }
            }
            RestoreOutcome(message, plan.identity)
        }
    }
}
