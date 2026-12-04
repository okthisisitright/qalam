package com.qalam.privatejournal

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

class MainActivity : FragmentActivity() {
    private val model: JournalModel by viewModels()
    private var prompt: BiometricPrompt? = null
    private lateinit var audio: AmbientPlayer
    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleLock = Runnable { model.lock() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        audio = AmbientPlayer(this, model)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.route, state.options.sound, state.options.volume, state.imports) { audio.update(state) }
            LaunchedEffect(state.route, state.options.idleMinutes, state.saving) { resetIdleLock() }
            val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream"), model::writeExport)
            val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model::selectBackup)
            val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model::selectMedia)
            val textPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain"), model::selectTextExport)
            val pickMedia = { kind: MediaKind -> model.requestMedia(kind) { mediaPicker.launch(it) } }
            val importBackup = { importPicker.launch(arrayOf("*/*")) }
            val exportBackup = { password: CharArray -> model.prepareExport(password) {
                exportPicker.launch("Qalam_Backup_${LocalDate.now()}.qalam")
            } }
            val privateMotion = state.motion && state.route != Route.DEMO && state.route != Route.AUTH && ValueAnimator.areAnimatorsEnabled()
            val privatePalette = sanctuaryPalette(state.environment, privateMotion)
            val colors = when (state.route) {
                Route.DEMO -> lightColorScheme()
                Route.AUTH -> palette(Environment.EVERGREEN).colorScheme()
                else -> privatePalette.colorScheme()
            }
            MaterialTheme(colorScheme = colors, typography = if(state.route==Route.DEMO) Typography() else QalamTypography) {
                BackHandler(state.route != Route.DEMO) { model.back() }
                when (state.route) {
                    Route.DEMO -> Demo(model::activate)
                    Route.AUTH -> Authentication(state, model::authenticate, model::lock, importBackup, { useBiometric(null) }, model::chooseInitialEnvironment)
                    else -> SanctuaryApp(state, model, privatePalette, privateMotion, exportBackup, importBackup, pickMedia, ::useBiometric,
                        { model.requestTextExport { textPicker.launch(it) } })
                }
            }
        }
    }
    private fun useBiometric(password: CharArray?) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            password?.fill('\u0000')
            model.report("No strong biometric is available. Check your Android enrollment or use your password.")
            return
        }
        model.beginBiometric(password) { cipher, enrollment ->
            prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    prompt = null
                    model.finishBiometric(result.cryptoObject?.cipher)
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    prompt = null
                    val quiet = errorCode in setOf(BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_CANCELED)
                    model.cancelBiometric(if (quiet) null else "Biometric verification unavailable. Use your password.", cipher)
                }
            })
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(if (enrollment) "Enable biometric unlock" else "Unlock your sanctuary")
                .setAllowedAuthenticators(authenticators)
                .setNegativeButtonText(if (enrollment) "Cancel" else "Use password")
                .setConfirmationRequired(true)
                .build()
            prompt?.authenticate(info, BiometricPrompt.CryptoObject(cipher))
        }
    }
    private fun resetIdleLock() {
        idleHandler.removeCallbacks(idleLock)
        val current = model.state.value
        if(current.route != Route.DEMO && current.route != Route.AUTH && current.options.idleMinutes > 0)
            idleHandler.postDelayed(idleLock, current.options.idleMinutes * 60_000L)
    }
    override fun onUserInteraction() { super.onUserInteraction(); resetIdleLock() }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        audio.stop()
        model.lock()
    }
    override fun onPause() {
        idleHandler.removeCallbacks(idleLock); audio.stop(); model.lock()
        prompt?.cancelAuthentication(); prompt = null; super.onPause()
    }
    override fun onDestroy() { idleHandler.removeCallbacks(idleLock); audio.stop(); super.onDestroy() }
}

private val Literary = FontFamily(Font(R.font.literata))
private val Interface = FontFamily(Font(R.font.manrope))
private data class ArchiveFilter(val query: String = "", val mode: String = "All", val sort: String = "Newest", val limit: Int = 120)
private val QalamTypography = Typography().let { t ->
    t.copy(displayLarge=t.displayLarge.copy(fontFamily=Literary),displayMedium=t.displayMedium.copy(fontFamily=Literary),displaySmall=t.displaySmall.copy(fontFamily=Literary),
        headlineLarge=t.headlineLarge.copy(fontFamily=Literary),headlineMedium=t.headlineMedium.copy(fontFamily=Literary),headlineSmall=t.headlineSmall.copy(fontFamily=Literary),
        titleLarge=t.titleLarge.copy(fontFamily=Literary),titleMedium=t.titleMedium.copy(fontFamily=Interface),titleSmall=t.titleSmall.copy(fontFamily=Interface),
        bodyLarge=t.bodyLarge.copy(fontFamily=Interface),bodyMedium=t.bodyMedium.copy(fontFamily=Interface),bodySmall=t.bodySmall.copy(fontFamily=Interface),
        labelLarge=t.labelLarge.copy(fontFamily=Interface),labelMedium=t.labelMedium.copy(fontFamily=Interface),labelSmall=t.labelSmall.copy(fontFamily=Interface))
}
private val PasswordKeyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

