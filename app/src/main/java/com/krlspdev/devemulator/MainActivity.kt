package com.krlspdev.devemulator

import android.os.Bundle
import android.os.Build
import android.app.ActivityManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val Night = Color(0xFF08070D)
private val Panel = Color(0xFF15111F)
private val Purple = Color(0xFF9B4DFF)
private val Violet = Color(0xFF6D28D9)
private val Pink = Color(0xFFE04BFF)
private val Muted = Color(0xFFAAA2B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DevEmulatorApp() }
    }
}

@Composable
private fun DevEmulatorApp() {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("dev_emulator_settings", android.content.Context.MODE_PRIVATE)
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val deviceRecommendation = remember(context) { detectDeviceRecommendation(context) }
    var performanceProfile by rememberSaveable { mutableStateOf(prefs.getString("performance_profile", deviceRecommendation.profile) ?: deviceRecommendation.profile) }
    var resolutionScale by rememberSaveable { mutableIntStateOf(prefs.getInt("resolution_scale", deviceRecommendation.resolution)) }
    var gameResolution by rememberSaveable { mutableStateOf(prefs.getString("game_resolution", "Native (device resolution)") ?: "Native (device resolution)") }
    var fpsLimit by rememberSaveable { mutableStateOf(prefs.getString("fps_limit", "60 FPS") ?: "60 FPS") }
    var cpuEngine by rememberSaveable { mutableStateOf(prefs.getString("cpu_engine", "Auto") ?: "Auto") }
    var graphicsRenderer by rememberSaveable { mutableStateOf(prefs.getString("graphics_renderer", "Auto") ?: "Auto") }
    var framePacing by rememberSaveable { mutableStateOf(prefs.getString("frame_pacing", "Stable (recommended)") ?: "Stable (recommended)") }
    var adaptiveWorkload by rememberSaveable { mutableStateOf(prefs.getBoolean("adaptive_workload", true)) }
    var controlLayout by rememberSaveable { mutableStateOf(prefs.getString("control_layout", "Classic") ?: "Classic") }
    var joystickScale by rememberSaveable { mutableStateOf(prefs.getFloat("joystick_scale", 1f)) }
    var buttonScale by rememberSaveable { mutableStateOf(prefs.getFloat("button_scale", 1f)) }
    var controlOpacity by rememberSaveable { mutableStateOf(prefs.getFloat("control_opacity", 0.85f)) }
    var invertLook by rememberSaveable { mutableStateOf(prefs.getBoolean("invert_look", false)) }
    var showController by rememberSaveable { mutableStateOf(false) }
    var importedGames by rememberSaveable {
        mutableStateOf(prefs.getStringSet("imported_games", emptySet())?.toList() ?: emptyList())
    }
    var steamGames by rememberSaveable {
        mutableStateOf(prefs.getStringSet("steam_games", emptySet())?.toSet() ?: emptySet())
    }
    var importingFiles by rememberSaveable { mutableStateOf(false) }
    var importedMods by rememberSaveable {
        mutableStateOf(prefs.getStringSet("imported_mods", emptySet())?.toList() ?: emptyList())
    }
    var modImportStatus by rememberSaveable { mutableStateOf("") }
    var importStatus by rememberSaveable { mutableStateOf("") }
    val importScope = androidx.compose.runtime.rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { selectedUris ->
        if (selectedUris.isNotEmpty()) {
            importingFiles = true
            importStatus = "Importing file details…"
            importScope.launch {
                val additions = withContext(Dispatchers.IO) {
                    selectedUris.map { uri ->
                        runCatching {
                            runCatching {
                                context.contentResolver.takePersistableUriPermission(
                                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                            val displayName = context.contentResolver.query(
                                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                            )?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            } ?: uri.lastPathSegment ?: "Imported game file"
                            "${uri}\t${displayName}"
                        }.getOrNull()
                    }.filterNotNull()
                }
                val merged = (importedGames + additions).distinctBy { it.substringBefore('\t') }
                importedGames = merged
                prefs.edit().putStringSet("imported_games", merged.toSet()).apply()
                importingFiles = false
                importStatus = if (additions.isEmpty()) "No readable files were selected." else "${additions.size} file(s) added. Only file details were imported."
            }
        }
    }
    val modArchiveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { selectedUris ->
        if (selectedUris.isNotEmpty()) {
            importingFiles = true
            modImportStatus = "Safely extracting mod archives…"
            importScope.launch {
                val results = withContext(Dispatchers.IO) {
                    selectedUris.map { uri ->
                        runCatching { extractZipModArchive(context, uri) }
                            .fold({ it }, { "FAILED: ${it.message ?: "Unknown archive error"}" })
                    }
                }
                val successes = results.filterNot { it.startsWith("FAILED:") }
                importedMods = (importedMods + successes).distinct()
                prefs.edit().putStringSet("imported_mods", importedMods.toSet()).apply()
                importingFiles = false
                modImportStatus = results.joinToString(" • ").ifBlank { "No mod archives selected." }
            }
        }
    }
    val steamManifestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { selectedUris ->
        if (selectedUris.isNotEmpty()) {
            importingFiles = true
            importStatus = "Reading Steam manifest details…"
            importScope.launch {
                val imported = withContext(Dispatchers.IO) {
                    selectedUris.mapNotNull { uri ->
                        runCatching {
                            runCatching {
                                context.contentResolver.takePersistableUriPermission(
                                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }
                            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                                val limit = 256 * 1024
                                val buffer = CharArray(4096)
                                buildString {
                                    var total = 0
                                    while (total < limit) {
                                        val count = reader.read(buffer, 0, minOf(buffer.size, limit - total))
                                        if (count <= 0) break
                                        append(buffer, 0, count)
                                        total += count
                                    }
                                }
                            } ?: return@runCatching null
                            val name = Regex(""" "name"\s+"([^"]+)" """.trim()).find(raw)?.groupValues?.get(1)
                                ?: return@runCatching null
                            val installDir = Regex(""" "installdir"\s+"([^"]+)" """.trim()).find(raw)?.groupValues?.get(1)
                                ?: name
                            "$uri\t$name ($installDir)"
                        }.getOrNull()
                    }
                }
                if (imported.isNotEmpty()) {
                    importedGames = (importedGames + imported).distinctBy { it.substringBefore('\t') }
                    steamGames = steamGames + imported
                    prefs.edit().putStringSet("imported_games", importedGames.toSet())
                        .putStringSet("steam_games", steamGames).apply()
                }
                importingFiles = false
                importStatus = if (imported.isEmpty()) "No valid Steam manifests found." else "${imported.size} Steam game(s) added."
            }
        }
    }
    val tabs = listOf("Home", "Library", "Performance", "Settings")
    val tabIcons = listOf(Icons.Default.Home, Icons.Default.Gamepad, Icons.Default.Memory, Icons.Default.Settings)
    val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600

    MaterialTheme {
        Scaffold(
            containerColor = Night,
            bottomBar = {
                NavigationBar(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = Color(0xFF100D17),
                    contentColor = Purple
                ) {
                    tabs.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(tabIcons[index], contentDescription = label) },
                            label = { Text(label, fontSize = if (isTablet) 12.sp else 10.sp) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier.fillMaxSize().background(Night).padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isTablet) Modifier.widthIn(max = 1120.dp) else Modifier)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isTablet) 24.dp else 12.dp)
                ) {
                    Header()
                    when (selectedTab) {
                        0 -> HomeScreen(onLibrary = { selectedTab = 1 }, isTablet = isTablet)
                        1 -> LibraryScreen(
                            games = importedGames,
                            steamGames = steamGames,
                            importingFiles = importingFiles,
                            importStatus = importStatus,
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                            importedMods = importedMods,
                            modImportStatus = modImportStatus,
                            onImportMods = { modArchiveLauncher.launch(arrayOf("application/zip", "application/java-archive", "application/octet-stream")) },
                            onRemove = { entry ->
                                importedGames = importedGames.filterNot { it == entry }
                                steamGames = steamGames - entry
                                prefs.edit().putStringSet("imported_games", importedGames.toSet())
                                    .putStringSet("steam_games", steamGames).apply()
                            },
                            onMarkSteam = { entry ->
                                steamGames = if (entry in steamGames) steamGames - entry else steamGames + entry
                                prefs.edit().putStringSet("steam_games", steamGames).apply()
                            },
                            onImportSteamManifests = { steamManifestLauncher.launch(arrayOf("*/*")) },
                            onOpenController = { showController = true }
                        )
                        2 -> PerformanceSettingsScreen(
                            performanceProfile,
                            { performanceProfile = it; prefs.edit().putString("performance_profile", it).apply() },
                            resolutionScale,
                            { resolutionScale = it; prefs.edit().putInt("resolution_scale", it).apply() },
                            deviceRecommendation,
                            gameResolution,
                            { gameResolution = it; prefs.edit().putString("game_resolution", it).apply() },
                            fpsLimit,
                            { fpsLimit = it; prefs.edit().putString("fps_limit", it).apply() },
                            cpuEngine,
                            { cpuEngine = it; prefs.edit().putString("cpu_engine", it).apply() },
                            graphicsRenderer,
                            { graphicsRenderer = it; prefs.edit().putString("graphics_renderer", it).apply() },
                            framePacing,
                            { framePacing = it; prefs.edit().putString("frame_pacing", it).apply() },
                            adaptiveWorkload,
                            { adaptiveWorkload = it; prefs.edit().putBoolean("adaptive_workload", it).apply() },
                            isTablet
                        )
                        else -> ControlSettingsScreen(
                            controlLayout, { controlLayout = it; prefs.edit().putString("control_layout", it).apply() },
                            joystickScale, { joystickScale = it; prefs.edit().putFloat("joystick_scale", it).apply() },
                            buttonScale, { buttonScale = it; prefs.edit().putFloat("button_scale", it).apply() },
                            controlOpacity, { controlOpacity = it; prefs.edit().putFloat("control_opacity", it).apply() },
                            invertLook, { invertLook = it; prefs.edit().putBoolean("invert_look", it).apply() },
                            onReset = {
                                controlLayout = "Classic"
                                joystickScale = 1f
                                buttonScale = 1f
                                controlOpacity = 0.85f
                                invertLook = false
                                prefs.edit().putString("control_layout", "Classic")
                                    .putFloat("joystick_scale", 1f).putFloat("button_scale", 1f)
                                    .putFloat("control_opacity", 0.85f).putBoolean("invert_look", false).apply()
                            },
                            isTablet = isTablet
                        )
                    }
                }
            }
        }
        if (showController) {
            ControllerOverlay(
                onClose = { showController = false },
                buttonScale = buttonScale,
                joystickScale = joystickScale,
                opacity = controlOpacity,
                layout = controlLayout
            )
        }
    }
}

