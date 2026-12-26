package com.example.bridge

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.example.data.PerformanceTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Auto-detects device RAM/performance class and listens for thermal throttling (API 29+).
 */
class DevicePerformanceMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var thermalListener: Any? = null

    private val _thermalWarning = MutableStateFlow(false)
    val thermalWarning: StateFlow<Boolean> = _thermalWarning.asStateFlow()

    val totalRamGb: Float by lazy {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        info.totalMem / (1024f * 1024f * 1024f)
    }

    val isLowRamDevice: Boolean by lazy {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.isLowRamDevice == true
    }

    fun detectDefaultTier(): PerformanceTier = when {
        isLowRamDevice || totalRamGb < 3.6f -> PerformanceTier.LOW
        totalRamGb >= 7.0f -> PerformanceTier.HIGH
        else -> PerformanceTier.MEDIUM
    }

    fun startMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener == null && powerManager != null) {
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                _thermalWarning.value = status >= PowerManager.THERMAL_STATUS_MODERATE
            }
            thermalListener = listener
            runCatching { powerManager?.addThermalStatusListener(listener) }
        }
    }

    fun stopMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener != null && powerManager != null) {
            val listener = thermalListener as PowerManager.OnThermalStatusChangedListener
            runCatching { powerManager?.removeThermalStatusListener(listener) }
            thermalListener = null
        }
    }
}
