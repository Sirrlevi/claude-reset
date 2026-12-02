package com.sirrlevi.claudereset

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sirrlevi.claudereset.automation.ClaudeAccessibilityService
import com.sirrlevi.claudereset.core.AutoPilotPrefs
import com.sirrlevi.claudereset.data.AppDatabase
import com.sirrlevi.claudereset.data.EventEntity
import com.sirrlevi.claudereset.data.PromptEntity
import com.sirrlevi.claudereset.scheduler.ResetScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 8418)
        }
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AutoPilotApp()
                }
            }
        }
    }
}

@Composable
private fun AutoPilotApp() {
    val context = LocalContext.current
    val database = remember { AppDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val prompts by database.promptDao().observeAll().collectAsState(initial = emptyList())
    val events by database.eventDao().observeRecent().collectAsState(initial = emptyList())

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var enabled by remember { mutableStateOf(AutoPilotPrefs.enabled(context)) }
    var resetAt by remember { mutableLongStateOf(AutoPilotPrefs.resetAt(context)) }
    var stage by remember { mutableStateOf(AutoPilotPrefs.stage(context)) }
    var targetTitle by remember { mutableStateOf(AutoPilotPrefs.targetTitle(context)) }
    var captureRequested by remember { mutableStateOf(AutoPilotPrefs.captureRequested(context)) }
    var captureStatus by remember { mutableStateOf(AutoPilotPrefs.captureStatus(context)) }
    var captureDetail by remember { mutableStateOf(AutoPilotPrefs.captureDetail(context)) }
    var serviceConnected by remember { mutableStateOf(AutoPilotPrefs.serviceConnected(context)) }
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            enabled = AutoPilotPrefs.enabled(context)
            resetAt = AutoPilotPrefs.resetAt(context)
            stage = AutoPilotPrefs.stage(context)
            targetTitle = AutoPilotPrefs.targetTitle(context)
            captureRequested = AutoPilotPrefs.captureRequested(context)
            captureStatus = AutoPilotPrefs.captureStatus(context)
            captureDetail = AutoPilotPrefs.captureDetail(context)
            serviceConnected = AutoPilotPrefs.serviceConnected(context) || isAccessibilityEnabled(context)
            delay(1000)
        }
    }

    val selectedPrompt = prompts.firstOrNull { it.id == AutoPilotPrefs.activePromptId(context) }

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Claude AutoPilot", style = MaterialTheme.typography.headlineMedium)
                Text("Session reset automation", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            TabRow(selectedTabIndex = selectedTab) {
                listOf("Home", "Prompts", "History", "Settings").forEachIndexed { index, label ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
                }
            }

            when (selectedTab) {
                0 -> DashboardScreen(
                    context = context,
                    now = now,
                    enabled = enabled,
                    resetAt = resetAt,
                    stage = stage,
                    targetTitle = targetTitle,
                    captureRequested = captureRequested,
                    captureStatus = captureStatus,
                    captureDetail = captureDetail,
                    serviceConnected = serviceConnected,
                    selectedPrompt = selectedPrompt,
                    onToggle = { value ->
                        AutoPilotPrefs.setEnabled(context, value)
                        enabled = value
                        if (value) ResetScheduler.rescheduleSaved(context) else ResetScheduler.cancel(context)
                    },
                    onCapture = {
                        if (!isAccessibilityEnabled(context)) {
                            Toast.makeText(context, "Enable Claude AutoPilot accessibility first.", Toast.LENGTH_LONG).show()
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        } else {
                            AutoPilotPrefs.clearTarget(context)
                            AutoPilotPrefs.requestCapture(context)
                            Toast.makeText(context, "Capture requested. Claude will be checked even if its composer is disabled by the usage-limit panel.", Toast.LENGTH_LONG).show()
                            openClaude(context)
                        }
                    },
                    onOpenClaude = { openClaude(context) }
                )
                1 -> PromptManagerScreen(
                    prompts = prompts,
                    selectedId = AutoPilotPrefs.activePromptId(context),
                    onSave = { id, title, content ->
                        scope.launch {
                            if (id == 0L) {
                                val newId = database.promptDao().insert(PromptEntity(title = title, content = content))
                                AutoPilotPrefs.setActivePrompt(context, newId, title, content)
                            } else {
                                val old = database.promptDao().findById(id)
                                if (old != null) {
                                    val updated = old.copy(title = title, content = content, updatedAt = System.currentTimeMillis())
                                    database.promptDao().update(updated)
                                    if (AutoPilotPrefs.activePromptId(context) == id) {
                                        AutoPilotPrefs.setActivePrompt(context, id, title, content)
                                    }
                                }
                            }
                        }
                    },
                    onDelete = { prompt ->
                        scope.launch {
                            database.promptDao().delete(prompt.id)
                            if (AutoPilotPrefs.activePromptId(context) == prompt.id) AutoPilotPrefs.clearActivePrompt(context)
                        }
                    },
                    onSelect = { prompt ->
                        AutoPilotPrefs.setActivePrompt(context, prompt.id, prompt.title, prompt.content)
                    }
                )
                2 -> HistoryScreen(events = events)
                else -> SettingsScreen(context = context, resetAt = resetAt, targetTitle = targetTitle)
            }
        }
    }
}

