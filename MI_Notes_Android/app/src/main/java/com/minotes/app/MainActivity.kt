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
private const val CHANNEL_ID = "mi_notes_reminders"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createReminderChannel()
        setContent { MiNotesApp() }
    }

    private fun createReminderChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Pengingat MI Notes", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Pengingat untuk catatan dan tugas" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "Pengingat MI Notes"
        val body = intent.getStringExtra("body") ?: "Jangan lupa membuka catatanmu."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body.ifBlank { "Waktunya mengerjakan tugasmu." })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        val manager = ContextCompat.getSystemService(context, NotificationManager::class.java)
        manager?.notify((intent.getLongExtra("noteId", 1L) % Int.MAX_VALUE).toInt(), notification)
    }
}

private fun scheduleReminder(context: Context, note: Note) {
    val whenAt = note.reminderAt ?: return
    if (whenAt <= System.currentTimeMillis()) return
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ReminderReceiver::class.java).apply {
        putExtra("title", note.title.ifBlank { "Pengingat MI Notes" })
        putExtra("body", note.body)
        putExtra("noteId", note.id)
    }
    val pending = PendingIntent.getBroadcast(
        context, note.id.hashCode(), intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
    } else {
        alarm.set(AlarmManager.RTC_WAKEUP, whenAt, pending)
    }
}

