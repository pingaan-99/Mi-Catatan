
package com.minotes.app

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Note(
    val id: Long,
    val title: String,
    val body: String,
    val category: String,
    val isTask: Boolean = false,
    val done: Boolean = false,
    val updated: Long = System.currentTimeMillis(),
    val reminderAt: Long? = null
)

private val XiaomiYellow = Color(0xFFFFC400)
private const val CHANNEL_ID = "mi_notes_alarm_v2"
private const val ACTION_SNOOZE = "com.minotes.app.SNOOZE"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createReminderChannel()
        setContent { MiNotesApp() }
    }

    private fun createReminderChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val alarmSound = RingtoneManager.getDefaultUri(
                RingtoneManager.TYPE_ALARM
            )
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alarm MI Catatan",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alarm untuk catatan dan tugas MI Catatan"
                setSound(alarmSound, audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 300, 500)
            }

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val noteId = intent.getLongExtra("noteId", 1L)
        val title = intent.getStringExtra("title") ?: "Alarm MI Catatan"
        val body = intent.getStringExtra("body") ?: "Waktunya mengerjakan tugasmu."

        if (intent.action == ACTION_SNOOZE) {
            val snoozedIntent = Intent(context, ReminderReceiver::class.java).apply {
                putExtra("title", title)
                putExtra("body", body)
                putExtra("noteId", noteId)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                noteId.hashCode(),
                snoozedIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val newTime = System.currentTimeMillis() + 5 * 60 * 1000L

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !alarm.canScheduleExactAlarms()
            ) {
                alarm.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, newTime, pending
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarm.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, newTime, pending
                )
            } else {
                alarm.setExact(AlarmManager.RTC_WAKEUP, newTime, pending)
            }

            val manager = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager
            manager.cancel(noteId.hashCode())
            return
        }

        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra("title", title)
            putExtra("body", body)
            putExtra("noteId", noteId)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            noteId.hashCode() + 1,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body.ifBlank { "Waktunya mengerjakan tugasmu." })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 500, 300, 500))
            .addAction(
                android.R.drawable.ic_menu_recent_history,
                "Tunda 5 menit",
                snoozePending
            )
            .build()

        val manager = ContextCompat.getSystemService(
            context, NotificationManager::class.java
        )
        manager?.notify(noteId.hashCode(), notification)
    }
}

private fun scheduleReminder(context: Context, note: Note) {
    val whenAt = note.reminderAt ?: return
    if (whenAt <= System.currentTimeMillis()) return

    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ReminderReceiver::class.java).apply {
        putExtra("title", note.title.ifBlank { "Alarm MI Catatan" })
        putExtra("body", note.body)
        putExtra("noteId", note.id)
    }

    val pending = PendingIntent.getBroadcast(
        context,
        note.id.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !alarm.canScheduleExactAlarms()
    ) {
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, whenAt, pending
        )
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        alarm.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, whenAt, pending
        )
    } else {
        alarm.setExact(AlarmManager.RTC_WAKEUP, whenAt, pending)
    }
}

