package com.qalam.privatejournal

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

class MainActivity : FragmentActivity() {
    private val model: JournalModel by viewModels()
    private var prompt: BiometricPrompt? = null
    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleLock = Runnable { model.lock() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.route, state.options.idleMinutes) { resetIdleLock() }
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
        model.lock()
    }
    override fun onPause() {
        idleHandler.removeCallbacks(idleLock); model.lock()
        prompt?.cancelAuthentication(); prompt = null; super.onPause()
    }
    override fun onDestroy() { idleHandler.removeCallbacks(idleLock); super.onDestroy() }
}

@OptIn(ExperimentalTextApi::class)
private val QalamSans = FontFamily(
    Font(R.font.qalam_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.qalam_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.qalam_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.qalam_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
)
private val EditorialSerif = FontFamily(Font(R.font.literata))
private data class ArchiveFilter(val query: String = "", val mode: String = "All", val sort: String = "Newest", val limit: Int = 120)
private val QalamTypography = Typography(
    displayLarge = TextStyle(fontFamily = QalamSans, fontSize = 44.sp, lineHeight = 47.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.4).sp),
    displayMedium = TextStyle(fontFamily = QalamSans, fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp),
    displaySmall = TextStyle(fontFamily = QalamSans, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.8).sp),
    headlineLarge = TextStyle(fontFamily = QalamSans, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.9).sp),
    headlineMedium = TextStyle(fontFamily = QalamSans, fontSize = 25.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.45).sp),
    headlineSmall = TextStyle(fontFamily = QalamSans, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontFamily = QalamSans, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = QalamSans, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontFamily = QalamSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = QalamSans, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = QalamSans, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = QalamSans, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = QalamSans, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontFamily = QalamSans, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontFamily = QalamSans, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
)
private val PasswordKeyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