private fun cancelReminder(context: Context, noteId: Long) {
    val intent = Intent(context, ReminderReceiver::class.java)
    val pending = PendingIntent.getBroadcast(
        context, noteId.hashCode(), intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiNotesApp() {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val prefs = remember { context.getSharedPreferences("mi_notes_local", 0) }
    val gson = remember { Gson() }
    val type = remember { object : TypeToken<MutableList<Note>>() {}.type }
    val notes = remember {
        mutableStateListOf<Note>().apply {
            val saved = prefs.getString("notes", null)
            if (saved != null) runCatching { addAll(gson.fromJson<List<Note>>(saved, type)) }
        }
    }
    var dark by remember { mutableStateOf(prefs.getBoolean("dark", true)) }
    var selected by remember { mutableStateOf("Semua") }
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Note?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                it.write(gson.toJson(notes.toList()))
            }
            info = "Cadangan MI Notes berhasil disimpan."
        }.onFailure { info = "Gagal menyimpan cadangan: ${it.message}" }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) runCatching {
            val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("File tidak dapat dibaca")
            val restored: List<Note> = gson.fromJson(json, type)
            notes.clear()
            notes.addAll(restored)
            notes.forEach { it.reminderAt?.let { _ -> scheduleReminder(context, it) } }
            prefs.edit().putString("notes", gson.toJson(notes.toList())).apply()
            info = "Cadangan berhasil dipulihkan."
        }.onFailure { info = "File cadangan tidak valid: ${it.message}" }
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
            primary = XiaomiYellow, background = bg, surface = surface,
            onBackground = fg, onSurface = fg
        ) else lightColorScheme(
            primary = Color(0xFFE5A900), background = bg, surface = surface,
            onBackground = fg, onSurface = fg
        )
    ) {
        Scaffold(
            containerColor = bg,
            topBar = {
                Column(Modifier.background(bg).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Catatan", style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.weight(1f))
                        IconButton(onClick = { exportLauncher.launch("MI-Notes-Cadangan.json") }) {
                            Icon(Icons.Default.CloudUpload, contentDescription = "Cadangkan", tint = muted)
                        }
                        IconButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) {
                            Icon(Icons.Default.CloudDownload, contentDescription = "Pulihkan", tint = muted)
                        }
                        IconButton(onClick = {
                            dark = !dark
                            prefs.edit().putBoolean("dark", dark).apply()
                        }) { Icon(Icons.Default.Settings, contentDescription = "Tema", tint = muted) }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = search, onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Cari catatan") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true, shape = RoundedCornerShape(16.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Semua", "Catatan", "Tugas", "Kutipan").forEach { tab ->
                            FilterChip(
                                selected = selected == tab, onClick = { selected = tab },
                                label = { Text(tab) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = XiaomiYellow,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { editing = null; showEditor = true },
                    containerColor = XiaomiYellow, contentColor = Color.Black
                ) { Icon(Icons.Default.Add, contentDescription = "Tambah catatan") }
            }
        ) { padding ->
            val visible = notes.filter {
                (selected == "Semua" ||
                    (selected == "Tugas" && it.isTask) ||
                    (selected == "Catatan" && !it.isTask) ||
                    (selected == "Kutipan" && it.category == "Kutipan")) &&
                (it.title.contains(search, true) || it.body.contains(search, true))
            }.sortedByDescending { it.updated }

            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(if (search.isBlank()) "Belum ada catatan\nTekan + untuk membuat catatan"
                         else "Catatan tidak ditemukan", color = muted)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visible, key = { it.id }) { note ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                editing = note; showEditor = true
                            },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = surface)
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (note.isTask) {
                                    Checkbox(checked = note.done, onCheckedChange = { checked ->
                                        val i = notes.indexOfFirst { it.id == note.id }
                                        if (i >= 0) {
                                            notes[i] = notes[i].copy(done = checked, updated = System.currentTimeMillis())
                                            persist()
                                        }
                                    })
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(note.title.ifBlank { "Tanpa judul" },
                                        fontWeight = FontWeight.SemiBold, color = fg)
                                    if (note.body.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(note.body, color = muted, maxLines = 2)
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (note.isTask) "Tugas" else note.category,
                                            color = XiaomiYellow, style = MaterialTheme.typography.labelSmall)
                                        if (note.reminderAt != null) {
                                            Spacer(Modifier.width(8.dp))
                                            Icon(Icons.Default.Notifications, null, tint = XiaomiYellow,
                                                modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(SimpleDateFormat("d MMM, HH:mm", Locale("id", "ID")).format(Date(note.reminderAt)),
                                                color = muted, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                IconButton(onClick = {
                                    cancelReminder(context, note.id)
                                    notes.removeAll { it.id == note.id }; persist()
                                }) { Icon(Icons.Default.Delete, null, tint = muted) }
                            }
                        }
                    }
                }
            }
        }

        if (showEditor) {
            var title by remember(editing?.id) { mutableStateOf(editing?.title ?: "") }
            var body by remember(editing?.id) { mutableStateOf(editing?.body ?: "") }
            var task by remember(editing?.id) { mutableStateOf(editing?.isTask ?: false) }
            var category by remember(editing?.id) { mutableStateOf(editing?.category ?: "Catatan") }
            var reminderAt by remember(editing?.id) { mutableStateOf(editing?.reminderAt) }

            AlertDialog(
                onDismissRequest = { showEditor = false },
                title = { Text(if (editing == null) "Catatan baru" else "Edit catatan") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(title, { title = it }, label = { Text("Judul") }, singleLine = true)
                        OutlinedTextField(body, { body = it }, label = { Text("Tulis sesuatu...") }, minLines = 4)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(task, { task = it })
                            Text("Jadikan tugas")
                        }
                        if (!task) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Catatan", "Kutipan").forEach {
                                    FilterChip(category == it, { category = it }, label = { Text(it) })
                                }
                            }
                        }
                        OutlinedButton(onClick = {
                            val now = Calendar.getInstance()
                            val initial = Calendar.getInstance().apply {
                                reminderAt?.let { timeInMillis = it }
                            }
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    val chosen = Calendar.getInstance().apply {
                                        set(Calendar.YEAR, year); set(Calendar.MONTH, month)
                                        set(Calendar.DAY_OF_MONTH, day)
                                        set(Calendar.HOUR_OF_DAY, initial.get(Calendar.HOUR_OF_DAY))
                                        set(Calendar.MINUTE, initial.get(Calendar.MINUTE))
                                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                                    }
                                    TimePickerDialog(context, { _, hour, minute ->
                                        chosen.set(Calendar.HOUR_OF_DAY, hour)
                                        chosen.set(Calendar.MINUTE, minute)
                                        reminderAt = chosen.timeInMillis
                                    }, initial.get(Calendar.HOUR_OF_DAY), initial.get(Calendar.MINUTE), true).show()
                                },
                                initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)
                            ).apply { datePicker.minDate = now.timeInMillis }.show()
                        }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Notifications, null)
                            Spacer(Modifier.width(8.dp))
                            Text(reminderAt?.let {
                                "Pengingat: " + SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(it))
                            } ?: "Atur pengingat")
                        }
                        if (reminderAt != null) {
                            TextButton(onClick = { reminderAt = null }) { Text("Hapus pengingat") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val item = Note(
                            id = editing?.id ?: System.currentTimeMillis(),
                            title = title, body = body,
                            category = if (task) "Tugas" else category,
                            isTask = task, done = editing?.done ?: false,
                            reminderAt = reminderAt
                        )
                        editing?.let { cancelReminder(context, it.id) }
                        val index = notes.indexOfFirst { it.id == item.id }
                        if (index >= 0) notes[index] = item else notes.add(item)
                        persist()
                        reminderAt?.let {
                            if (Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED) {
                                activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 701)
                            }
                            scheduleReminder(context, item)
                        }
                        showEditor = false
                    }) { Text("Simpan", color = Color(0xFFE5A900)) }
                },
                dismissButton = {
                    TextButton(onClick = { showEditor = false }) { Text("Batal") }
                }
            )
        }

        if (info != null) {
            AlertDialog(
                onDismissRequest = { info = null },
                confirmButton = { TextButton(onClick = { info = null }) { Text("OK") } },
                text = { Text(info ?: "") }
            )
        }
    }
}
