package com.qalam.privatejournal

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    private val model: JournalModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream"), model::writeExport)
            val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model::selectBackup)
            val importBackup = { importPicker.launch(arrayOf("*/*")) }
            val exportBackup = { password: CharArray -> model.prepareExport(password) {
                exportPicker.launch("Qalam_Backup_${LocalDate.now()}.qalam")
            } }
            MaterialTheme {
                BackHandler(state.route != Route.DEMO) { model.back() }
                when (state.route) {
                    Route.DEMO -> Demo(model::activate)
                    Route.AUTH -> Authentication(state, model::authenticate, model::lock, importBackup)
                    else -> SanctuaryApp(state, model, exportBackup, importBackup)
                }
            }
        }
    }
    override fun onPause() { model.lock(); super.onPause() }
}

private data class Palette(val sky: Color, val horizon: Color, val distant: Color, val near: Color,
    val paper: Color, val ink: Color, val muted: Color, val accent: Color)
private fun palette(theme: Environment) = when (theme) {
    Environment.EVERGREEN -> Palette(Color(0xFFB6D8E0), Color(0xFFE7EBD3), Color(0xFF91B4A3),
        Color(0xFF5C836B), Color(0xFFF5F6EC), Color(0xFF253C32), Color(0xFF52685A), Color(0xFF38634D))
    Environment.REVERIE -> Palette(Color(0xFFC1C6E1), Color(0xFFF6DACB), Color(0xFFB5A8BF),
        Color(0xFF8C799A), Color(0xFFF7F0F6), Color(0xFF473C52), Color(0xFF6E5D76), Color(0xFF775D83))
}

@Composable private fun Demo(activate: () -> Unit) {
    var field by remember { mutableStateOf("") }
    var count by remember { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize(), color = Color(0xFFF4F5F2)) {
        Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Layout playground", style = MaterialTheme.typography.headlineSmall)
            Text("Component preview", color = Color.DarkGray)
            OutlinedTextField(field, { field = it }, label = { Text("Sample input") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { count++ }) { Text("Test button") }
            Text("Clicks: $count")
            Box(Modifier.fillMaxWidth().height(88.dp).background(Color(0xFFD7DED9), RoundedCornerShape(4.dp)))
            Spacer(Modifier.weight(1f))
            Text("build 0.1.0", Modifier.clickable(onClick = activate).padding(vertical = 16.dp), color = Color.DarkGray)
        }
    }
}

@Composable private fun Authentication(state: JournalState, authenticate: (CharArray, CharArray?, Boolean) -> Unit, back: () -> Unit, importBackup: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var backupPassword by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf(false) }
    val p = palette(Environment.EVERGREEN)
    Box(Modifier.fillMaxSize().background(p.paper)) {
        Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(30.dp),
            horizontalAlignment = Alignment.Start) {
            TextButton(onClick = back) { Text("‹ Back", color = p.accent) }
            Spacer(Modifier.height(32.dp))
            Image(painterResource(R.drawable.qalam_calligraphy), "Qalam", Modifier.size(110.dp).align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(28.dp))
            Heading(if (state.restoring) "Restore your sanctuary." else if (state.initialized) "Your sanctuary awaits." else "Make a place of your own.", p)
            Text(if (state.restoring) "Enter the backup passphrase and your ${if (state.initialized) "current" else "new"} sanctuary password." else if (state.initialized) "Enter your password to continue." else "Choose a password of at least 12 characters. Without it, your writing cannot be recovered.",
                color = p.muted, lineHeight = 23.sp, fontSize = 15.sp)
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(), enabled = !state.busy)
            if (!state.initialized) OutlinedTextField(confirmation, { confirmation = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text("Confirm password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !state.busy)
            TextButton(onClick = { show = !show }) { Text(if (show) "Hide password" else "Show password", color = p.accent) }
            if (state.restoring) {
                OutlinedTextField(backupPassword, { backupPassword = it }, Modifier.fillMaxWidth(),
                    label = { Text("Backup passphrase") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !state.busy)
                if (state.initialized) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(replace, { replace = it }, enabled = !state.busy)
                    Text("I have saved a separate backup and understand this replaces my current entries.", color = p.ink, fontSize = 14.sp)
                }
            }
            state.error?.let { Text(it, color = Color(0xFF9A3F48), fontSize = 14.sp) }
            Action(if (state.busy) "Opening…" else if (state.restoring) "Restore backup" else if (state.initialized) "Enter" else "Create sanctuary", p,
                enabled = !state.busy && password.isNotEmpty() && (state.initialized || (password.length >= 12 && password == confirmation)) &&
                    (!state.restoring || (backupPassword.isNotEmpty() && (!state.initialized || replace)))) {
                authenticate(password.toCharArray(), if (state.restoring) backupPassword.toCharArray() else null, replace)
                password = ""; confirmation = ""; backupPassword = ""
            }
            if (!state.initialized && !state.restoring) TextButton(onClick = importBackup, enabled = !state.busy) { Text("Restore existing sanctuary", color = p.accent) }
        }
    }
}

