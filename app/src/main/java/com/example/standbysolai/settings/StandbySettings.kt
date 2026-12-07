package com.example.standbysolai.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

enum class ClockStyle(val label: String) {
    Digital("Digital"), Stacked("Stacked"), Analog("Analog"),
}

enum class Orientation(val label: String, val activityValue: Int) {
    Landscape("Landscape", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    Portrait("Portrait", ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT),
    Automatic("Automatic", ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR),
}

enum class NightColor(val label: String, val color: Color) {
    Red("Red", Color(0xFFFF2A1A)),
    Amber("Amber", Color(0xFFFF8A00)),
    Green("Green", Color(0xFF4CD964)),
    Teal("Teal", Color(0xFF19D3C5)),
    Blue("Blue", Color(0xFF3D7BFF)),
}

/** What the screen does when the sleep timer runs out. */
enum class SleepAction(val label: String) { BlackScreen("Black screen"), Dim("Minimum dim") }

/**
 * App-wide settings, backed by SharedPreferences and exposed as Compose state so the
 * activity and the screen saver (same process) both react to changes immediately.
 */
class StandbySettings private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("standby", Context.MODE_PRIVATE)

    // --- General ---
    private var clockStyleIndex by IntPref("clock_style_v4", 0)
    var clockStyle: ClockStyle
        get() = ClockStyle.entries.getOrElse(clockStyleIndex) { ClockStyle.Digital }
        set(value) { clockStyleIndex = value.ordinal }

    private var orientationIndex by IntPref("orientation_v2", Orientation.Automatic.ordinal)
    var orientation: Orientation
        get() = Orientation.entries.getOrElse(orientationIndex) { Orientation.Automatic }
        set(value) { orientationIndex = value.ordinal }

    /** Which of the three pages (clock, media, combined) was showing last. */
    var lastPage by IntPref("last_page", 0)
    var showStatusBar by BoolPref("show_status_bar", false)
    var showNavigationBar by BoolPref("show_navigation_bar", false)

    // --- Display ---
    /** Move everything a few pixels every minute so static pixels don't burn in. */
    var burnInShift by BoolPref("burn_in_shift", true)
    /** Fade the screen down after a period without touches. */
    var dimWhenIdle by BoolPref("dim_when_idle", true)
    /** Black out every other pixel (checkerboard), flipping each minute. */
    var pixelDimmer by BoolPref("pixel_dimmer_v2", true)
    var pixelDimmerStrength by FloatPref("pixel_dimmer_strength_v2", 1f)
    /** Minutes without a touch before the screen sleeps; 0 = never. */
    var sleepTimerMinutes by IntPref("sleep_timer_minutes", 0)
    private var sleepActionIndex by IntPref("sleep_action", 0)
    var sleepAction: SleepAction
        get() = SleepAction.entries.getOrElse(sleepActionIndex) { SleepAction.BlackScreen }
        set(value) { sleepActionIndex = value.ordinal }

    // --- Night mode ---
    /** Keep the night tint on all the time. */
    var forceNight by BoolPref("force_night", false)
    /** Turn on the night tint automatically when the room is dark. */
    var autoNight by BoolPref("auto_night", true)
    /** Room light (lux) at or below which auto night mode turns on. */
    var nightLuxThreshold by IntPref("night_lux_threshold", 10)
    var scheduledNight by BoolPref("scheduled_night", false)
    var nightStartHour by IntPref("night_start_hour", 22)
    var nightEndHour by IntPref("night_end_hour", 7)
    /** 0 = barely tinted, 1 = pure colour. */
    var nightTintStrength by FloatPref("night_tint_strength", 1f)
    private var nightColorIndex by IntPref("night_color", 0)
    var nightColor: NightColor
        get() = NightColor.entries.getOrElse(nightColorIndex) { NightColor.Red }
        set(value) { nightColorIndex = value.ordinal }
    /** Lower the screen brightness while night mode is on. */
    var nightLowBrightness by BoolPref("night_low_brightness", true)

    fun nextClockStyle() {
        clockStyle = ClockStyle.entries[(clockStyle.ordinal + 1) % ClockStyle.entries.size]
    }

    private inner class BoolPref(private val key: String, default: Boolean) :
        ReadWriteProperty<Any?, Boolean> {
        private val state = mutableStateOf(prefs.getBoolean(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            if (state.value == value) return
            state.value = value
            prefs.edit { putBoolean(key, value) }
        }
    }

    private inner class IntPref(private val key: String, default: Int) :
        ReadWriteProperty<Any?, Int> {
        private val state = mutableIntStateOf(prefs.getInt(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>): Int = state.intValue
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            if (state.intValue == value) return
            state.intValue = value
            prefs.edit { putInt(key, value) }
        }
    }

    private inner class FloatPref(private val key: String, default: Float) :
        ReadWriteProperty<Any?, Float> {
        private val state = mutableFloatStateOf(prefs.getFloat(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>): Float = state.floatValue
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Float) {
            if (state.floatValue == value) return
            state.floatValue = value
            prefs.edit { putFloat(key, value) }
        }
    }

    companion object {
        @Volatile
        private var instance: StandbySettings? = null

        fun get(context: Context): StandbySettings =
            instance ?: synchronized(this) {
                instance ?: StandbySettings(context.applicationContext).also { instance = it }
            }
    }
}
