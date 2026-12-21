package com.pause.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class ReminderSlot(val hour: Int, val minute: Int, val days: Set<Int>) {
    fun label(): String {
        val time = LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern("h:mm a"))
        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        return "$time • " + if (days.size == 7) "Every day" else names.filterIndexed { i, _ -> days.contains(i + 1) }.joinToString(", ")
    }
    fun toJson() = JSONObject().put("hour", hour).put("minute", minute)
        .put("days", days.sorted().joinToString(",")).toString()
    companion object {
        fun parse(json: String): List<ReminderSlot> = try {
            val a = JSONArray(json)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                ReminderSlot(o.optInt("hour"), o.optInt("minute"),
                    o.optString("days").split(",").mapNotNull { it.toIntOrNull() }.toSet())
            }
        } catch (_: Exception) { emptyList() }
    }
}

class MainActivity : ComponentActivity() {
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val channel = NotificationChannel(PausePrefs.CHANNEL, "Pause reminders", NotificationManager.IMPORTANCE_DEFAULT)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        setContent { PauseTheme {
            PauseHome(
                requestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                sendTest = { showTestReminder() }
            )
        } }
    }
    private fun showTestReminder() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS); return
        }
        val msg = "Take a breath. You can choose what happens next."
        val n = NotificationCompat.Builder(this, PausePrefs.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Pause reminder")
            .setContentText(msg).setAutoCancel(true).build()
        NotificationManagerCompat.from(this).notify(777, n)
    }
}

@Composable
private fun PauseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF8ED9B0), secondary = Color(0xFF9ABCB0),
        background = Color(0xFF101715), surface = Color(0xFF19231F),
        onPrimary = Color(0xFF102018), onBackground = Color(0xFFEAF3EE),
        onSurface = Color(0xFFEAF3EE)
    ), content = content)
}

@Composable
private fun PauseHome(requestNotificationPermission: () -> Unit, sendTest: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PausePrefs.FILE, Context.MODE_PRIVATE) }
    var promise by remember { mutableStateOf(prefs.getString("personal_promise", "I want to be in control of my choices.") ?: "") }
    var editingPromise by remember { mutableStateOf(false) }
    var messagesText by remember { mutableStateOf(prefs.getString(PausePrefs.MESSAGES, "I choose my long-term goals over a temporary impulse.") ?: "") }
    var randomEnabled by remember { mutableStateOf(prefs.getBoolean(PausePrefs.RANDOM, true)) }
    var scheduleEnabled by remember { mutableStateOf(prefs.getBoolean(PausePrefs.ENABLED, false)) }
    var slots by remember { mutableStateOf(ReminderSlot.parse(prefs.getString(PausePrefs.SCHEDULES, "[]") ?: "[]")) }
    var selectedDays by remember { mutableStateOf(setOf(1,2,3,4,5,6,7)) }
    var resetSeconds by remember { mutableIntStateOf(0) }
    var showAddSchedule by remember { mutableStateOf(false) }

    LaunchedEffect(resetSeconds) {
        if (resetSeconds > 0) {
            delay(1000)
            resetSeconds -= 1
        }
    }

    fun persistSchedules() {
        val array = JSONArray()
        slots.forEach { array.put(JSONObject(it.toJson())) }
        prefs.edit().putString(PausePrefs.SCHEDULES, array.toString()).putBoolean(PausePrefs.ENABLED, scheduleEnabled).apply()
        ReminderScheduler.scheduleNext(context)
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PauseCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.width(10.dp))
                    Column { Text("PAUSE", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text("Your moment to choose", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                    Spacer(Modifier.weight(1f)); Icon(Icons.Default.Shield, "Privacy-first", tint = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Text("A little space between an urge and an action.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("You don't have to act on every impulse. Take a moment and choose what happens next.", color = MaterialTheme.colorScheme.secondary)
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("YOUR PERSONAL PROMISE", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        if (editingPromise) {
                            OutlinedTextField(promise, { promise = it }, label = { Text("Your promise") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                            Button(onClick = { prefs.edit().putString("personal_promise", promise).apply(); editingPromise = false }) { Text("Save promise") }
                        } else {
                            Text(promise.ifBlank { "Write a promise to yourself." })
                            OutlinedButton(onClick = { editingPromise = true }) { Text("Edit promise") }
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF20372D)), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("60-SECOND RESET", color = Color(0xFFB7E6CB), fontWeight = FontWeight.Bold)
                        Text(if (resetSeconds > 0) "$resetSeconds" else "Breathe. Refocus. Choose.", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Button(onClick = { resetSeconds = if (resetSeconds > 0) 0 else 60 }) { Text(if (resetSeconds > 0) "End reset" else "Start reset") }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("REMINDER SETTINGS", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text("Custom schedule", fontWeight = FontWeight.SemiBold); Text("Pause will send reminders on selected days and times.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                            Switch(checked = scheduleEnabled, onCheckedChange = { scheduleEnabled = it; persistSchedules(); if (it) requestNotificationPermission() })
                        }
                        slots.forEachIndexed { index, slot ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Schedule, null, tint = MaterialTheme.colorScheme.secondary)
                                Text(slot.label(), Modifier.weight(1f).padding(start = 8.dp))
                                TextButton(onClick = { slots = slots.toMutableList().also { it.removeAt(index) }; persistSchedules() }) { Text("Remove") }
                            }
                        }
                        OutlinedButton(onClick = { showAddSchedule = true }, modifier = Modifier.fillMaxWidth()) { Text("Add reminder time") }
                        Divider()
                        Text("PERSONAL MESSAGES", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(messagesText, { messagesText = it }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                            label = { Text("Write one message per line") }, supportingText = { Text("Pause can choose from these messages.") })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text("Include motivational messages"); Text("Mix your messages with built-in reminders.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
                            Switch(checked = randomEnabled, onCheckedChange = { randomEnabled = it; prefs.edit().putBoolean(PausePrefs.RANDOM, it).apply() })
                        }
                        Button(onClick = { prefs.edit().putString(PausePrefs.MESSAGES, messagesText).apply(); persistSchedules() }, modifier = Modifier.fillMaxWidth()) { Text("Save reminder settings") }
                        TextButton(onClick = sendTest, modifier = Modifier.align(Alignment.CenterHorizontally)) { Icon(Icons.Default.NotificationsActive, null); Spacer(Modifier.width(6.dp)); Text("Send test notification") }
                    }
                }
            }
        }
    }
    if (showAddSchedule) {
        var hour by remember { mutableIntStateOf(20) }
        var minute by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { showAddSchedule = false },
            title = { Text("Add reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, false).show()
                    }) { Text("Choose time: %02d:%02d".format(hour, minute)) }
                    Text("Repeat on")
                    val days = listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun")
                    days.forEachIndexed { i, day ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selectedDays.contains(i + 1), onCheckedChange = { checked ->
                                selectedDays = if (checked) selectedDays + (i + 1) else selectedDays - (i + 1)
                            })
                            Text(day)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                if (selectedDays.isNotEmpty()) {
                    slots = slots + ReminderSlot(hour, minute, selectedDays)
                    persistSchedules()
                }
                selectedDays = setOf(1,2,3,4,5,6,7)
                showAddSchedule = false
            }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showAddSchedule = false }) { Text("Cancel") } }
        )
    }
}