@Composable
private fun DashboardScreen(
    context: Context,
    now: Long,
    enabled: Boolean,
    resetAt: Long,
    stage: String,
    targetTitle: String,
    captureRequested: Boolean,
    captureStatus: String,
    captureDetail: String,
    serviceConnected: Boolean,
    selectedPrompt: PromptEntity?,
    onToggle: (Boolean) -> Unit,
    onCapture: () -> Unit,
    onOpenClaude: () -> Unit
) {
    val remaining = if (resetAt > now) (resetAt - now) / 1000L else 0L
    val statusColor = when (stage) {
        "NEEDS_REVIEW" -> MaterialTheme.colorScheme.error
        "COMPLETED" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Automation", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (enabled) "AutoPilot is enabled" else "AutoPilot is paused")
                            Text(
                                if (serviceConnected) "Accessibility service connected."
                                else "Accessibility service is not connected yet. Enable it in Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (serviceConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                        Switch(checked = enabled, onCheckedChange = onToggle)
                    }
                    Text("Execution state: " + stage.replace('_', ' '), color = statusColor)
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Next Claude session reset", style = MaterialTheme.typography.titleMedium)
                    if (resetAt > now) {
                        Text(formatCountdown(remaining), style = MaterialTheme.typography.headlineLarge)
                        Text(formatTime(resetAt), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("No reset time scheduled", style = MaterialTheme.typography.titleLarge)
                        Text("The accessibility service will read a reset time when Claude displays a session-limit message.")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Target conversation", style = MaterialTheme.typography.titleMedium)
                    Text(targetTitle.ifBlank { "Not captured yet" }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        when (captureStatus) {
                            "SUCCESS" -> "Conversation captured successfully."
                            "WAITING" -> "Waiting for Claude's conversation screen…"
                            "WAITING_FOR_CLAUDE" -> captureDetail.ifBlank { "Waiting for Claude's screen…" }
                            "WAITING_FOR_WINDOW" -> captureDetail.ifBlank { "Waiting for an active Claude window…" }
                            "SCREEN_NOT_READABLE", "SCREEN_NOT_RECOGNIZED" -> captureDetail.ifBlank { "Claude screen could not be read. Open the chat and capture again." }
                            "NOT_STARTED" -> "Capture the intended chat before enabling automatic sending."
                            else -> captureDetail.ifBlank { "Capture status: " + captureStatus.replace('_', ' ').lowercase() }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (captureStatus == "SUCCESS") MaterialTheme.colorScheme.primary
                            else if (captureStatus == "SCREEN_NOT_READABLE" || captureStatus == "SCREEN_NOT_RECOGNIZED")
                                MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onCapture, modifier = Modifier.fillMaxWidth()) {
                        Text(if (captureRequested) "Capture requested — open Claude" else "Capture current Claude conversation")
                    }
                    OutlinedButton(onClick = onOpenClaude, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Claude")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Active prompt", style = MaterialTheme.typography.titleMedium)
                    Text(selectedPrompt?.title ?: "No prompt selected")
                    Text(
                        selectedPrompt?.content ?: "Create a prompt in the Prompts tab and select it here.",
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        item {
            Text(
                "Safety: AutoPilot will not overwrite text already in Claude's composer. If it cannot verify the saved conversation or a labelled Send button, it pauses for review instead of guessing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PromptManagerScreen(
    prompts: List<PromptEntity>,
    selectedId: Long,
    onSave: (Long, String, String) -> Unit,
    onDelete: (PromptEntity) -> Unit,
    onSelect: (PromptEntity) -> Unit
) {
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PromptEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { editing = null; showEditor = true },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Add prompt preset") }

        if (prompts.isEmpty()) {
            Text("No prompts yet. Add a prompt you want AutoPilot to send after a session reset.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(prompts, key = { it.id }) { prompt ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(prompt.title, style = MaterialTheme.typography.titleMedium)
                            Text(prompt.content, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (prompt.id == selectedId) "Selected for automation" else "Not selected",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(onClick = { onSelect(prompt) }) { Text("Use this") }
                                OutlinedButton(onClick = { editing = prompt; showEditor = true }) { Text("Edit") }
                                TextButton(onClick = { onDelete(prompt) }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        val original = editing
        var title by remember(showEditor, original?.id) { mutableStateOf(original?.title.orEmpty()) }
        var content by remember(showEditor, original?.id) { mutableStateOf(original?.content.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (original == null) "New prompt" else "Edit prompt") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Preset name") }, singleLine = true)
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Prompt to send") },
                        minLines = 5,
                        maxLines = 10
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = title.isNotBlank() && content.isNotBlank(),
                    onClick = {
                        onSave(original?.id ?: 0L, title.trim(), content.trim())
                        showEditor = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HistoryScreen(events: List<EventEntity>) {
    if (events.isEmpty()) {
        Text("No activity yet. Detected reset times, scheduling, send attempts and verification results will appear here.")
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(events, key = { it.id }) { event ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(event.type.replace('_', ' '), style = MaterialTheme.typography.titleSmall)
                        Text(event.detail)
                        Text(formatTime(event.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(context: Context, resetAt: Long, targetTitle: String) {
    val accessibilityOn = isAccessibilityEnabled(context)
    val exactAlarmsAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.canScheduleExactAlarms()
    } else true

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Accessibility service", style = MaterialTheme.typography.titleMedium)
                    Text(if (accessibilityOn) "Enabled" else "Disabled")
                    Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Open accessibility settings")
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Exact reset alarms", style = MaterialTheme.typography.titleMedium)
                    Text(if (exactAlarmsAllowed) "Exact-alarm access available" else "Exact-alarm access not granted; scheduling may be delayed")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exactAlarmsAllowed) {
                        Button(onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                .setData(Uri.parse("package:" + context.packageName))
                            context.startActivity(intent)
                        }) { Text("Allow exact alarms") }
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Current setup", style = MaterialTheme.typography.titleMedium)
                    Text("Captured conversation: " + targetTitle.ifBlank { "None" })
                    Text("Reset timestamp: " + if (resetAt > 0L) formatTime(resetAt) else "Not scheduled")
                    OutlinedButton(onClick = {
                        AutoPilotPrefs.clearTarget(context)
                        Toast.makeText(context, "Saved conversation identity cleared.", Toast.LENGTH_SHORT).show()
                    }) { Text("Clear captured conversation") }
                }
            }
        }
        item {
            Text(
                "Important Android limits: a secure lock screen cannot be bypassed. Background app launches can be blocked by Android or the phone manufacturer. When blocked, AutoPilot keeps the task pending and shows an Open Claude notification. A reset timestamp is only scheduled when a session-limit message includes a parseable reset time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, ClaudeAccessibilityService::class.java).flattenToString()
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ).orEmpty()
    return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
}

private fun openClaude(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage("com.anthropic.claude")
    if (intent == null) {
        Toast.makeText(context, "Claude app was not found on this device.", Toast.LENGTH_LONG).show()
        return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    context.startActivity(intent)
}

private fun formatCountdown(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
}

private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("EEE, dd MMM yyyy · hh:mm a", Locale.getDefault()).format(Date(timestamp))
