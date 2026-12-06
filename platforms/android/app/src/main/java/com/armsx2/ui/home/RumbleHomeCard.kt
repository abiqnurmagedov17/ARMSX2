package com.armsx2.ui.home

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.armsx2.GameInfo
import com.armsx2.config.RumbleProfiles
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.navigation.UiNavigator
import com.armsx2.runtime.MainActivityRuntime

/**
 * Rumble — the single-game front screen for Digimon Rumble Arena 2.
 *
 * Shown at the top of Home, it is also the first-run wizard: step 1 picks the
 * BIOS (via the app's own BiosManager, which copies the .bin into app storage),
 * step 2 picks the game ISO (SAF, stored as a persistable URI — the file itself
 * is never copied). Once both are ready the big MAIN button boots the game
 * (from the library entry when the ISO is scanned there, else straight from
 * the stored URI), and the profile chips switch Lancar / Seimbang / Visual.
 *
 * Strings are hard-coded Indonesian: this is a single-game build for an
 * Indonesian user, not the multi-language stock app.
 */
@Composable
fun RumbleHomeCard(
    game: GameInfo?,
    onOpenGameSettings: (GameInfo) -> Unit,
    viewModel: HomeViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var biosOk by remember { mutableStateOf(RumbleProfiles.hasBios(context)) }
    var isoUri by remember { mutableStateOf(RumbleProfiles.storedIsoUri()) }
    var isoName by remember { mutableStateOf(RumbleProfiles.storedIsoName()) }
    var profile by remember { mutableStateOf(RumbleProfiles.currentProfile()) }

    // Re-check when coming back to Home (e.g. after picking a BIOS in BiosManager).
    LaunchedEffect(Unit) {
        biosOk = RumbleProfiles.hasBios(context)
        isoUri = RumbleProfiles.storedIsoUri()
        isoName = RumbleProfiles.storedIsoName()
        profile = RumbleProfiles.currentProfile()
        RumbleProfiles.refreshSetupState(context, game != null)
    }

    val isoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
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
        isoUri = uri.toString()
        isoName = name
        RumbleProfiles.refreshSetupState(context, game != null)
    }

    val canBoot = biosOk && (game != null || isoUri != null)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        tonalElevation = 2.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "DIGIMON RUMBLE ARENA 2",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "PlayStation 2 • SLUS-21067 • NTSC-U",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Langkah 1 — BIOS (file milik user sendiri, disalin BiosManager ke storage app).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (biosOk) "1. BIOS: Terpasang ✓" else "1. BIOS: Belum ada",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!biosOk) {
                    Button(onClick = { UiNavigator.navigate(AppRoute.BiosManager(game)) }) {
                        Text("Pilih BIOS")
                    }
                }
            }

            // Langkah 2 — ISO (SAF, URI + izin persisten disimpan, file tidak disalin).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isoName != null) "2. ISO: $isoName" else "2. ISO: Belum dipilih",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                OutlinedButton(onClick = { isoPicker.launch(arrayOf("*/*")) }) {
                    Text(if (isoName == null) "Pilih ISO" else "Ganti ISO")
                }
            }

            // Profil performa — berlaku saat game di-boot (ulang).
            Text(
                "Profil performa (berlaku saat game di-boot):",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RumbleProfiles.RumbleProfile.values().forEach { p ->
                    if (p == profile) {
                        Button(onClick = { /* sudah aktif */ }) { Text(p.label) }
                    } else {
                        OutlinedButton(onClick = {
                            RumbleProfiles.setProfile(p, context)
                            profile = p
                            Toast.makeText(
                                context,
                                "Profil ${p.label} aktif untuk Digimon Rumble Arena 2",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }) { Text(p.label) }
                    }
                }
            }
            Text(
                profile.blurb,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(2.dp))

            Button(
                onClick = {
                    if (game != null) viewModel.launch(game)
                    else isoUri?.let { MainActivityRuntime.launchGame(it) }
                },
                enabled = canBoot,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text(
                    "▶  MAIN",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (!canBoot) {
                Text(
                    if (!biosOk) "Pilih BIOS dulu (langkah 1) sebelum main."
                    else "Pilih ISO game-nya dulu (langkah 2) sebelum main.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Setting lengkap: hub pengaturan bawaan (semua kategori bisa
            // dijangkau dari sana), grafik+driver, overlay, dan kredit.
            Row {
                TextButton(onClick = {
                    UiNavigator.navigate(AppRoute.Settings(SettingsCategory.General))
                }) { Text("⚙ Setting") }
                TextButton(onClick = {
                    if (game != null) onOpenGameSettings(game)
                    else UiNavigator.navigate(AppRoute.Settings(SettingsCategory.Graphics))
                }) { Text("Pengaturan grafik") }
                TextButton(onClick = {
                    UiNavigator.navigate(AppRoute.Settings(SettingsCategory.OnScreen))
                }) { Text("Overlay FPS") }
            }
            Row {
                // DriverManagerSection (driver Vulkan kustom: MaliSX2 buat
                // Mali-G52, Turnip buat Adreno) tinggal di tab Renderer, yang
                // merupakan isi kategori Graphics.
                TextButton(onClick = {
                    UiNavigator.navigate(AppRoute.Settings(SettingsCategory.Graphics))
                }) { Text("Driver grafis") }
                TextButton(onClick = {
                    UiNavigator.navigate(AppRoute.About)
                }) { Text("Tentang & Kredit") }
            }
        }
    }
}
