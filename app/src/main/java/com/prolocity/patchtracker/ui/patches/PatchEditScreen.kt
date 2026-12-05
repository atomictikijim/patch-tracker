package com.prolocity.patchtracker.ui.patches

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.prolocity.patchtracker.data.PatchAwardEvent
import com.prolocity.patchtracker.data.PatchAwardLine
import com.prolocity.patchtracker.data.PatchType
import com.prolocity.patchtracker.data.Player
import com.prolocity.patchtracker.data.RepeatRules
import com.prolocity.patchtracker.data.Session
import com.prolocity.patchtracker.ui.PatchTrackerViewModel
import com.prolocity.patchtracker.ui.components.BrandTopAppBar
import com.prolocity.patchtracker.ui.components.ConfirmDialog
import com.prolocity.patchtracker.ui.components.DatePickerField
import com.prolocity.patchtracker.ui.components.PatchTypeFormDialog
import com.prolocity.patchtracker.ui.components.PatchTypeIcon
import com.prolocity.patchtracker.ui.components.PlayerLookupField
import com.prolocity.patchtracker.ui.components.SaveButton
import com.prolocity.patchtracker.ui.components.SectionLabel
import com.prolocity.patchtracker.ui.components.PhotoEditorDialog
import com.prolocity.patchtracker.ui.components.PhotoViewerDialog
import com.prolocity.patchtracker.ui.components.copyUriToPatchPhotoFile
import com.prolocity.patchtracker.ui.components.createPatchAwardPhotoFile
import com.prolocity.patchtracker.ui.components.patchAwardPhotosDir
import com.prolocity.patchtracker.ui.components.patchPhotoUriFor
import com.prolocity.patchtracker.ui.navigation.Routes
import java.io.File
import java.time.LocalDate

private const val RAFFLE_FEE_REQUIRED = "Collect the $1 for the Mini Mania entry."

