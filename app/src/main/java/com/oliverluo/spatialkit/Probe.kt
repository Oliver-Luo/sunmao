package com.oliverluo.spatialkit

import android.util.Log

/**
 * Structured JSON telemetry emitter to logcat for automated playtesting,
 * JVM-vs-Emulator physics parity checks, and 30-min soak test memory/pool verification.
 */
object SpatialProbe {
    const val TAG = "SpatialProbe"

    fun emit(app: String, event: String, fields: Map<String, Any?>) {
        val sb = StringBuilder(160)
        sb.append("{\"app\":\"").append(escape(app))
            .append("\",\"event\":\"").append(escape(event))
            .append("\",\"uptimeSec\":").append("%.2f".format(SpatialTickHub.uptimeSec))
            .append(",\"avgFrameMs\":").append("%.2f".format(SpatialTickHub.avgFrameMs))
        for ((k, v) in fields) {
            sb.append(",\"").append(escape(k)).append("\":")
            when (v) {
                null -> sb.append("null")
                is Number, is Boolean -> sb.append(v.toString())
                else -> sb.append("\"").append(escape(v.toString())).append("\"")
            }
        }
        sb.append("}")
        Log.i(TAG, sb.toString())
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}
