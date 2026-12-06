package com.armsx2.config

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import com.armsx2.DeviceTier
import com.armsx2.runtime.MainActivityRuntime
import java.io.File

/**
 * Rumble — single-game build for Digimon Rumble Arena 2 (SLUS-21067).
 *
 * Three performance profiles (Lancar / Seimbang / Visual) baked as per-game
 * overrides for this serial only, through the app's own sparse-override store
 * ([ConfigStore.saveOverrides]). The core reads them at boot via
 * `Settings.writeGameSettingsIni`; nothing here touches native C++ code, the
 * GameDB, or any other game's settings.
 *
 * The "Lancar" profile is the POCO M6 (Helio G91 / Mali-G52) default from the
 * spec: Vulkan, 1x native, mipmapping/aniso off, blending minimum, partial
 * texture preload, EE Cycle Rate -1, MTVU + Instant VU1, Fast CDVD, VSync and
 * anti-blur off, FPS/Speed/Resolution OSD on. The other two profiles trade
 * speed for quality so stronger phones can turn things up — nothing is locked
 * to one device, and every value stays editable in Settings / the overlay.
 *
 * No BIOS or game image is ever bundled or downloaded here: the wizard only
 * records files the user picks themselves on their own phone (BIOS is copied
 * by the existing BiosManager; an ISO is stored as a persistable SAF URI).
 */
object RumbleProfiles {
    const val SERIAL = "SLUS-21067"
    const val GAME_NAME = "Digimon Rumble Arena 2"

    /**
     * Whether the first-run wizard is complete (BIOS installed AND an ISO
     * chosen — stored SAF URI or the game present in the library). Home reads
     * this to decide between the launcher's wizard mode (hero card only) and
     * the full library; recomputed by [refreshSetupState] whenever the app
     * starts, the library loads, or the wizard state changes.
     */
    val setupComplete = mutableStateOf(false)

    /** Recompute [setupComplete] from the durable signals (never from UI state). */
    fun refreshSetupState(context: Context, gameInLibrary: Boolean) {
        setupComplete.value = hasBios(context) && (gameInLibrary || storedIsoUri() != null)
    }

    private const val SEED_KEY = "rumble.seeded.v1"
    private const val PROFILE_KEY = "rumble.profile.$SERIAL"
    private const val ISO_URI_KEY = "rumble.iso.uri"
    private const val ISO_NAME_KEY = "rumble.iso.name"

    enum class RumbleProfile(val label: String, val blurb: String) {
        LANCAR("Lancar", "1x • Vulkan • hemat GPU (default)"),
        SEIMBANG("Seimbang", "1.5x • kualitas naik, tetap ringan"),
        VISUAL("Visual", "2x • kualitas penuh (HP kuat)"),
    }

    /** The profile currently chosen for this game, defaulting to Lancar. */
    fun currentProfile(): RumbleProfile = runCatching {
        RumbleProfile.valueOf(
            MainActivityRuntime.prefs.getString(PROFILE_KEY, RumbleProfile.LANCAR.name)
                ?: RumbleProfile.LANCAR.name,
        )
    }.getOrDefault(RumbleProfile.LANCAR)

    /** Whether this device's Vulkan driver is 1.1+, the version the Vulkan renderer asks for. */
    fun hasVulkan11(context: Context): Boolean = runCatching {
        context.packageManager.hasSystemFeature(
            PackageManager.FEATURE_VULKAN_HARDWARE_VERSION,
            0x00401000,
        )
    }.getOrDefault(true)