@Composable
private fun LibraryScreen(
    games: List<String>,
    steamGames: Set<String>,
    importingFiles: Boolean,
    importStatus: String,
    onImport: () -> Unit,
    importedMods: List<String>,
    modImportStatus: String,
    onImportMods: () -> Unit,
    onRemove: (String) -> Unit,
    onMarkSteam: (String) -> Unit,
    onImportSteamManifests: () -> Unit,
    onOpenController: () -> Unit
) {
    var libraryFilter by rememberSaveable { mutableStateOf("All Games") }
    val visibleGames = if (libraryFilter == "Steam Games") games.filter { it in steamGames } else games
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (importingFiles || importStatus.isNotBlank()) {
            Text(if (importingFiles) "IMPORTING IN BACKGROUND…" else importStatus,
                color = if (importingFiles) Purple else Muted, fontSize = 10.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("YOUR LIBRARY", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text("${games.size} imported file${if (games.size == 1) "" else "s"}", color = Muted, fontSize = 11.sp)
            }
            Button(
                onClick = onImport,
                colors = ButtonDefaults.buttonColors(containerColor = Violet),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("IMPORT GAME", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xFF28143D), Panel))).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("CUSTOM MOD MANAGER", color = Pink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text("Import ZIP or JAR mod packs, including files downloaded from Buzzheavier. Archives are extracted into DEV Emulator's private mod storage with path-traversal protection.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            Button(onClick = onImportMods, colors = ButtonDefaults.buttonColors(containerColor = Violet), shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(7.dp))
                Text("IMPORT MOD ARCHIVES")
            }
            if (modImportStatus.isNotBlank()) Text(modImportStatus, color = Muted, fontSize = 9.sp)
            Text("${importedMods.size} extracted mod archive(s)", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            importedMods.forEach { mod ->
                Row(Modifier.fillMaxWidth().background(Color(0xFF21182D), RoundedCornerShape(8.dp)).padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Gamepad, contentDescription = null, tint = Purple, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(mod, color = Color.White, fontSize = 10.sp, maxLines = 1)
                }
            }
            Text("Current archive extractor: ZIP and JAR only. RAR/7Z, automatic game-specific installation, and mod activation require additional engine/format support.", color = Muted, fontSize = 9.sp, lineHeight = 13.sp)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All Games", "Steam Games").forEach { filter ->
                val selected = libraryFilter == filter
                Text(
                    filter,
                    color = if (selected) Color.White else Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Violet else Panel)
                        .clickable { libraryFilter = filter }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        if (libraryFilter == "Steam Games") {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF182C50), Panel))).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text("STEAM GAMES", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("Import Steam appmanifest .acf files to add real game titles and install-folder names. You can usually find these in Steam's steamapps folder on a PC.", color = Muted, fontSize = 10.sp)
                Button(onClick = onImportSteamManifests, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF245A9A)), shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(7.dp))
                    Text("IMPORT STEAM MANIFESTS")
                }
            }
        }
        if (visibleGames.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF28143D), Panel)))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Gamepad, contentDescription = null, tint = Pink, modifier = Modifier.size(42.dp))
                Text("Your game library starts here", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text("Choose a game file from your device. Imported file access is remembered for this app.", color = Muted, fontSize = 11.sp)
                Button(onClick = onImport, colors = ButtonDefaults.buttonColors(containerColor = Violet), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(7.dp))
                    Text("BROWSE GAME FILES")
                }
                Text("Supported file examples: .exe, .msi, .zip, .7z and .iso", color = Muted, fontSize = 9.sp)
            }
        } else {
            visibleGames.forEach { entry ->
                val gameName = entry.substringAfter('\t', "Imported game file")
                val fileUri = entry.substringBefore('\t')
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF302044)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Gamepad, contentDescription = null, tint = Pink)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(gameName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(Uri.parse(fileUri).lastPathSegment ?: "Imported file", color = Muted, fontSize = 9.sp, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (entry in steamGames) "STEAM ✓" else "MARK STEAM", color = if (entry in steamGames) Color(0xFF80B7FF) else Purple,
                            fontSize = 8.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onMarkSteam(entry) }.padding(6.dp))
                        Text("REMOVE", color = Pink, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onRemove(entry) }.padding(6.dp))
                    }
                }
            }
            Button(onClick = onImport, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF30233D)), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(7.dp))
                Text("IMPORT MORE FILES")
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("PLAYSTATION-STYLE TOUCH CONTROLLER", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Text("Open the on-screen controller layout to test its touch buttons.", color = Muted, fontSize = 11.sp)
            Button(onClick = onOpenController, colors = ButtonDefaults.buttonColors(containerColor = Violet), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Gamepad, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("OPEN CONTROLLER OVERLAY")
            }
        }
        Text(
            "Steam manifest import stores game metadata only. Launching Windows games and Steam account syncing are not available until the compatibility runtime and official Steam integration are implemented.",
            color = Muted, fontSize = 10.sp, lineHeight = 15.sp
        )
    }
}