private data class PatchLineState(
    val key: Long,
    val lineId: Long,
    val patchType: PatchType?,
    val awardedAtTime: Boolean,
    val optedForRaffle: Boolean,
    val fulfilled: Boolean,
    val fulfilledDate: LocalDate,
    // True once the rep collected this repeat patch's $1. Only a repeat line that actually takes the
    // patch charges it, and such a line cannot be saved as awarded until it is set
    // (RepeatRules.mayMarkAwarded).
    val repeatFeePaid: Boolean = false,
    // The raffle's own $1, ticked once the rep has it. Not stored: the form refuses to save a raffle
    // entry until it is ticked, so a save raffle line is always one the player paid for. Seeded from
    // the line's existing raffle mark when editing.
    val raffleFeeCollected: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatchEditScreen(
    viewModel: PatchTrackerViewModel,
    patchAwardId: Long,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val isNew = patchAwardId == Routes.NEW_ID
    val context = LocalContext.current
    val players by viewModel.players.collectAsStateWithLifecycle()
    val patchTypes by viewModel.patchTypes.collectAsStateWithLifecycle()
    val patchAwardLines by viewModel.patchAwards.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val currentSession by viewModel.currentSession.collectAsStateWithLifecycle()
    val teams by viewModel.teams.collectAsStateWithLifecycle()

    var loaded by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf<PatchAwardEvent?>(null) }
    var rawLines by remember { mutableStateOf<List<PatchAwardLine>?>(null) }
    var linesInitialized by remember { mutableStateOf(false) }

    var selectedPlayer by remember { mutableStateOf<Player?>(null) }
    var selectedSession by remember { mutableStateOf<Session?>(null) }
    // null = no choice made yet; "" = explicitly "No division"; otherwise a division code.
    var division by remember { mutableStateOf<String?>(null) }
    var dateEarned by remember { mutableStateOf(LocalDate.now()) }
    var photoPath by remember { mutableStateOf<String?>(null) }
    var pendingPhotoPath by remember { mutableStateOf<String?>(null) }
    var showPhotoViewer by remember { mutableStateOf(false) }
    var showPhotoEditor by remember { mutableStateOf(false) }

    var lines by remember { mutableStateOf(listOf<PatchLineState>()) }
    var nextKey by remember { mutableStateOf(0L) }
    fun newKey(): Long {
        nextKey += 1
        return nextKey
    }

    var pendingNewPatchTypeName by remember { mutableStateOf<String?>(null) }
    var pendingNewPatchTypeForLineKey by remember { mutableStateOf<Long?>(null) }
    var showAddPatchTypeDialog by remember { mutableStateOf(false) }
    var addPatchTypeForLineKey by remember { mutableStateOf<Long?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) photoPath = pendingPhotoPath
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            copyUriToPatchPhotoFile(context, uri, patchAwardPhotosDir(context))?.let { photoPath = it.absolutePath }
        }
    }

    LaunchedEffect(patchAwardId) {
        if (!isNew) {
            val event = viewModel.getPatchAwardEvent(patchAwardId)
            existing = event
            if (event != null) {
                division = event.division
                dateEarned = event.dateEarned
                photoPath = event.photoPath
            }
            rawLines = viewModel.getPatchAwardLines(patchAwardId)
        } else {
            rawLines = emptyList()
        }
        loaded = true
    }

    LaunchedEffect(players, existing) {
        val event = existing
        if (event != null && selectedPlayer == null) {
            selectedPlayer = players.find { it.id == event.playerId }
        } else if (isNew && selectedPlayer == null && players.size == 1) {
            selectedPlayer = players.first()
        }
    }

    LaunchedEffect(sessions, existing, currentSession) {
        val event = existing
        if (event != null && selectedSession == null) {
            selectedSession = sessions.find { it.id == event.sessionId }
        } else if (isNew && selectedSession == null && currentSession?.isFinalized != true) {
            selectedSession = currentSession
        }
    }

    LaunchedEffect(patchTypes, rawLines, pendingNewPatchTypeForLineKey) {
        val raw = rawLines
        if (raw != null && !linesInitialized && (raw.isEmpty() || patchTypes.isNotEmpty())) {
            lines = if (raw.isEmpty()) {
                listOf(PatchLineState(key = newKey(), lineId = 0, patchType = null, awardedAtTime = true, optedForRaffle = false, fulfilled = false, fulfilledDate = LocalDate.now()))
            } else {
                raw.map { line ->
                    PatchLineState(
                        key = newKey(),
                        lineId = line.id,
                        patchType = patchTypes.find { it.id == line.patchTypeId },
                        awardedAtTime = line.awardedAtTime,
                        optedForRaffle = line.optedForRaffle,
                        fulfilled = line.fulfilledDate != null,
                        fulfilledDate = line.fulfilledDate ?: LocalDate.now(),
                        repeatFeePaid = line.repeatFeePaid,
                        raffleFeeCollected = line.optedForRaffle
                    )
                }
            }
            linesInitialized = true
        }

        val lineKey = pendingNewPatchTypeForLineKey
        val name = pendingNewPatchTypeName
        if (lineKey != null && name != null) {
            patchTypes.find { it.name.equals(name, ignoreCase = true) }?.let { newType ->
                lines = lines.map { if (it.key == lineKey) it.copy(patchType = newType) else it }
                pendingNewPatchTypeForLineKey = null
                pendingNewPatchTypeName = null
            }
        }
    }

    // The division options are the divisions of the teams the selected player is rostered on.
    val playerDivisions = remember(teams, selectedPlayer) {
        val pid = selectedPlayer?.id
        if (pid == null) emptyList()
        else teams.filter { tw -> tw.members.any { it.id == pid } }
            .map { it.team.division }
            .distinct()
            .sorted()
    }
    // Keep an already-recorded division selectable even if the player is no longer on a team in
    // it (e.g. editing an older award), so its value is never silently dropped.
    val divisionOptions = remember(playerDivisions, division) {
        (playerDivisions + listOfNotNull(division?.takeIf { it.isNotBlank() })).distinct().sorted()
    }

    // When creating, default the division to the player's only team division; if the current pick
    // isn't one of the newly chosen player's divisions, reset it (to their single division, or to
    // no choice when they have zero/several). Existing awards keep their recorded division.
    LaunchedEffect(isNew, selectedPlayer?.id, playerDivisions) {
        val current = division
        if (isNew && (current == null || current !in playerDivisions)) {
            division = playerDivisions.singleOrNull()
        }
    }

    // An event whose session has already been exported is locked: it can no longer be
    // added/edited, though it stays visible for reference.
    val isLocked = !isNew && existing?.sessionId?.let { sid -> sessions.find { it.id == sid }?.isFinalized } == true

    // Which cards are repeats by the very rule the Patches list uses (RepeatRules), judged against the
    // saved lines at this moment's player/session/division/patch/date. The event being edited is passed
    // in so its own saved lines are not counted as "other" awards.
    val draftRepeatIndices = remember(
        patchAwardLines, lines, selectedPlayer?.id, selectedSession?.id, division, dateEarned, existing?.id
    ) {
        RepeatRules.draftRepeatIndices(
            saved = patchAwardLines,
            drafts = lines.map { line ->
                RepeatRules.DraftLineKey(
                    playerId = selectedPlayer?.id,
                    sessionId = selectedSession?.id,
                    division = division,
                    patchTypeId = line.patchType?.id,
                    dateEarned = dateEarned
                )
            },
            editedEventId = existing?.id
        )
    }

    // A division must be chosen (a code or the explicit "No division"), but it may be blank — "No
    // division" lets an award be kept for a player who isn't on a team. A repeat can never be saved as
    // Awarded while its $1 is uncollected: the form lets the rep tick the fee, pick Awarded and untick
    // the fee again, and the picker's own refusal is bypassed by that sequence. A raffle entry is the
    // same: the $1 that buys the entry has to be recorded before the entry can be saved.
    val canSave = !isLocked && selectedPlayer != null && selectedSession != null && division != null &&
        lines.isNotEmpty() && lines.all { it.patchType != null } &&
        draftRepeatIndices.none { index -> lines[index].awardedAtTime && !lines[index].repeatFeePaid } &&
        lines.all { !it.optedForRaffle || it.raffleFeeCollected }

    // A finalized session can't be picked for a new entry, but an existing (locked) entry
    // still shows its own finalized session as the selected value.
    val selectableSessions = sessions.filter { !it.isFinalized || it.id == selectedSession?.id }

    Scaffold(
        topBar = {
            BrandTopAppBar(
                title = if (isNew) "Add Patch Award" else "Edit Patch Award",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!isNew && !isLocked) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!loaded) return@Scaffold

        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isLocked) {
                Text(
                    text = "This session has been finalized and can no longer be edited.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            PlayerLookupField(
                label = "Player",
                players = players,
                selected = selectedPlayer,
                onSelectedChange = { selectedPlayer = it }
            )

            SessionDropdown(
                sessions = selectableSessions,
                selected = selectedSession,
                onSelected = { selectedSession = it }
            )

            DivisionDropdown(
                selected = division,
                options = divisionOptions,
                placeholder = if (selectedPlayer == null) "Select a player first" else "Select a division",
                onSelected = { division = it },
                modifier = Modifier.fillMaxWidth()
            )

            DatePickerField(
                label = "Date Earned",
                date = dateEarned,
                onDateSelected = { dateEarned = it },
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                SectionLabel("Patches")
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    lines.forEachIndexed { index, line ->
                        PatchLineCard(
                            index = index,
                            line = line,
                            patchTypes = patchTypes,
                            isRepeat = index in draftRepeatIndices,
                            canRemove = lines.size > 1,
                            onPatchTypeSelected = { type ->
                                lines = lines.map { if (it.key == line.key) it.copy(patchType = type) else it }
                            },
                            onAddNewPatchType = {
                                addPatchTypeForLineKey = line.key
                                showAddPatchTypeDialog = true
                            },
                            onAwardedAtTimeChanged = { awarded ->
                                lines = lines.map {
                                    if (it.key != line.key) it
                                    // Awarded keeps the raffle mark: the player can take the patch and
                                    // enter the raffle. "Still owed" clears it, since the app has no
                                    // owed-and-in-the-raffle line.
                                    else if (awarded) it.copy(awardedAtTime = true)
                                    else it.copy(awardedAtTime = false, optedForRaffle = false, raffleFeeCollected = false)
                                }
                            },
                            onOptedForRaffleChanged = { raffle ->
                                lines = lines.map { if (it.key == line.key) it.copy(optedForRaffle = raffle, awardedAtTime = false) else it }
                            },
                            onRaffleAddOnChanged = { raffle ->
                                lines = lines.map {
                                    if (it.key != line.key) it
                                    else it.copy(
                                        optedForRaffle = raffle,
                                        raffleFeeCollected = if (raffle) it.raffleFeeCollected else false
                                    )
                                }
                            },
                            onRaffleFeeCollectedChanged = { collected ->
                                lines = lines.map { if (it.key == line.key) it.copy(raffleFeeCollected = collected) else it }
                            },
                            onFulfilledChanged = { fulfilled ->
                                lines = lines.map { if (it.key == line.key) it.copy(fulfilled = fulfilled) else it }
                            },
                            onFulfilledDateChanged = { date ->
                                lines = lines.map { if (it.key == line.key) it.copy(fulfilledDate = date) else it }
                            },
                            onRepeatFeePaidChanged = { paid ->
                                lines = lines.map { if (it.key == line.key) it.copy(repeatFeePaid = paid) else it }
                            },
                            onRemove = {
                                lines = lines.filterNot { it.key == line.key }
                            }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        lines = lines + PatchLineState(
                            key = newKey(),
                            lineId = 0,
                            patchType = null,
                            awardedAtTime = true,
                            optedForRaffle = false,
                            fulfilled = false,
                            fulfilledDate = LocalDate.now()
                        )
                    },
                    enabled = !isLocked,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) { Text("+ Add Another Patch") }
            }

            Column {
                SectionLabel("Photo")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    val currentPath = photoPath
                    if (!currentPath.isNullOrBlank()) {
                        AsyncImage(
                            model = File(currentPath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { showPhotoViewer = true }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                        }
                    }
                    Column {
                        TextButton(onClick = {
                            val file = createPatchAwardPhotoFile(context)
                            pendingPhotoPath = file.absolutePath
                            cameraLauncher.launch(patchPhotoUriFor(context, file))
                        }) { Text(if (photoPath == null) "Take Photo" else "Retake Photo") }
                        TextButton(onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) { Text("Choose from Device") }
                        if (photoPath != null) {
                            TextButton(onClick = { photoPath = null }) { Text("Remove Photo") }
                        }
                    }
                }
            }

            SaveButton(
                enabled = canSave,
                onClick = {
                    val event = PatchAwardEvent(
                        id = existing?.id ?: 0,
                        playerId = selectedPlayer!!.id,
                        sessionId = selectedSession!!.id,
                        division = division.orEmpty().trim(),
                        dateEarned = dateEarned,
                        photoPath = photoPath
                    )
                    val awardLines = lines.map { line ->
                        PatchAwardLine(
                            id = line.lineId,
                            eventId = event.id,
                            patchTypeId = line.patchType!!.id,
                            awardedAtTime = line.awardedAtTime,
                            fulfilledDate = if (!line.awardedAtTime && !line.optedForRaffle && line.fulfilled) line.fulfilledDate else null,
                            optedForRaffle = line.optedForRaffle,
                            repeatFeePaid = line.repeatFeePaid
                        )
                    }
                    if (isNew) viewModel.addPatchAwardEvent(event, awardLines) else viewModel.updatePatchAwardEvent(event, awardLines)
                    onDone()
                }
            )
        }
    }

    if (showAddPatchTypeDialog) {
        PatchTypeFormDialog(
            title = "Add Patch Type",
            onSave = { name, imagePath ->
                if (name.isNotBlank()) {
                    pendingNewPatchTypeName = name
                    pendingNewPatchTypeForLineKey = addPatchTypeForLineKey
                    viewModel.addPatchType(name, imagePath)
                }
                showAddPatchTypeDialog = false
                addPatchTypeForLineKey = null
            },
            onDismiss = {
                showAddPatchTypeDialog = false
                addPatchTypeForLineKey = null
            }
        )
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = "Delete patch award?",
            text = "This removes every patch in this award entry. This cannot be undone.",
            onConfirm = {
                existing?.let { viewModel.deletePatchAwardEvent(it) }
                showDeleteDialog = false
                onDone()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showPhotoViewer && photoPath != null) {
        PhotoViewerDialog(
            photoPath = photoPath!!,
            canEdit = !isLocked,
            onDismiss = { showPhotoViewer = false },
            onEdit = { showPhotoViewer = false; showPhotoEditor = true }
        )
    }
    if (showPhotoEditor && photoPath != null && !isLocked) {
        PhotoEditorDialog(
            photoPath = photoPath!!,
            onCancel = { showPhotoEditor = false },
            onSave = { newPath -> photoPath = newPath; showPhotoEditor = false }
        )
    }
}

