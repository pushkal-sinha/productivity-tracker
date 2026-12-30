package com.pushkal.productivity

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Paper = Color(0xFFFBFAF5)
private val Card = Color(0xFFF0EFE8)
private val Ink = Color(0xFF14231D)
private val Muted = Color(0xFF6F7A74)
private val Forest = Color(0xFF0F2A22)
private val Lime = Color(0xFFB9E34A)
private val Green = Color(0xFF2F9E44)

data class TaskItem(
    val id: Long = System.currentTimeMillis(), val title: String, val date: String,
    val start: String = "09:00", val end: String = "10:00", val category: String = "Personal",
    val high: Boolean = false, val notes: String = "", val done: Boolean = false
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var tasks by remember { mutableStateOf(loadTasks()) }
            val prefs = getSharedPreferences("myday", MODE_PRIVATE)
            var setupComplete by remember { mutableStateOf(prefs.getBoolean("setup_complete", false)) }
            var pendingStartMode by remember { mutableStateOf<WorkbookStartMode?>(null) }
            var lockEnabled by remember { mutableStateOf(prefs.contains("pin_hash")) }
            var unlocked by remember { mutableStateOf(!prefs.contains("pin_hash")) }
            var enteredPin by remember { mutableStateOf("") }
            var lockError by remember { mutableStateOf("") }
            var dark by remember { mutableStateOf(false) }
            var tab by remember { mutableIntStateOf(0) }
            var selectedDate by remember { mutableStateOf(LocalDate.now()) }
            var editing by remember { mutableStateOf<TaskItem?>(null) }
            var showEditor by remember { mutableStateOf(false) }
            var showQuick by remember { mutableStateOf(false) }
            var workbookStatus by remember { mutableStateOf("Connect a folder in Google Drive or device storage.") }
            var workbookFolderUri by remember { mutableStateOf(prefs.getString("workbook_folder_uri", null)?.let(Uri::parse)) }
            var workbookFileUri by remember { mutableStateOf(prefs.getString("workbook_file_uri", null)?.let(Uri::parse)) }
            var workbookTargetIsFile by remember { mutableStateOf(prefs.getBoolean("workbook_target_is_file", false)) }
            fun persist() {
                val arr = JSONArray()
                tasks.forEach { t -> arr.put(JSONObject().apply {
                    put("id",t.id); put("title",t.title); put("date",t.date); put("start",t.start)
                    put("end",t.end); put("category",t.category); put("high",t.high); put("notes",t.notes); put("done",t.done)
                }) }
                getSharedPreferences("myday", MODE_PRIVATE).edit().putString("tasks",arr.toString()).apply()
            }
            val scope = rememberCoroutineScope()
            val runWorkbookSync: () -> Unit = {
                val selectedTarget = if (workbookTargetIsFile) workbookFileUri else workbookFolderUri
                if (selectedTarget == null) workbookStatus = "Choose a workbook first."
                else scope.launch {
                    workbookStatus = "Syncing workbook…"
                    val result = WorkbookSync.sync(this@MainActivity, selectedTarget, tasks, isFile = workbookTargetIsFile)
                    result.fold(
                        onSuccess = { synced -> tasks = synced.tasks; persist(); workbookStatus = synced.message },
                        onFailure = { error -> workbookStatus = "Sync failed: " + (error.localizedMessage ?: "Check folder access.") }
                    )
                }
            }
            val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
                if (uri != null) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
                    workbookFolderUri = uri
                    workbookFileUri = null
                    workbookTargetIsFile = false
                    prefs.edit().putString("workbook_folder_uri", uri.toString()).remove("workbook_file_uri").putBoolean("workbook_target_is_file", false).apply()
                    val initialMode = pendingStartMode
                    pendingStartMode = null
                    if (initialMode != null) {
                        scope.launch {
                            workbookStatus = "Setting up your workbook…"
                            val result = WorkbookSync.sync(this@MainActivity, uri, tasks, initialMode)
                            result.fold(
                                onSuccess = { synced ->
                                    tasks = synced.tasks
                                    persist()
                                    setupComplete = true
                                    prefs.edit().putBoolean("setup_complete", true).apply()
                                    workbookStatus = synced.message
                                },
                                onFailure = { error ->
                                    workbookStatus = "Setup failed: " + (error.localizedMessage ?: "Check the selected folder.")
                                    workbookFolderUri = null
                                    prefs.edit().remove("workbook_folder_uri").apply()
                                }
                            )
                        }
                    } else {
                        workbookStatus = "Folder connected. Preparing workbook…"
                    }
                }
            }
            val workbookFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
                if (uri != null) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
                    workbookFileUri = uri
                    workbookFolderUri = null
                    workbookTargetIsFile = true
                    prefs.edit().putString("workbook_file_uri", uri.toString()).remove("workbook_folder_uri").putBoolean("workbook_target_is_file", true).apply()
                    scope.launch {
                        workbookStatus = "Importing your workbook…"
                        val result = WorkbookSync.sync(this@MainActivity, uri, tasks, WorkbookStartMode.IMPORT_EXISTING, isFile = true)
                        result.fold(
                            onSuccess = { synced ->
                                tasks = synced.tasks
                                persist()
                                setupComplete = true
                                prefs.edit().putBoolean("setup_complete", true).apply()
                                workbookStatus = synced.message
                            },
                            onFailure = { error ->
                                workbookStatus = "Import failed: " + (error.localizedMessage ?: "Check the selected workbook.")
                                workbookFileUri = null
                                workbookTargetIsFile = false
                                prefs.edit().remove("workbook_file_uri").putBoolean("workbook_target_is_file", false).apply()
                            }
                        )
                    }
                }
            }
            LaunchedEffect(workbookFolderUri, workbookFileUri, workbookTargetIsFile, setupComplete) {
                if (setupComplete && (workbookFileUri != null || workbookFolderUri != null)) runWorkbookSync()
            }
            val colors = if (dark) darkColorScheme(primary=Lime, background=Color(0xFF0E1A16), surface=Color(0xFF182822), onBackground=Color(0xFFEEF3E9), onSurface=Color(0xFFEEF3E9)) else lightColorScheme(primary=Forest, background=Paper, surface=Card, onBackground=Ink, onSurface=Ink)
            MaterialTheme(colorScheme=colors) {
                Surface(Modifier.fillMaxSize(), color=MaterialTheme.colorScheme.background) {
                    if (!setupComplete) {
                        WorkbookWelcomeScreen(
                            onCreate = { pendingStartMode = WorkbookStartMode.CREATE_NEW; folderPicker.launch(null) },
                            onImport = { workbookFilePicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel")) }
                        )
                    } else {
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().padding(bottom=88.dp)) {
                            when(tab) {
                                0 -> HomeScreen(tasks, selectedDate, { selectedDate=it }, { item -> editing=item; showEditor=true }, { id -> tasks=tasks.map { if(it.id==id) it.copy(done=!it.done) else it }; persist(); runWorkbookSync() }, { dark=!dark })
                                1 -> CalendarScreen(tasks, selectedDate, { selectedDate=it }, { item -> editing=item; showEditor=true })
                                2 -> TimerScreen()
                                3 -> InsightsScreen(tasks)
                                else -> PlanScreen(tasks, { item -> editing=item; showEditor=true }, { dark=!dark }, dark, workbookStatus, workbookFolderUri != null || workbookFileUri != null, { folderPicker.launch(workbookFolderUri) }, runWorkbookSync, lockEnabled, { pin ->
                                    savePin(pin)
                                    lockEnabled = true
                                    unlocked = true
                                }, {
                                    prefs.edit().remove("pin_hash").remove("pin_salt").apply()
                                    lockEnabled = false
                                    unlocked = true
                                })
                            }
                        }
                        if(tab==0) FloatingActionButton(onClick={ showQuick=true }, modifier=Modifier.align(Alignment.BottomEnd).padding(bottom=98.dp,end=22.dp), containerColor=Lime, contentColor=Ink) { Icon(Icons.Default.Add,"Quick actions") }
                        NavigationBar(modifier=Modifier.align(Alignment.BottomCenter).padding(horizontal=12.dp, vertical=10.dp).height(72.dp), containerColor=Forest, contentColor=Color.White) {
                            val items=listOf(Icons.Default.Home to "Home",Icons.Default.CalendarMonth to "Calendar",Icons.Default.Timer to "Timer",Icons.Default.BarChart to "Insights",Icons.Default.EventNote to "Plan")
                            items.forEachIndexed { index, pair ->
                                NavigationBarItem(selected=tab==index,onClick={tab=index},icon={Icon(pair.first,pair.second)},label={Text(pair.second,fontSize=10.sp)},colors=NavigationBarItemDefaults.colors(selectedIconColor=Color.White,selectedTextColor=Color.White,indicatorColor=Color.White.copy(alpha=.18f),unselectedIconColor=Color.White.copy(alpha=.65f),unselectedTextColor=Color.White.copy(alpha=.65f)))
                            }
                        }
                        if(showQuick) AlertDialog(onDismissRequest={showQuick=false}, title={Text("Quick actions",fontWeight=FontWeight.ExtraBold)}, text={
                            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                listOf("New task","New habit","Task with reminder").forEach { label -> TextButton(onClick={ editing=TaskItem(title="",date=selectedDate.toString()); showEditor=true; showQuick=false }) { Text(label,color=Ink) } }
                            }
                        },confirmButton={TextButton(onClick={showQuick=false}){Text("Close")}})
                        if(showEditor) TaskEditor(editing, selectedDate, onClose={showEditor=false}, onSave={ item ->
                            tasks=if(tasks.any{it.id==item.id}) tasks.map{if(it.id==item.id)item else it} else tasks+item
                            persist(); showEditor=false; runWorkbookSync()
                        }, onDelete={ item -> tasks=tasks.filterNot{it.id==item.id}; persist(); showEditor=false; runWorkbookSync() })
                        if (lockEnabled && !unlocked) {
                            PinUnlockDialog(enteredPin, { enteredPin=it }, lockError, {
                                if (verifyPin(it)) { unlocked=true; enteredPin=""; lockError="" }
                                else { enteredPin=""; lockError="Incorrect PIN. Try again." }
                            })
                        }
                    }
                    }
                }
            }
        }
    }
    private fun savePin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltText = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hash = derivePinHash(pin, salt)
        getSharedPreferences("myday", MODE_PRIVATE).edit()
            .putString("pin_salt", saltText)
            .putString("pin_hash", hash)
            .apply()
    }

    private fun verifyPin(pin: String): Boolean {
        val prefs = getSharedPreferences("myday", MODE_PRIVATE)
        val saltText = prefs.getString("pin_salt", null) ?: return false
        val expected = prefs.getString("pin_hash", null) ?: return false
        return runCatching {
            val actual = derivePinHash(pin, Base64.decode(saltText, Base64.NO_WRAP))
            java.security.MessageDigest.isEqual(
                Base64.decode(expected, Base64.NO_WRAP),
                Base64.decode(actual, Base64.NO_WRAP)
            )
        }.getOrDefault(false)
    }

    private fun derivePinHash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            Base64.encodeToString(
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
                Base64.NO_WRAP
            )
        } finally {
            spec.clearPassword()
        }
    }

    private fun loadTasks(): List<TaskItem> = try {
        val raw=getSharedPreferences("myday", MODE_PRIVATE).getString("tasks","[]") ?: "[]"
        val arr=JSONArray(raw); (0 until arr.length()).map { i -> arr.getJSONObject(i).let { o ->
            TaskItem(o.optLong("id"),o.optString("title"),o.optString("date"),o.optString("start","09:00"),o.optString("end","10:00"),o.optString("category","Personal"),o.optBoolean("high"),o.optString("notes"),o.optBoolean("done"))
        } }
    } catch (_: Exception) { emptyList() }
}