@Composable
private fun ControllerOverlay(
    onClose: () -> Unit,
    buttonScale: Float,
    joystickScale: Float,
    opacity: Float,
    layout: String
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        var pressed by remember { mutableStateOf("") }
        val alpha = opacity.coerceIn(0.2f, 1f)
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Color(0xE6080610)).padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            val fit = minOf((maxWidth / 740.dp), (maxHeight / 300.dp), 1f).coerceIn(0.55f, 1f)
            val faceSize = (42f * buttonScale * fit).coerceIn(27f, 48f).dp
            val shoulderSize = faceSize * 0.78f
            val stickSize = (94f * joystickScale * fit).coerceIn(58f, 104f).dp
            Text("DEV CONTROLLER", color = Purple, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp))
            Text("✕", color = Color.White, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).clickable { onClose() }.padding(horizontal = 10.dp, vertical = 2.dp))
            Row(
                Modifier.fillMaxWidth().align(Alignment.Center).padding(top = 14.dp, bottom = 30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        ControllerPadButton("L1", pressed, { pressed = "L1" }, shoulderSize, alpha)
                        ControllerPadButton("L2", pressed, { pressed = "L2" }, shoulderSize, alpha)
                    }
                    ControllerStick(stickSize, pressed == "LEFT STICK", { pressed = "LEFT STICK" }, alpha)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ControllerPadButton("↑", pressed, { pressed = "↑" }, faceSize * 0.68f, alpha)
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            ControllerPadButton("←", pressed, { pressed = "←" }, faceSize * 0.68f, alpha)
                            ControllerPadButton("↓", pressed, { pressed = "↓" }, faceSize * 0.68f, alpha)
                            ControllerPadButton("→", pressed, { pressed = "→" }, faceSize * 0.68f, alpha)
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        ControllerPadButton("R1", pressed, { pressed = "R1" }, shoulderSize, alpha)
                        ControllerPadButton("R2", pressed, { pressed = "R2" }, shoulderSize, alpha)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ControllerStick(stickSize, pressed == "RIGHT STICK", { pressed = "RIGHT STICK" }, alpha)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ControllerPadButton("△", pressed, { pressed = "△" }, faceSize, alpha)
                                ControllerPadButton("○", pressed, { pressed = "○" }, faceSize, alpha)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ControllerPadButton("□", pressed, { pressed = "□" }, faceSize, alpha)
                                ControllerPadButton("✕", pressed, { pressed = "✕" }, faceSize, alpha)
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ControllerPadButton("SHARE", pressed, { pressed = "SHARE" }, (faceSize * 1.12f).coerceAtMost(52.dp), alpha)
                ControllerPadButton("OPTIONS", pressed, { pressed = "OPTIONS" }, (faceSize * 1.12f).coerceAtMost(52.dp), alpha)
                Text(pressed.ifEmpty { "READY" }, color = Muted, fontSize = 8.sp)
            }
        }
    }
}

