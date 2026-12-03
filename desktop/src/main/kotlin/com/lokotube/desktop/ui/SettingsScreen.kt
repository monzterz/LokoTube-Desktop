/**
 * LOKOTUBE (C) 2026, derived from Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.lokotube.desktop.ui

import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlin.system.exitProcess
import java.io.File
import java.awt.Frame
import java.awt.FileDialog
import com.lokotube.desktop.window.Uninstall
import com.lokotube.desktop.window.DataChoice
import com.lokotube.desktop.data.Backup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.lokotube.desktop.data.BlockedChannels
import com.lokotube.desktop.data.Downloads
import com.lokotube.desktop.data.EqProfile
import com.lokotube.desktop.data.EqProfiles
import com.lokotube.desktop.data.Pref
import com.lokotube.desktop.data.Updates
import com.lokotube.desktop.data.Settings
import com.lokotube.desktop.data.VideoPositions
import com.lokotube.desktop.playback.Equalizer
import com.lokotube.desktop.playback.LyricsTranslator
import com.lokotube.desktop.playback.SongCache
import com.lokotube.desktop.Os
import com.lokotube.desktop.keepsPlayingInTray
import com.lokotube.desktop.window.StartAtLogin
import com.lokotube.innertube.YouTube
import com.lokotube.innertube.models.YouTubeAccount
import kotlin.math.roundToInt

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(bottom = Spacing.XL)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Spacing.S, bottom = Spacing.S))
        Column(Modifier.fillMaxWidth().clip(ErShape.Medium).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(Spacing.M)) { content() }
    }
}

@Composable
private fun SettingRow(title: String, description: String?, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.S)) {
        Column(Modifier.weight(1f).padding(end = Spacing.L)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        trailing()
    }
}

@Composable
private fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        modifier = Modifier.handCursor(),
    )
}

@Composable
private fun SwitchRow(title: String, description: String?, pref: Pref<Boolean>) {
    SettingRow(title, description) { Toggle(pref.value) { pref.value = it } }
}

@Composable
private fun <T> ChoiceRow(title: String, description: String?, options: List<Pair<T, String>>, selected: T, menuModifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, description) {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(ErShape.Small).clickable { open = true }.handCursor().padding(Spacing.S)) {
                Text(options.firstOrNull { it.first == selected }?.second.orEmpty(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Icon(icon("expand_more"), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Size.IconSmall))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = ErShape.Medium, containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = menuModifier) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        onSelect(value)
                        open = false
                    }, modifier = Modifier.handCursor())
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(app: AppState) {
    var cacheBytes by remember { mutableLongStateOf(SongCache.sizeBytes()) }
    var startsAtLogin by remember { mutableStateOf(StartAtLogin.enabled()) }
    var restoreReady by remember { mutableStateOf(false) }
    var uninstalling by remember { mutableStateOf(false) }
    var channels by remember { mutableStateOf<List<YouTubeAccount>>(emptyList()) }
    var switchingChannel by remember { mutableStateOf(false) }
    if (restoreReady) RestoreReadyDialog(app) { restoreReady = false }
    if (uninstalling) UninstallDialog(app) { uninstalling = false }
    if (switchingChannel) {
        AlertDialog(
            onDismissRequest = { switchingChannel = false },
            title = { Text("Switch channel") },
            text = {
                if (channels.isEmpty()) {
                    Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column {
                        channels.forEach { account ->
                            val current =
                                account.dataSyncId?.substringBefore("||") == YouTube.dataSyncId ||
                                    account.pageId == YouTube.dataSyncId
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ErShape.Medium)
                                    .clickable {
                                        app.switchChannel(account.dataSyncId?.substringBefore("||") ?: account.pageId ?: "")
                                        switchingChannel = false
                                    }
                                    .padding(vertical = Spacing.S, horizontal = Spacing.XS),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(account.name, style = MaterialTheme.typography.bodyLarge)
                                    account.byline?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (current) Icon(icon("check"), null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { switchingChannel = false }) { Text("Cancel") } },
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        ScrollingColumn(Modifier.widthIn(max = Layout.ReadingMaxWidth).fillMaxSize(), contentPadding = PaddingValues(horizontal = Spacing.L, vertical = Spacing.L)) {
            item(key = "title", contentType = "title") { Text("Settings", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(start = Spacing.S, bottom = Spacing.L)) }
            item(key = "look", contentType = "group") {
                Group("Appearance") {
                    ChoiceRow("Theme", null, listOf("dark" to "Dark", "light" to "Light", "system" to "Same as ${Os.name}"), Settings.theme.value) { Settings.theme.value = it }
                    SwitchRow("Open the song panel when playing", "Shows the cover, the artist and what's next on the right.", Settings.openNowPlaying)
                }
            }
            item(key = "playback", contentType = "group") {
                Group("Playback") {
                    SwitchRow("High quality audio", "Uses more data per song.", Settings.highQuality)
                    SwitchRow("Normalize volume", "Turns loud songs down so they match the rest.", Settings.normalize)
                    SwitchRow("Mono audio", "Plays the same sound in both ears.", Settings.mono)
                    SwitchRow("Skip sponsored parts", "Jumps over sponsor, intro and outro segments marked by the SponsorBlock community.", Settings.sponsorBlock)
                    SwitchRow("Autoplay", "When the queue ends, carries on with similar songs.", Settings.autoplay)
                    val seconds = Settings.crossfadeSeconds.value
                    SettingRow("Crossfade", if (seconds == 0) "Off" else "$seconds seconds between songs") {
                        ThinSlider(value = seconds.toFloat() / MAX_CROSSFADE, onChange = { Settings.crossfadeSeconds.value = (it * MAX_CROSSFADE).roundToInt() }, modifier = Modifier.width(CROSSFADE_WIDTH))
                    }
                }
            }
            item(key = "equalizer", contentType = "group") {
                Group("Equalizer") {
                    SwitchRow("Equalizer", null, Settings.eqEnabled)
                    if (Settings.eqEnabled.value) EqualizerControls()
                }
            }
            item(key = "content", contentType = "group") {
                Group("Content") {
                    SwitchRow("Hide explicit content", "Leaves out songs and albums marked explicit.", Settings.hideExplicit)
                    SwitchRow("Hide music videos", "Shows songs only.", Settings.hideVideos)
                }
            }
            item(key = "lyrics", contentType = "group") {
                Group("Lyrics") {
                    SwitchRow("AI translator", "Translates lyrics as soon as they load.", Settings.translator)
                    if (Settings.translator.value) {
                        ChoiceRow("Translate into", null, LyricsTranslator.languages, Settings.translateLanguage.value, Modifier.height(MENU_HEIGHT)) { Settings.translateLanguage.value = it }
                    }
                }
            }
            item(key = "app", contentType = "group") {
                Group(Os.name) {
                    if (Os.isMac) {
                        SwitchRow("Keep playing in the menu bar", "Closing the window leaves LokoTube in the menu bar.", Settings.closeToTray)
                    } else if (Os.isLinux) {
                        if (keepsPlayingInTray) SwitchRow("Keep playing in the tray", "Closing the window leaves LokoTube in the system tray.", Settings.closeToTray)
                    } else {
                        SwitchRow("Keep playing in the tray", "Closing the window leaves LokoTube in the taskbar corner.", Settings.closeToTray)
                    }
                    if (StartAtLogin.available) {
                        SettingRow(StartAtLogin.label, null) {
                            Toggle(startsAtLogin) {
                                StartAtLogin.set(it)
                                startsAtLogin = StartAtLogin.enabled()
                            }
                        }
                    }
                }
            }
            item(key = "storage", contentType = "group") {
                Group("Storage") {
                    ChoiceRow(
                        "Keep for playing again",
                        "Songs played lately stay on the computer, so they start at once and play offline. The oldest go first.",
                        SongCache.sizes.map { it to if (it < MB_PER_GB) "$it MB" else "${it / MB_PER_GB} GB" },
                        Settings.songCacheMb.value,
                    ) {
                        Settings.songCacheMb.value = it
                        SongCache.trim()
                        cacheBytes = SongCache.sizeBytes()
                    }
                    SettingRow("Song cache", "%.0f MB in use. Songs you downloaded are kept.".format(cacheBytes / BYTES_PER_MB)) {
                        OutlinedButton(onClick = {
                            SongCache.clear()
                            cacheBytes = SongCache.sizeBytes()
                            app.showToast("Cache cleared")
                        }, modifier = Modifier.handCursor()) { Text("Clear") }
                    }
                    SettingRow("Downloads", songCount(Downloads.tracks.size)) {
                        OutlinedButton(onClick = { Downloads.tracks.toList().forEach { Downloads.remove(it.id) } }, enabled = Downloads.tracks.isNotEmpty(), modifier = Modifier.handCursor()) { Text("Remove all") }
                    }
                    SettingRow("Watch progress", "Videos longer than a minute carry on where you left them. Shorts don't count.") {
                        OutlinedButton(onClick = {
                            VideoPositions.clear()
                            app.showToast("Watch progress cleared")
                        }, modifier = Modifier.handCursor()) { Text("Clear") }
                    }
                    SettingRow("Back up", "Settings, history, speed dial, downloads and lyrics in one file you can keep anywhere. Your sign-in isn't included.") {
                        OutlinedButton(onClick = { backUp(app) }, modifier = Modifier.handCursor()) { Text("Back up…") }
                    }
                    SettingRow("Restore", "Brings back a backup. LokoTube finishes restoring the next time it opens.") {
                        OutlinedButton(onClick = { if (restore(app)) restoreReady = true }, modifier = Modifier.handCursor()) { Text("Restore…") }
                    }
                    SettingRow(
                        "Uninstall LokoTube",
                        if (Os.isWindows) "Remove it from Settings → Apps. You'll be asked whether to keep your data." else "Removes LokoTube. You choose whether to keep your data.",
                    ) {
                        OutlinedButton(onClick = { if (Os.isWindows) openAppsSettings() else uninstalling = true }, modifier = Modifier.handCursor()) {
                            Text(if (Os.isWindows) "Open Apps" else "Uninstall…")
                        }
                    }
                }
            }
            item(key = "account", contentType = "group") {
                Group("Account") {
                    SettingRow(app.profile?.name ?: "Google account", app.profile?.email) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    app.scope.launch { channels = YouTube.accountsList().getOrDefault(emptyList()) }
                                    switchingChannel = true
                                },
                                modifier = Modifier.handCursor(),
                            ) { Text("Switch") }
                            Spacer(Modifier.width(Spacing.S))
                            OutlinedButton(onClick = app.onSignOut, modifier = Modifier.handCursor()) { Text("Sign out") }
                        }
                    }
                }
            }
            item(key = "blocked", contentType = "group") {
                if (BlockedChannels.channels.isNotEmpty()) {
                    Group("Blocked channels") {
                        BlockedChannels.channels.forEach { blocked ->
                            SettingRow(blocked.name, "Hidden from Home and search") {
                                TextButton(onClick = { app.unblockArtist(blocked.id) }, modifier = Modifier.handCursor()) { Text("Unblock") }
                            }
                        }
                    }
                }
            }
            item(key = "about", contentType = "group") {
                Group("About") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("LokoTube ${Updates.currentVersion} for ${Os.name}", style = MaterialTheme.typography.titleSmall)
                            app.updateAvailable?.let { update ->
                                Text(
                                    "Version ${update.version} is available",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        OutlinedButton(onClick = { app.checkForUpdates() }, enabled = !app.updateChecking) {
                            Text(if (app.updateChecking) "Checking…" else "Check for updates")
                        }
                    }
                    Spacer(Modifier.height(Spacing.XS))
                    Text("Free software under GPL-3.0, derived from Metrolist.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    app.updateAvailable?.let { update ->
                        TextButton(onClick = { app.updateDialog = true }) { Text("What's new in ${update.version}") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerControls() {
    val gains = Equalizer.parse(Settings.eqGains.value)
    val preamp = Settings.eqPreamp.value
    val preset = Equalizer.PRESETS.entries.firstOrNull { (_, values) -> values.map { it.toFloat() } == gains }?.key
    val saved = EqProfiles.all.firstOrNull { it.gains == Settings.eqGains.value && it.preamp == preamp }?.name
    val selected = when {
        preset != null -> "preset:$preset"
        saved != null -> "profile:$saved"
        else -> CUSTOM_CURVE
    }
    var saving by remember { mutableStateOf(false) }
    val options =
        Equalizer.PRESETS.keys.map { "preset:$it" to it } +
            EqProfiles.all.map { "profile:${it.name}" to "${it.name} (saved)" } +
            (CUSTOM_CURVE to "Custom")
    ChoiceRow("Preset", null, options, selected) { key ->
        when {
            key.startsWith("preset:") -> Equalizer.PRESETS[key.removePrefix("preset:")]?.let { values -> Settings.eqGains.value = Equalizer.encode(values.map { it.toFloat() }) }
            key.startsWith("profile:") -> EqProfiles.all.firstOrNull { it.name == key.removePrefix("profile:") }?.let { profile ->
                Settings.eqGains.value = profile.gains
                Settings.eqPreamp.value = profile.preamp
            }
        }
    }
    SettingRow("Preamp", "Applies before the bands. The loudest boost is still pulled back automatically, so it can't clip.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ThinSlider(
                value = (preamp - Equalizer.MIN_PREAMP_DB) / (Equalizer.MAX_PREAMP_DB - Equalizer.MIN_PREAMP_DB),
                onChange = { level -> Settings.eqPreamp.value = (Equalizer.MIN_PREAMP_DB + level * (Equalizer.MAX_PREAMP_DB - Equalizer.MIN_PREAMP_DB)).roundToInt() },
                modifier = Modifier.width(EQ_PREAMP_WIDTH),
            )
            Text(formatPreamp(preamp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(EQ_PREAMP_LABEL).padding(start = Spacing.S))
        }
    }
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(top = Spacing.S)) {
        Equalizer.LABELS.forEachIndexed { band, label ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                VerticalSlider((gains[band] + Equalizer.MAX_GAIN_DB) / (2 * Equalizer.MAX_GAIN_DB), EQ_SLIDER_HEIGHT) { level ->
                    val value = (level * 2 * Equalizer.MAX_GAIN_DB - Equalizer.MAX_GAIN_DB).roundToInt().toFloat()
                    val current = Equalizer.parse(Settings.eqGains.value)
                    Settings.eqGains.value = Equalizer.encode(current.mapIndexed { index, old -> if (index == band) value else old })
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    SettingRow("My presets", if (EqProfiles.all.isEmpty()) "Saves this curve and preamp under a name you pick." else null) {
        OutlinedButton(onClick = { saving = true }, modifier = Modifier.handCursor()) { Text("Save current…") }
    }
    EqProfiles.all.forEach { profile ->
        SettingRow(profile.name, "Saved curve · ${formatPreamp(profile.preamp)}") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    Settings.eqGains.value = profile.gains
                    Settings.eqPreamp.value = profile.preamp
                }, modifier = Modifier.handCursor()) { Text("Use") }
                TextButton(onClick = { EqProfiles.remove(profile.name) }, modifier = Modifier.handCursor()) { Text("Delete") }
            }
        }
    }
    if (saving) SaveEqProfileDialog(onDismiss = { saving = false })
}

private fun formatPreamp(db: Int): String = if (db > 0) "+$db dB" else "$db dB"

/** Names the curve on screen so it can be picked again from the preset menu. */
@Composable
private fun SaveEqProfileDialog(onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Save this curve", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text("It keeps the ten bands and the preamp. Picking a name you already used replaces that one.")
                Spacer(Modifier.height(Spacing.M))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chosen = name.trim()
                    if (chosen.isNotEmpty()) {
                        EqProfiles.put(EqProfile(chosen, Settings.eqGains.value, Settings.eqPreamp.value))
                        onDismiss()
                    }
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.handCursor(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.handCursor()) { Text("Cancel") } },
    )
}