@Composable private fun Heading(text: String, p: Palette) = Text(text, fontFamily = FontFamily.Serif,
    color = p.ink, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.8).sp)

@Composable private fun Action(label: String, p: Palette, enabled: Boolean = true, motion: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && motion) .975f else 1f,
        animationSpec = if (motion) spring(dampingRatio = .9f, stiffness = 700f) else snap(), label = "press")
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.paper),
        shape = RoundedCornerShape(15.dp), interactionSource = interaction, enabled = enabled) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable private fun Landscape(p: Palette, motion: Boolean, modifier: Modifier = Modifier) {
    val cloud = if (motion) rememberInfiniteTransition(label = "clouds").animateFloat(
        initialValue = 0f, targetValue = 1f, animationSpec = infiniteRepeatable(tween(52_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift").value else 0.4f
    Canvas(modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(p.sky, p.horizon, p.paper)))
        fun cloudAt(cx: Float, cy: Float, scale: Float) {
            for (i in 0..5) drawOval(Color.White.copy(alpha = .23f), Offset(cx + i * 26f * scale, cy + sin(i.toFloat()) * 18f * scale), androidx.compose.ui.geometry.Size(110f * scale, 44f * scale))
        }
        cloudAt(w * (.06f + cloud * .10f), h * .12f, w / 500f)
        cloudAt(w * (.58f - cloud * .08f), h * .23f, w / 650f)
        fun hill(color: Color, y: Float, depth: Float, phase: Float) {
            val path = Path().apply {
                moveTo(0f, h * y)
                cubicTo(w*.22f, h*(y-depth), w*.33f, h*(y+phase), w*.51f, h*(y-depth*.6f))
                cubicTo(w*.76f, h*(y-depth*1.4f), w*.89f, h*(y+depth*.25f), w, h*(y-depth*.5f))
                lineTo(w, h); lineTo(0f,h); close()
            }
            drawPath(path, color)
        }
        hill(p.distant.copy(alpha=.72f), .47f, .09f, .05f)
        hill(p.near.copy(alpha=.75f), .56f, .09f, .02f)
        hill(p.paper, .72f, .07f, .04f)
        for (i in 0..16) {
            val x = w * ((i * 37 % 97) / 100f)
            val y = h * (.65f + (i % 4) * .018f)
            drawLine(p.near.copy(alpha=.38f), Offset(x,y), Offset(x + (i%3-1)*w*.014f,y-h*.045f), strokeWidth=1.5.dp.toPx(), cap=StrokeCap.Round)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable private fun SanctuaryApp(state: JournalState, model: JournalModel, exportBackup: (CharArray) -> Unit, importBackup: () -> Unit) {
    val p = palette(state.environment)
    val motion = state.motion
    val privateEntries = state.entries.filter { it.deletedAt == null && !it.archived }
    SharedTransitionLayout {
        AnimatedContent(targetState = state.route, transitionSpec = {
            if (!motion) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(170)) + slideInVertically(tween(280)) { it / 14 }) togetherWith fadeOut(tween(110))
        }, label = "private route") { route ->
            val visible = this
            Surface(Modifier.fillMaxSize(), color = p.paper, contentColor = p.ink) {
                when(route) {
                    Route.SANCTUARY -> Box {
                        Landscape(p, motion && state.route == Route.SANCTUARY)
                        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(25.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Image(painterResource(R.drawable.qalam_calligraphy), "Qalam", Modifier.size(56.dp))
                                TextButton(onClick = model::lock) { Text("Close", color = p.ink) }
                            }
                            Spacer(Modifier.height(46.dp))
                            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color=p.ink, fontSize=14.sp)
                            Spacer(Modifier.height(12.dp))
                            Heading("A little space\nfor yourself.",p)
                            Spacer(Modifier.height(105.dp))
                            Action("Begin writing", p, motion=motion) { model.create() }
                            Spacer(Modifier.height(18.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton({ model.navigate(Route.MEMORIES) }) { Text("Memories", color=p.ink) }
                                TextButton({ model.navigate(Route.CALENDAR) }) { Text("Calendar", color=p.ink) }
                                TextButton({ model.navigate(Route.SETTINGS) }) { Text("Settings", color=p.ink) }
                            }
                            Spacer(Modifier.height(26.dp))
                            Text("Recent thoughts", color=p.ink, fontSize=22.sp, fontFamily=FontFamily.Serif)
                            if(privateEntries.isEmpty()) Text("A quiet beginning. Your writing will live here.", color=p.muted, modifier=Modifier.padding(vertical=16.dp))
                            privateEntries.take(3).forEach { entry ->
                                EntryRow(entry,p,Modifier.then(if(motion) Modifier.sharedBounds(rememberSharedContentState("entry-${entry.id}"),visible) else Modifier)) { model.open(entry) }
                            }
                        }
                    }
                    Route.EDITOR -> state.selected?.let { entry ->
                        Editor(entry,state,p,model,Modifier.then(if(motion) Modifier.sharedBounds(rememberSharedContentState("entry-${entry.id}"),visible) else Modifier))
                    } ?: Box(Modifier.fillMaxSize())
                    Route.MEMORIES -> Memories(state,p,model) { entry ->
                        EntryRow(entry,p,Modifier.then(if(motion) Modifier.sharedBounds(rememberSharedContentState("entry-${entry.id}"),visible) else Modifier)) { model.open(entry) }
                    }
                    Route.CALENDAR -> CalendarScreen(state,p,model)
                    Route.SETTINGS -> Settings(state,p,model,exportBackup,importBackup)
                    else -> Box(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable private fun EntryRow(entry: Entry, p: Palette, modifier: Modifier = Modifier, open: () -> Unit) {
    Column(modifier.fillMaxWidth().clickable(onClick=open).padding(vertical=16.dp)) {
        Text(entry.journalDate + if(entry.favorite) "  ·  ★" else "", color=p.muted,fontSize=12.sp)
        Text(entry.title.ifBlank { "Untitled thought" }, fontFamily=FontFamily.Serif, color=p.ink,fontSize=23.sp)
        Text(entry.body.take(120).ifBlank { "Unfinished thought" }, color=p.muted,fontSize=14.sp,maxLines=2)
        HorizontalDivider(Modifier.padding(top=16.dp), color=p.muted.copy(alpha=.15f))
    }
}

@Composable private fun Editor(entry: Entry, state: JournalState, p: Palette, model: JournalModel, modifier: Modifier) {
    var focus by remember(entry.id) { mutableStateOf(false) }
    var delete by remember(entry.id) { mutableStateOf(false) }
    Column(modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=25.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(model::back) { Text("‹ Back",color=p.accent) }
            Text(if(state.error != null) "Not saved" else if(state.saving) "Saving…" else "Saved", color=p.muted,fontSize=12.sp)
            TextButton({ focus=!focus }) { Text(if(focus) "Done" else "Focus",color=p.accent) }
        }
        if(!focus) Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
            Text(entry.journalDate, color=p.muted,modifier=Modifier.padding(vertical=16.dp))
            TextButton({ model.change(entry.copy(favorite=!entry.favorite)) }) { Text(if(entry.favorite) "★" else "☆",color=p.accent,fontSize=24.sp) }
        }
        OutlinedTextField(entry.title,{ model.change(entry.copy(title=it)) }, Modifier.fillMaxWidth(),
            textStyle=TextStyle(fontFamily=FontFamily.Serif,fontSize=30.sp,color=p.ink),placeholder={Text("Untitled",color=p.muted)}, singleLine=true)
        RichEditor(entry,p.ink,p.muted,p.accent,focus,Modifier.weight(1f).padding(top=12.dp)) { body, document ->
            model.change(entry.copy(body=body,document=document))
        }
        if(!focus) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                Text("${entry.body.trim().split(Regex("\\s+")).count{it.isNotBlank()}} words",color=p.muted,fontSize=12.sp)
                TextButton({ delete=true }) { Text("Move to trash",color=p.muted) }
            }
        }
        state.error?.let { Text(it,color=Color(0xFF9A3F48)) }
    }
    if(delete) AlertDialog(onDismissRequest={delete=false},title={Text("Move to trash?")},text={Text("You can restore this entry from Memories.")},
        confirmButton={TextButton({delete=false;model.trash(entry)}){Text("Move")}},dismissButton={TextButton({delete=false}){Text("Cancel")}})
}

@Composable private fun Memories(state: JournalState,p: Palette,model:JournalModel, row:@Composable (Entry)->Unit) {
    var query by remember { mutableStateOf("") }; var mode by remember { mutableStateOf("All") }
    var purge by remember { mutableStateOf<Entry?>(null) }
    val entries = state.entries.filter{e -> when(mode){"Trash"->e.deletedAt!=null;"Archived"->e.archived&&e.deletedAt==null;"Favorites"->e.favorite&&!e.archived&&e.deletedAt==null;else->!e.archived&&e.deletedAt==null} &&
        listOf(e.title,e.body,e.tags,e.mood).any{it.contains(query,ignoreCase=true)} }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=25.dp)) {
        TextButton(model::back){Text("‹ Sanctuary",color=p.accent)}
        Heading("Memories",p)
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(top=20.dp),placeholder={Text("Search your journal")},singleLine=true)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf("All","Favorites","Archived","Trash").forEach{ FilterChip(mode==it,{mode=it},{Text(it)}) }
        }
        if(entries.isEmpty()) Text("Nothing to see here yet.",color=p.muted,modifier=Modifier.padding(top=24.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(entries,key={it.id}){ e ->
                if(mode=="Trash") {
                    Column(Modifier.padding(vertical=8.dp)) { Text(e.title.ifBlank{"Untitled thought"},fontSize=20.sp,color=p.ink)
                        Row { TextButton({model.restore(e)}){Text("Restore")}; TextButton({purge=e}){Text("Delete permanently")} } }
                } else { row(e); TextButton({model.write(e.copy(archived=!e.archived))}){Text(if(e.archived) "Unarchive" else "Archive",color=p.muted)} }
            }
        }
    }
    purge?.let { e -> AlertDialog(onDismissRequest={purge=null},title={Text("Permanently delete?")},text={Text("This cannot be undone.")},
        confirmButton={TextButton({model.purge(e);purge=null}){Text("Delete")}},dismissButton={TextButton({purge=null}){Text("Cancel")}}) }
}

