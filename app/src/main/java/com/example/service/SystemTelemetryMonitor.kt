package com.example.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

data class DeviceTelemetry(
    val batteryPercent: Int,
    val batteryTempCelsius: Float,
    val isCharging: Boolean,
    val thermalStatusLabel: String,
    val isThermalThrottled: Boolean,
    val manufacturer: String,
    val oemKillerDetected: Boolean,
    val oemGuideSteps: List<String>
)

class SystemTelemetryMonitor(private val context: Context) {

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10f
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val (thermalLabel, throttled) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (pm.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "NOMINAL" to false
                PowerManager.THERMAL_STATUS_LIGHT -> "WARM" to false
                PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE" to false
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE (DOWNCLOCK)" to true
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL (THROTTLED)" to true
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "EMERGENCY (LOCKED)" to true
                else -> "NOMINAL" to false
            }
        } else {
            val highTemp = tempC >= 42.0f
            (if (highTemp) "ELEVATED (DOWNCLOCK)" else "NOMINAL") to highTemp
        }

        val mfr = Build.MANUFACTURER.orEmpty()
        val lower = mfr.lowercase()
        val (isOemKiller, steps) = when {
            lower.contains("xiaomi") || lower.contains("redmi") || lower.contains("poco") -> true to listOf(
                "1. Open Settings -> Apps -> Manage Apps -> Lilith-OS.",
                "2. Enable 'Autostart' to protect Proot background sessions.",
                "3. Set Battery Saver to 'No restrictions'."
            )
            lower.contains("huawei") || lower.contains("honor") -> true to listOf(
                "1. Open Settings -> Battery -> App Launch.",
                "2. Locate Lilith-OS and toggle off 'Manage automatically'.",
                "3. Enable Auto-launch, Secondary launch, and Run in background."
            )
            lower.contains("oneplus") || lower.contains("oppo") || lower.contains("realme") -> true to listOf(
                "1. Open App Info -> Battery Usage -> Lilith-OS.",
                "2. Enable 'Allow background activity' and 'Allow auto launch'.",
                "3. Lock Lilith-OS in Recents tray to prevent ColorOS/OxygenOS sweeps."
            )
            lower.contains("samsung") -> true to listOf(
                "1. Open Settings -> Battery -> Background usage limits.",
                "2. Add Lilith-OS to 'Never sleeping apps'.",
                "3. Set App Battery Usage to 'Unrestricted'."
            )
            else -> false to listOf(
                "1. Standard Android Doze detected ($mfr).",
                "2. Recommended: Keep 'Keep Awake During Tasks' enabled in Wake Management."
            )
        }

        return DeviceTelemetry(
            batteryPercent = pct,
            batteryTempCelsius = tempC,
            isCharging = charging,
            thermalStatusLabel = thermalLabel,
            isThermalThrottled = throttled || tempC >= 43.0f,
            manufacturer = mfr.ifBlank { "Android" },
            oemKillerDetected = isOemKiller,
            oemGuideSteps = steps
        )
    }

    fun pulseHaptic(enabled: Boolean, heavy: Boolean = false) {
        if (!enabled) return
        runCatching {
            val duration = if (heavy) 24L else 10L
            val amplitude = if (heavy) 160 else 80
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                val v = vm.defaultVibrator
                if (v.hasVibrator()) {
                    v.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                }
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (v.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(duration)
                    }
                }
            }
        }
    }
}
