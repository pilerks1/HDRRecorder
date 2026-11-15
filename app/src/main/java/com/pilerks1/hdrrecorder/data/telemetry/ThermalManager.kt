package com.pilerks1.hdrrecorder.data.telemetry

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.os.PowerManager
import androidx.annotation.RequiresApi
import com.pilerks1.hdrrecorder.data.diagnostics.ErrorReporter
import com.pilerks1.hdrrecorder.data.diagnostics.IssueCode
import kotlin.math.abs

/**
 * Converts the raw battery-current property to amps.
 *
 * Android documents BATTERY_PROPERTY_CURRENT_NOW as microamps, but some OEM fuel gauges
 * report milliamps instead. Values below 20,000 are treated as milliamps so those devices
 * retain useful wattage reporting while standard microamp readings continue to work.
 */
private fun batteryCurrentToAmps(rawCurrent: Long): Double? {
    if (rawCurrent == Long.MIN_VALUE) return null
    return if (abs(rawCurrent) < 20_000L) {
        rawCurrent.toDouble() / 1_000.0
    } else {
        rawCurrent.toDouble() / 1_000_000.0
    }
}

/**
 * Passive thermal and power source. StatsManager's polling loop decides when to query it.
 */
class ThermalManager(private val context: Context, private val reporter: ErrorReporter) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    // Cached values for fast, non-blocking retrieval
    @Volatile private var currentThermalStatus = PowerManager.THERMAL_STATUS_NONE
    @Volatile private var cachedForecast: ThermalForecast = ThermalForecast.Unavailable
    private var lastHeadroomPollMs: Long? = null
    @Volatile private var cachedVoltageMv = 4000

    @Volatile private var headroomThresholds: Map<Int, Float>? = null
    private val headroomListener = if (Build.VERSION.SDK_INT >= 36) {
        PowerManager.OnThermalHeadroomChangedListener { _, _, _, thresholds ->
            headroomThresholds = thresholds
        }
    } else null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // ACTION_BATTERY_CHANGED is a sticky broadcast, we get it immediately on register
            // and then whenever battery state changes.
            cachedVoltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4000) ?: 4000
        }
    }

    private val thermalStatusListener =
        PowerManager.OnThermalStatusChangedListener { status ->
            currentThermalStatus = status
        }

    init {
        powerManager.addThermalStatusListener(thermalStatusListener)
        if (Build.VERSION.SDK_INT >= 36) headroomListener?.let {
            powerManager.addThermalHeadroomListener(context.mainExecutor, it)
        }
        context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    /** Heavy API call; StatsManager calls it about every 10 seconds off the main thread. */
    @Synchronized
    fun updateHeadroom() {
        val now = SystemClock.elapsedRealtime()
        if (lastHeadroomPollMs?.let { now - it < 10_000L } == true) return
        lastHeadroomPollMs = now
        if (Build.VERSION.SDK_INT >= 35 && headroomThresholds == null) {
            headroomThresholds = try { powerManager.thermalHeadroomThresholds } catch (error: Exception) {
                reporter.report(IssueCode.TELEMETRY, "thermalThresholds", error, notify = false)
                emptyMap()
            }
        }
        val headroom = try {
            powerManager.getThermalHeadroom(60)
        } catch (e: Exception) {
            reporter.report(IssueCode.TELEMETRY, "thermalHeadroom", e, notify = false)
            Float.NaN
        }
        cachedForecast = if (!headroom.isFinite() || headroom < 0f) {
            ThermalForecast.Unavailable
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            mapHeadroomToStatus(headroom)
        } else {
            ThermalForecast.Headroom(headroom)
        }
    }

    /**
     * Synchronous, non-blocking retrieval of current thermal and power metrics.
     * Uses cached voltage and listener status, but polls current amperage (fast).
     */
    fun getInstantThermalState(): ThermalPowerSample {
        // Poll current amperage (fast memory read on most modern devices)
        val rawCurrent = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)

        val currentAmps = batteryCurrentToAmps(rawCurrent) ?: 0.0

        // Use cached voltage from the broadcast receiver
        val netWatts = (cachedVoltageMv.toDouble() / 1000.0) * currentAmps

        return ThermalPowerSample(
            thermalStatus = ThermalStatus.fromInt(currentThermalStatus),
            thermalForecast = cachedForecast,
            netPowerWatts = netWatts
        )
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun mapHeadroomToStatus(headroom: Float): ThermalForecast {
        val thresholds = headroomThresholds.orEmpty().filter { (status, value) ->
            status in PowerManager.THERMAL_STATUS_LIGHT..PowerManager.THERMAL_STATUS_SHUTDOWN &&
                value.isFinite() && value > 0f
        }
        if (thresholds.isEmpty()) return ThermalForecast.Headroom(headroom)
        val highestStatus = thresholds.entries
            .filter { headroom >= it.value }
            .maxByOrNull { it.key }?.key
        return when {
            highestStatus != null -> ThermalForecast.Status(ThermalStatus.fromInt(highestStatus))
            thresholds.containsKey(PowerManager.THERMAL_STATUS_LIGHT) -> ThermalForecast.Status(ThermalStatus.NONE)
            else -> ThermalForecast.Headroom(headroom)
        }
    }

    fun cleanup() {
        try {
            try {
                if (Build.VERSION.SDK_INT >= 36) headroomListener?.let(powerManager::removeThermalHeadroomListener)
            } finally {
                powerManager.removeThermalStatusListener(thermalStatusListener)
            }
        } finally {
            try {
                context.unregisterReceiver(batteryReceiver)
            } catch (_: IllegalArgumentException) {
                // Cleanup may be requested more than once.
            }
        }
    }
}
