package com.armsx2.ui.rumble

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.armsx2.CustomDriver
import com.armsx2.EmuState
import com.armsx2.GpuInfo
import com.armsx2.config.ConfigStore
import com.armsx2.config.RumbleProfiles
import com.armsx2.config.Settings
import com.armsx2.config.SettingsScope
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.bios.BiosManagerViewModel
import com.armsx2.ui.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kr.co.iefriends.pcsx2.NativeApp

/**
 * Rumble frontend (Addendum v3): a fully custom Android UI for this single-game build.
 * No stock ARMSX2 screen is user-facing any more — Home/library, the settings hub,
 * About and the onboarding wizard are all replaced by the composables in this file.
 *
 * Function is NOT re-implemented: the wizard drives the stock [BiosManagerViewModel]
 * (same BIOS copy/validation/selection the core boots from), settings write through
 * [ConfigStore.save] in Game scope for [RumbleProfiles.SERIAL] — the exact store the
 * stock screens use and the one `MainActivityRuntime.applyRendererPrefs` resolves via
 * [ConfigStore.resolveForGame] at boot — and games launch through
 * [MainActivityRuntime.launchGame] / [HomeViewModel.launch], same as the stock Home.
 */

private val RumbleOrange = Color(0xFFFF7A00)

private enum class RumblePage { Main, Wizard, Settings, About }

/** Root of the custom frontend, hosted at AppRoute.Home (every stock route renders this too). */
@Composable
fun RumbleApp() {
    var page by remember { mutableStateOf(RumblePage.Main) }
    BackHandler(enabled = page != RumblePage.Main) { page = RumblePage.Main }
    when (page) {
        RumblePage.Main -> RumbleMainScreen(
            onOpenWizard = { page = RumblePage.Wizard },
            onOpenSettings = { page = RumblePage.Settings },
            onOpenAbout = { page = RumblePage.About },
        )
        RumblePage.Wizard -> RumbleWizardContent(
            title = "Ubah BIOS / ISO",
            doneLabel = "Selesai",
            onDone = { page = RumblePage.Main },
        )
        RumblePage.Settings -> RumbleSettingsScreen(onBack = { page = RumblePage.Main })
        RumblePage.About -> RumbleAboutScreen(onBack = { page = RumblePage.Main })
    }
}

