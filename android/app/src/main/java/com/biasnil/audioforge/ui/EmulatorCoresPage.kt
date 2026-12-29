package com.biasnil.audioforge.ui
import java.io.File
import com.biasnil.audioforge.emu.RetroAchievements
import com.biasnil.audioforge.emu.RaGameProgress
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.OutlinedTextField

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.emu.EmulatorCores
import com.biasnil.audioforge.emu.ImportedRom
import com.biasnil.audioforge.emu.InstalledCore
import kotlinx.coroutines.launch

@Composable
fun EmulatorCoresPage(onBack: () -> Unit, onOpenPage: (Page) -> Unit = {}) {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val tracks by container.library.tracks.collectAsStateWithLifecycle()
    val groups by container.library.groups.collectAsStateWithLifecycle()
    val playbackState by container.playback.state.collectAsStateWithLifecycle()
    val abi = remember { EmulatorCores.primaryAbi() }

    var tab by remember { mutableIntStateOf(0) }
    var cores by remember { mutableStateOf<List<InstalledCore>>(emptyList()) }
    var roms by remember { mutableStateOf<List<ImportedRom>>(emptyList()) }
    var touchPrefs by remember { mutableStateOf(TouchControlPrefs.load(context)) }
    var showGamepadTester by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    // Download state
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    // Play setup state: system / ROM / save slot (level) / album / song
    var selectedSystemId by remember { mutableStateOf("all") }
    var selectedRomId by remember { mutableStateOf<String?>(null) }
    var selectedAlbumName by remember { mutableStateOf<String?>(null) }
    var selectedSongUri by remember { mutableStateOf<String?>(null) }
    var playingRom by remember { mutableStateOf<ImportedRom?>(null) }
    var ejsChannel by remember { mutableStateOf(EmulatorCores.cdnChannel(context)) }
    var n64Core by remember { mutableStateOf(EmulatorCores.n64Core(context)) }

    // RetroAchievements state
    var raAccount by remember { mutableStateOf(RetroAchievements.loadAccount(context)) }
    var raUserInput by remember { mutableStateOf(raAccount?.username.orEmpty()) }
    var raPassInput by remember { mutableStateOf("") }
    var raBusy by remember { mutableStateOf(false) }
    var raError by remember { mutableStateOf<String?>(null) }
    var raProgress by remember { mutableStateOf<RaGameProgress?>(null) }

    LaunchedEffect(Unit) {
        cores = EmulatorCores.listInstalledCores(context)
        roms = EmulatorCores.listRoms(context)
    }

    val filteredRoms = remember(roms, selectedSystemId) {
        if (selectedSystemId == "all") roms else roms.filter { it.systemId == selectedSystemId }
    }
    val selectedRom = remember(filteredRoms, roms, selectedRomId) {
        roms.firstOrNull { it.id == selectedRomId } ?: filteredRoms.firstOrNull()
    }
    var selectedSlot by remember(selectedRom?.id) {
        mutableIntStateOf(selectedRom?.let { EmulatorCores.savedSlot(context, it.id) } ?: 1)
    }
    val selectedAlbum = remember(groups.albums, selectedAlbumName) {
        groups.albums.firstOrNull { it.name == selectedAlbumName }
    }
    val albumTracks = selectedAlbum?.tracks.orEmpty()

    val pickCore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                EmulatorCores.importCore(context, uri)
                    .onSuccess {
                        cores = EmulatorCores.listInstalledCores(context)
                        status = "Imported ${it.fileName}"
                    }
                    .onFailure { status = it.message ?: "Core import failed" }
            }
        }
    }

    val pickRom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                EmulatorCores.importRom(context, uri)
                    .onSuccess {
                        roms = EmulatorCores.listRoms(context)
                        selectedRomId = it.id
                        status = "Added ${it.title}"
                    }
                    .onFailure { status = it.message ?: "ROM import failed" }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            DetailTopBar(
                title = "Emulator Cores",
                onBack = onBack,
                icon = AppIcons.Emulator,
                actions = {
                    TextButton(onClick = { onOpenPage(Page.RomsLegal) }) {
                        Text("Legal")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("Play", "Cores", "ROMs", "Pad", "RA").forEachIndexed { idx, label ->
                    val picked = tab == idx
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (picked) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable {
                                if (!picked) AeroSounds.play(AeroSounds.Kind.Tab)
                                tab = idx
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                            color = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }

            status?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            when (tab) {
                0 -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // System / Core filter
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("System", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SelectChip("All", selectedSystemId == "all") { selectedSystemId = "all" }
                                EmulatorCores.CATALOG.forEach { info ->
                                    SelectChip(info.systemName, selectedSystemId == info.id) {
                                        selectedSystemId = info.id
                                    }
                                }
                            }
                        }
                    }

                    // ROM / Game picker
                    item {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Game / ROM", fontWeight = FontWeight.SemiBold)
                                TextButton(onClick = { pickRom.launch(arrayOf("*/*")) }) { Text("Import ROM") }
                            }
                            if (filteredRoms.isEmpty()) {
                                Text("Import a legal ROM to launch.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    filteredRoms.forEach { rom ->
                                        SelectChip(rom.title, selectedRom?.id == rom.id) { selectedRomId = rom.id }
                                    }
                                }
                            }
                        }
                    }

                    // Save slot / Level picker
                    if (selectedRom != null) {
                        item {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Level / Save Slot", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    (1..5).forEach { slot ->
                                        SelectChip("Slot $slot", selectedSlot == slot) {
                                            selectedSlot = slot
                                            EmulatorCores.saveSlot(context, selectedRom.id, slot)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SelectChip("Nightly", ejsChannel == "nightly") {
                                        ejsChannel = "nightly"
                                        EmulatorCores.setCdnChannel(context, "nightly")
                                    }
                                    SelectChip("Stable", ejsChannel == "stable") {
                                        ejsChannel = "stable"
                                        EmulatorCores.setCdnChannel(context, "stable")
                                    }
                                }
                                if (selectedRom.systemId == "mupen64" || selectedRom.fileName.substringAfterLast('.', "").lowercase() in listOf("z64", "n64", "v64")) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SelectChip("Mupen64Plus-Next", n64Core == "mupen64plus_next") {
                                            n64Core = "mupen64plus_next"
                                            EmulatorCores.setN64Core(context, "mupen64plus_next")
                                        }
                                        SelectChip("ParaLLEl N64", n64Core == "parallel_n64") {
                                            n64Core = "parallel_n64"
                                            EmulatorCores.setN64Core(context, "parallel_n64")
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (!EmulatorCores.launchInRetroArch(context, selectedRom)) {
                                            status = "RetroArch not installed on this device."
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Open in RetroArch (native ARM64)") }
                            }
                        }
                    }

                    // Soundtrack Album & Song picker + Whole Album analyzer
                    item {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Soundtrack Album & Song", fontWeight = FontWeight.SemiBold)
                            if (groups.albums.isEmpty()) {
                                Text("No albums loaded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SelectChip("None", selectedAlbumName == null) {
                                        selectedAlbumName = null
                                        selectedSongUri = null
                                    }
                                    groups.albums.take(40).forEach { album ->
                                        SelectChip(album.name.ifEmpty { "Unknown" }, selectedAlbumName == album.name) {
                                            selectedAlbumName = album.name
                                            selectedSongUri = null
                                        }
                                    }
                                }
                            }
                            if (albumTracks.isNotEmpty()) {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SelectChip("Whole album", selectedSongUri == null) { selectedSongUri = null }
                                    albumTracks.forEach { song ->
                                        SelectChip(song.title, selectedSongUri == song.uri) { selectedSongUri = song.uri }
                                    }
                                }
                                // Keep Play tab compact and user-driven
                            }
                        }
                    }

                    // Launch CTA
                    item {
                        Button(
                            onClick = {
                                val rom = selectedRom ?: return@Button
                                if (albumTracks.isNotEmpty()) {
                                    val startIdx = selectedSongUri?.let { u -> albumTracks.indexOfFirst { it.uri == u }.coerceAtLeast(0) } ?: 0
                                    container.playback.playQueue(albumTracks, startIdx, from = selectedAlbum?.name ?: "Emulator")
                                }
                                playingRom = rom
                            },
                            enabled = selectedRom != null,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Text("Play in landscape", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }

                1 -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("ABI: $abi · ${cores.size} installed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            OutlinedButton(onClick = { pickCore.launch(arrayOf("*/*")) }) {
                                Text("Import .so / .zip")
                            }
                        }
                    }
                    if (cores.isNotEmpty()) {
                        item {
                            Text("Installed", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        items(cores, key = { it.path }) { core ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(core.fileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${core.matchedSystem} · ${EmulatorCores.formatBytes(core.sizeBytes)} · #${core.sha256Short}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        EmulatorCores.deleteCore(context, core.fileName)
                                        cores = EmulatorCores.listInstalledCores(context)
                                    }
                                }) { Text("Remove") }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text("Libretro Buildbot (1-tap)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    items(EmulatorCores.CATALOG, key = { it.id }) { info ->
                        val isBusy = downloadingId == info.id
                        val installed = cores.any { it.fileName.contains(info.id, ignoreCase = true) }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(info.displayName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${info.systemName} · ${info.extensions.joinToString("/")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (installed) {
                                    TextButton(onClick = { InAppBrowser.open(info.buildbotUrl(abi)) }) {
                                        Text("Update")
                                    }
                                } else {
                                    Button(
                                        enabled = downloadingId == null,
                                        onClick = {
                                            downloadingId = info.id
                                            downloadProgress = 0f
                                            status = "Downloading ${info.displayName}…"
                                            scope.launch {
                                                EmulatorCores.downloadCore(context, info, abi) { p ->
                                                    downloadProgress = p
                                                }.onSuccess {
                                                    cores = EmulatorCores.listInstalledCores(context)
                                                    status = "Installed ${it.fileName}"
                                                }.onFailure { err ->
                                                    status = "Download failed (${err.message}). Opening link…"
                                                    InAppBrowser.open(info.buildbotUrl(abi))
                                                }
                                                downloadingId = null
                                            }
                                        },
                                    ) {
                                        Text(if (isBusy) "…" else "Download")
                                    }
                                }
                            }
                            if (isBusy) {
                                LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }

                2 -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${roms.size} imported", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Button(onClick = { pickRom.launch(arrayOf("*/*")) }) { Text("Import ROM") }
                        }
                    }
                    if (roms.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("No ROMs imported yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(roms, key = { it.id }) { rom ->
                            val coreMatch = EmulatorCores.CATALOG.firstOrNull { it.id == rom.systemId }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(rom.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${coreMatch?.systemName ?: "Unknown"} · ${EmulatorCores.formatBytes(rom.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(onClick = { playingRom = rom }) { Text("Play") }
                                TextButton(onClick = {
                                    scope.launch {
                                        EmulatorCores.deleteRom(context, rom.id)
                                        roms = EmulatorCores.listRoms(context)
                                    }
                                }) { Text("Remove") }
                            }
                        }
                    }
                }

                3 -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Touch Controls", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Button(onClick = { showGamepadTester = true }) { Text("Test gamepad") }
                        }
                    }
                    item {
                        EmulatorTouchControlsSettings(
                            prefs = touchPrefs,
                            onPrefsChange = { next ->
                                touchPrefs = next
                                TouchControlPrefs.save(context, next)
                            },
                            onOpenTester = { showGamepadTester = true },
                        )
                    }
                }

                4 -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("RetroAchievements", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val acc = raAccount
                            if (acc == null) {
                                OutlinedTextField(
                                    value = raUserInput,
                                    onValueChange = { raUserInput = it },
                                    label = { Text("Username") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = raPassInput,
                                    onValueChange = { raPassInput = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    onClick = {
                                        if (raBusy) return@Button
                                        raBusy = true
                                        raError = null
                                        val pw = raPassInput
                                        scope.launch {
                                            val res = RetroAchievements.signIn(context, raUserInput, pw)
                                            raBusy = false
                                            raPassInput = ""
                                            res.onSuccess {
                                                raAccount = it
                                                status = "Signed in as ${it.username}"
                                                AeroSounds.play(AeroSounds.Kind.AlbumOpen)
                                            }.onFailure { err ->
                                                raError = err.message ?: "Sign in failed."
                                            }
                                        }
                                    },
                                    enabled = !raBusy && raUserInput.isNotBlank() && raPassInput.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(if (raBusy) "Signing in..." else "Sign in")
                                }
                            } else {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(acc.username, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${acc.score} pts · ${acc.softcoreScore} softcore",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    OutlinedButton(onClick = {
                                        RetroAchievements.signOut(context)
                                        raAccount = null
                                        raProgress = null
                                        raError = null
                                    }) { Text("Sign out") }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Hardcore mode", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = acc.hardcore,
                                        onCheckedChange = { on ->
                                            RetroAchievements.setHardcore(context, on)
                                            raAccount = acc.copy(hardcore = on)
                                        },
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (raBusy) return@OutlinedButton
                                        raBusy = true
                                        raError = null
                                        scope.launch {
                                            val res = RetroAchievements.refreshProfile(context, acc)
                                            raBusy = false
                                            res.onSuccess { raAccount = it }
                                                .onFailure { raError = it.message ?: "Refresh failed." }
                                        }
                                    },
                                    enabled = !raBusy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Refresh score") }
                            }
                            raError?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    item {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Selected ROM lookup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                selectedRom?.title ?: "No ROM selected",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Button(
                                onClick = {
                                    val target = selectedRom ?: return@Button
                                    if (raBusy) return@Button
                                    raBusy = true
                                    raError = null
                                    scope.launch {
                                        val res = RetroAchievements.lookupGameForRom(File(target.path), raAccount)
                                        raBusy = false
                                        res.onSuccess {
                                            raProgress = it
                                            AeroSounds.play(AeroSounds.Kind.Tap)
                                        }.onFailure { err ->
                                            raProgress = null
                                            raError = err.message ?: "Lookup failed."
                                        }
                                    }
                                },
                                enabled = !raBusy && selectedRom != null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (raBusy) "Checking MD5..." else "Check achievements")
                            }
                        }
                    }

                    val progress = raProgress
                    if (progress != null) {
                        item {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(progress.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${progress.unlockedCount}/${progress.totalCount} unlocked · ${progress.earnedPoints}/${progress.totalPoints} pts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (progress.totalCount > 0) {
                                    LinearProgressIndicator(
                                        progress = { progress.unlockedCount.toFloat() / progress.totalCount.toFloat() },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        items(progress.achievements, key = { it.id }) { ach ->
                            val done = ach.unlocked || ach.unlockedHardcore
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (done) Color(0x2EFFD166)
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        ach.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (done) FontWeight.Bold else FontWeight.Medium,
                                        color = if (done) Color(0xFFFFD166) else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (ach.description.isNotBlank()) {
                                        Text(
                                            ach.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    if (ach.unlockedHardcore) "HC · ${ach.points}"
                                    else if (ach.unlocked) "✓ · ${ach.points}"
                                    else "${ach.points}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (done) Color(0xFFFFD166) else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }

    playingRom?.let { rom ->
        val slot = EmulatorCores.savedSlot(context, rom.id)
        val songLabel = playbackState.current?.title?.takeIf { tracks.isNotEmpty() }
        val raBadge = raProgress?.takeIf { it.totalCount > 0 }?.let {
            "RA ${it.unlockedCount}/${it.totalCount}"
        } ?: raAccount?.let { "RA: ${it.username}" }
        EmulatorWebPlayerDialog(
            rom = rom,
            slot = slot,
            touchPrefs = touchPrefs,
            soundtrackLabel = songLabel?.let { if (playbackState.isPlaying) "Pause: $it" else "Play: $it" },
            onToggleSoundtrack = { container.playback.togglePlayPause() },
            raLabel = raBadge,
            onPrefsChange = { next ->
                touchPrefs = next
                TouchControlPrefs.save(context, next)
            },
            onRefreshRa = {
                scope.launch {
                    RetroAchievements.lookupGameForRom(File(rom.path), raAccount).onSuccess {
                        raProgress = it
                    }
                }
            },
            onDismiss = { playingRom = null },
        )
    }

    if (showGamepadTester) {
        EmulatorTouchControlsTesterDialog(
            prefs = touchPrefs,
            onDismiss = { showGamepadTester = false },
        )
    }

    if (showLegalDialog) {
        LegalRomsDialog(onDismiss = { showLegalDialog = false })
    }
}

@Composable
private fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
fun LegalRomsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ROMs Legal Notice & Credits") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Track Fusion includes ZERO copyrighted ROMs, BIOS files, or commercial game assets.")
                Text("Only load homebrew, public-domain software, or legal personal backups of games you own, in compliance with your local copyright laws.")
                Text("Built with acknowledgement to Libretro / RetroArch, Libretro Buildbot, and EmulatorJS (Libretro Web).")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