private data class Palette(val horizon: Color, val distant: Color,
    val paper: Color, val ink: Color, val muted: Color, val accent: Color, val art: Int) {
    fun colorScheme() = lightColorScheme(
        primary = accent, onPrimary = paper, primaryContainer = horizon, onPrimaryContainer = ink,
        secondary = accent, onSecondary = paper, secondaryContainer = lerp(paper, distant, .22f),
        onSecondaryContainer = ink, tertiary = muted, onTertiary = paper,
        background = paper, onBackground = ink, surface = paper, onSurface = ink,
        surfaceVariant = lerp(paper, distant, .12f), onSurfaceVariant = muted, surfaceTint = accent,
        surfaceContainer = lerp(paper, distant, .10f), surfaceContainerHigh = lerp(paper, distant, .17f),
        outline = muted, outlineVariant = lerp(paper, muted, .34f), error = Color(0xFF913743)
    )
}
private fun palette(theme: Environment) = when (theme) {
    Environment.EVERGREEN -> Palette(Color(0xFFE7EBD3), Color(0xFF91B4A3),
        Color(0xFFF5F6EC), Color(0xFF253C32), Color(0xFF52685A), Color(0xFF38634D), R.drawable.evergreen_art)
    Environment.REVERIE -> Palette(Color(0xFFF6DACB), Color(0xFFB5A8BF),
        Color(0xFFF7F0F6), Color(0xFF473C52), Color(0xFF6E5D76), Color(0xFF775D83), R.drawable.reverie_art)
}

@Composable private fun sanctuaryPalette(environment: Environment, motion: Boolean): Palette {
    if (!motion) return palette(environment)
    val transition = updateTransition(environment, label = "sanctuary palette")
    val horizon by transition.animateColor({ tween(320) }, "horizon") { palette(it).horizon }
    val distant by transition.animateColor({ tween(320) }, "distant") { palette(it).distant }
    val paper by transition.animateColor({ tween(320) }, "paper") { palette(it).paper }
    val ink by transition.animateColor({ tween(320) }, "ink") { palette(it).ink }
    val muted by transition.animateColor({ tween(320) }, "muted") { palette(it).muted }
    val accent by transition.animateColor({ tween(320) }, "accent") { palette(it).accent }
    return Palette(horizon, distant, paper, ink, muted, accent, palette(environment).art)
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

@Composable private fun Authentication(state: JournalState, authenticate: (CharArray, CharArray?, Boolean) -> Unit, back: () -> Unit,
    importBackup: () -> Unit, unlockBiometric: () -> Unit, chooseEnvironment: (Environment) -> Unit) {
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
            Text(if (state.restoring) "Enter the backup passphrase and your ${if (state.initialized) "current" else "new"} sanctuary password."
                else if (state.importingMedia) "Unlock to copy the selected file into your encrypted sanctuary."
                else if (state.exportingEntry) "Unlock to finish saving the unencrypted text file."
                else if (state.initialized) "Enter your password to continue." else "Choose a password of at least 12 characters. Without it, your writing cannot be recovered.",
                color = p.muted, lineHeight = 23.sp, fontSize = 15.sp)
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") },
                singleLine = true, keyboardOptions = PasswordKeyboard,
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(), enabled = !state.busy)
            if (!state.initialized) OutlinedTextField(confirmation, { confirmation = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text("Confirm password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = PasswordKeyboard, enabled = !state.busy)
            TextButton(onClick = { show = !show }) { Text(if (show) "Hide password" else "Show password", color = p.accent) }
            if (!state.initialized && !state.restoring) {
                Text("First environment", color = p.muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Environment.entries.forEach { env ->
                        FilterChip(state.environment == env, { chooseEnvironment(env) }, { Text(env.name.lowercase().replaceFirstChar(Char::uppercaseChar)) }, enabled = !state.busy)
                    }
                }
            }
            if (state.restoring) {
                OutlinedTextField(backupPassword, { backupPassword = it }, Modifier.fillMaxWidth(),
                    label = { Text("Backup passphrase") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = PasswordKeyboard, enabled = !state.busy)
                if (state.initialized) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(replace, { replace = it }, enabled = !state.busy)
                    Text("I have saved a separate backup and understand this replaces my current entries.", color = p.ink, fontSize = 14.sp)
                }
            }
            state.error?.let { Text(it, color = Color(0xFF9A3F48), fontSize = 14.sp) }
            Action(if (state.busy) "Working…" else if (state.restoring) "Restore backup" else if (state.importingMedia) "Unlock and import"
                else if (state.exportingEntry) "Unlock and export" else if (state.initialized) "Enter" else "Create sanctuary", p,
                enabled = !state.busy && password.isNotEmpty() && (state.initialized || (password.length >= 12 && password == confirmation)) &&
                    (!state.restoring || (backupPassword.isNotEmpty() && (!state.initialized || replace)))) {
                authenticate(password.toCharArray(), if (state.restoring) backupPassword.toCharArray() else null, replace)
                password = ""; confirmation = ""; backupPassword = ""
            }
            if (state.busy && state.restoring) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
                TextButton(onClick = back) { Text("Cancel restore", color = p.accent) }
            }
            if (!state.initialized && !state.restoring) TextButton(onClick = importBackup, enabled = !state.busy) { Text("Restore existing sanctuary", color = p.accent) }
            if (state.biometricEnabled && !state.restoring && !state.importingMedia && !state.exportingEntry)
                TextButton(onClick = unlockBiometric, enabled = !state.busy) { Text("Unlock with biometrics", color = p.accent) }
        }
    }
}