internal data class Palette(val horizon: Color, val distant: Color,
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
        Color(0xFFF2F6EE), Color(0xFF202F32), Color(0xFF465853), Color(0xFF325447), R.drawable.evergreen_art)
    Environment.REVERIE -> Palette(Color(0xFFF6DACB), Color(0xFFB5A8BF),
        Color(0xFFF7F1FC), Color(0xFF2B2440), Color(0xFF534760), Color(0xFF5C4275), R.drawable.reverie_art)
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
        ScreenAtmosphere(Route.AUTH, p, false, Modifier.matchParentSize())
        Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(30.dp),
            horizontalAlignment = Alignment.Start) {
            TextButton(onClick = back) { Text("‹ Back", color = p.accent) }
            Spacer(Modifier.height(32.dp))
            Image(painterResource(R.drawable.qalam_emblem), "Qalam",
                Modifier.size(72.dp).clip(RoundedCornerShape(23.dp)))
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

@Composable internal fun Heading(text: String, p: Palette) =
    Text(text, color = p.ink, style = MaterialTheme.typography.headlineLarge)

@Composable internal fun Action(label: String, p: Palette, enabled: Boolean = true, motion: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    CompositionLocalProvider(LocalJournalMotion provides (motion && LocalJournalMotion.current)) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).pressable(enabled = enabled, onClick = onClick)
                .clip(shape).background(p.accent.copy(alpha = if (enabled) 1f else .38f)).padding(horizontal = 16.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = p.paper)
        }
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable private fun SanctuaryApp(
    state: JournalState, model: JournalModel, p: Palette, motion: Boolean,
    exportBackup: (CharArray) -> Unit, importBackup: () -> Unit,
    pickMedia: (MediaKind) -> Unit, enrollBiometric: (CharArray) -> Unit, exportText: () -> Unit,
) {
    val custom = state.imports.firstOrNull { it.id == state.options.wallpaper }
    val artwork by produceState<Bitmap?>(null, custom?.id, state.route == Route.SANCTUARY) {
        if (state.route == Route.SANCTUARY && custom != null) value = model.mediaBitmap(custom, 380)
        else if (custom == null) value = null
    }
    val homeScroll = rememberScrollState()
    val calendarScroll = rememberScrollState()
    val archiveScroll = rememberLazyListState()
    var calendarMonth by remember { mutableStateOf(YearMonth.from(state.calendarDay)) }
    var calendarSelection by remember { mutableStateOf(state.calendarDay) }
    var archiveFilter by remember { mutableStateOf(ArchiveFilter()) }
    var archiveRows by remember { mutableStateOf<List<Entry>>(emptyList()) }
    LaunchedEffect(state.route, archiveFilter) {
        if (state.route == Route.MEMORIES) {
            if (archiveFilter.query.isNotEmpty()) delay(160)
            model.browse(archiveFilter.query, archiveFilter.mode, archiveFilter.sort, archiveFilter.limit).collect { archiveRows = it }
        }
    }
    LaunchedEffect(archiveFilter.mode, archiveFilter.sort, archiveFilter.query) { archiveScroll.scrollToItem(0) }

    val dockRoute = remember { mutableStateOf(Route.SANCTUARY) }
    SideEffect { if (state.route.hasJournalTabs) dockRoute.value = state.route }
    val dockVisibility = animateFloatAsState(if (state.route.hasJournalTabs) 1f else 0f,
        if (motion) spring(.99f, 540f) else snap(), label = "dock visibility")

    CompositionLocalProvider(LocalJournalMotion provides motion) {
        Surface(Modifier.fillMaxSize(), color = p.paper, contentColor = p.ink) {
            Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.TopCenter) {
                ScreenAtmosphere(state.route, p, motion, Modifier.matchParentSize())
                SharedTransitionLayout(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                    val share = this
                    PrivateNavigation(state.route, motion, state.origin, Modifier.fillMaxSize()) { route ->
                        val visibility = this
                        val page = if (route.hasJournalTabs) Modifier.safeDrawingPadding().padding(bottom = 76.dp) else Modifier
                        @Composable fun match(id: String): Modifier = with(share) {
                            if (motion) Modifier.sharedBounds(
                                rememberSharedContentState(id), visibility,
                                boundsTransform = { _, _ -> spring(.93f, 490f) },
                            ) else Modifier
                        }
                        Box(Modifier.fillMaxSize().then(page)) {
                            when (route) {
                                Route.SANCTUARY -> GratitudeHome(state, p, model, motion, artwork, homeScroll) { entry ->
                                    EntryRow(entry, p, match("entry-${entry.id}"), model) { model.open(entry) }
                                }
                                Route.EDITOR -> state.selected?.let { entry ->
                                    Editor(
                                        entry, state, p, model, match("entry-${entry.id}"),
                                        match("day-${entry.journalDate}"),
                                        pickPhoto = { pickMedia(MediaKind.PHOTO) }, exportText = exportText,
                                    ) { id -> match("photo-$id") }
                                }
                                Route.IMAGE -> state.viewing?.let { image ->
                                    PrivateImageViewer(image, state.selected?.coverPhotoId == image.id, model,
                                        p.ink, p.paper, state.error, match("photo-${image.id}"), motion)
                                }
                                Route.MEMORIES -> Memories(p, model, archiveFilter, archiveRows, archiveScroll,
                                    { archiveFilter = it }) { entry ->
                                    EntryRow(entry, p, match("entry-${entry.id}"), model) { model.open(entry) }
                                }
                                Route.CALENDAR -> CalendarScreen(
                                    p, model, calendarMonth, calendarSelection, motion, calendarScroll,
                                    setMonth = { month ->
                                        calendarMonth = month
                                        if (YearMonth.from(calendarSelection) != month) {
                                            val today = LocalDate.now()
                                            calendarSelection = if (YearMonth.from(today) == month) today else month.atDay(1)
                                        }
                                    },
                                    select = { calendarSelection = it },
                                ) { date -> match("day-$date") }
                                Route.DAY -> DayScreen(state, p, model, match("day-${state.calendarDay}")) { entry ->
                                    EntryRow(entry, p, match("entry-${entry.id}"), model) { model.open(entry) }
                                }
                                Route.SETTINGS -> Settings(state, p, model, exportBackup, importBackup, pickMedia, enrollBiometric) {
                                    match("environment-$it")
                                }
                                Route.ENVIRONMENT -> EnvironmentPreview(state, model, match("environment-${state.preview}"))
                                else -> Unit
                            }
                        }
                    }
                }
                Box(
                    Modifier.align(Alignment.BottomCenter)
                        .offset { IntOffset(0, ((1f - dockVisibility.value) * 116.dp.toPx()).roundToInt()) }
                        .graphicsLayer { alpha = dockVisibility.value }
                        .navigationBarsPadding(),
                ) {
                    JournalDock(dockRoute.value, p, motion, state.route.hasJournalTabs, model::navigate)
                }
            }
        }
    }
}