    /** [base] with [profile]'s values applied. Renderer is forced to Vulkan only where the
     *  device actually has it; elsewhere it stays on Auto so the game can still boot. */
    fun Settings.withRumbleProfile(
        profile: RumbleProfile,
        hasVulkan11: Boolean,
        mtvu: Boolean,
    ): Settings {
        val renderer = if (hasVulkan11) "vulkan" else "auto"
        val osd = osd.copy(osdShowFps = true, osdShowSpeed = true, osdShowResolution = true)
        return when (profile) {
            RumbleProfile.LANCAR -> copy(
                output = output.copy(
                    renderer = renderer,
                    upscaleFloat = 1.0f,
                    deinterlaceMode = 0,
                ),
                graphics = graphics.copy(
                    hwMipmap = false,
                    accurateBlendingUnit = 0,
                    textureFiltering = 2,
                    texturePreloading = 1,
                ),
                display = display.copy(antiBlur = false, vsyncEnable = false),
                hwFixes = hwFixes.copy(
                    gpuPaletteConversion = true,
                    disablePartialInvalidation = true,
                    maxAnisotropy = 0,
                ),
                cpu = cpu.copy(
                    eeCycleRate = -1,
                    mtvu = mtvu,
                    vu1Instant = true,
                    fastCDVD = true,
                ),
                emuCore = emuCore.copy(
                    enableWideScreenPatches = false,
                    enableNoInterlacingPatches = false,
                ),
                osd = osd,
            )
            RumbleProfile.SEIMBANG -> copy(
                output = output.copy(
                    renderer = renderer,
                    upscaleFloat = 1.5f,
                    deinterlaceMode = 0,
                ),
                graphics = graphics.copy(
                    hwMipmap = true,
                    accurateBlendingUnit = 1,
                    textureFiltering = 2,
                    texturePreloading = 2,
                ),
                display = display.copy(antiBlur = false, vsyncEnable = false),
                hwFixes = hwFixes.copy(
                    gpuPaletteConversion = true,
                    disablePartialInvalidation = true,
                    maxAnisotropy = 4,
                ),
                cpu = cpu.copy(
                    eeCycleRate = 0,
                    mtvu = mtvu,
                    vu1Instant = true,
                    fastCDVD = true,
                ),
                emuCore = emuCore.copy(
                    enableWideScreenPatches = false,
                    enableNoInterlacingPatches = false,
                ),
                osd = osd,
            )
            RumbleProfile.VISUAL -> copy(
                output = output.copy(
                    renderer = renderer,
                    upscaleFloat = 2.0f,
                    deinterlaceMode = 0,
                ),
                graphics = graphics.copy(
                    hwMipmap = true,
                    accurateBlendingUnit = 2,
                    textureFiltering = 2,
                    texturePreloading = 2,
                ),
                display = display.copy(antiBlur = true, vsyncEnable = false),
                hwFixes = hwFixes.copy(
                    gpuPaletteConversion = true,
                    disablePartialInvalidation = true,
                    maxAnisotropy = 8,
                ),
                cpu = cpu.copy(
                    eeCycleRate = 0,
                    mtvu = mtvu,
                    vu1Instant = true,
                    fastCDVD = true,
                ),
                emuCore = emuCore.copy(
                    enableWideScreenPatches = false,
                    enableNoInterlacingPatches = false,
                ),
                osd = osd,
            )
        }
    }

    /**
     * Apply [profile] to this game's per-game overrides (sparse: only the fields
     * that differ from global are stored, so later global tweaks still flow
     * through untouched fields). The choice is remembered for the UI.
     */
    fun setProfile(profile: RumbleProfile, context: Context) {
        val global = ConfigStore.loadGlobal()
        val target = global.withRumbleProfile(
            profile,
            hasVulkan11(context),
            DeviceTier.mtvuDefault(),
        )
        ConfigStore.saveOverrides(SERIAL, Settings.diff(global, target))
        MainActivityRuntime.prefs.edit { putString(PROFILE_KEY, profile.name) }
    }

    /**
     * One-time seed, called from app init after [ConfigStore.seedFreshInstallDefaults].
     * Gives this game the Lancar profile + FPS overlay even on an existing install,
     * without touching the user's global settings or any other game. Never overwrites
     * a per-game override the user already has for this serial.
     */
    fun seedRumbleDefaults(context: Context) {
        val prefs = MainActivityRuntime.prefs
        if (prefs.getBoolean(SEED_KEY, false)) {
            refreshSetupState(context, gameInLibrary = false)
            return
        }
        prefs.edit { putBoolean(SEED_KEY, true) }
        if (ConfigStore.loadOverrides(SERIAL) == null) {
            setProfile(RumbleProfile.LANCAR, context)
        }
        refreshSetupState(context, gameInLibrary = false)
    }

    /**
     * True when a BIOS is installed. Primary signal is [MainActivityRuntime.bios]
     * (the path of the BIOS file the app copied into private storage); fallback
     * scans the BIOS folder for a non-empty .bin. NOTE: `biosDir` is a tree URI
     * (the folder the user picked the BIOS *from*), not a filesystem path, so it
     * must never be wrapped in [File] — that was the first version's bug.
     */
    fun hasBios(context: Context): Boolean {
        val biosPath = MainActivityRuntime.bios.value
        if (!biosPath.isNullOrBlank()) {
            val f = File(biosPath)
            if (f.isFile && f.length() > 0L) return true
        }
        val folder = MainActivityRuntime.biosFolderPosix()?.let { File(it) }
            ?: File(context.getExternalFilesDir(null) ?: context.dataDir, "bios")
        val files = runCatching { folder.listFiles() }.getOrNull() ?: return false
        return files.any { it.isFile && it.name.endsWith(".bin", ignoreCase = true) && it.length() > 0L }
    }

    /** Remember the user's picked ISO (SAF URI + display name). The file itself is never copied. */
    fun storeIso(context: Context, uri: Uri, displayName: String) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        MainActivityRuntime.prefs.edit {
            putString(ISO_URI_KEY, uri.toString())
            putString(ISO_NAME_KEY, displayName)
        }
    }

    fun storedIsoUri(): String? = MainActivityRuntime.prefs.getString(ISO_URI_KEY, null)

    fun storedIsoName(): String? = MainActivityRuntime.prefs.getString(ISO_NAME_KEY, null)

    fun clearStoredIso() {
        MainActivityRuntime.prefs.edit { remove(ISO_URI_KEY); remove(ISO_NAME_KEY) }
    }
}