@Composable private fun CalendarScreen(state:JournalState,p:Palette,model:JournalModel) {
    var month by remember { mutableStateOf(YearMonth.now()) }; var day by remember { mutableStateOf(LocalDate.now()) }
    val entries = state.entries.filter{it.deletedAt==null&&!it.archived}
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=25.dp)) {
        TextButton(model::back){Text("‹ Sanctuary",color=p.accent)}; Heading("Calendar",p)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            TextButton({month=month.minusMonths(1)}){Text("‹",fontSize=24.sp)}
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),fontFamily=FontFamily.Serif,fontSize=22.sp,color=p.ink)
            TextButton({month=month.plusMonths(1)}){Text("›",fontSize=24.sp)}
        }
        Row(Modifier.fillMaxWidth()){listOf("M","T","W","T","F","S","S").forEach{ Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it,color=p.muted)} }}
        val offset=month.atDay(1).dayOfWeek.value-1
        for(week in 0..5) Row(Modifier.fillMaxWidth()) { for(col in 0..6){
            val n=week*7+col-offset+1
            Box(Modifier.weight(1f).aspectRatio(1f),contentAlignment=Alignment.Center){
                if(n in 1..month.lengthOfMonth()) {
                    val date=month.atDay(n);val selected=date==day;val has=entries.any{it.journalDate==date.toString()}
                    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(if(selected)p.accent else Color.Transparent).clickable{day=date},
                        verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                        Text(n.toString(),color=if(selected)p.paper else p.ink);if(has)Text("•",color=if(selected)p.paper else p.accent,fontSize=10.sp)
                    }
                }
            }
        } }
        TextButton({month=YearMonth.now();day=LocalDate.now()}){Text("Today",color=p.accent)}
        Text(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),fontFamily=FontFamily.Serif,fontSize=24.sp,color=p.ink)
        entries.filter{it.journalDate==day.toString()}.forEach{ EntryRow(it,p){model.open(it)} }
        Spacer(Modifier.height(24.dp));Action("Write for this day",p,motion=state.motion){model.create(day)}
    }
}