@Composable private fun WorkbookWelcomeScreen(onCreate:()->Unit,onImport:()->Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement=Arrangement.Center
    ) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Forest).padding(24.dp)) {
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.EventNote,null,tint=Lime,modifier=Modifier.size(38.dp))
                Text("Welcome to My Day",fontSize=29.sp,fontWeight=FontWeight.ExtraBold,color=Color.White)
                Text("Choose how you want to set up your productivity workbook. You can connect a Google Drive folder or a folder on this device.",fontSize=14.sp,color=Color.White.copy(alpha=.78f))
            }
        }
        Text("Get started",Modifier.padding(top=26.dp,bottom=12.dp),fontSize=20.sp,fontWeight=FontWeight.ExtraBold)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface).clickable(onClick=onCreate).padding(18.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.NoteAdd,null,tint=Forest,modifier=Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Create a new sheet",fontWeight=FontWeight.Bold,fontSize=16.sp)
                    Text("Start fresh with a new Productivity Tracker.xlsx workbook.",fontSize=12.sp,color=Muted)
                }
                Icon(Icons.Default.ChevronRight,null,tint=Muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface).clickable(onClick=onImport).padding(18.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.FolderOpen,null,tint=Forest,modifier=Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Import an existing sheet",fontWeight=FontWeight.Bold,fontSize=16.sp)
                    Text("Choose the folder containing your existing Productivity Tracker.xlsx workbook.",fontSize=12.sp,color=Muted)
                }
                Icon(Icons.Default.ChevronRight,null,tint=Muted)
            }
        }
        Text("Your tasks will be stored on this device and synced with the workbook you select.",Modifier.padding(top=18.dp),fontSize=11.sp,color=Muted)
    }
}

