@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.standbysolai.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.standbysolai.aod.rememberAmbientLux
import com.example.standbysolai.settings.ClockStyle
import com.example.standbysolai.settings.NightColor
import com.example.standbysolai.settings.Orientation
import com.example.standbysolai.settings.SleepAction
import com.example.standbysolai.settings.StandbySettings
import kotlin.math.roundToInt

private enum class SettingsTab(val label: String) { General("General"), Display("Display"), Night("Night mode") }

private val CardColor = Color(0xFF151815)

/** Full-screen settings, split into tabs. Back (or the arrow) closes it. */
@Composable
fun SettingsScreen(settings: StandbySettings, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(Color.Black).padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onClose) { Text("←", fontSize = 22.sp, color = Color.White) }
            Text("Settings", fontSize = 22.sp, color = Color.White, modifier = Modifier.weight(1f))
        }
        PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Black) {
            SettingsTab.entries.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t.label) })
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (SettingsTab.entries[tab]) {
                    SettingsTab.General -> GeneralTab(settings)
                    SettingsTab.Display -> DisplayTab(settings)
                    SettingsTab.Night -> NightTab(settings)
                }
            }
        }
    }
}

@Composable
private fun GeneralTab(settings: StandbySettings) {
    val context = LocalContext.current
    Card("App orientation", "Choose your preferred orientation") {
        Segmented(Orientation.entries, settings.orientation, { it.label }) { settings.orientation = it }
    }
    Card("Clock style", "Tap the clock on the standby screen to cycle styles") {
        Segmented(ClockStyle.entries, settings.clockStyle, { it.label }) { settings.clockStyle = it }
    }
    SwitchCard("Show status bar", "Time, notifications and battery icons at the top",
        settings.showStatusBar) { settings.showStatusBar = it }
    SwitchCard("Show navigation bar", "Turn off for a cleaner look; swipe from the edge to reveal it",
        settings.showNavigationBar) { settings.showNavigationBar = it }
    Card("Screen saver", "Show StandBy as the system screen saver while charging") {
        OutlinedButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text("Open screen saver settings") }
    }
    Card("Music access", "Needed to show what's playing in other apps") {
        OutlinedButton(onClick = {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }) { Text("Notification access settings") }
    }
}

@Composable
private fun DisplayTab(settings: StandbySettings) {
    SwitchCard("Burn-in shift", "Moves everything a few pixels every minute",
        settings.burnInShift) { settings.burnInShift = it }
    ExpandableSwitchCard("Advanced burn-in protection",
        "Switches off every other pixel in a checkerboard that swaps each minute, so each OLED pixel rests half the time. The screen looks a bit darker.",
        settings.pixelDimmer, { settings.pixelDimmer = it }) {
        if (settings.pixelDimmer) {
            Label("Strength (full = pixels completely off)")
            Slider(settings.pixelDimmerStrength, { settings.pixelDimmerStrength = it }, valueRange = 0.2f..1f)
        }
    }
    SwitchCard("Dim when idle", "Fades down 30 s after the last touch",
        settings.dimWhenIdle) { settings.dimWhenIdle = it }
    ExpandableSwitchCard("Screen sleep timer", "After a set time without touches the screen sleeps. Tap anywhere to wake it.",
        settings.sleepTimerMinutes > 0, { settings.sleepTimerMinutes = if (it) 20 else 0 }) {
        if (settings.sleepTimerMinutes > 0) {
            Label("Sleep after ${settings.sleepTimerMinutes} min")
            Slider(
                settings.sleepTimerMinutes.toFloat(),
                { settings.sleepTimerMinutes = it.roundToInt().coerceAtLeast(1) },
                valueRange = 1f..120f,
            )
            Label("Action after sleep")
            Segmented(SleepAction.entries, settings.sleepAction, { it.label }) { settings.sleepAction = it }
        }
    }
}

@Composable
private fun NightTab(settings: StandbySettings) {
    SectionHeader("Activation")
    SwitchCard("Manual night mode", "Keeps the colour tint on to make the screen easier on the eyes in the dark",
        settings.forceNight) { settings.forceNight = it }
    ExpandableSwitchCard("Auto night mode in dark rooms",
        "Uses the light sensor to turn night mode on when the room gets dark",
        settings.autoNight, { settings.autoNight = it }) {
        if (settings.autoNight) {
            val lux = rememberAmbientLux(true)
            val threshold = settings.nightLuxThreshold
            Label(if (lux == null) "No light sensor reading" else "Current light level: ${lux.roundToInt()} lux")
            Slider(
                threshold.toFloat(), { settings.nightLuxThreshold = it.roundToInt() },
                valueRange = 1f..50f,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Hint("Less sensitive"); Hint("More sensitive")
            }
            Hint(
                when {
                    lux == null -> "Night mode turns on at $threshold lux or darker."
                    lux <= threshold -> "Right now: dark enough for night mode."
                    else -> "Right now: too bright. Night mode turns on after 5 s at $threshold lux or darker."
                }
            )
        }
    }
    ExpandableSwitchCard("Scheduled night mode", "Turn night mode on during set hours",
        settings.scheduledNight, { settings.scheduledNight = it }) {
        if (settings.scheduledNight) {
            Label("From %02d:00".format(settings.nightStartHour))
            Slider(settings.nightStartHour.toFloat(), { settings.nightStartHour = it.roundToInt() },
                valueRange = 0f..23f, steps = 22)
            Label("Until %02d:00".format(settings.nightEndHour))
            Slider(settings.nightEndHour.toFloat(), { settings.nightEndHour = it.roundToInt() },
                valueRange = 0f..23f, steps = 22)
        }
    }
    SectionHeader("Customisation")
    Card("Night mode colour", null) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            NightColor.entries.forEach { c ->
                val selected = settings.nightColor == c
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(c.color)
                        .border(BorderStroke(if (selected) 3.dp else 0.dp, Color.White), CircleShape)
                        .clickable(onClickLabel = c.label) { settings.nightColor = c }
                )
            }
        }
    }
    Card("Tint strength", "How strongly the colour replaces the normal colours") {
        Slider(settings.nightTintStrength, { settings.nightTintStrength = it }, valueRange = 0.3f..1f)
    }
    SwitchCard("Lower brightness in night mode", "Drops the screen to its minimum brightness",
        settings.nightLowBrightness) { settings.nightLowBrightness = it }
}

// --- building blocks ---------------------------------------------------------------------------

@Composable
private fun SectionHeader(text: String) {
    Text(text.uppercase(), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
        letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
}

@Composable
private fun Label(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
}

@Composable
private fun Card(title: String, description: String?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardColor).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (description != null) Hint(description)
        Spacer(Modifier.height(2.dp))
        content()
    }
}

@Composable
private fun SwitchCard(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    ExpandableSwitchCard(title, description, checked, onChange) {}

@Composable
private fun ExpandableSwitchCard(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    extra: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardColor).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Hint(description)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
        extra()
    }
}

@Composable
private fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = { Text(label(option), maxLines = 1, fontSize = 13.sp, softWrap = false) },
            )
        }
    }
}