@Composable private fun Heading(text: String, p: Palette) = Text(text, fontFamily = Literary,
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

@Composable private fun Landscape(p: Palette, motion: Boolean, modifier: Modifier = Modifier, artwork: Bitmap? = null, cinematic:Boolean = false) {
    val mist = remember(cinematic, motion) { if(cinematic && motion) AtmosphericMist.available() else null }
    val drift = if (motion && ValueAnimator.areAnimatorsEnabled()) rememberInfiniteTransition(label = "breathing environment").animateFloat(
        initialValue = -1f, targetValue = 1f, animationSpec = infiniteRepeatable(tween(36_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift") else null
    Box(modifier.fillMaxSize().clipToBounds()) {
        val framed = Modifier.matchParentSize().graphicsLayer {
            val phase=drift?.value?:0f; scaleX=1.045f;scaleY=1.045f;translationX=phase*size.width*.018f;translationY=phase*size.height*.008f
        }
        if(artwork == null) Crossfade(targetState = p.art, modifier = framed,
            animationSpec = if (motion) tween(320) else snap(), label = "landscape artwork") { asset ->
            Image(painterResource(asset), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter)
        }
        else Image(artwork.asImageBitmap(), null, framed, contentScale = ContentScale.Crop)
        Canvas(Modifier.matchParentSize()) {
            val phase=drift?.value?:0f
            drawRect(Brush.verticalGradient(listOf(p.paper.copy(alpha=if(artwork == null) .47f else .82f),p.paper.copy(alpha=.24f),Color.Transparent,p.ink.copy(alpha=.18f))))
            if (motion) {
                drawRect(Brush.radialGradient(listOf(p.paper.copy(alpha=if(cinematic) .20f else .09f),Color.Transparent),center=Offset(size.width*(.1f+phase*.12f),size.height*.10f),radius=size.width*.8f))
                if(cinematic) drawRect(if(drawContext.canvas.nativeCanvas.isHardwareAccelerated && mist!=null)
                    mist.brush(size.width,size.height,phase,p.horizon)
                    else Brush.radialGradient(listOf(p.horizon.copy(alpha=.13f),Color.Transparent),
                        center=Offset(size.width*(.82f-phase*.15f),size.height*.47f),radius=size.width*.61f))
            }
        }
    }
}

private fun Modifier.reveal(progress: Float, start: Float, end: Float, enabled: Boolean): Modifier = graphicsLayer {
    val t=if(enabled)((progress-start)/(end-start)).coerceIn(0f,1f) else 1f
    alpha=t;translationY=(1f-t)*14.dp.toPx()
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable private fun SanctuaryApp(state: JournalState, model: JournalModel, p: Palette, motion: Boolean,
    exportBackup: (CharArray) -> Unit, importBackup: () -> Unit,
    pickMedia: (MediaKind) -> Unit, enrollBiometric: (CharArray) -> Unit, exportText: () -> Unit) {
    val entrance=remember{Animatable(0f)}
    LaunchedEffect(Unit){if(motion) entrance.animateTo(1f,tween(540,easing=FastOutSlowInEasing)) else entrance.snapTo(1f)}
    val custom = state.imports.firstOrNull { it.id == state.options.wallpaper }
    val artwork by produceState<Bitmap?>(null, custom?.id) {
        value = null
        value = custom?.let { model.mediaBitmap(it, 1100) }
    }
    val drift = motion && state.options.motion && state.options.graphics != "quiet"
    val cinematic = state.options.graphics == "cinematic"
    val archiveScroll = rememberLazyListState()
    var calendarMonth by remember { mutableStateOf(YearMonth.from(state.calendarDay)) }
    var calendarSelection by remember { mutableStateOf(state.calendarDay) }
    var archiveFilter by remember { mutableStateOf(ArchiveFilter()) }
    var archiveRows by remember { mutableStateOf<List<Entry>>(emptyList()) }
    LaunchedEffect(state.route, archiveFilter) {
        if(state.route == Route.MEMORIES) {
            if(archiveFilter.query.isNotEmpty()) delay(160)
            model.browse(archiveFilter.query,archiveFilter.mode,archiveFilter.sort,archiveFilter.limit).collect { archiveRows = it }
        }
    }
    LaunchedEffect(archiveFilter.mode, archiveFilter.sort, archiveFilter.query) { archiveScroll.scrollToItem(0) }
    SharedTransitionLayout {
        PrivateNavigation(state.route, motion, state.origin) { route ->
            val visible = this
            Surface(Modifier.fillMaxSize(), color = p.paper, contentColor = p.ink) {
                when(route) {
                    Route.SANCTUARY -> Column(Modifier.fillMaxSize().navigationBarsPadding().verticalScroll(rememberScrollState())) {
                        val textScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 2f)
                        Box(Modifier.fillMaxWidth().height((510 + (textScale - 1) * 220).dp)) {
                            Landscape(p, drift && state.route == Route.SANCTUARY, artwork = artwork, cinematic = cinematic)
                            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(start=25.dp,end=25.dp,top=12.dp,bottom=25.dp)) {
                                Row(Modifier.fillMaxWidth().reveal(entrance.value,.05f,.60f,motion), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Image(painterResource(R.drawable.qalam_calligraphy), "Qalam", Modifier.size(56.dp))
                                    TextButton(onClick = model::lock) { Text("Close", color = p.ink) }
                                }
                                Spacer(Modifier.height(28.dp))
                                Column(Modifier.reveal(entrance.value,.17f,.74f,motion).background(p.paper.copy(alpha = .74f),
                                    RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                                    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color=p.ink, fontSize=14.sp)
                                    Spacer(Modifier.height(10.dp)); Heading("A little space for yourself.",p)
                                }
                                Spacer(Modifier.weight(1f))
                                Column(Modifier.reveal(entrance.value,.35f,1f,motion)) {
                                    Action("Begin writing", p, motion=motion) { model.create() }
                                    TextButton({model.navigate(Route.SILENCE)},modifier=Modifier.align(Alignment.CenterHorizontally),
                                        colors=ButtonDefaults.textButtonColors(containerColor=p.ink.copy(alpha=.84f),contentColor=p.paper)) { Text("Stay a little while") }
                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth().background(p.paper).padding(horizontal=25.dp,vertical=18.dp)) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton({ model.navigate(Route.MEMORIES) }) { Text("Memories", color=p.ink) }
                                TextButton({ model.navigate(Route.CALENDAR) }) { Text("Calendar", color=p.ink) }
                                TextButton({ model.navigate(Route.SETTINGS) }) { Text("Settings", color=p.ink) }
                            }
                            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                            state.notice?.takeIf { it.startsWith("Backup") }?.let {
                                Text(it, color = p.accent, modifier = Modifier.padding(top = 8.dp))
                            }
                            Spacer(Modifier.height(26.dp))
                            val privateEntries by remember { model.recent() }.collectAsStateWithLifecycle(initialValue = emptyList())
                            Text("Recent thoughts", color=p.ink, fontSize=22.sp, fontFamily=Literary)
                            if(privateEntries.isEmpty()) Text("A quiet beginning. Your writing will live here.", color=p.muted, modifier=Modifier.padding(vertical=16.dp))
                            privateEntries.forEach { entry ->
                                EntryRow(entry,p,Modifier.then(if(motion) Modifier.sharedBounds(rememberSharedContentState("entry-${entry.id}"),visible) else Modifier),model) { model.open(entry) }
                            }
                            if (state.options.onThisDay) {
                                val today = LocalDate.now()
                                val memories by remember(today) { model.onThisDay(today) }.collectAsStateWithLifecycle(initialValue = emptyList())
                                if (memories.isNotEmpty()) {
                                    Spacer(Modifier.height(18.dp))
                                    Text("On this day", fontFamily = Literary, fontSize = 22.sp, color = p.ink)
                                    memories.forEach { entry -> EntryRow(entry, p, model = model) { model.open(entry) } }
                                }
                            }
                        }
                    }
                    Route.EDITOR -> state.selected?.let { entry ->
                        Editor(entry,state,p,model,Modifier.then(if(motion) Modifier.sharedBounds(rememberSharedContentState("entry-${entry.id}"),visible) else Modifier),
                            pickPhoto = { pickMedia(MediaKind.PHOTO) }, exportText = exportText) { id ->
                            if(motion) Modifier.sharedBounds(rememberSharedContentState("photo-$id"),visible) else Modifier
                        }
                    } ?: Box(Modifier.fillMaxSize())
                    Route.IMAGE -> state.viewing?.let { image ->
                        PrivateImageViewer(image, state.selected?.coverPhotoId == image.id, model, p.ink, p.paper, state.error,
                            if(motion) Modifier.sharedBounds(rememberSharedContentState("photo-${image.id}"),visible) else Modifier)
                    }
                    Route.MEMORIES -> Memories(p,model,archiveFilter,archiveRows,archiveScroll,{ archiveFilter = it }) { entry ->
                        EntryRow(entry,p,Modifier.then(if(motion) Modifier.sharedBounds(rememberSharedContentState("entry-${entry.id}"),visible) else Modifier),model) { model.open(entry) }
                    }
                    Route.CALENDAR -> CalendarScreen(state,p,model,calendarMonth,calendarSelection,{ calendarMonth = it },{ calendarSelection = it }) { date ->
                        if(motion) Modifier.sharedBounds(rememberSharedContentState("day-$date"),visible) else Modifier
                    }
                    Route.DAY -> DayScreen(state,p,model,if(motion) Modifier.sharedBounds(rememberSharedContentState("day-${state.calendarDay}"),visible) else Modifier) { entry ->
                        EntryRow(entry,p,if(motion) Modifier.sharedBounds(rememberSharedContentState("entry-${entry.id}"),visible) else Modifier,model){model.open(entry)}
                    }
                    Route.SETTINGS -> Settings(state,p,model,exportBackup,importBackup,pickMedia,enrollBiometric) { env ->
                        if(motion) Modifier.sharedBounds(rememberSharedContentState("environment-$env"),visible) else Modifier
                    }
                    Route.ENVIRONMENT -> EnvironmentPreview(state,model,if(motion) Modifier.sharedBounds(rememberSharedContentState("environment-${state.preview}"),visible) else Modifier)
                    Route.SILENCE -> Box(Modifier.fillMaxSize()) {
                        Landscape(p,drift,artwork = artwork,cinematic = cinematic)
                        TextButton(model::back,Modifier.safeDrawingPadding().padding(18.dp).align(Alignment.TopStart)){Text("‹ Return",color=p.ink)}
                        SilenceTimer(p, Modifier.align(Alignment.Center))
                    }
                    else -> Box(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable private fun SilenceTimer(p: Palette, modifier: Modifier) {
    var deadline by remember { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(deadline) {
        while (deadline > 0) {
            seconds = ((deadline - SystemClock.elapsedRealtime() + 999L)/1000).coerceAtLeast(0L).toInt()
            if(seconds == 0) break
            delay(250)
        }
    }
    Column(modifier.background(p.paper.copy(alpha = .88f),RoundedCornerShape(18.dp)).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if(deadline>0 && seconds==0) "Take a breath." else "Take your time.",fontSize=29.sp,fontFamily=Literary,color=p.ink)
        if(deadline>0 && seconds>0) Text("%d:%02d".format(seconds/60,seconds%60), color=p.ink)
        Row {
            if(deadline==0L || seconds==0) listOf(5,10).forEach { minutes ->
                TextButton({ seconds=minutes*60; deadline=SystemClock.elapsedRealtime()+minutes*60_000L }) { Text("$minutes min",color=p.accent) }
            } else TextButton({ deadline=0; seconds=0 }) { Text("Clear timer",color=p.accent) }
        }
    }
}

@Composable private fun EntryRow(entry: Entry, p: Palette, modifier: Modifier = Modifier, model: JournalModel, open: () -> Unit) {
    Column(modifier.fillMaxWidth().clickable(onClick=open).padding(vertical=16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(LocalDate.parse(entry.journalDate).format(DateTimeFormatter.ofPattern("d MMM yyyy")) +
                    if (entry.favorite) "  ·  ★" else "", color = p.muted, fontSize = 12.sp)
                Text(entry.title.ifBlank { "Untitled thought" }, fontFamily = Literary, color = p.ink, fontSize = 23.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(entry.body.take(120).ifBlank { "Unfinished thought" }, color = p.muted, fontSize = 14.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            entry.coverPhotoId?.let { id ->
                key(id) {
                    val bitmap by produceState<Bitmap?>(null) { value = model.coverBitmap(id, entry.id) }
                    bitmap?.let {
                        Image(it.asImageBitmap(), "Cover photo", Modifier.size(70.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop)
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top=16.dp), color=p.muted.copy(alpha=.15f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Editor(entry: Entry, state: JournalState, p: Palette, model: JournalModel, modifier: Modifier,
    pickPhoto: () -> Unit, exportText: () -> Unit, photoModifier: @Composable (String) -> Modifier) {
    var focus by remember(entry.id) { mutableStateOf(false) }
    var delete by remember(entry.id) { mutableStateOf(false) }
    var details by remember(entry.id) { mutableStateOf(false) }
    var history by remember(entry.id) { mutableStateOf(false) }
    var exportWarning by remember(entry.id) { mutableStateOf(false) }
    var revision by remember(entry.id) { mutableStateOf<Revision?>(null) }
    val keyboardVisible = WindowInsets.isImeVisible
    val animatedFocus = state.motion && ValueAnimator.areAnimatorsEnabled()
    Column(modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=25.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(model::back) { Text("‹ Back",color=p.accent) }
            Text(if(state.saving) "Saving…" else if(state.saveFailed) "Not saved" else "Saved", color=p.muted,fontSize=12.sp,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            TextButton({ focus=!focus }) { Text(if(focus) "Done" else "Focus",color=p.accent) }
        }
        AnimatedVisibility(!focus && !keyboardVisible,
            enter = if (animatedFocus) fadeIn(tween(150)) else EnterTransition.None,
            exit = if (animatedFocus) fadeOut(tween(105)) else ExitTransition.None) {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton({details=true}){Text(entry.journalDate+"  ·  Details",color=p.accent)}
                    TextButton({ model.change(entry.id) { it.copy(favorite = !it.favorite) } },
                        modifier = Modifier.semantics { contentDescription = if (entry.favorite) "Remove favorite" else "Add favorite" }) {
                        Text(if(entry.favorite) "★" else "☆",color=p.accent,fontSize=24.sp)
                    }
                }
                entry.letterOpenDate?.let {
                    Text("A letter to yourself · $it",fontSize=13.sp,color=p.accent,modifier=Modifier.padding(bottom=8.dp))
                }
            }
        }
        OutlinedTextField(entry.title,{ title -> model.change(entry.id) { it.copy(title = title) } }, Modifier.fillMaxWidth(),
            textStyle=TextStyle(fontFamily=Literary,fontSize=30.sp,color=p.ink),placeholder={Text("Untitled",color=p.muted)}, singleLine=true)
        key(entry.id,state.editorEpoch) {
            RichEditor(entry,p.ink,p.muted,p.accent,focus,Modifier.weight(1f).padding(top=12.dp), state.options) { body, document ->
                model.change(entry.id) { it.copy(body = body, document = document) }
            }
        }
        if(!focus && !keyboardVisible) {
            AttachmentStrip(state.photos, model, p.accent, pickPhoto, photoModifier)
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                val counts = remember(entry.body) {
                    var words = 0; var inWord = false
                    for (char in entry.body) {
                        if (char.isWhitespace()) inWord = false
                        else if (!inWord) { inWord = true; words++ }
                    }
                    words to entry.body.codePointCount(0, entry.body.length)
                }
                Text("${counts.first} words\n${counts.second} characters",color=p.muted,fontSize=11.sp)
                TextButton({history=true}){Text("History",color=p.accent)}
                TextButton({ delete=true }) { Text("Move to trash",color=p.muted) }
            }
        }
        if (state.saveFailed) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Could not save. Check device storage.", color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
            TextButton(model::retrySave, enabled = !state.saving) { Text("Retry") }
        }
        state.error?.let { Text(it,color=Color(0xFF9A3F48)) }
        state.notice?.takeIf { it == "Unencrypted text exported." }?.let { Text(it,color=p.accent,fontSize=12.sp) }
    }
    if(delete) AlertDialog(onDismissRequest={delete=false},title={Text("Move to trash?")},text={Text("You can restore this entry from Memories.")},
        confirmButton={TextButton({delete=false;model.trash(entry)}){Text("Move")}},dismissButton={TextButton({delete=false}){Text("Cancel")}})
    if(details) EntryDetails(entry,onDismiss={details=false},onSave={ updated ->
        model.change(entry.id) { it.copy(journalDate = updated.journalDate, mood = updated.mood, tags = updated.tags, letterOpenDate = updated.letterOpenDate) }
        details=false
    },onDuplicate={model.duplicate(entry);details=false},
        onExport={details=false;exportWarning=true})
    if(exportWarning) AlertDialog(onDismissRequest={exportWarning=false},title={Text("Export unencrypted text?")},
        text={Text("Anyone with access to the exported file can read it. Only the title, date and plain text are exported, without formatting or photos.")},
        confirmButton={TextButton({exportWarning=false;exportText()}){Text("Choose destination")}},dismissButton={TextButton({exportWarning=false}){Text("Cancel")}})
    if(history) AlertDialog(onDismissRequest={history=false},title={Text("Earlier words")},text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())){
        if(state.revisions.isEmpty())Text("Meaningful revisions appear here as you continue writing.")
        state.revisions.forEach{item-> TextButton({revision=item;history=false}){Column{
            Text(java.time.Instant.ofEpochMilli(item.recordedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().format(DateTimeFormatter.ofPattern("d MMM, HH:mm")))
            Text(item.body.take(90),maxLines=2,color=p.muted)
        }}}
    }},confirmButton={TextButton({history=false}){Text("Close")}})
    revision?.let { item ->
        val full by produceState<Revision?>(null, item.id) { value = model.readRevision(item) }
        AlertDialog(onDismissRequest={revision=null},title={Text(item.title.ifBlank{"Earlier version"})},text={
            Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())) {
                Text(full?.body ?: "Loading earlier version…")
                Spacer(Modifier.height(12.dp))
                Text("Restoring keeps your current version in history.",color=p.muted)
            }
        },confirmButton={TextButton({model.restoreRevision(item);revision=null},enabled=full!=null&&!state.saveFailed){Text("Restore revision")}},
            dismissButton={TextButton({revision=null}){Text("Cancel")}})
    }
}

@Composable private fun EntryDetails(entry:Entry,onDismiss:()->Unit,onSave:(Entry)->Unit,onDuplicate:()->Unit,onExport:()->Unit) {
    var date by remember(entry.id){mutableStateOf(entry.journalDate)}
    var mood by remember(entry.id){mutableStateOf(entry.mood)}
    var tags by remember(entry.id){mutableStateOf(entry.tags)}
    var letter by remember(entry.id){mutableStateOf(entry.letterOpenDate.orEmpty())}
    val dateValid=runCatching{LocalDate.parse(date).toString()==date}.getOrDefault(false)
    val letterValid=letter.isBlank()||runCatching{LocalDate.parse(letter).toString()==letter}.getOrDefault(false)
    AlertDialog(onDismissRequest=onDismiss,title={Text("About this entry")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedTextField(date,{date=it},label={Text("Journal date (YYYY-MM-DD)")},isError=!dateValid,singleLine=true)
        OutlinedTextField(mood,{mood=it},label={Text("Mood (optional)")},singleLine=true)
        OutlinedTextField(tags,{tags=it},label={Text("Tags (optional)")},singleLine=true)
        OutlinedTextField(letter,{letter=it},label={Text("Letter opening date (optional)")},isError=!letterValid,singleLine=true)
        Text("An opening date is a personal reminder, not a security lock.",fontSize=12.sp)
        TextButton(onClick=onDuplicate){Text("Duplicate entry")}
        TextButton(onClick=onExport){Text("Export plain text…")}
    }},confirmButton={TextButton(onClick={onSave(entry.copy(journalDate=date,mood=mood,tags=tags,letterOpenDate=letter.ifBlank{null}))},enabled=dateValid&&letterValid){Text("Save details")}},dismissButton={TextButton(onDismiss){Text("Cancel")}})
}

@Composable private fun Memories(p: Palette,model:JournalModel, filter: ArchiveFilter, entries: List<Entry>, scroll: LazyListState,
    update: (ArchiveFilter) -> Unit, row:@Composable (Entry)->Unit) {
    var purge by remember { mutableStateOf<Entry?>(null) }
    val order = listOf("Newest", "Oldest", "Edited")
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=25.dp)) {
        TextButton(model::back){Text("‹ Sanctuary",color=p.accent)}
        Heading("Memories",p)
        OutlinedTextField(filter.query,{update(filter.copy(query=it.take(160),limit=120))},Modifier.fillMaxWidth().padding(top=20.dp),label={Text("Search your journal")},singleLine=true)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf("All","Favorites","Photos","Archived","Trash").forEach{ mode ->
                FilterChip(filter.mode==mode,{update(filter.copy(mode=mode,limit=120))},{Text(mode)})
            }
        }
        TextButton({ update(filter.copy(sort=order[(order.indexOf(filter.sort)+1)%order.size],limit=120)) }) { Text("Sort: ${filter.sort}", color=p.accent) }
        if (entries.isEmpty()) {
            if (filter.query.isEmpty() && filter.mode == "All") {
                Image(painterResource(R.drawable.qalam_emblem), null, Modifier.padding(top = 24.dp).size(48.dp))
            }
            Text(if (filter.query.isBlank()) "No entries in this view." else "No entries match your search.",
                color = p.muted, modifier = Modifier.padding(top = 18.dp))
        }
        LazyColumn(Modifier.weight(1f),state=scroll) {
            items(entries.size,key={entries[it].id}){ index ->
                val e=entries[index]
                val month=YearMonth.from(LocalDate.parse(e.journalDate))
                if(filter.sort!="Edited" && (index==0 || entries[index-1].journalDate.take(7)!=e.journalDate.take(7))) {
                    Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),fontFamily=Literary,fontSize=20.sp,
                        color=p.ink,modifier=Modifier.padding(top=20.dp,bottom=6.dp))
                }
                if(filter.mode=="Trash") {
                    Column(Modifier.padding(vertical=8.dp)) { Text(e.title.ifBlank{"Untitled thought"},fontSize=20.sp,color=p.ink)
                        Row { TextButton({model.restore(e)}){Text("Restore")}; TextButton({purge=e}){Text("Delete permanently")} } }
                } else { row(e); TextButton({model.archive(e)}){Text(if(e.archived) "Unarchive" else "Archive",color=p.muted)} }
            }
            if(entries.size>=filter.limit) item { TextButton({update(filter.copy(limit=filter.limit+120))}) { Text("Show older results") } }
        }
    }
    purge?.let { e -> AlertDialog(onDismissRequest={purge=null},title={Text("Permanently delete?")},text={Text("This cannot be undone.")},
        confirmButton={TextButton({model.purge(e);purge=null}){Text("Delete")}},dismissButton={TextButton({purge=null}){Text("Cancel")}}) }
}

@Composable private fun CalendarScreen(state: JournalState, p: Palette, model: JournalModel, month: YearMonth, day: LocalDate,
    setMonth: (YearMonth) -> Unit, select: (LocalDate) -> Unit, dayModifier: @Composable (LocalDate) -> Modifier) {
    var yearDialog by remember { mutableStateOf(false) }
    val days by remember(month) { model.daysIn(month) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val counts = remember(days) { days.associate { it.journalDate to it.count } }
    val dayEntries by remember(day) { model.forDay(day, 9) }.collectAsStateWithLifecycle(initialValue = emptyList())
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=25.dp)) {
        TextButton(model::back){Text("‹ Sanctuary",color=p.accent)}; Heading("Calendar",p)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            TextButton({setMonth(month.minusMonths(1))}, enabled = month > YearMonth.of(1, 1)) {
                Text("‹",fontSize=24.sp,modifier=Modifier.semantics { contentDescription="Previous month" })
            }
            TextButton({yearDialog=true},modifier=Modifier.weight(1f)){Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),fontFamily=Literary,fontSize=20.sp,color=p.ink)}
            TextButton({setMonth(month.plusMonths(1))}, enabled = month < YearMonth.of(9999, 12)) {
                Text("›",fontSize=24.sp,modifier=Modifier.semantics { contentDescription="Next month" })
            }
        }
        Row(Modifier.fillMaxWidth()){listOf("M","T","W","T","F","S","S").forEach{ Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it,color=p.muted)} }}
        val offset=month.atDay(1).dayOfWeek.value-1
        for(week in 0..5) Row(Modifier.fillMaxWidth()) { for(col in 0..6){
            val n=week*7+col-offset+1
            Box(Modifier.weight(1f).aspectRatio(1f),contentAlignment=Alignment.Center){
                if(n in 1..month.lengthOfMonth()) {
                    val date = month.atDay(n)
                    val isSelected = date == day
                    val count = counts[date.toString()] ?: 0
                    Column(dayModifier(date).fillMaxSize().clip(RoundedCornerShape(12.dp)).background(if(isSelected)p.accent else Color.Transparent)
                        .semantics {
                            selected = isSelected
                            contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")) +
                                if (count == 1) ", 1 entry" else ", $count entries"
                        }
                        .clickable(onClickLabel="Show entries"){select(date);model.openDay(date)},
                        verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                        Text(n.toString(),color=if(isSelected)p.paper else p.ink)
                        if(count>0)Text("•",color=if(isSelected)p.paper else p.accent,fontSize=10.sp)
                    }
                }
            }
        } }
        TextButton({setMonth(YearMonth.now());select(LocalDate.now())}){Text("Today",color=p.accent)}
        Text(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),fontFamily=Literary,fontSize=24.sp,color=p.ink)
        if(dayEntries.isEmpty()) Text("No entries for this date.",color=p.muted,modifier=Modifier.padding(top=8.dp))
        dayEntries.take(8).forEach{ EntryRow(it,p,model=model){model.open(it)} }
        if(dayEntries.size>8) TextButton({model.openDay(day)}){Text("Show all entries")}
        Spacer(Modifier.height(24.dp));Action("Write for this day",p,motion=state.motion){model.create(day)}
    }
    if(yearDialog) {
        var year by remember(month) { mutableStateOf(month.year.toString()) }
        val number=year.toIntOrNull()?.takeIf { it in 1..9999 }
        AlertDialog(onDismissRequest={yearDialog=false},title={Text("Jump to a year")},text={
            OutlinedTextField(year,{ year=it.take(4) },label={Text("Year")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        },confirmButton={TextButton({ number?.let { setMonth(month.withYear(it)) }; yearDialog=false },enabled=number!=null){Text("Go to year")}},
            dismissButton={TextButton({yearDialog=false}){Text("Cancel")}})
    }
}

@Composable private fun DayScreen(state:JournalState,p:Palette,model:JournalModel,heading:Modifier,row:@Composable (Entry)->Unit) {
    var limit by remember(state.calendarDay) { mutableIntStateOf(80) }
    val dayEntries by remember(state.calendarDay, limit) { model.forDay(state.calendarDay, limit + 1) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(25.dp)) {
        TextButton(model::back){Text("‹ Calendar",color=p.accent)}
        Box(heading.padding(vertical=18.dp)){Heading(state.calendarDay.format(DateTimeFormatter.ofPattern("d MMMM")),p)}
        Text(state.calendarDay.format(DateTimeFormatter.ofPattern("EEEE, yyyy")),color=p.muted)
        LazyColumn(Modifier.weight(1f)) {
            if(dayEntries.isEmpty()) item { Text("A blank page for this date.",color=p.muted,modifier=Modifier.padding(top=24.dp)) }
            items(dayEntries.take(limit),key={it.id}) { row(it) }
            if (dayEntries.size > limit) item { TextButton({ limit += 80 }) { Text("Show more entries") } }
        }
        Action("Write for this day",p,motion=state.motion){model.create(state.calendarDay)}
    }
}

@Composable private fun EnvironmentPreview(state:JournalState,model:JournalModel,artModifier:Modifier) {
    val p=palette(state.preview)
    Box(Modifier.fillMaxSize()) {
        Landscape(p,state.motion && state.options.motion && state.options.graphics!="quiet",artModifier,cinematic=state.options.graphics=="cinematic")
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(25.dp)) {
            TextButton(model::back){Text("‹ Back",color=p.ink)}
            Spacer(Modifier.height(32.dp));Heading(state.preview.name.lowercase().replaceFirstChar{it.uppercase()},p)
            Text(if(state.preview==Environment.EVERGREEN) "An afternoon in the green." else "A sky holding the last light.",color=p.ink,fontSize=15.sp)
            Spacer(Modifier.weight(1f));Action("Make this my sanctuary",p,motion=state.motion){model.setEnvironment(state.preview);model.back()}
        }
    }
}