@Composable private fun PinUnlockDialog(pin:String,onPinChange:(String)->Unit,error:String,onUnlock:(String)->Unit) {
    AlertDialog(
        onDismissRequest={},
        title={Text("App locked",fontWeight=FontWeight.ExtraBold)},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Enter your security PIN to continue.")
                OutlinedTextField(
                    value=pin,
                    onValueChange={ value -> if(value.length<=8 && value.all(Char::isDigit)) onPinChange(value) },
                    label={Text("PIN")},
                    singleLine=true,
                    visualTransformation=PasswordVisualTransformation(),
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword)
                )
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
            }
        },
        confirmButton={Button(onClick={onUnlock(pin)},enabled=pin.length>=4){Text("Unlock")}}
    )
}

@Composable private fun PinSetupDialog(onDismiss:()->Unit,onSave:(String)->Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest=onDismiss,
        title={Text("Set app PIN",fontWeight=FontWeight.ExtraBold)},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Create a 4–8 digit PIN. You will need it whenever you reopen the app.")
                OutlinedTextField(value=pin,onValueChange={if(it.length<=8 && it.all(Char::isDigit)) pin=it},label={Text("New PIN")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
                OutlinedTextField(value=confirm,onValueChange={if(it.length<=8 && it.all(Char::isDigit)) confirm=it},label={Text("Confirm PIN")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
            }
        },
        confirmButton={
            Button(onClick={
                if(pin.length<4) error="Use at least 4 digits."
                else if(pin!=confirm) error="PINs do not match."
                else onSave(pin)
            },enabled=pin.length>=4 && confirm.length>=4){Text("Save PIN")}
        },
        dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}}
    )
}