@Composable
private fun ControllerPadButton(label: String, pressed: String, onPress: () -> Unit, size: androidx.compose.ui.unit.Dp, alpha: Float) {
    Box(Modifier.size(size).clip(CircleShape).background(if (pressed == label) Pink.copy(alpha = alpha) else Purple.copy(alpha = alpha * 0.28f)).clickable { onPress() }, contentAlignment = Alignment.Center) {
        Text(label, color = Color.White.copy(alpha = alpha), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun ControllerStick(size: androidx.compose.ui.unit.Dp, active: Boolean, onPress: () -> Unit, alpha: Float) {
    Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF241934).copy(alpha = alpha)).clickable { onPress() }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.48f).clip(CircleShape).background((if (active) Pink else Purple).copy(alpha = alpha)))
    }
}

@Composable
private fun Header() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                .background(Brush.linearGradient(listOf(Purple, Violet, Pink))),
            contentAlignment = Alignment.Center
        ) {
            Text("D", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text("DEV EMULATOR", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
            Text("PLAY BEYOND LIMITS", color = Purple, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.clip(CircleShape).background(Color(0xFF18251D)).padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF39D98A)))
                Spacer(Modifier.width(6.dp))
                Text("BETA", color = Color(0xFF7DE6AD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HomeScreen(onLibrary: () -> Unit, isTablet: Boolean) {
    if (isTablet) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HeroCard(onLibrary)
                SectionTitle("QUICK ACCESS", "SHORTCUTS")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("Add game", "Import a game", Icons.Default.Add, Modifier.weight(1f))
                    QuickTile("Device", "Check hardware", Icons.Default.Memory, Modifier.weight(1f))
                }
            }
            Column(Modifier.weight(0.85f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("YOUR LIBRARY", "0 GAMES")
                LibraryEmptyCard()
                SectionTitle("DEVICE OVERVIEW", "DETECTED LOCALLY")
                DeviceCard()
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroCard(onLibrary)
            SectionTitle("QUICK ACCESS", "SHORTCUTS")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile("Add game", "Import a game", Icons.Default.Add, Modifier.weight(1f))
                QuickTile("Device", "Check hardware", Icons.Default.Memory, Modifier.weight(1f))
            }
            SectionTitle("YOUR LIBRARY", "0 GAMES")
            LibraryEmptyCard()
            SectionTitle("DEVICE OVERVIEW", "DETECTED LOCALLY")
            DeviceCard()
            Text("DEV Emulator • Early development build", color = Color(0xFF716A7D), fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp))
        }
    }
}

