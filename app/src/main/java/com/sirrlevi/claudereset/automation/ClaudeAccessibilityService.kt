package com.sirrlevi.claudereset.automation

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.sirrlevi.claudereset.core.AutoPilotPrefs
import com.sirrlevi.claudereset.core.LimitParser
import com.sirrlevi.claudereset.scheduler.ResetScheduler
import java.util.Locale

class ClaudeAccessibilityService : AccessibilityService() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.packageName?.toString() != CLAUDE_PACKAGE) return

        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != CLAUDE_PACKAGE) return

        val text = collectText(root)
        if (text.isBlank()) return

        handleCaptureRequest(root, text)
        handleLimitDetection(text)
        if (AutoPilotPrefs.enabled(this) && AutoPilotPrefs.pending(this)) {
            handlePendingExecution(root, text)
        }
    }

    override fun onInterrupt() = Unit

    private fun handleCaptureRequest(root: AccessibilityNodeInfo, text: String) {
        if (!AutoPilotPrefs.captureRequested(this) || findComposer(root) == null) return
        val identity = ConversationIdentity.capture(root, text)
        if (identity == null) {
            NotificationHelper.show(
                this,
                "Conversation not captured",
                "Keep the intended Claude chat open with its message composer visible, then try capturing again."
            )
            return
        }

        AutoPilotPrefs.saveTarget(this, identity.title, identity.anchor)
        AutoPilotPrefs.clearCaptureRequest(this)
        EventLogger.log(this, "TARGET_CAPTURED", "Captured visible chat: " + identity.title)
        NotificationHelper.show(
            this,
            "Claude conversation captured",
            "Saved visible identity for: " + identity.title + ". AutoPilot will require this identity before sending."
        )
    }

    private fun handleLimitDetection(text: String) {
        val detection = LimitParser.parse(text) ?: return
        val key = detection.resetAtMillis.toString()
        if (AutoPilotPrefs.lastDetectionKey(this) == key) return
        AutoPilotPrefs.setLastDetectionKey(this, key)

        if (!AutoPilotPrefs.enabled(this)) {
            EventLogger.log(this, "LIMIT_DETECTED", detection.detail + " (automation currently off)")
            NotificationHelper.show(
                this,
                "Claude session limit detected",
                detection.detail + ". Turn AutoPilot on to schedule automatic resume."
            )
            return
        }

        val exact = ResetScheduler.schedule(this, detection.resetAtMillis, detection.detail)
        EventLogger.log(
            this,
            "RESET_SCHEDULED",
            detection.detail + if (exact) " (exact alarm)" else " (inexact fallback; exact-alarm access unavailable)"
        )
        NotificationHelper.show(
            this,
            "Claude reset scheduled",
            detection.detail + if (exact) ". Exact alarm scheduled." else ". Exact alarm access is unavailable; Android may deliver the fallback alarm late."
        )
    }

    private fun handlePendingExecution(root: AccessibilityNodeInfo, text: String) {
        val stage = AutoPilotPrefs.stage(this)
        val identity = ConversationIdentity(
            AutoPilotPrefs.targetTitle(this),
            AutoPilotPrefs.targetAnchor(this)
        )

        if (!AutoPilotPrefs.hasTarget(this)) {
            pauseForReview("No target conversation has been captured. Capture the intended Claude chat first.")
            return
        }
        if (!identity.matches(text)) {
            pauseForReview("The visible Claude conversation does not match the saved target. No message was sent.")
            return
        }

        val prompt = AutoPilotPrefs.activePromptText(this).trim()
        if (prompt.isBlank()) {
            pauseForReview("No active prompt is selected. Choose a prompt in AutoPilot.")
            return
        }

        when (stage) {
            "PENDING", "WAITING_FOR_COMPOSER" -> insertPrompt(root, prompt)
            "PROMPT_INSERTED" -> clickSend(root, prompt)
            "VERIFYING" -> verifySubmission(root, text, prompt)
            "COMPLETED", "NEEDS_REVIEW" -> Unit
            "SCHEDULED" -> AutoPilotPrefs.setStage(this, "PENDING")
        }
    }

    private fun insertPrompt(root: AccessibilityNodeInfo, prompt: String) {
        val composer = findComposer(root) ?: run {
            AutoPilotPrefs.setStage(this, "WAITING_FOR_COMPOSER")
            return
        }
        val current = composer.text?.toString().orEmpty().trim()
        if (current.isNotEmpty()) {
            pauseForReview("The Claude message box already contains text. AutoPilot will not overwrite it.")
            return
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, prompt)
        }
        if (!composer.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            pauseForReview("Claude's message box did not accept automated text entry.")
            return
        }
        AutoPilotPrefs.setStage(this, "PROMPT_INSERTED")
        EventLogger.log(this, "PROMPT_INSERTED", "Prompt text inserted; waiting for a labelled send control.")
    }

    private fun clickSend(root: AccessibilityNodeInfo, prompt: String) {
        val current = findComposer(root)?.text?.toString().orEmpty().trim()
        if (current != prompt.trim()) {
            pauseForReview("The text in Claude's composer changed after insertion. No send action was taken.")
            return
        }

        val button = findSendButton(root)
        if (button == null) {
            pauseForReview("Prompt inserted, but Claude did not expose a clearly labelled Send button. Tap Send manually.")
            return
        }
        if (!button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            pauseForReview("Claude's Send control rejected the accessibility click. The prompt remains unverified.")
            return
        }

        AutoPilotPrefs.setStage(this, "VERIFYING")
        AutoPilotPrefs.setVerificationDeadline(this, System.currentTimeMillis() + VERIFY_TIMEOUT_MS)
        mainHandler.postDelayed({
            if (AutoPilotPrefs.stage(this) == "VERIFYING") {
                pauseForReview("The send action was tapped, but Claude did not expose enough visible evidence to verify it. AutoPilot will not retry to avoid duplicates.")
            }
        }, VERIFY_TIMEOUT_MS)
        EventLogger.log(this, "SEND_TAPPED", "Send control activated; awaiting visible message confirmation.")
        NotificationHelper.show(
            this,
            "Claude prompt submitted — verifying",
            "AutoPilot activated Claude's Send control and is checking for the message in the conversation."
        )
    }

    private fun verifySubmission(root: AccessibilityNodeInfo, text: String, prompt: String) {
        val snippet = prompt.take(64).trim()
        val promptVisible = snippet.length >= 24 &&
            ConversationIdentity.normalize(text).contains(ConversationIdentity.normalize(snippet))
        val composerText = findComposer(root)?.text?.toString().orEmpty().trim()

        if (promptVisible && composerText.isBlank()) {
            AutoPilotPrefs.setStage(this, "COMPLETED")
            AutoPilotPrefs.setPending(this, false)
            EventLogger.log(this, "SUBMISSION_VERIFIED", "Prompt visible in target conversation after sending.")
            NotificationHelper.show(
                this,
                "Claude prompt verified",
                "The saved prompt is visible in the captured Claude conversation."
            )
            return
        }

        if (System.currentTimeMillis() > AutoPilotPrefs.verificationDeadline(this)) {
            pauseForReview("Send was tapped, but the message could not be verified. AutoPilot will not retry to avoid sending duplicates.")
        }
    }

    private fun pauseForReview(message: String) {
        if (AutoPilotPrefs.stage(this) == "NEEDS_REVIEW") return
        AutoPilotPrefs.setStage(this, "NEEDS_REVIEW")
        EventLogger.log(this, "NEEDS_REVIEW", message)
        NotificationHelper.show(this, "Claude AutoPilot paused", message)
    }

    private fun findComposer(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        val candidates = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            if (node.isEditable && node.isEnabled && node.isVisibleToUser) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                candidates.add(bounds.bottom to node)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { stack.add(it) }
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            if (node.isClickable && node.isEnabled && node.isVisibleToUser) {
                val text = node.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val description = node.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
                if (text == "send" || text == "send message" ||
                    description == "send" || description == "send message"
                ) return node
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { stack.add(it) }
        }
        return null
    }

    private fun collectText(root: AccessibilityNodeInfo): String {
        val output = StringBuilder()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            val value = node.text?.toString()?.trim().orEmpty()
            if (value.isNotBlank()) output.append(value).append('\n')
            val description = node.contentDescription?.toString()?.trim().orEmpty()
            if (description.isNotBlank() && description != value) output.append(description).append('\n')
            for (i in node.childCount - 1 downTo 0) node.getChild(i)?.let { stack.add(it) }
        }
        return output.toString()
    }

    companion object {
        private const val CLAUDE_PACKAGE = "com.anthropic.claude"
        private const val VERIFY_TIMEOUT_MS = 60_000L
    }
}