private fun cancelReminder(context: Context, noteId: Long) {
    val intent = Intent(context, ReminderReceiver::class.java)
    val pending = PendingIntent.getBroadcast(
        context,
        noteId.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        .cancel(pending)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiNotesApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("mi_notes_local", Context.MODE_PRIVATE)
    }
    val gson = remember { Gson() }
    val type = remember {
        object : TypeToken<MutableList<Note>>() {}.type
    }

    val notes = remember {
        mutableStateListOf<Note>().apply {
            val saved = prefs.getString("notes", null)
            if (saved != null) {
                runCatching {
                    addAll(gson.fromJson<List<Note>>(saved, type))
                }
            }
        }
    }

    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var selected by remember { mutableStateOf("Semua") }
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Note?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showQuickTask by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                it.write(gson.toJson(notes.toList()))
            }
            info = "Cadangan MI Catatan berhasil disimpan."
        }.onFailure {
            info = "Gagal menyimpan: ${it.message}"
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) runCatching {
            val json = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.use { it.readText() }
                ?: error("File tidak dapat dibaca")
            val restored: List<Note> = gson.fromJson(json, type)
            notes.clear()
            notes.addAll(restored)
            notes.forEach { note ->
                note.reminderAt?.let { scheduleReminder(context, note) }
            }
            prefs.edit().putString("notes", gson.toJson(notes.toList())).apply()
            info = "Cadangan berhasil dipulihkan."
        }.onFailure {
            info = "File cadangan tidak valid: ${it.message}"
        }
    }

    val bg = if (dark) Color(0xFF101114) else Color(0xFFF5F5F5)
    val surface = if (dark) Color(0xFF202126) else Color.White
    val fg = if (dark) Color(0xFFF4F4F4) else Color(0xFF202124)
    val muted = if (dark) Color(0xFFAAAAAA) else Color(0xFF777777)

    fun persist() {
        prefs.edit().putString("notes", gson.toJson(notes.toList())).apply()
    }

    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(
            primary = XiaomiYellow,
            background = bg,
            surface = surface,
            onBackground = fg,
            onSurface = fg
        ) else lightColorScheme(
            primary = Color(0xFFE5A900),
            background = bg,
            surface = surface,
            onBackground = fg,
            onSurface = fg
        )
    ) {
        Scaffold(
            containerColor = bg,
            topBar = {
                Column(
                    Modifier.background(bg)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Catatan",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                exportLauncher.launch("MI-Notes-Cadangan.json")
                            }
                        ) {
                            Icon(Icons.Default.CloudUpload, "Cadangkan", tint = muted)
                        }
                        IconButton(
                            onClick = {
                                importLauncher.launch(
                                    arrayOf("application/json", "text/*")
                                )
                            }
                        ) {
                            Icon(Icons.Default.CloudDownload, "Pulihkan", tint = muted)
                        }
                        IconButton(onClick = {
                            dark = !dark
                            prefs.edit().putBoolean("dark", dark).apply()
                        }) {
                            Icon(Icons.Default.Settings, "Tema", tint = muted)
                        }
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Cari catatan") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("Semua", "Catatan", "Tugas", "Kutipan").forEach { tab ->
                            FilterChip(
                                selected = selected == tab,
                                onClick = { selected = tab },
                                label = { Text(tab) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = XiaomiYellow,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }

                    TextButton(
                        onClick = { showQuickTask = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Check, null)
                        Spacer(Modifier.width(6.dp))
                        Text("＋ Tugas Cepat")
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editing = null
                        showEditor = true
                    },
                    containerColor = XiaomiYellow,
                    contentColor = Color.Black
                ) {
                    Icon(Icons.Default.Add, "Tambah catatan")
                }
            }
        ) { padding ->
            val visible = notes.filter {
                (selected == "Semua" ||
                    (selected == "Tugas" && it.isTask) ||
                    (selected == "Catatan" && !it.isTask) ||
                    (selected == "Kutipan" && it.category == "Kutipan")) &&
                    (it.title.contains(search, true) ||
                        it.body.contains(search, true))
            }.sortedByDescending { it.updated }

            if (visible.isEmpty()) {
                Box(
                    Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (search.isBlank()) "Belum ada catatan\nTekan + untuk membuat catatan"
                        else "Catatan tidak ditemukan",
                        color = muted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 4.dp, bottom = 100.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { it.id }) { note ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                editing = note
                                showEditor = true
                            },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = surface
                            )
                        ) {
                            Row(
                                Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (note.isTask) {
                                    Checkbox(
                                        checked = note.done,
                                        onCheckedChange = { checked ->
                                            val index = notes.indexOfFirst {
                                                it.id == note.id
                                            }
                                            if (index >= 0) {
                                                notes[index] = notes[index].copy(
                                                    done = checked,
                                                    updated = System.currentTimeMillis()
                                                )
                                                persist()
                                            }
                                        }
                                    )
                                }

                                Column(Modifier.weight(1f)) {
                                    Text(
                                        note.title.ifBlank { "Tanpa judul" },
                                        fontWeight = FontWeight.SemiBold,
                                        color = fg
                                    )
                                    if (note.body.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(note.body, color = muted, maxLines = 2)
                                    }
                                    Spacer(Modifier.height(7.dp))

Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
        if (note.isTask) "Tugas" else note.category,
        color = XiaomiYellow,
        style = MaterialTheme.typography.labelSmall
    )

    note.reminderAt?.let { reminder ->
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Default.Notifications,
            null,
            tint = XiaomiYellow,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
    }
}

                            }
                        }
                    }
                }
            }
        }

        if (showEditor) {
            val current = editing
            var title by remember(current) {
                mutableStateOf(current?.title ?: "")
            }
            var body by remember(current) {
                mutableStateOf(current?.body ?: "")
            }
            var category by remember(current) {
                mutableStateOf(current?.category ?: "Umum")
            }
            var isTask by remember(current) {
                mutableStateOf(current?.isTask ?: false)
            }
            var reminderAt by remember(current) {
                mutableStateOf(current?.reminderAt)
            }

            AlertDialog(
                onDismissRequest = { showEditor = false },
                title = {
                    Text(if (current == null) "Catatan Baru" else "Edit Catatan")
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Judul") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = body,
                            onValueChange = { body = it },
                            label = { Text("Isi catatan") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3
                        )

                        OutlinedTextField(
                            value = category,
                            onValueChange = { category = it },
                            label = { Text("Kategori") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = isTask,
                                onCheckedChange = { isTask = it }
                            )
                            Text("Jadikan sebagai tugas")
                        }

                        TextButton(
                            onClick = {
                                val calendar = Calendar.getInstance()
                                reminderAt?.let {
                                    calendar.timeInMillis = it
                                }

                                DatePickerDialog(
                                    context,
                                    { _, year, month, day ->
                                        calendar.set(
                                            Calendar.YEAR, year
                                        )
                                        calendar.set(
                                            Calendar.MONTH, month
                                        )
                                        calendar.set(
                                            Calendar.DAY_OF_MONTH, day
                                        )

                                        TimePickerDialog(
                                            context,
                                            { _, hour, minute ->
                                                calendar.set(
                                                    Calendar.HOUR_OF_DAY, hour
                                                )
                                                calendar.set(
                                                    Calendar.MINUTE, minute
                                                )
                                                calendar.set(
                                                    Calendar.SECOND, 0
                                                )
                                                reminderAt =
                                                    calendar.timeInMillis
                                            },
                                            calendar.get(Calendar.HOUR_OF_DAY),
                                            calendar.get(Calendar.MINUTE),
                                            true
                                        ).show()
                                    },
                                    calendar.get(Calendar.YEAR),
                                    calendar.get(Calendar.MONTH),
                                    calendar.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                        ) {
                            Icon(
                                Icons.Default.Notifications,
                                null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (reminderAt == null)
                                    "Atur pengingat"
                                else
                                    SimpleDateFormat(
                                        "dd MMM yyyy, HH:mm",
                                        Locale.getDefault()
                                    ).format(Date(reminderAt!!))
                            )
                        }

                        if (reminderAt != null) {
                            TextButton(
                                onClick = { reminderAt = null }
                            ) {
                                Text("Hapus pengingat")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (title.isNotBlank() || body.isNotBlank()) {
                                val note = Note(
                                    id = current?.id
                                        ?: System.currentTimeMillis(),
                                    title = title,
                                    body = body,
                                    category = category.ifBlank { "Umum" },
                                    isTask = isTask,
                                    done = current?.done ?: false,
                                    updated = System.currentTimeMillis(),
                                    reminderAt = reminderAt
                                )

                                if (current != null) {
                                    cancelReminder(context, current.id)
                                    val index = notes.indexOfFirst {
                                        it.id == current.id
                                    }
                                    if (index >= 0) {
                                        notes[index] = note
                                    }
                                } else {
                                    notes.add(note)
                                }

                                reminderAt?.let {
                                    scheduleReminder(context, note)
                                }

                                persist()
                                showEditor = false
                                editing = null
                            }
                        }
                    ) {
                        Text("Simpan")
                    }
                },
                dismissButton = {
                    Row {
                        if (current != null) {
                            TextButton(
                                onClick = {
                                    cancelReminder(context, current.id)
                                    notes.removeAll {
                                        it.id == current.id
                                    }
                                    persist()
                                    showEditor = false
                                    editing = null
                                }
                            ) {
                                Text(
                                    "Hapus",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        TextButton(
                            onClick = {
                                showEditor = false
                                editing = null
                            }
                        ) {
                            Text("Batal")
                        }
                    }
                }
            )
        }

        if (showQuickTask) {
            var taskTitle by remember {
                mutableStateOf("")
            }

            AlertDialog(
                onDismissRequest = {
                    showQuickTask = false
                },
                title = {
                    Text("Tugas Cepat")
                },
                text = {
                    OutlinedTextField(
                        value = taskTitle,
                        onValueChange = { taskTitle = it },
                        label = { Text("Nama tugas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (taskTitle.isNotBlank()) {
                                notes.add(
                                    Note(
                                        id = System.currentTimeMillis(),
                                        title = taskTitle,
                                        body = "",
                                        category = "Tugas",
                                        isTask = true
                                    )
                                )
                                persist()
                                showQuickTask = false
                            }
                        }
                    ) {
                        Text("Tambah")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showQuickTask = false
                        }
                    ) {
                        Text("Batal")
                    }
                }
            )
        }

        info?.let { message ->
            AlertDialog(
                onDismissRequest = { info = null },
                title = { Text("MI Catatan") },
                text = { Text(message) },
                confirmButton = {
                    TextButton(onClick = { info = null }) {
                        Text("OK")
                    }
                }
            )
        }
    }
}}