@Composable internal fun EntryRow(entry: Entry, p: Palette, modifier: Modifier = Modifier, model: JournalModel, open: () -> Unit) {
    val date = remember(entry.journalDate) { LocalDate.parse(entry.journalDate) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(onClick = open)
                .padding(vertical = 13.dp, horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.widthIn(min = 42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.dayOfMonth.toString(), color = p.accent, style = MaterialTheme.typography.titleLarge)
                Text(date.format(DateTimeFormatter.ofPattern("MMM")), color = p.muted, style = MaterialTheme.typography.labelMedium)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val fallback = if (entry.kind == GRATITUDE) "Gratitude" else "Untitled entry"
                Text(entry.title.ifBlank { fallback } + if (entry.favorite) "  ★" else "",
                    color = p.ink, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (entry.body.isNotBlank()) Text(entry.body.take(160), color = p.muted, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            entry.coverPhotoId?.let { id ->
                key(id) {
                    val bitmap by produceState<Bitmap?>(null, id) { value = model.coverBitmap(id, entry.id) }
                    bitmap?.let { Image(it.asImageBitmap(), "Cover photo", Modifier.size(63.dp).clip(RoundedCornerShape(11.dp)),
                        contentScale = ContentScale.Crop) }
                }
            }
        }
        HorizontalDivider(thickness = .6.dp, color = p.muted.copy(alpha = .19f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Editor(entry: Entry, state: JournalState, p: Palette, model: JournalModel, modifier: Modifier,
    dateModifier: Modifier, pickPhoto: () -> Unit, exportText: () -> Unit, photoModifier: @Composable (String) -> Modifier) {
    var focus by remember(entry.id) { mutableStateOf(false) }
    var delete by remember(entry.id) { mutableStateOf(false) }
    var details by remember(entry.id) { mutableStateOf(false) }
    var history by remember(entry.id) { mutableStateOf(false) }
    var more by remember(entry.id) { mutableStateOf(false) }
    var exportWarning by remember(entry.id) { mutableStateOf(false) }
    var revision by remember(entry.id) { mutableStateOf<Revision?>(null) }
    val keyboardVisible = WindowInsets.isImeVisible
    val motion = LocalJournalMotion.current
    val gratitude = entry.kind == GRATITUDE || state.origin == Route.DAY || state.origin == Route.CALENDAR
    Column(modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = JournalMargin)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            JournalLink("‹ Back", p, onClick = model::back)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SaveIndicator(model, p) }
            JournalLink(if (focus) "Done" else "Focus", p) { focus = !focus }
            if (!focus) Box {
                JournalIconButton(R.drawable.journal_more, "Entry actions", p) { more = true }
                DropdownMenu(more, { more = false }, containerColor = p.paper) {
                    DropdownMenuItem(text = { Text("Details") }, onClick = { more = false; details = true })
                    DropdownMenuItem(text = { Text(if (entry.favorite) "Remove favorite" else "Add favorite") },
                        onClick = { more = false; model.change(entry.id) { it.copy(favorite = !it.favorite) } })
                    DropdownMenuItem(text = { Text("History") }, onClick = { more = false; history = true })
                    DropdownMenuItem(text = { Text(if (entry.archived) "Unarchive" else "Archive") },
                        onClick = { more = false; model.archive(entry) })
                    DropdownMenuItem(text = { Text("Move to trash") }, onClick = { more = false; delete = true })
                }
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp)) {
            AnimatedVisibility(!focus && !keyboardVisible,
                enter = if (motion && !keyboardVisible) fadeIn(tween(110)) else EnterTransition.None,
                exit = if (motion && !keyboardVisible) fadeOut(tween(90)) else ExitTransition.None) {
                Column(dateModifier.fillMaxWidth().padding(top = 7.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(LocalDate.parse(entry.journalDate).format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                        style = MaterialTheme.typography.labelLarge, color = p.muted)
                    entry.letterOpenDate?.let {
                        Text("Letter · $it", style = MaterialTheme.typography.labelMedium, color = p.accent)
                    }
                }
            }
            key(entry.id, state.editorEpoch) {
                EntryTitle(entry, p, model, state.editorEpoch)
                HorizontalDivider(Modifier.padding(top = 8.dp), thickness = .7.dp, color = p.muted.copy(alpha = .26f))
                RichEditor(
                    entry, p.ink, p.muted, p.accent, focus,
                    Modifier.weight(1f).padding(top = 5.dp), state.options, model.bodyFor(entry),
                    if (gratitude) "I’m grateful for…" else "Write a note…",
                ) { capture -> model.writingChanged(entry.id, state.editorEpoch, capture) }
            }
        }
        if (!focus && !keyboardVisible) {
            HorizontalDivider(thickness = .6.dp, color = p.muted.copy(alpha = .20f))
            AttachmentStrip(state.photos, model, p.accent, pickPhoto, photoModifier)
        }
        SaveFailure(model)
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.notice?.takeIf { it == "Unencrypted text exported." }?.let { Text(it, color = p.accent) }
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
        val saveStatus by model.writingStatus.collectAsStateWithLifecycle()
        val full by produceState<Revision?>(null, item.id) { value = model.readRevision(item) }
        AlertDialog(onDismissRequest={revision=null},title={Text(item.title.ifBlank{"Earlier version"})},text={
            Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())) {
                Text(full?.body ?: "Loading earlier version…")
                Spacer(Modifier.height(12.dp))
                Text("Restoring keeps your current version in history.",color=p.muted)
            }
        },confirmButton={TextButton({model.restoreRevision(item);revision=null},enabled=full!=null&&!saveStatus.failed){Text("Restore revision")}},
            dismissButton={TextButton({revision=null}){Text("Cancel")}})
    }
}

@Composable private fun EntryTitle(entry: Entry, p: Palette, model: JournalModel, epoch: Int) {
    var title by remember(entry.id) { mutableStateOf(model.titleFor(entry)) }
    val style = MaterialTheme.typography.headlineLarge.copy(color = p.ink)
    BasicTextField(
        title, {
            title = it.replace('\n', ' ')
            model.changeTitle(entry.id, epoch, title)
        },
        Modifier.fillMaxWidth().padding(top = 5.dp), maxLines = 2, textStyle = style,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        cursorBrush = SolidColor(p.accent),
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                if (title.isEmpty()) Text("Title", color = p.muted, style = style)
                field()
            }
        },
    )
}