@Composable
private fun RumbleMainScreen(
    onOpenWizard: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val homeViewModel: HomeViewModel = viewModel()
    val game = homeViewModel.state.value.allGames.firstOrNull { it.serial == RumbleProfiles.SERIAL }
    var biosOk by remember { mutableStateOf(RumbleProfiles.hasBios(context)) }
    var isoUri by remember { mutableStateOf(RumbleProfiles.storedIsoUri()) }
    var isoName by remember { mutableStateOf(RumbleProfiles.storedIsoName()) }
    var profile by remember { mutableStateOf(RumbleProfiles.currentProfile()) }

    LaunchedEffect(Unit) {
        biosOk = RumbleProfiles.hasBios(context)
        isoUri = RumbleProfiles.storedIsoUri()
        isoName = RumbleProfiles.storedIsoName()
        profile = RumbleProfiles.currentProfile()
        RumbleProfiles.refreshSetupState(context, game != null)
    }

    val canBoot = biosOk && (game != null || isoUri != null)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            "DIGIMON RUMBLE ARENA 2",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = RumbleOrange,
        )
        Text(
            "Versi kustom oleh Abiqnurmagedov",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "BIOS: " + if (biosOk) (MainActivityRuntime.bios.value?.substringAfterLast('/') ?: "terpasang") else "BELUM DIPILIH",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Game: " + (game?.title ?: isoName ?: "BELUM DIPILIH"),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Profil: ${profile.label} — ${profile.blurb}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Button(
            onClick = {
                if (game != null) homeViewModel.launch(game)
                else isoUri?.let { MainActivityRuntime.launchGame(it) }
            },
            enabled = canBoot,
            colors = ButtonDefaults.buttonColors(containerColor = RumbleOrange, contentColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Text("▶  MAIN", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        if (!canBoot) {
            Text(
                "Selesaikan wizard dulu: pilih BIOS dan file ISO game.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Button(onClick = onOpenWizard, modifier = Modifier.fillMaxWidth()) {
                Text("Buka Wizard BIOS / ISO")
            }
        }

        Text("Profil performa", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RumbleProfiles.RumbleProfile.entries.forEach { p ->
                FilterChip(
                    selected = profile == p,
                    onClick = {
                        RumbleProfiles.setProfile(p, context)
                        profile = p
                    },
                    label = { Text(p.label) },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("⚙  Setting")
        }
        OutlinedButton(onClick = onOpenWizard, modifier = Modifier.fillMaxWidth()) {
            Text("Ganti BIOS / ISO")
        }
        OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) {
            Text("Tentang & Kredit")
        }
    }
}

/**
 * First-run setup gate: MainActivityRuntime shows this instead of the stock
 * OnboardingScreen while its `setupComplete` pref is false. Finishing calls
 * [MainActivityRuntime.finishSetup] — the same call the stock wizard ends with —
 * so the runtime flips to the main UI and kicks off core init exactly as before.
 * With no data folder chosen the core uses app-private storage (the stock
 * wizard's own default), which is where the BIOS import copies to anyway.
 */
@Composable
fun RumbleSetupWizard() {
    RumbleWizardContent(
        title = "Selamat datang!",
        doneLabel = "Selesai — Mulai",
        onDone = { MainActivityRuntime.finishSetup() },
    )
}

@Composable
private fun RumbleWizardContent(
    title: String,
    doneLabel: String,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val biosVm: BiosManagerViewModel = viewModel()
    val biosState = biosVm.state.value
    var isoName by remember { mutableStateOf(RumbleProfiles.storedIsoName()) }

    LaunchedEffect(Unit) {
        biosVm.refresh()
        isoName = RumbleProfiles.storedIsoName()
    }

    val biosOk = !MainActivityRuntime.bios.value.isNullOrBlank() || biosState.items.any { it.selected }
    val isoOk = RumbleProfiles.storedIsoUri() != null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = RumbleOrange)
        Text(
            "Digimon Rumble Arena 2 — versi kustom oleh Abiqnurmagedov.\n" +
                "Dua langkah sekali saja, setelah itu tersimpan permanen:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // ---- Step 1: BIOS ----
        RumbleSectionCard("1 · BIOS PlayStation 2") {
            if (biosState.busy) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.height(18.dp))
                    Text("Memproses BIOS…")
                }
            }
            biosState.items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        (if (item.selected) "● " else "○ ") + item.file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (!item.selected) {
                        OutlinedButton(onClick = { biosVm.select(item.file) }) { Text("Pakai") }
                    }
                }
            }
            if (biosState.items.isEmpty() && !biosState.busy) {
                Text("Belum ada BIOS. Pilih file BIOS PS2 kamu (mis. scph-xxxx.bin).", style = MaterialTheme.typography.bodySmall)
            }
            BiosPickButton(biosVm)
            biosState.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Text(
                if (biosOk) "✓ BIOS siap." else "BIOS wajib ada agar game bisa jalan.",
                style = MaterialTheme.typography.bodySmall,
                color = if (biosOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ---- Step 2: ISO ----
        RumbleSectionCard("2 · File game (ISO)") {
            Text(
                "Game: " + (isoName ?: "BELUM DIPILIH"),
                style = MaterialTheme.typography.bodyMedium,
            )
            IsoPickButton("Pilih file ISO game") { isoName = RumbleProfiles.storedIsoName() }
            Text(
                if (isoOk) "✓ ISO tersimpan." else "Pilih file .iso / .bin / .chd Digimon Rumble Arena 2 (USA).",
                style = MaterialTheme.typography.bodySmall,
                color = if (isoOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(
            onClick = onDone,
            enabled = biosOk && isoOk,
            colors = ButtonDefaults.buttonColors(containerColor = RumbleOrange, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(doneLabel, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "BIOS dan ISO berasal dari perangkat kamu sendiri dan tidak disertakan di dalam aplikasi ini.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BiosPickButton(biosVm: BiosManagerViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) biosVm.import(uri)
    }
    Button(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
        Text("Pilih file BIOS")
    }
}

@Composable
private fun IsoPickButton(label: String, onPicked: () -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "game.iso"
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in setOf("iso", "bin", "chd", "cso")) {
            Toast.makeText(context, "Pilih file game .iso / .bin / .chd", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        RumbleProfiles.storeIso(context, uri, name)
        onPicked()
    }
    Button(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
        Text(label)
    }
}

@Composable
private fun RumbleSectionCard(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/**
 * Custom settings screen. Every control edits the [Settings] resolved for
 * [RumbleProfiles.SERIAL] and persists through [ConfigStore.save] in Game scope —
 * the same single entry point the stock settings tabs use (via InGameOverlay.saveSettings) —
 * then regenerates the per-game INI exactly like InGameOverlay does, so the core
 * (which resolves these overrides at boot in applyRendererPrefs) really runs them.
 */
@Composable
fun RumbleSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(ConfigStore.resolveForDisplay(RumbleProfiles.SERIAL)) }
    var previous by remember { mutableStateOf(settings) }

    fun update(next: Settings) {
        ConfigStore.save(SettingsScope.Game, RumbleProfiles.SERIAL, next, previous)
        previous = next
        settings = next
        // Mirror InGameOverlay.saveSettings' post-save steps: refresh the native per-game
        // INI from what is now stored, and if a game is running re-apply it live.
        runCatching {
            if (MainActivityRuntime.eState.value == EmuState.STOPPED) {
                ConfigStore.resolveForGame(RumbleProfiles.SERIAL)
                    .writeGameSettingsIni(ConfigStore.loadGlobal(), RumbleProfiles.SERIAL)
            } else {
                ConfigStore.resolveForGame(RumbleProfiles.SERIAL)
                    .writeGameSettingsIni(ConfigStore.loadGlobal(), claimsFor = RumbleProfiles.SERIAL)
                NativeApp.reloadGameSettingsLayer()
                ConfigStore.resolveForGame(RumbleProfiles.SERIAL).applyTo()
                runCatching { com.armsx2.ui.InGameOverlay.reapplyOsdMode() }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onBack) { Text("‹ Kembali") }
            Text("Setting", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Text(
            "Setting khusus Digimon Rumble Arena 2 — tersimpan permanen dan langsung dipakai core saat game jalan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        RumbleSectionCard("Profil performa") {
            var profile by remember { mutableStateOf(RumbleProfiles.currentProfile()) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RumbleProfiles.RumbleProfile.entries.forEach { p ->
                    FilterChip(
                        selected = profile == p,
                        onClick = {
                            RumbleProfiles.setProfile(p, context)
                            profile = p
                            val fresh = ConfigStore.resolveForDisplay(RumbleProfiles.SERIAL)
                            settings = fresh
                            previous = fresh
                        },
                        label = { Text(p.label) },
                    )
                }
            }
            Text(profile.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        RumbleSectionCard("Grafik") {
            RumbleChipRow(
                label = "Renderer",
                options = listOf("Otomatis", "Vulkan", "OpenGL", "Software"),
                selectedIndex = listOf("auto", "vulkan", "opengl", "software").indexOf(settings.output.renderer).coerceAtLeast(0),
                onSelect = { i ->
                    val id = listOf("auto", "vulkan", "opengl", "software")[i]
                    update(settings.copy(output = settings.output.copy(renderer = id)))
                },
            )
            RumbleChipRow(
                label = "Resolusi internal",
                options = listOf("1x (native)", "1.5x", "2x", "3x"),
                selectedIndex = listOf(1.0f, 1.5f, 2.0f, 3.0f).indexOf(settings.output.upscaleFloat).coerceAtLeast(0),
                onSelect = { i ->
                    update(settings.copy(output = settings.output.copy(upscaleFloat = listOf(1.0f, 1.5f, 2.0f, 3.0f)[i])))
                },
            )
            RumbleChipRow(
                label = "Blending accuracy",
                options = listOf("Minimum", "Dasar", "Sedang", "Tinggi"),
                selectedIndex = settings.graphics.accurateBlendingUnit.coerceIn(0, 3),
                onSelect = { i -> update(settings.copy(graphics = settings.graphics.copy(accurateBlendingUnit = i))) },
            )
            RumbleChipRow(
                label = "Texture filtering",
                options = listOf("Nearest", "Bilinear PS2", "Bilinear Paksa", "Bilinear Paksa+"),
                selectedIndex = settings.graphics.textureFiltering.coerceIn(0, 3),
                onSelect = { i -> update(settings.copy(graphics = settings.graphics.copy(textureFiltering = i))) },
            )
            RumbleChipRow(
                label = "Texture preloading",
                options = listOf("Mati", "Sebagian", "Penuh"),
                selectedIndex = settings.graphics.texturePreloading.coerceIn(0, 2),
                onSelect = { i -> update(settings.copy(graphics = settings.graphics.copy(texturePreloading = i))) },
            )
            RumbleChipRow(
                label = "Anisotropic filtering",
                options = listOf("Mati", "2x", "4x", "8x", "16x"),
                selectedIndex = listOf(0, 2, 4, 8, 16).indexOf(settings.hwFixes.maxAnisotropy).coerceAtLeast(0),
                onSelect = { i -> update(settings.copy(hwFixes = settings.hwFixes.copy(maxAnisotropy = listOf(0, 2, 4, 8, 16)[i]))) },
            )
            RumbleSwitchRow("HW mipmapping", settings.graphics.hwMipmap) {
                update(settings.copy(graphics = settings.graphics.copy(hwMipmap = it)))
            }
            RumbleSwitchRow("GPU palette conversion", settings.hwFixes.gpuPaletteConversion) {
                update(settings.copy(hwFixes = settings.hwFixes.copy(gpuPaletteConversion = it)))
            }
            RumbleSwitchRow("Disable partial invalidation", settings.hwFixes.disablePartialInvalidation) {
                update(settings.copy(hwFixes = settings.hwFixes.copy(disablePartialInvalidation = it)))
            }
            RumbleSwitchRow("Anti-blur", settings.display.antiBlur) {
                update(settings.copy(display = settings.display.copy(antiBlur = it)))
            }
            RumbleSwitchRow("VSync", settings.display.vsyncEnable) {
                update(settings.copy(display = settings.display.copy(vsyncEnable = it)))
            }
        }

        RumbleSectionCard("Emulasi (CPU)") {
            RumbleChipRow(
                label = "EE cycle rate",
                options = listOf("-2", "-1", "0 (normal)", "+1", "+2"),
                selectedIndex = (settings.cpu.eeCycleRate + 2).coerceIn(0, 4),
                onSelect = { i -> update(settings.copy(cpu = settings.cpu.copy(eeCycleRate = i - 2))) },
            )
            RumbleSwitchRow("MTVU (multi-threaded VU1)", settings.cpu.mtvu) {
                update(settings.copy(cpu = settings.cpu.copy(mtvu = it)))
            }
            RumbleSwitchRow("VU1 instant", settings.cpu.vu1Instant) {
                update(settings.copy(cpu = settings.cpu.copy(vu1Instant = it)))
            }
            RumbleSwitchRow("Fast CDVD", settings.cpu.fastCDVD) {
                update(settings.copy(cpu = settings.cpu.copy(fastCDVD = it)))
            }
        }

        RumbleSectionCard("Overlay di dalam game") {
            RumbleSwitchRow("Tampilkan FPS", settings.osd.osdShowFps) {
                update(settings.copy(osd = settings.osd.copy(osdShowFps = it)))
            }
            RumbleSwitchRow("Tampilkan kecepatan (%)", settings.osd.osdShowSpeed) {
                update(settings.copy(osd = settings.osd.copy(osdShowSpeed = it)))
            }
            RumbleSwitchRow("Tampilkan resolusi", settings.osd.osdShowResolution) {
                update(settings.copy(osd = settings.osd.copy(osdShowResolution = it)))
            }
        }

        RumbleDriverSection(settings, ::update)
    }
}

@Composable
private fun RumbleDriverSection(settings: Settings, update: (Settings) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf(CustomDriver.listInstalled(context)) }
    var remote by remember { mutableStateOf<List<CustomDriver.RemoteDriver>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val gpuModel = remember { GpuInfo.rendererName() }
    val globalDriverId = remember(settings) { ConfigStore.loadGlobal().output.customDriverId }
    val effectiveId = CustomDriver.effectiveId(settings.output.customDriverId, globalDriverId, installed.map { it.id })

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val d = withContext(Dispatchers.IO) { runCatching { CustomDriver.installFromUri(context, uri) }.getOrNull() }
            installed = CustomDriver.listInstalled(context)
            busy = false
            Toast.makeText(
                context,
                if (d != null) "Driver terpasang: ${d.name}" else "File itu bukan paket driver yang valid.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    RumbleSectionCard("Driver grafis (Vulkan)") {
        Text(
            "GPU: " + (gpuModel ?: "tidak diketahui"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Driver sistem selalu aman. Driver kustom (mis. MaliSX2 untuk Mali, Turnip untuk Adreno) " +
                "dipakai core lewat mekanisme bawaan ARMSX2 dan berlaku saat game dimulai ulang.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RumbleDriverRow(
            title = "Driver sistem (bawaan)",
            subtitle = "Tanpa driver kustom",
            selected = effectiveId == null,
            onClick = { update(settings.copy(output = settings.output.copy(customDriverId = ""))) },
        )
        installed.forEach { driver ->
            RumbleDriverRow(
                title = driver.name,
                subtitle = listOf(driver.vendor, driver.version).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Terpasang" },
                selected = effectiveId == driver.id,
                onClick = { update(settings.copy(output = settings.output.copy(customDriverId = driver.id))) },
                onDelete = {
                    runCatching { CustomDriver.delete(driver) }
                    installed = CustomDriver.listInstalled(context)
                },
            )
        }
        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.height(18.dp))
                Text("Memproses driver…")
            }
        }
        OutlinedButton(onClick = { zipPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Impor driver dari file (.zip)")
        }
        OutlinedButton(
            onClick = {
                busy = true
                scope.launch {
                    remote = withContext(Dispatchers.IO) {
                        runCatching { CustomDriver.fetchRemote(gpuModel) }.getOrDefault(emptyList())
                    }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Lihat driver yang bisa diunduh")
        }
        remote?.let { list ->
            if (list.isEmpty()) {
                Text("Tidak ada driver unduhan untuk GPU ini.", style = MaterialTheme.typography.bodySmall)
            }
            list.forEach { rd ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(rd.title.ifBlank { rd.assetName }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            busy = true
                            scope.launch {
                                val d = withContext(Dispatchers.IO) { runCatching { CustomDriver.download(context, rd) }.getOrNull() }
                                installed = CustomDriver.listInstalled(context)
                                busy = false
                                Toast.makeText(
                                    context,
                                    if (d != null) "Driver terunduh: ${d.name}" else "Unduhan gagal.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                    ) { Text("Unduh") }
                }
            }
        }
    }
}

@Composable
private fun RumbleDriverRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text((if (selected) "● " else "○ ") + title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!selected) OutlinedButton(onClick = onClick) { Text("Pakai") }
        if (onDelete != null) OutlinedButton(onClick = onDelete) { Text("Hapus") }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RumbleChipRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, text ->
            FilterChip(selected = i == selectedIndex, onClick = { onSelect(i) }, label = { Text(text) })
        }
    }
}

@Composable
private fun RumbleSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RumbleAboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onBack) { Text("‹ Kembali") }
            Text("Tentang", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Text(
            "Digimon Rumble Arena 2",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = RumbleOrange,
        )
        Text("Versi aplikasi: $version", style = MaterialTheme.typography.bodyMedium)
        RumbleSectionCard("Versi Kustom") {
            Text(
                "Digimon Rumble Arena 2 — versi kustom oleh Abiqnurmagedov.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Aplikasi ini memakai ARMSX2 (https://github.com/ARMSX2/ARMSX2), emulator PlayStation 2 " +
                    "open-source yang merupakan fork dari PCSX2, dan dirilis di bawah lisensi GPL-3.0. " +
                    "Seluruh kredit untuk emulator aslinya adalah milik tim ARMSX2 dan PCSX2.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "BIOS dan file game tidak disertakan dalam aplikasi ini — keduanya kamu sediakan " +
                    "sendiri dari perangkatmu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