@Composable
private fun PatchLineCard(
    index: Int,
    line: PatchLineState,
    patchTypes: List<PatchType>,
    isRepeat: Boolean,
    canRemove: Boolean,
    onPatchTypeSelected: (PatchType) -> Unit,
    onAddNewPatchType: () -> Unit,
    onAwardedAtTimeChanged: (Boolean) -> Unit,
    onOptedForRaffleChanged: (Boolean) -> Unit,
    onRaffleAddOnChanged: (Boolean) -> Unit,
    onRaffleFeeCollectedChanged: (Boolean) -> Unit,
    onFulfilledChanged: (Boolean) -> Unit,
    onFulfilledDateChanged: (LocalDate) -> Unit,
    onRepeatFeePaidChanged: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Patch ${index + 1}", fontWeight = FontWeight.Bold)
            if (canRemove) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove patch")
                }
            }
        }

        PatchTypeDropdown(
            patchTypes = patchTypes,
            selected = line.patchType,
            onSelected = onPatchTypeSelected,
            onAddNew = onAddNewPatchType
        )

        // A repeat card owes the player's $1: the rep records the collection here, and until then the
        // card cannot be saved as awarded (the chip is disabled and the reason is shown). A repeat the
        // player took the raffle *instead of* pays nothing — no patch is handed over — while an awarded
        // repeat that also entered the raffle still costs its $1.
        val raffleInsteadOfPatch = line.optedForRaffle && !line.awardedAtTime
        val feeShown = RepeatRules.feeShown(repeat = isRepeat, raffleInsteadOfPatch = raffleInsteadOfPatch)
        if (feeShown) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = line.repeatFeePaid, onCheckedChange = onRepeatFeePaidChanged)
                Text("$1 collected")
            }
        }
        val awardedChoiceEnabled = !isRepeat || line.repeatFeePaid
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = line.awardedAtTime,
                onClick = { onAwardedAtTimeChanged(true) },
                enabled = awardedChoiceEnabled,
                label = { Text("Awarded at the time") }
            )
            FilterChip(
                selected = !line.awardedAtTime && !line.optedForRaffle,
                onClick = { onAwardedAtTimeChanged(false) },
                label = { Text("Still owed") }
            )
            FilterChip(
                selected = raffleInsteadOfPatch,
                onClick = { onOptedForRaffleChanged(true) },
                label = { Text("Opted for Mini Mania raffle") }
            )
        }
        if (feeShown && !awardedChoiceEnabled) {
            Text(
                text = RepeatRules.FEE_REQUIRED,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        // The raffle is an add-on: on an awarded line this records that the player also entered it,
        // with the patch still handed over. The chip above already covers "instead of the patch".
        if (line.awardedAtTime) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = line.optedForRaffle, onCheckedChange = onRaffleAddOnChanged)
                Text("Also entered Mini Mania raffle")
            }
        }
        // A raffle entry costs the player $1, collected as they opt in. The form will not save the
        // entry until the rep has it, so the tick is a record of cash in hand, not a later promise.
        if (line.optedForRaffle) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = line.raffleFeeCollected, onCheckedChange = onRaffleFeeCollectedChanged)
                Text("Raffle $1 collected")
            }
            if (!line.raffleFeeCollected) {
                Text(
                    text = RAFFLE_FEE_REQUIRED,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        if (!line.awardedAtTime && !line.optedForRaffle) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = line.fulfilled, onCheckedChange = onFulfilledChanged)
                Text("Since fulfilled")
            }
            if (line.fulfilled) {
                DatePickerField(
                    label = "Fulfilled Date",
                    date = line.fulfilledDate,
                    onDateSelected = onFulfilledDateChanged,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionDropdown(
    sessions: List<Session>,
    selected: Session?,
    onSelected: (Session) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.name ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Session") },
            placeholder = { Text(if (sessions.isEmpty()) "Add a session first" else "Select a session") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            sessions.forEach { session ->
                DropdownMenuItem(
                    text = { Text(session.name) },
                    onClick = {
                        onSelected(session)
                        expanded = false
                    }
                )
            }
        }
    }
}

// Division picker limited to the divisions of the teams the selected player is on, plus an
// explicit "No division" option (so an award can be kept for a player who isn't on a team).
// Read-only, no free text. `selected` is null (unchosen), "" (No division), or a division code.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DivisionDropdown(
    selected: String?,
    options: List<String>,
    placeholder: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val displayText = when {
        selected == null -> ""
        selected.isBlank() -> "No division"
        else -> selected
    }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = displayText,
            onValueChange = {},
            readOnly = true,
            label = { Text("Division") },
            placeholder = { Text(placeholder) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { division ->
                DropdownMenuItem(
                    text = { Text(division) },
                    onClick = {
                        onSelected(division)
                        expanded = false
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("No division") },
                onClick = {
                    onSelected("")
                    expanded = false
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PatchTypeDropdown(
    patchTypes: List<PatchType>,
    selected: PatchType?,
    onSelected: (PatchType) -> Unit,
    onAddNew: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.name ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Patch") },
            placeholder = { Text("Select a patch") },
            leadingIcon = selected?.let { { PatchTypeIcon(patchType = it, size = 28.dp) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            patchTypes.forEach { patchType ->
                DropdownMenuItem(
                    text = { Text(patchType.name) },
                    leadingIcon = { PatchTypeIcon(patchType = patchType, size = 28.dp) },
                    onClick = {
                        onSelected(patchType)
                        expanded = false
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("+ Add new patch type") },
                onClick = {
                    expanded = false
                    onAddNew()
                }
            )
        }
    }
}