@Composable private fun Header(title:String, subtitle:String?=null, trailing:(@Composable ()->Unit)?=null) {
    Row(Modifier.fillMaxWidth().background(BrushPlaceholder).padding(horizontal=20.dp, vertical=18.dp), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
        Column { Text(title,fontSize=27.sp,fontWeight=FontWeight.ExtraBold,color=Color.White); if(subtitle!=null) Text(subtitle,fontSize=13.sp,color=Color.White.copy(alpha=.7f)) }
        trailing?.invoke()
    }
}
private val BrushPlaceholder = Forest

@Composable private fun HomeScreen(tasks:List<TaskItem>, date:LocalDate, pick:(LocalDate)->Unit, edit:(TaskItem)->Unit, toggle:(Long)->Unit, settings:()->Unit) {
    val today=LocalDate.now()
    val dayTasks=tasks.filter{it.date==date.toString()}.sortedBy{it.start}
    val done=dayTasks.count{it.done}; val progress=if(dayTasks.isEmpty()) 0 else done*100/dayTasks.size
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(Forest, RoundedCornerShape(bottomStart=28.dp,bottomEnd=28.dp)).padding(20.dp)) {
            Column {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    Column { Text(greeting()+",",fontSize=29.sp,fontWeight=FontWeight.ExtraBold,color=Color.White); Text("Make today count.",fontSize=13.sp,color=Color.White.copy(alpha=.7f)) }
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        IconButton(onClick=settings){Icon(Icons.Default.Settings,null,tint=Color.White)}
                        Box(contentAlignment=Alignment.Center) { CircularProgressIndicator(progress={progress/100f},color=Lime,trackColor=Color.White.copy(alpha=.2f),strokeWidth=7.dp,modifier=Modifier.size(62.dp)); Text("$progress%",color=Color.White,fontWeight=FontWeight.Bold,fontSize=15.sp) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) { dayTasks.forEach { Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if(it.done) Green else Color.White.copy(alpha=.24f))) } }
                dayTasks.firstOrNull{!it.done}?.let { next ->
                    Row(Modifier.fillMaxWidth().padding(top=14.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha=.09f)).padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(next.title,color=Color.White,fontWeight=FontWeight.Bold); Text("Next up, ${next.start} to ${next.end}",color=Color.White.copy(alpha=.7f),fontSize=11.sp) }
                        Button(onClick={toggle(next.id)},colors=ButtonDefaults.buttonColors(containerColor=Lime,contentColor=Ink)){Text("Done",fontWeight=FontWeight.ExtraBold)}
                    }
                }
            }
        }
        Text(date.format(DateTimeFormatter.ofPattern("MMMM yyyy")),Modifier.padding(start=18.dp,top=16.dp),fontSize=21.sp,fontWeight=FontWeight.ExtraBold,color=MaterialTheme.colorScheme.onBackground)
        WeekStrip(date,pick,tasks)
        Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),horizontalArrangement=Arrangement.SpaceBetween) { Text(date.format(DateTimeFormatter.ofPattern("EEEE, d MMM")),fontSize=12.sp,color=Muted,fontWeight=FontWeight.Bold); Text("● Holiday     ● Done",fontSize=11.sp,color=Muted) }
        Column(Modifier.padding(horizontal=14.dp, vertical=8.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            if(dayTasks.isEmpty()) Text("Nothing planned. Tap + to add your first task.",Modifier.fillMaxWidth().padding(32.dp),color=Muted)
            dayTasks.forEach { TaskRow(it,{toggle(it.id)},{edit(it)}) }
        }
    }
}
@Composable private fun WeekStrip(date:LocalDate,pick:(LocalDate)->Unit,tasks:List<TaskItem>) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=10.dp, vertical=14.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        val start=date.minusDays(3)
        (0..6).forEach { i -> val d=start.plusDays(i.toLong()); val selected=d==date
            Column(Modifier.width(46.dp).clip(RoundedCornerShape(15.dp)).background(if(selected) Forest else Card).clickable{pick(d)}.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(d.dayOfWeek.name.take(3),fontSize=9.sp,color=if(selected) Color.White.copy(alpha=.7f) else Muted)
                Text(d.dayOfMonth.toString(),fontSize=17.sp,fontWeight=FontWeight.ExtraBold,color=if(selected) Color.White else Ink)
                Box(Modifier.padding(top=5.dp).size(5.dp).clip(CircleShape).background(if(tasks.any{it.date==d.toString()}) Lime else Color.Transparent))
            }
        }
    }
}
@Composable private fun TaskRow(t:TaskItem,toggle:()->Unit,edit:()->Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface).clickable{edit()}.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
        Checkbox(t.done,onCheckedChange={toggle()},colors=CheckboxDefaults.colors(checkedColor=Green))
        Column(Modifier.weight(1f)) { Text(t.title,fontWeight=FontWeight.Bold,color=if(t.done) Muted else MaterialTheme.colorScheme.onSurface,textDecoration=if(t.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null); Text("${t.start} – ${t.end}  ·  ${t.category}",fontSize=11.sp,color=Muted) }
        if(t.high) Text("HIGH",fontSize=9.sp,color=Color(0xFFF08C00),fontWeight=FontWeight.ExtraBold)
        IconButton(onClick=edit){Icon(Icons.Default.ChevronRight,null,tint=Muted)}
    }
}
@Composable private fun CalendarScreen(tasks:List<TaskItem>, selected:LocalDate, pick:(LocalDate)->Unit, edit:(TaskItem)->Unit) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Calendar",month.format(DateTimeFormatter.ofPattern("MMMM yyyy")))
        Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={month=month.minusMonths(1)}){Icon(Icons.Default.ChevronLeft,null)}
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),fontWeight=FontWeight.ExtraBold,fontSize=20.sp)
            IconButton(onClick={month=month.plusMonths(1)}){Icon(Icons.Default.ChevronRight,null)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){listOf("S","M","T","W","T","F","S").forEach{Text(it,color=Muted,fontWeight=FontWeight.Bold)}}
        val first=month.atDay(1); val offset=first.dayOfWeek.value%7
        val cells=(0 until 42).map{first.minusDays(offset.toLong()).plusDays(it.toLong())}
        Column(Modifier.padding(10.dp)) { cells.chunked(7).forEach { week -> Row { week.forEach { day ->
            val isMonth=day.month==month.month; val selectedDay=day==selected; val count=tasks.count{it.date==day.toString()}
            Column(Modifier.weight(1f).padding(2.dp).aspectRatio(0.82f).clip(RoundedCornerShape(12.dp)).background(if(selectedDay) Forest else if(isMonth) Card else Color.Transparent).clickable{pick(day)}.padding(5.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Text(day.dayOfMonth.toString(),color=if(selectedDay) Color.White else if(isMonth) Ink else Muted.copy(alpha=.4f),fontWeight=if(selectedDay) FontWeight.Bold else FontWeight.Normal)
                if(count>0) Box(Modifier.padding(top=3.dp).size(5.dp).clip(CircleShape).background(if(selectedDay) Lime else Green))
            }
        } } } }
        Text(selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),Modifier.padding(16.dp),fontWeight=FontWeight.ExtraBold,fontSize=18.sp)
        tasks.filter{it.date==selected.toString()}.forEach{TaskRow(it,{}, {edit(it)})}
    }
}
@Composable private fun TimerScreen() {
    var focus by remember { mutableIntStateOf(0) }; var running by remember { mutableStateOf(false) }
    var remaining by remember { mutableIntStateOf(25*60) }
    val presets=listOf(25,5,15,4)
    Column(Modifier.fillMaxSize().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Text("Focus timer",fontSize=27.sp,fontWeight=FontWeight.ExtraBold)
        Spacer(Modifier.height(30.dp))
        Box(contentAlignment=Alignment.Center) { CircularProgressIndicator(progress={remaining.toFloat()/(presets[focus]*60)},modifier=Modifier.size(230.dp),strokeWidth=10.dp,color=Forest,trackColor=Card); Text("%02d:%02d".format(remaining/60,remaining%60),fontSize=43.sp,fontWeight=FontWeight.ExtraBold) }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){presets.forEachIndexed{i,v->FilterChip(selected=focus==i,onClick={focus=i;remaining=v*60;running=false},label={Text("${v}m")})}}
        Spacer(Modifier.height(20.dp))
        Button(onClick={running=!running},colors=ButtonDefaults.buttonColors(containerColor=Forest)){Text(if(running)"Pause" else "Start focus",color=Color.White)}
        TextButton(onClick={remaining=presets[focus]*60;running=false}){Text("Reset")}
    }
}
@Composable private fun InsightsScreen(tasks:List<TaskItem>) {
    val completed=tasks.count{it.done}; val rate=if(tasks.isEmpty()) 0 else completed*100/tasks.size
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Insights",fontSize=28.sp,fontWeight=FontWeight.ExtraBold)
        Text("Your progress at a glance",color=Muted)
        Row(Modifier.fillMaxWidth().padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){MetricCard("Total tasks",tasks.size.toString(),Modifier.weight(1f));MetricCard("Completed",completed.toString(),Modifier.weight(1f))}
        Row(Modifier.fillMaxWidth().padding(top=10.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){MetricCard("Completion", "$rate%",Modifier.weight(1f));MetricCard("Open", (tasks.size-completed).toString(),Modifier.weight(1f))}
        Text("Completion overview",Modifier.padding(top=26.dp,bottom=10.dp),fontWeight=FontWeight.ExtraBold,fontSize=18.sp)
        LinearProgressIndicator(progress={rate/100f},modifier=Modifier.fillMaxWidth().height(12.dp).clip(CircleShape),color=Green,trackColor=Card)
        Text("$completed of ${tasks.size} tasks completed",Modifier.padding(top=8.dp),color=Muted,fontSize=12.sp)
        Text("By category",Modifier.padding(top=24.dp,bottom=10.dp),fontWeight=FontWeight.ExtraBold,fontSize=18.sp)
        tasks.groupBy{it.category}.forEach{(cat,list)->Row(Modifier.fillMaxWidth().padding(vertical=7.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(cat);Text("${list.count{it.done}} / ${list.size}",color=Muted)}}
    }
}
@Composable private fun MetricCard(label:String,value:String,modifier:Modifier=Modifier) { Column(modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)){Text(label,color=Muted,fontSize=12.sp);Text(value,fontSize=27.sp,fontWeight=FontWeight.ExtraBold)} }
@Composable private fun PlanScreen(tasks:List<TaskItem>,edit:(TaskItem)->Unit,toggleTheme:()->Unit,dark:Boolean,workbookStatus:String,workbookConnected:Boolean,onConnect:()->Unit,onSync:()->Unit,lockEnabled:Boolean,onSetPin:(String)->Unit,onDisableLock:()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Plan",fontSize=28.sp,fontWeight=FontWeight.ExtraBold)
        Text("Shape your day and stay consistent.",color=Muted)
        Text("Workbook sync",Modifier.padding(top=20.dp,bottom=8.dp),fontWeight=FontWeight.ExtraBold,fontSize=18.sp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Default.CloudSync, null, tint=Forest)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Productivity workbook",fontWeight=FontWeight.Bold)
                    Text(if(workbookConnected) "Folder connected" else "Not connected",fontSize=11.sp,color=Muted)
                }
            }
            Text(workbookStatus,fontSize=12.sp,color=Muted)
            Text("A two-way Excel workbook is kept in your selected folder. Choose a Google Drive folder to access it across devices.",fontSize=12.sp,color=Muted)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick=onConnect,modifier=Modifier.weight(1f)) {
                    Icon(Icons.Default.FolderOpen,null); Spacer(Modifier.width(5.dp)); Text(if(workbookConnected) "Change folder" else "Connect folder")
                }
                Button(onClick=onSync,modifier=Modifier.weight(1f),enabled=workbookConnected,colors=ButtonDefaults.buttonColors(containerColor=Forest)) {
                    Icon(Icons.Default.Sync,null); Spacer(Modifier.width(5.dp)); Text("Sync now")
                }
            }
        }
        Text("All tasks",Modifier.padding(top=20.dp,bottom=8.dp),fontWeight=FontWeight.ExtraBold,fontSize=18.sp)
        tasks.sortedBy{it.date}.forEach{TaskRow(it,{}, {edit(it)})}
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).clickable{toggleTheme()}.padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween){Text("Dark theme");Text(if(dark)"On" else "Off",color=Muted)}
        var showPinSetup by remember { mutableStateOf(false) }
        Text("Security",Modifier.padding(top=20.dp,bottom=8.dp),fontWeight=FontWeight.ExtraBold,fontSize=18.sp)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("App lock",fontWeight=FontWeight.Bold)
                Text(if(lockEnabled) "PIN protection is enabled" else "Protect the app with a PIN",fontSize=12.sp,color=Muted)
            }
            TextButton(onClick={ if(lockEnabled) onDisableLock() else showPinSetup=true }) { Text(if(lockEnabled) "Disable" else "Set PIN") }
        }
        if(lockEnabled) TextButton(onClick={showPinSetup=true}) { Text("Change PIN") }
        if(showPinSetup) PinSetupDialog(onDismiss={showPinSetup=false},onSave={pin->onSetPin(pin);showPinSetup=false})
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TaskEditor(task:TaskItem?,date:LocalDate,onClose:()->Unit,onSave:(TaskItem)->Unit,onDelete:(TaskItem)->Unit) {
    var title by remember(task?.id){mutableStateOf(task?.title ?: "")}
    var day by remember(task?.id){mutableStateOf(task?.date ?: date.toString())}
    var start by remember(task?.id){mutableStateOf(task?.start ?: "09:00")}
    var end by remember(task?.id){mutableStateOf(task?.end ?: "10:00")}
    var category by remember(task?.id){mutableStateOf(task?.category ?: "Personal")}
    var high by remember(task?.id){mutableStateOf(task?.high ?: false)}
    var notes by remember(task?.id){mutableStateOf(task?.notes ?: "")}
    AlertDialog(onDismissRequest=onClose,title={Text(if(task==null)"New task" else "Edit task",fontWeight=FontWeight.ExtraBold)},text={
        Column(Modifier.heightIn(max=500.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            OutlinedTextField(title,{title=it},label={Text("What needs doing?")},singleLine=true)
            OutlinedTextField(day,{day=it},label={Text("Date (YYYY-MM-DD)")},singleLine=true)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(start,{start=it},Modifier.weight(1f),label={Text("Start")});OutlinedTextField(end,{end=it},Modifier.weight(1f),label={Text("End")})}
            var expanded by remember{mutableStateOf(false)}
            ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=!expanded}) {
                OutlinedTextField(category,{category=it},Modifier.menuAnchor().fillMaxWidth(),readOnly=true,label={Text("Category")},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)})
                ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){listOf("Work","Learning","Health","Personal","Team","Product").forEach{DropdownMenuItem(text={Text(it)},onClick={category=it;expanded=false})}}
            }
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(high,{high=it});Text("High priority")}
            OutlinedTextField(notes,{notes=it},label={Text("Notes")},minLines=2)
        }
    },confirmButton={Button(enabled=title.isNotBlank(),onClick={onSave(TaskItem(task?.id ?: System.currentTimeMillis(),title,day,start,end,category,high,notes,task?.done ?: false))},colors=ButtonDefaults.buttonColors(containerColor=Forest)){Text("Save task",color=Color.White)}},dismissButton={
        Row { if(task!=null) TextButton(onClick={onDelete(task)}){Text("Delete",color=Color(0xFFF08C00))}; TextButton(onClick=onClose){Text("Cancel")} }
    })
}
private fun greeting() = when(java.time.LocalTime.now().hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..20 -> "Good evening"; else -> "Good night" }