@Composable private fun SaveIndicator(model: JournalModel, p: Palette) {
    val status by model.writingStatus.collectAsStateWithLifecycle()
    Text(if (status.failed) "Not saved" else if (status.saving) "Saving…" else "Saved",
        color = p.muted, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable private fun SaveFailure(model: JournalModel) {
    val status by model.writingStatus.collectAsStateWithLifecycle()
    if (status.failed) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Could not save. Check device storage.", color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
        TextButton(model::retrySave, enabled = !status.saving) { Text("Retry") }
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

@Composable private fun Memories(
    p: Palette, model: JournalModel, filter: ArchiveFilter, entries: List<Entry>,
    scroll: LazyListState, update: (ArchiveFilter) -> Unit, row: @Composable (Entry) -> Unit,
) {
    var purge by remember { mutableStateOf<Entry?>(null) }
    var sorting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = JournalMargin)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 15.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Heading("Memories", p)
            EnvironmentArtwork(p.art, Modifier.size(74.dp, 44.dp).clip(RoundedCornerShape(20.dp)), LocalJournalMotion.current)
        }
        BasicTextField(
            filter.query, { update(filter.copy(query = it.take(160), limit = 120)) },
            Modifier.fillMaxWidth(), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.ink),
            cursorBrush = SolidColor(p.accent),
            decorationBox = { field ->
                Row(Modifier.fillMaxWidth().heightIn(min = 49.dp)
                    .background(p.accent.copy(alpha = .065f), RoundedCornerShape(13.dp)).padding(horizontal = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    JournalIcon(R.drawable.journal_search)
                    Box(Modifier.weight(1f)) {
                        if (filter.query.isEmpty()) Text("Search your journal", color = p.muted, style = MaterialTheme.typography.bodyMedium)
                        field()
                    }
                }
            },
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("All", "Favorites", "Photos", "Archived", "Trash").forEach { mode ->
                val active = filter.mode == mode
                Column(
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).semantics { selected = active }
                        .pressable { update(filter.copy(mode = mode, limit = 120)) }.padding(horizontal = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(mode, color = if (active) p.accent else p.muted, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.padding(top = 4.dp).size(11.dp, 2.dp).background(if (active) p.accent else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = p.muted.copy(alpha = .19f), thickness = .6.dp)
        Box(Modifier.align(Alignment.End)) {
            JournalLink("Sort · ${filter.sort}", p) { sorting = true }
            DropdownMenu(sorting, { sorting = false }, containerColor = p.paper) {
                listOf("Newest", "Oldest", "Edited").forEach { order ->
                    DropdownMenuItem(text = { Text(order) }, onClick = {
                        sorting = false
                        update(filter.copy(sort = order, limit = 120))
                    })
                }
            }
        }
        if (entries.isEmpty()) Text(
            if (filter.query.isBlank()) "No entries in this view." else "No entries match your search.",
            color = p.muted, modifier = Modifier.padding(top = 12.dp),
        )
        LazyColumn(Modifier.weight(1f), state = scroll) {
            items(entries.size, key = { entries[it].id }) { index ->
                val entry = entries[index]
                val month = YearMonth.from(LocalDate.parse(entry.journalDate))
                if (filter.sort != "Edited" && (index == 0 || entries[index - 1].journalDate.take(7) != entry.journalDate.take(7))) {
                    Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = EditorialSerif, fontWeight = FontWeight.Normal),
                        color = p.ink, modifier = Modifier.padding(top = if (index == 0) 6.dp else 23.dp, bottom = 4.dp))
                }
                if (filter.mode == "Trash") {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(entry.title.ifBlank { "Untitled entry" }, style = MaterialTheme.typography.titleMedium, color = p.ink)
                        Row {
                            JournalLink("Restore", p) { model.restore(entry) }
                            JournalLink("Delete permanently", p) { purge = entry }
                        }
                    }
                } else row(entry)
            }
            if (entries.size >= filter.limit) item { JournalLink("Show older results", p) { update(filter.copy(limit = filter.limit + 120)) } }
        }
    }
    purge?.let { entry ->
        AlertDialog(onDismissRequest = { purge = null }, title = { Text("Permanently delete?") },
            text = { Text("This cannot be undone.") },
            confirmButton = { TextButton({ model.purge(entry); purge = null }) { Text("Delete") } },
            dismissButton = { TextButton({ purge = null }) { Text("Cancel") } })
    }
}

@Composable private fun CalendarScreen(
    p: Palette, model: JournalModel, month: YearMonth, day: LocalDate, motion: Boolean,
    scroll: ScrollState, setMonth: (YearMonth) -> Unit, select: (LocalDate) -> Unit,
    dayModifier: @Composable (LocalDate) -> Modifier,
) {
    var yearDialog by remember { mutableStateOf(false) }
    val dayEntries by remember(day) { model.forDay(day, 3) }.collectAsStateWithLifecycle(initialValue = emptyList())
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = JournalMargin).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 3.dp)) {
                Text("Daily gratitude", color = p.muted, style = MaterialTheme.typography.labelLarge)
                Heading("Calendar", p)
            }
            JournalLink("Today", p) {
                val today = LocalDate.now()
                setMonth(YearMonth.from(today))
                select(today)
            }
        }
        CalendarGrid(p, model, month, day, motion, setMonth, { yearDialog = true }, { date ->
            select(date)
            model.openDay(date)
        }, dayModifier)
        Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), color = p.ink, style = MaterialTheme.typography.titleLarge)
            dayEntries.take(2).forEach { entry ->
                key(entry.id) { EntryRow(entry, p, model = model) { model.open(entry) } }
            }
            JournalLink(if (dayEntries.isEmpty()) "Write for this day" else "Open this day", p) {
                model.openDay(day)
            }
        }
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
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = JournalMargin, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(model::back) { Text("‹ Calendar", color = p.accent) }
        Column(heading.fillMaxWidth().clip(RoundedCornerShape(23.dp)).background(p.paper.copy(alpha = .66f))
            .padding(horizontal = 20.dp, vertical = 19.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(state.calendarDay.format(DateTimeFormatter.ofPattern("EEEE, yyyy")), color = p.muted,
                style = MaterialTheme.typography.labelLarge)
            Text(state.calendarDay.format(DateTimeFormatter.ofPattern("d MMMM")),
                color = p.ink, style = MaterialTheme.typography.displaySmall.copy(fontFamily = EditorialSerif, fontWeight = FontWeight.Normal))
            Text("Daily gratitude", style = MaterialTheme.typography.labelLarge, color = p.accent)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(dayEntries.take(limit),key={it.id}) { row(it) }
            if (dayEntries.size > limit) item { TextButton({ limit += 80 }) { Text("Show more entries") } }
        }
        Action(if (dayEntries.isEmpty()) "Write for this day" else "Continue writing",
            p, motion = state.motion && ValueAnimator.areAnimatorsEnabled()) { model.openGratitude(state.calendarDay) }
    }
}