@Composable private fun Settings(state:JournalState,p:Palette,model:JournalModel,exportBackup:(CharArray)->Unit,importBackup:()->Unit,
    pickMedia:(MediaKind)->Unit,enrollBiometric:(CharArray)->Unit,previewModifier:@Composable (Environment)->Modifier) {
    var exportDialog by remember { mutableStateOf(false) }
    var passwordDialog by remember { mutableStateOf(false) }
    var biometricDialog by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=25.dp)){
        TextButton(model::back){Text("‹ Sanctuary",color=p.accent)};Heading("Your space",p)
        Spacer(Modifier.height(24.dp));Text("Living environment",fontSize=20.sp,fontFamily=Literary,color=p.ink)
        Environment.entries.forEach{ env ->
            val preview=palette(env)
            Box(previewModifier(env).fillMaxWidth().height(186.dp).padding(vertical=6.dp).clip(RoundedCornerShape(16.dp)).clickable{model.previewEnvironment(env)}){
                Landscape(preview,false)
                Text(env.name.lowercase().replaceFirstChar{it.uppercase()}+if(state.environment==env) "  ✓" else "",Modifier.align(Alignment.TopStart).padding(16.dp),fontFamily=Literary,fontSize=22.sp,color=preview.ink)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical=20.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("Atmospheric movement",color=p.ink);Switch(state.options.motion,model::setMotion)}
        PersonalControls(state, model, p.accent, p.muted, pickMedia)
        HorizontalDivider(color=p.muted.copy(alpha=.2f)); Spacer(Modifier.height(24.dp))
        Text("Portable sanctuary",fontFamily=Literary,fontSize=22.sp,color=p.ink)
        Text("Transfer entries, revisions, attachments, imported artwork and sound, and preferences using a separate backup passphrase.",color=p.muted,fontSize=14.sp,lineHeight=21.sp,modifier=Modifier.padding(vertical=8.dp))
        state.notice?.let { Text(it,color=p.accent,fontSize=14.sp) }
        state.error?.let { Text(it,color=Color(0xFF9A3F48),fontSize=14.sp) }
        Action(if (state.preparingBackup) "Preparing encrypted backup…" else "Export encrypted backup",p,enabled=!state.busy,motion=state.motion){exportDialog=true}
        if (state.preparingBackup) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            TextButton(model::cancelBackupPreparation) { Text("Cancel backup", color = p.accent) }
        }
        TextButton(onClick=importBackup,enabled=!state.busy){Text("Restore backup…",color=p.accent)}
        BackupDetails(state,model,p.muted)
        HorizontalDivider(color=p.muted.copy(alpha=.2f));Spacer(Modifier.height(24.dp))
        Text("Privacy",fontFamily=Literary,fontSize=22.sp,color=p.ink)
        TextButton(onClick={passwordDialog=true},enabled=!state.busy){Text("Change sanctuary password",color=p.accent)}
        if (state.biometricEnabled) TextButton(model::disableBiometric, enabled = !state.busy) { Text("Disable biometric unlock", color = p.accent) }
        else TextButton({biometricDialog=true}, enabled = !state.busy) { Text("Enable biometric unlock", color = p.accent) }
        Text("Automatically locks whenever you leave the application.",color=p.muted,fontSize=13.sp,lineHeight=19.sp)
        Spacer(Modifier.height(20.dp))
        Text("Qalam · ${BuildConfig.VERSION_NAME}",color=p.muted,fontSize=12.sp)
        Text("Do not use for irreplaceable writing until portable backup and security verification are complete.",color=p.muted,lineHeight=21.sp)
        Spacer(Modifier.height(20.dp));Action("Lock sanctuary",p,motion=state.motion,onClick=model::lock)
    }
    if(exportDialog) AlertDialog(onDismissRequest={exportDialog=false;passphrase="";confirmation=""},title={Text("Protect your backup")},
        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Use at least 12 characters. This passphrase is independent of your device password.")
            OutlinedTextField(passphrase,{passphrase=it},label={Text("Backup passphrase")},singleLine=true,
                visualTransformation=PasswordVisualTransformation(),keyboardOptions=PasswordKeyboard)
            OutlinedTextField(confirmation,{confirmation=it},label={Text("Confirm passphrase")},singleLine=true,
                visualTransformation=PasswordVisualTransformation(),keyboardOptions=PasswordKeyboard)
        }},confirmButton={TextButton(onClick={exportDialog=false;exportBackup(passphrase.toCharArray());passphrase="";confirmation=""},enabled=passphrase.length>=12&&passphrase==confirmation){Text("Choose file")}},
        dismissButton={TextButton({exportDialog=false;passphrase="";confirmation=""}){Text("Cancel")}})
    if(passwordDialog){
        var current by remember { mutableStateOf("") };var next by remember{mutableStateOf("")};var repeat by remember{mutableStateOf("")}
        AlertDialog(onDismissRequest={passwordDialog=false},title={Text("Change password")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedTextField(current,{current=it},label={Text("Current password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
            OutlinedTextField(next,{next=it},label={Text("New password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
            OutlinedTextField(repeat,{repeat=it},label={Text("Confirm new password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
        }},confirmButton={TextButton(onClick={model.changePassword(current.toCharArray(),next.toCharArray());current="";next="";repeat="";passwordDialog=false},enabled=current.isNotBlank()&&next.length>=12&&next==repeat){Text("Change password")}},dismissButton={TextButton({passwordDialog=false}){Text("Cancel")}})
    }
    if (biometricDialog) {
        var current by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { biometricDialog = false }, title = { Text("Biometric unlock") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This device's enrolled biometrics can unlock the journal. Your password is still required for recovery and exports.")
                OutlinedTextField(current, { current = it }, label = { Text("Current password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            } },
            confirmButton = { TextButton({ val password = current.toCharArray(); current = ""; biometricDialog = false; enrollBiometric(password) }, enabled = current.isNotEmpty()) { Text("Continue") } },
            dismissButton = { TextButton({ biometricDialog = false }) { Text("Cancel") } })
    }
}