private val EQ_SLIDER_HEIGHT = 140.dp
private const val CUSTOM_CURVE = "custom"
private val EQ_PREAMP_WIDTH = 160.dp
private val EQ_PREAMP_LABEL = 64.dp
/** Bumped with appVersion in build.gradle.kts for every installer. */
private const val BYTES_PER_MB = 1_048_576.0
private const val MB_PER_GB = 1024
private const val MAX_CROSSFADE = 12
private val CROSSFADE_WIDTH = 160.dp
private val MENU_HEIGHT = 320.dp

/** Saves a backup where the user picks; says how it went. */
private fun backUp(app: AppState) {
    val dialog = FileDialog(null as Frame?, "Save a backup of your LokoTube data", FileDialog.SAVE)
    dialog.file = Uninstall.backupName()
    dialog.isVisible = true
    val name = dialog.file ?: return
    val target = File(dialog.directory, if (name.endsWith(".zip")) name else "$name.zip")
    app.scope.launch(Dispatchers.IO) {
        runCatching { Backup.write(target, version = Updates.currentVersion) }
            .onSuccess { app.showToast("Backed up to ${target.name}") }
            .onFailure { app.showToast("Couldn't save the backup there. Try another folder.") }
    }
}

/** Checks the backup the user picks and readies it; true when it is ready for the next start. */
private fun restore(app: AppState): Boolean {
    val dialog = FileDialog(null as Frame?, "Choose a LokoTube backup", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> name.endsWith(".zip", ignoreCase = true) }
    dialog.isVisible = true
    val name = dialog.file ?: return false
    return runCatching { Backup.stage(File(dialog.directory, name)) }
        .onFailure { app.showToast(it.message?.takeIf { message -> message.startsWith("This") } ?: "That file couldn't be read as a LokoTube backup.") }
        .isSuccess
}