@Composable private fun EnvironmentPreview(state:JournalState,model:JournalModel,artModifier:Modifier) {
    val p=palette(state.preview)
    Box(Modifier.fillMaxSize()) {
        Landscape(p,state.motion && state.options.motion && state.options.graphics!="quiet",artModifier,cinematic=state.options.graphics=="cinematic")
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(25.dp)) {
            TextButton(model::back){Text("‹ Back",color=p.ink)}
            Spacer(Modifier.height(32.dp));Heading(state.preview.name.lowercase().replaceFirstChar{it.uppercase()},p)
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
        JournalLink("‹ Sanctuary", p, onClick = model::back)
        Heading("Settings", p)
        Spacer(Modifier.height(24.dp))
        Text("Living environment", style = MaterialTheme.typography.titleLarge, color = p.ink)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Environment.entries.forEach { env ->
                val preview = palette(env)
                val active = state.environment == env
                val shape = RoundedCornerShape(21.dp)
                Box(Modifier.weight(1f).height(148.dp).then(previewModifier(env)).clip(shape)
                    .semantics { selected = active }.pressable { model.previewEnvironment(env) }) {
                    Image(painterResource(preview.art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Text(env.name.lowercase().replaceFirstChar(Char::uppercaseChar) + if (active) "  ✓" else "",
                        Modifier.align(Alignment.BottomStart).padding(7.dp).background(preview.paper, RoundedCornerShape(13.dp))
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelLarge, color = preview.ink)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        PersonalControls(state, model, p.accent, p.muted, pickMedia)
        HorizontalDivider(color=p.muted.copy(alpha=.2f)); Spacer(Modifier.height(24.dp))
        Text("Portable sanctuary",fontFamily=QalamSans,fontSize=22.sp,color=p.ink)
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
        Text("Privacy",fontFamily=QalamSans,fontSize=22.sp,color=p.ink)
        TextButton(onClick={passwordDialog=true},enabled=!state.busy){Text("Change sanctuary password",color=p.accent)}
        if (state.biometricEnabled) TextButton(model::disableBiometric, enabled = !state.busy) { Text("Disable biometric unlock", color = p.accent) }
        else TextButton({biometricDialog=true}, enabled = !state.busy) { Text("Enable biometric unlock", color = p.accent) }
        Text("Automatically locks whenever you leave the application.",color=p.muted,fontSize=13.sp,lineHeight=19.sp)
        Spacer(Modifier.height(20.dp))
        Text("Qalam · ${BuildConfig.VERSION_NAME}",color=p.muted,fontSize=12.sp)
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
