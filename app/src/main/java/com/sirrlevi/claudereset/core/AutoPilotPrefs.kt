package com.sirrlevi.claudereset.core

import android.content.Context
import java.util.UUID

object AutoPilotPrefs {
    private const val FILE = "claude_autopilot_state"
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean("enabled", false)
    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("enabled", value).commit()
    }

    fun resetAt(context: Context): Long = prefs(context).getLong("reset_at", 0L)
    fun setReset(context: Context, timestamp: Long, detail: String) {
        prefs(context).edit()
            .putLong("reset_at", timestamp)
            .putString("reset_detail", detail)
            .putString("execution_id", UUID.randomUUID().toString())
            .putString("execution_stage", "SCHEDULED")
            .putBoolean("pending_resume", false)
            .commit()
    }
    fun resetDetail(context: Context): String = prefs(context).getString("reset_detail", "") ?: ""

    fun activePromptId(context: Context): Long = prefs(context).getLong("active_prompt_id", -1L)
    fun setActivePrompt(context: Context, id: Long, title: String, content: String) {
        prefs(context).edit()
            .putLong("active_prompt_id", id)
            .putString("active_prompt_title", title)
            .putString("active_prompt_text", content)
            .commit()
    }
    fun activePromptTitle(context: Context): String = prefs(context).getString("active_prompt_title", "") ?: ""
    fun activePromptText(context: Context): String = prefs(context).getString("active_prompt_text", "") ?: ""
    fun clearActivePrompt(context: Context) {
        prefs(context).edit()
            .remove("active_prompt_id")
            .remove("active_prompt_title")
            .remove("active_prompt_text")
            .commit()
    }

    fun requestCapture(context: Context) {
        prefs(context).edit()
            .putBoolean("capture_requested", true)
            .putString("capture_status", "WAITING")
            .putLong("capture_started_at", System.currentTimeMillis())
            .putInt("capture_attempts", 0)
            .remove("capture_error")
            .commit()
    }
    fun captureRequested(context: Context): Boolean = prefs(context).getBoolean("capture_requested", false)
    fun clearCaptureRequest(context: Context) {
        prefs(context).edit().putBoolean("capture_requested", false).commit()
    }
    fun captureStatus(context: Context): String =
        prefs(context).getString("capture_status", "NOT_STARTED") ?: "NOT_STARTED"
    fun setCaptureStatus(context: Context, status: String, detail: String = "") {
        prefs(context).edit()
            .putString("capture_status", status)
            .putString("capture_error", detail)
            .commit()
    }
    fun captureDetail(context: Context): String =
        prefs(context).getString("capture_error", "") ?: ""
    fun incrementCaptureAttempts(context: Context): Int {
        val p = prefs(context)
        val next = p.getInt("capture_attempts", 0) + 1
        p.edit().putInt("capture_attempts", next).commit()
        return next
    }
    fun serviceConnected(context: Context): Boolean =
        prefs(context).getBoolean("accessibility_connected", false)
    fun setServiceConnected(context: Context, connected: Boolean) {
        prefs(context).edit()
            .putBoolean("accessibility_connected", connected)
            .putLong("accessibility_last_seen", System.currentTimeMillis())
            .commit()
    }
    fun lastServicePackage(context: Context): String =
        prefs(context).getString("accessibility_last_package", "") ?: ""
    fun setLastServicePackage(context: Context, value: String) {
        prefs(context).edit()
            .putString("accessibility_last_package", value)
            .putLong("accessibility_last_seen", System.currentTimeMillis())
            .commit()
    }

    fun saveTarget(context: Context, title: String, anchor: String) {
        prefs(context).edit()
            .putString("target_title", title)
            .putString("target_anchor", anchor)
            .putLong("target_captured_at", System.currentTimeMillis())
            .putString("capture_status", "SUCCESS")
            .putString("capture_error", "")
            .putBoolean("capture_requested", false)
            .commit()
    }
    fun targetTitle(context: Context): String = prefs(context).getString("target_title", "") ?: ""
    fun targetAnchor(context: Context): String = prefs(context).getString("target_anchor", "") ?: ""
    fun hasTarget(context: Context): Boolean =
        targetTitle(context).isNotBlank() && targetAnchor(context).isNotBlank()
    fun clearTarget(context: Context) {
        prefs(context).edit()
            .remove("target_title")
            .remove("target_anchor")
            .remove("target_captured_at")
            .commit()
    }

    fun pending(context: Context): Boolean = prefs(context).getBoolean("pending_resume", false)
    fun setPending(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("pending_resume", value).commit()
    }
    fun stage(context: Context): String =
        prefs(context).getString("execution_stage", "IDLE") ?: "IDLE"
    fun setStage(context: Context, value: String) {
        prefs(context).edit()
            .putString("execution_stage", value)
            .putLong("stage_changed_at", System.currentTimeMillis())
            .commit()
    }
    fun stageChangedAt(context: Context): Long = prefs(context).getLong("stage_changed_at", 0L)
    fun verificationDeadline(context: Context): Long = prefs(context).getLong("verification_deadline", 0L)
    fun setVerificationDeadline(context: Context, timestamp: Long) {
        prefs(context).edit().putLong("verification_deadline", timestamp).commit()
    }
    fun lastDetectionKey(context: Context): String =
        prefs(context).getString("last_detection_key", "") ?: ""
    fun setLastDetectionKey(context: Context, key: String) {
        prefs(context).edit().putString("last_detection_key", key).commit()
    }
}