private fun openAppsSettings() {
    runCatching { ProcessBuilder("explorer.exe", "ms-settings:appsfeatures").start() }
}

private fun quit(app: AppState) {
    app.player.shutdown()
    exitProcess(0)
}

@Composable
private fun RestoreReadyDialog(app: AppState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Backup ready to restore", style = MaterialTheme.typography.titleLarge) },
        text = { Text("LokoTube puts it in place the next time it opens. Quit now and open LokoTube again to finish.") },
        confirmButton = { TextButton(onClick = { quit(app) }, modifier = Modifier.handCursor()) { Text("Quit now") } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.handCursor()) { Text("Later") } },
    )
}

/** A Mac's and Linux's way to remove LokoTube, with the user's say over their data. */
@Composable
private fun UninstallDialog(app: AppState, onDismiss: () -> Unit) {
    var choice by remember { mutableStateOf(DataChoice.Keep) }
    var outcome by remember { mutableStateOf<String?>(null) }
    val done = outcome
    if (done != null) {
        AlertDialog(
            onDismissRequest = { quit(app) },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Uninstall LokoTube", style = MaterialTheme.typography.titleLarge) },
            text = { Text(done) },
            confirmButton = { TextButton(onClick = { quit(app) }, modifier = Modifier.handCursor()) { Text("Quit") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Uninstall LokoTube", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text("What should happen to your LokoTube data: sign-in, settings, history, downloads and song cache?")
                Spacer(Modifier.height(Spacing.M))
                listOf(
                    DataChoice.Keep to "Keep it, for when I install LokoTube again",
                    DataChoice.BackUpThenDelete to "Back it up to a file, then delete it",
                    DataChoice.Delete to "Delete it",
                ).forEach { (option, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(ErShape.Small).clickable { choice = option }.handCursor().padding(vertical = Spacing.XS),
                    ) {
                        RadioButton(selected = choice == option, onClick = { choice = option })
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                outcome =
                    when (val result = Uninstall.uninstallHere(choice)) {
                        Uninstall.Result.Removed -> "LokoTube was removed." + if (choice == DataChoice.Keep) " Your data was kept." else ""
                        is Uninstall.Result.RemoveYourself -> "Your data was handled as you chose. To finish: ${result.how}"
                        Uninstall.Result.BackupSkipped -> "No backup was made, so nothing was removed."
                    }
            }, modifier = Modifier.handCursor()) { Text("Uninstall") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.handCursor()) { Text("Cancel") } },
    )
}