@Composable private fun Settings(state:JournalState,p:Palette,model:JournalModel,exportBackup:(CharArray)->Unit,importBackup:()->Unit) {
    var exportDialog by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=25.dp)){
        TextButton(model::back){Text("‹ Sanctuary",color=p.accent)};Heading("Your space",p)
        Spacer(Modifier.height(24.dp));Text("Living environment",fontSize=20.sp,fontFamily=FontFamily.Serif,color=p.ink)
        Environment.entries.forEach{ env ->
            val preview=palette(env)
            Box(Modifier.fillMaxWidth().height(146.dp).padding(vertical=6.dp).clip(RoundedCornerShape(16.dp)).clickable{model.setEnvironment(env)}){
                Landscape(preview,false)
                Text(env.name.lowercase().replaceFirstChar{it.uppercase()}+if(state.environment==env) "  ✓" else "",Modifier.align(Alignment.BottomStart).padding(16.dp),fontFamily=FontFamily.Serif,fontSize=22.sp,color=preview.ink)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical=20.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("Atmospheric movement",color=p.ink);Switch(state.motion,model::setMotion)}
        HorizontalDivider(color=p.muted.copy(alpha=.2f)); Spacer(Modifier.height(24.dp))
        Text("Portable sanctuary",fontFamily=FontFamily.Serif,fontSize=22.sp,color=p.ink)
        Text("Safely transfer your existing text entries and appearance preferences using a separate backup passphrase.",color=p.muted,fontSize=14.sp,lineHeight=21.sp,modifier=Modifier.padding(vertical=8.dp))
        state.notice?.let { Text(it,color=p.accent,fontSize=14.sp) }
        state.error?.let { Text(it,color=Color(0xFF9A3F48),fontSize=14.sp) }
        Action(if (state.busy) "Preparing…" else "Export encrypted backup",p,enabled=!state.busy,motion=state.motion){exportDialog=true}
        TextButton(onClick=importBackup,enabled=!state.busy){Text("Restore backup…",color=p.accent)}
        HorizontalDivider(color=p.muted.copy(alpha=.2f));Spacer(Modifier.height(24.dp))
        Text("Development build",color=p.muted,fontSize=12.sp)
        Text("Do not use for irreplaceable writing until portable backup and security verification are complete.",color=p.muted,lineHeight=21.sp)
        Spacer(Modifier.height(20.dp));Action("Lock sanctuary",p,motion=state.motion,onClick=model::lock)
    }
    if(exportDialog) AlertDialog(onDismissRequest={exportDialog=false;passphrase="";confirmation=""},title={Text("Protect your backup")},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Use at least 12 characters. This passphrase is independent of your device password.")
            OutlinedTextField(passphrase,{passphrase=it},label={Text("Backup passphrase")},singleLine=true,visualTransformation=PasswordVisualTransformation())
            OutlinedTextField(confirmation,{confirmation=it},label={Text("Confirm passphrase")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        }},confirmButton={TextButton(onClick={exportDialog=false;exportBackup(passphrase.toCharArray());passphrase="";confirmation=""},enabled=passphrase.length>=12&&passphrase==confirmation){Text("Choose file")}},
        dismissButton={TextButton({exportDialog=false;passphrase="";confirmation=""}){Text("Cancel")}})
}
