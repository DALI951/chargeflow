package com.dali951.chargeflow.data.export

import com.dali951.chargeflow.data.db.BatterySessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {
    fun buildSessionsCsv(sessions: List<BatterySessionEntity>, dualCell: Boolean): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("id,type,plugged_source,start_time,end_time,duration_sec,start_pct,end_pct,delta_pct,avg_wattage_w,peak_wattage_w,avg_temp_c,max_temp_c,peak_voltage_mv,estimated_capacity_mah")
        for (s in sessions) {
            val startStr = df.format(Date(s.startTimeMs))
            val endStr = s.endTimeMs?.let { df.format(Date(it)) } ?: ""
            val durSec = s.durationMs() / 1000L
            val peakV = if (dualCell && s.peakRawVoltageMv in 2800..4900) s.peakRawVoltageMv * 2 else s.peakRawVoltageMv
            sb.appendLine(
                String.format(
                    Locale.US,
                    "%d,%s,%s,%s,%s,%d,%d,%d,%d,%.2f,%.2f,%.1f,%.1f,%d,%s",
                    s.id,
                    s.type,
                    s.pluggedType,
                    startStr,
                    endStr,
                    durSec,
                    s.startLevel,
                    s.endLevel,
                    s.deltaLevel,
                    s.displayAvgWattageW(dualCell),
                    s.displayPeakWattageW(dualCell),
                    s.avgTempC,
                    s.maxTempC,
                    peakV,
                    s.estimatedCapacityMah?.toString() ?: "",
                ),
            )
        }
        return sb.toString()
    }
}
