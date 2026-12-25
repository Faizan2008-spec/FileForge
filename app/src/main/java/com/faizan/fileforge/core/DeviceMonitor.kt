package com.faizan.fileforge.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import com.faizan.fileforge.model.BatterySnapshot
import com.faizan.fileforge.model.DeviceSpecSection
import com.faizan.fileforge.model.Formatters
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

object DeviceMonitor {

    fun collectBattery(context: Context): BatterySnapshot {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val statusCode = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val status = when (statusCode) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
            else -> "Unknown"
        }
        val pluggedCode = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugged = when (pluggedCode) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
        val health = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val currentNowUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = if (kotlin.math.abs(currentNowUa) > 10_000) currentNowUa / 1000f else currentNowUa.toFloat()
        val watts = (kotlin.math.abs(currentMa) * voltageMv) / 1_000_000f
        val chargeCounterUah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeCounterMah = if (chargeCounterUah > 0) chargeCounterUah / 1000f else null

        return BatterySnapshot(
            level = pct.coerceIn(0, 100),
            status = status,
            plugged = plugged,
            health = health,
            technology = tech,
            temperatureC = tempC,
            voltageMv = voltageMv,
            currentMa = currentMa,
            powerWatts = watts,
            chargeCounterMah = chargeCounterMah
        )
    }

    fun collectSpecs(context: Context): List<DeviceSpecSection> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.totalBytes
        val availStorage = stat.availableBytes

        val dm = context.resources.displayMetrics
        val uptimeSec = SystemClock.elapsedRealtime() / 1000
        val uptimeStr = String.format(Locale.US, "%dh %dm %ds", uptimeSec / 3600, (uptimeSec % 3600) / 60, uptimeSec % 60)

        val cores = Runtime.getRuntime().availableProcessors()
        val freqs = (0 until cores).mapNotNull { i ->
            readSmall("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
                ?.toLongOrNull()?.let { "cpu$i: ${it / 1000} MHz" }
        }.joinToString("  •  ").ifEmpty { "Restricted" }

        val kernel = readSmall("/proc/version")?.take(120) ?: System.getProperty("os.version").orEmpty()
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE

        return listOf(
            DeviceSpecSection(
                "Device & OS",
                listOf(
                    "Manufacturer" to Build.MANUFACTURER,
                    "Brand / Model" to "${Build.BRAND} ${Build.MODEL}",
                    "Device / Board" to "${Build.DEVICE} / ${Build.BOARD}",
                    "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    "Security Patch" to Build.VERSION.SECURITY_PATCH,
                    "Build ID" to Build.DISPLAY,
                    "Uptime" to uptimeStr,
                    "Kernel" to kernel
                )
            ),
            DeviceSpecSection(
                "Hardware",
                listOf(
                    "SoC / Hardware" to "$socModel (${Build.HARDWARE})",
                    "CPU Cores" to "$cores",
                    "ABIs" to Build.SUPPORTED_ABIS.joinToString(", "),
                    "CPU Freq" to freqs,
                    "Display" to "${dm.widthPixels}×${dm.heightPixels} @ ${dm.densityDpi} dpi"
                )
            ),
            DeviceSpecSection(
                "Memory & Storage",
                listOf(
                    "RAM Total" to Formatters.size(mi.totalMem),
                    "RAM Available" to "${Formatters.size(mi.availMem)} (${if (mi.lowMemory) "LOW" else "OK"})",
                    "Storage Total" to Formatters.size(totalStorage),
                    "Storage Free" to Formatters.size(availStorage)
                )
            )
        )
    }

    fun exportJson(specs: List<DeviceSpecSection>, battery: BatterySnapshot): String {
        val root = JSONObject()
        val sections = JSONArray()
        for (s in specs) {
            val items = JSONObject()
            for ((k, v) in s.items) items.put(k, v)
            sections.put(JSONObject().apply {
                put("title", s.title)
                put("items", items)
            })
        }
        root.put("specs", sections)
        root.put("battery", JSONObject().apply {
            put("level", battery.level)
            put("status", battery.status)
            put("plugged", battery.plugged)
            put("health", battery.health)
            put("temperatureC", battery.temperatureC)
            put("voltageMv", battery.voltageMv)
            put("currentMa", battery.currentMa)
            put("powerWatts", battery.powerWatts)
        })
        return root.toString(2)
    }

    private fun readSmall(path: String): String? = runCatching {
        File(path).takeIf { it.canRead() }?.readText()?.trim()
    }.getOrNull()
}