@Composable
private fun HeroCard(onLibrary: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF291044), Color(0xFF130D20), Color(0xFF09080E))))
             .padding(14.dp)
    ) {
        Column {
            Text("YOUR PC GAMES.\\nON ANDROID.", color = Color.White, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Text("A new way to explore your PC game library.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(17.dp))
            Button(onClick = onLibrary, colors = ButtonDefaults.buttonColors(containerColor = Violet), shape = RoundedCornerShape(13.dp)) {
                Icon(Icons.Default.Gamepad, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("OPEN GAME LIBRARY", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LibraryEmptyCard() {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Gamepad, contentDescription = null, tint = Purple, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(9.dp))
            Text("Your library is waiting", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Import compatible PC games to get started.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SectionTitle(title: String, trailing: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        Spacer(Modifier.weight(1f))
        Text(trailing, color = Purple, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QuickTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).background(Panel).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF302044)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Pink, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column {
            Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun DeviceCard() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Panel).padding(15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Memory, contentDescription = null, tint = Purple)
            Spacer(Modifier.width(9.dp))
            Text("Android device", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text("DETECTION PENDING", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text("Hardware details will be detected on your phone.", color = Muted, fontSize = 11.sp)
    }
}

private data class DeviceRecommendation(
    val profile: String,
    val resolution: Int,
    val cpuCores: Int,
    val abi: String,
    val hardwareHint: String,
    val reason: String
)

private fun detectDeviceRecommendation(context: android.content.Context): DeviceRecommendation {
    val manager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
    val ramGb = (memory.totalMem / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(1)
    val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
    val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.orEmpty() else Build.HARDWARE.orEmpty()
    val hardwareText = "${Build.MANUFACTURER} ${Build.MODEL} $soc".lowercase()
    val maliOrMediatek = hardwareText.contains("mali") || hardwareText.contains("mediatek") ||
        hardwareText.contains("mt6789") || hardwareText.contains("helio g99")
    val lowTier = manager.isLowRamDevice || ramGb <= 4 || cores <= 4
    val midTier = !lowTier && (ramGb <= 6 || cores <= 6 || maliOrMediatek)
    val profile = when { lowTier -> "Battery saver"; midTier -> "Balanced"; else -> "Performance" }
    val resolution = when { lowTier -> 50; midTier -> 75; else -> 100 }
    val reason = when {
        lowTier -> "Conservative preset for limited memory or CPU capacity. Start with lighter games and lower graphics."
        midTier -> "Balanced preset to reduce graphics workload while retaining a responsive experience."
        else -> "Higher starting preset based on reported memory and CPU capacity. Reduce it if a game stutters or heats up."
    }
    val hint = when {
        maliOrMediatek -> "MediaTek/Mali-family hint; graphics compatibility must be tested"
        hardwareText.contains("adreno") || hardwareText.contains("qualcomm") -> "Qualcomm/Adreno-family hint; driver support varies"
        else -> "Graphics chipset not reliably identified by Android"
    }
    return DeviceRecommendation(profile, resolution, cores, abi, hint, reason)
}

@Composable
private fun SettingChoices(
    title: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    note: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, color = Purple, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
        options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                pair.forEach { option ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                            .background(if (selected == option) Violet else Color(0xFF211B2B))
                            .clickable { onSelected(option) }
                            .padding(horizontal = 8.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(option, color = if (selected == option) Color.White else Muted,
                            fontSize = 9.sp, fontWeight = if (selected == option) FontWeight.Bold else FontWeight.Medium)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Text("Selected: $selected", color = Pink, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(note, color = Muted, fontSize = 9.sp, lineHeight = 13.sp)
    }
}

@Composable
private fun PerformanceSettingsScreen(
    selectedProfile: String,
    onProfileSelected: (String) -> Unit,
    resolutionScale: Int,
    onResolutionScaleChange: (Int) -> Unit,
    recommendation: DeviceRecommendation,
    gameResolution: String,
    onGameResolutionChange: (String) -> Unit,
    fpsLimit: String,
    onFpsLimitChange: (String) -> Unit,
    cpuEngine: String,
    onCpuEngineChange: (String) -> Unit,
    graphicsRenderer: String,
    onGraphicsRendererChange: (String) -> Unit,
    framePacing: String,
    onFramePacingChange: (String) -> Unit,
    adaptiveWorkload: Boolean,
    onAdaptiveWorkloadChange: (Boolean) -> Unit,
    isTablet: Boolean
) {
    val context = LocalContext.current
    val activityManager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as ActivityManager
    val memoryInfo = android.app.ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
    val totalRamGb = (memoryInfo.totalMem / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(1)
    val deviceLabel = listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Android device" }

    val profiles = listOf(
        Triple("Battery saver", "Prioritizes lower power use and a cooler device.", "LOW POWER"),
        Triple("Balanced", "A middle-ground preset for everyday use.", "RECOMMENDED"),
        Triple("Performance", "Prioritizes responsiveness when the device has room.", "HIGHER LOAD"),
        Triple("eSports", "A low-distraction preset designed for responsive gameplay sessions.", "LOW OVERHEAD")
    )

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("PERFORMANCE SETTINGS", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "Choose how DEV Emulator should prioritize your device.",
            color = Muted,
            fontSize = 13.sp
        )

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF29183B), Panel))).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text("DEVICE DETECTED", color = Pink, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(deviceLabel, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Android ${Build.VERSION.RELEASE}  •  ${totalRamGb} GB RAM (reported)", color = Muted, fontSize = 11.sp)
            Text("Recommended: ${recommendation.profile} • ${recommendation.resolution}% resolution",
                color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("CPU: ${recommendation.cpuCores} logical cores • ABI: ${recommendation.abi} • ${recommendation.hardwareHint}",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            Text(recommendation.reason, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            Button(
                onClick = {
                    onProfileSelected(recommendation.profile)
                    onResolutionScaleChange(recommendation.resolution)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Violet),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("APPLY RECOMMENDED SETTINGS", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "Recommendations use Android-reported RAM, CPU core count and device/ABI hints. They are starting points, not benchmarks. Actual game tuning requires the emulator engine.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
        }

        if (isTablet) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                profiles.forEach { profile ->
                    ProfileCard(
                        profile = profile,
                        selected = selectedProfile == profile.first,
                        onClick = { onProfileSelected(profile.first) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            profiles.forEach { profile ->
                ProfileCard(
                    profile = profile,
                    selected = selectedProfile == profile.first,
                    onClick = { onProfileSelected(profile.first) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Panel).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("GAME RESOLUTION SCALE", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text("Lower rendering resolution can improve speed on supported games, at the cost of a softer image.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(100, 75, 50, 25).forEach { scale ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (resolutionScale == scale) Violet else Color(0xFF211B2B))
                            .clickable { onResolutionScaleChange(scale) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${scale}%", color = if (resolutionScale == scale) Color.White else Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text("Selected: ${resolutionScale}% of the game's target render resolution", color = Pink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Saved preference only for now. It will change actual game rendering after the graphics/emulation engine is integrated.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF29183B), Panel))).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("ADVANCED EMULATOR SETTINGS", color = Pink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text("Saved configuration for the future game runtime. Options are not applied to game execution until a compatible engine is connected.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            SettingChoices("GAME RESOLUTION", gameResolution,
                listOf("Native (device resolution)", "1920 × 1080", "1600 × 900", "1280 × 720", "960 × 540"),
                onGameResolutionChange, "Native selection follows the device's reported screen size when a renderer is available.")
            SettingChoices("FPS LIMIT", fpsLimit,
                listOf("30 FPS", "60 FPS", "100 FPS", "120 FPS", "144 FPS", "Unlimited FPS"),
                onFpsLimitChange, "60 FPS is selected by default. Actual frame limiting requires runtime support.")
            SettingChoices("CPU TRANSLATION ENGINE", cpuEngine,
                listOf("Auto", "Box64", "Box86"),
                onCpuEngineChange, "Auto is selected. Box64/Box86 cannot run until their native runtime components are integrated.")
            SettingChoices("GRAPHICS RENDERER", graphicsRenderer,
                listOf("Auto", "VirGL", "Zink", "Turnip (supported Adreno devices)", "System compatible renderer"),
                onGraphicsRendererChange, "Auto is selected. Renderer availability depends on the device, drivers and engine build.")
            SettingChoices("FRAME PACING", framePacing,
                listOf("Stable (recommended)", "Performance"),
                onFramePacingChange, "Stable pacing prioritizes even frame delivery over chasing peak FPS. Requires engine support.")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF211B2B))
                    .clickable { onAdaptiveWorkloadChange(!adaptiveWorkload) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("ADAPTIVE WORKLOAD", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Allow a compatible runtime to lower rendering workload when performance drops.", color = Muted, fontSize = 9.sp, lineHeight = 13.sp)
                }
                Text(if (adaptiveWorkload) "ON" else "OFF", color = if (adaptiveWorkload) Pink else Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text("Recommended setup: 60 FPS + Stable frame pacing + Adaptive workload ON. This is a saved runtime profile, not a live FPS guarantee.", color = Pink, fontSize = 10.sp, lineHeight = 15.sp)
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF20152B)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text("ENGINE STATUS", color = Pink, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Text(
                "Performance profiles, FPS limit, frame pacing, adaptive workload and renderer choices are saved runtime preferences. They do not change game FPS or rendering until a compatible emulation engine is integrated and tested.",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 17.sp
            )
        }
        Text(
            "Selected: $selectedProfile",
            color = Purple,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ProfileCard(
    profile: Triple<String, String, String>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Color(0xFF29183B) else Panel)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                profile.first,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Text("ACTIVE", color = Pink, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Text(profile.second, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        Text(profile.third, color = Purple, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        if (selected) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Purple))
        }
    }
}

@Composable
private fun ControlSettingsScreen(
    layout: String,
    onLayoutChange: (String) -> Unit,
    joystickScale: Float,
    onJoystickScaleChange: (Float) -> Unit,
    buttonScale: Float,
    onButtonScaleChange: (Float) -> Unit,
    opacity: Float,
    onOpacityChange: (Float) -> Unit,
    invertLook: Boolean,
    onInvertLookChange: (Boolean) -> Unit,
    onReset: () -> Unit,
    isTablet: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Text("CONTROL SETTINGS", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Customize your on-screen controller layout and touch controls.", color = Muted, fontSize = 13.sp)

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("LAYOUT PRESET", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Classic", "Compact", "Wide").forEach { option ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (layout == option) Color(0xFF392052) else Color(0xFF211B2B))
                            .clickable { onLayoutChange(option) }.padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(option, color = if (layout == option) Color.White else Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text("Preview", color = Muted, fontSize = 10.sp)
            ControlPreview(layout, joystickScale, buttonScale, opacity, invertLook)
        }

        if (isTablet) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SliderSetting("Joystick size", joystickScale, "Small", "Large", onJoystickScaleChange)
                    SliderSetting("Button size", buttonScale, "Small", "Large", onButtonScaleChange)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SliderSetting("Control opacity", opacity, "Transparent", "Solid", onOpacityChange, 0.2f..1f)
                    ToggleSetting("Invert look axis", invertLook, onInvertLookChange)
                }
            }
        } else {
            SliderSetting("Joystick size", joystickScale, "Small", "Large", onJoystickScaleChange)
            SliderSetting("Button size", buttonScale, "Small", "Large", onButtonScaleChange)
            SliderSetting("Control opacity", opacity, "Transparent", "Solid", onOpacityChange)
            ToggleSetting("Invert look axis", invertLook, onInvertLookChange)
        }

        Button(
            onClick = onReset,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF30233D)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("RESET CONTROLS", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "Note: These settings currently save your control preferences and preview the layout. They will affect gameplay once the on-screen controller is connected to the emulator engine.",
            color = Muted,
            fontSize = 10.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun SliderSetting(
    title: String,
    value: Float,
    lowLabel: String,
    highLabel: String,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0.5f..1.5f
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${(value * 100).toInt()}%", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = value.coerceIn(valueRange.start, valueRange.endInclusive), onValueChange = onValueChange, valueRange = valueRange)
        Row {
            Text(lowLabel, color = Muted, fontSize = 9.sp)
            Spacer(Modifier.weight(1f))
            Text(highLabel, color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun ToggleSetting(title: String, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)
            .clickable { onToggle(!enabled) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(if (enabled) "Enabled" else "Disabled", color = Muted, fontSize = 10.sp)
        }
        Text(if (enabled) "ON" else "OFF", color = if (enabled) Pink else Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun ControlPreview(layout: String, joystickScale: Float, buttonScale: Float, opacity: Float, invertLook: Boolean) {
    val alpha = opacity.coerceIn(0.2f, 1f)
    val joystickSize = (58 * joystickScale).coerceIn(38f, 92f).dp
    val buttonSize = (38 * buttonScale).coerceIn(28f, 64f).dp
    Row(
        Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0B0910)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(joystickSize).clip(CircleShape)
                .background(Purple.copy(alpha = alpha * 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(joystickSize * 0.42f).clip(CircleShape).background(Purple.copy(alpha = alpha)))
        }
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (layout == "Compact") 5.dp else if (layout == "Wide") 14.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("A", "B", "X", "Y").forEach { label ->
                    Box(
                        Modifier.size(buttonSize).clip(CircleShape)
                            .background(Pink.copy(alpha = alpha * 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White.copy(alpha = alpha), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(if (invertLook) "LOOK: INVERTED" else "LOOK: NORMAL", color = Muted, fontSize = 8.sp)
        }
    }
}

@Composable
private fun SimpleScreen(title: String, description: String) {
    Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
        Text(title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text(description, color = Muted, fontSize = 13.sp)
    }
}
