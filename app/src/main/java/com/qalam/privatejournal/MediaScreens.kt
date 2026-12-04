package com.qalam.privatejournal

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun AttachmentStrip(photos: List<VaultMedia>, model: JournalModel, accent: Color, add: () -> Unit,
    shared: @Composable (String) -> Modifier) {
    LazyRow(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        item { TextButton(onClick = add, enabled = photos.size < MediaStore.PHOTO_COUNT_LIMIT) { Text("Add photo", color = accent) } }
        items(photos, key = { it.id }) { photo ->
            Box(shared(photo.id).size(56.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = .13f))
                .pressable(label = "Open photo") { model.showImage(photo) }, contentAlignment = Alignment.Center) {
                val bitmap by produceState<Bitmap?>(null, photo.id) { value = model.mediaBitmap(photo, 160) }
                if (bitmap == null) Text("Photo", fontSize = 11.sp) else Image(requireNotNull(bitmap).asImageBitmap(), photo.label, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
internal fun PrivateImageViewer(
    photo: VaultMedia, isCover: Boolean, model: JournalModel, ink: Color, paper: Color,
    error: String?, shared: Modifier, motion: Boolean,
) {
    var confirming by remember(photo.id) { mutableStateOf(false) }
    var actions by remember(photo.id) { mutableStateOf(false) }
    var loaded by remember(photo.id) { mutableStateOf(false) }
    val thumb by produceState<Bitmap?>(null, photo.id) { value = model.mediaBitmap(photo, 160) }
    val bitmap by produceState<Bitmap?>(null, photo.id) { value = model.mediaBitmap(photo, 1500); loaded = true }
    var zoom by remember(photo.id) { mutableFloatStateOf(1f) }
    var pan by remember(photo.id) { mutableStateOf(Offset.Zero) }
    var displacement by remember(photo.id) { mutableFloatStateOf(0f) }
    var bounce by remember(photo.id) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val releaseDistance = with(density) { 110.dp.toPx() }
    val flingDistance = with(density) { 22.dp.toPx() }
    val releaseVelocity = with(density) { 880.dp.toPx() }
    val gesture = rememberTransformableState { scale, shift, _ ->
        zoom = (zoom * scale).coerceIn(1f, 4f)
        pan = if (zoom <= 1f) Offset.Zero else pan + shift
    }
    val drag = rememberDraggableState { displacement = (displacement + it).coerceAtLeast(0f) }
    Column(Modifier.fillMaxSize().background(paper).safeDrawingPadding().padding(horizontal = 15.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(model::back) { Text("‹ Entry", color = ink) }
            Text(photo.label, color = ink, modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Box {
                TextButton({ actions = true }) { Text("More", color = ink) }
                DropdownMenu(actions, { actions = false }, containerColor = paper) {
                    DropdownMenuItem(
                        text = { Text(if (isCover) "Remove as cover" else "Use as cover") },
                        enabled = bitmap != null, onClick = { actions = false; model.toggleCover(photo) },
                    )
                    DropdownMenuItem(text = { Text("Remove photo") }, onClick = { actions = false; confirming = true })
                }
            }
        }
        Box(
            shared.weight(1f).fillMaxWidth().clipToBounds()
                .transformable(gesture, canPan = { zoom > 1f })
                .draggable(
                    drag, Orientation.Vertical, enabled = zoom <= 1f,
                    onDragStarted = { bounce?.cancel() },
                    onDragStopped = { velocity ->
                        if (displacement > releaseDistance || (displacement > flingDistance && velocity > releaseVelocity)) {
                            model.back()
                        } else if (motion) {
                            bounce = scope.launch {
                                animate(displacement, 0f, animationSpec = spring(.88f, 460f)) { value, _ -> displacement = value }
                            }
                        } else {
                            displacement = 0f
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val current = bitmap ?: thumb
            if (current != null) Image(current.asImageBitmap(), photo.label, Modifier.fillMaxSize().graphicsLayer {
                val retreat = if (motion) (displacement / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f) else 0f
                scaleX = zoom * (1f - retreat * .35f)
                scaleY = scaleX
                translationX = pan.x.coerceIn(-size.width * (zoom - 1) / 2, size.width * (zoom - 1) / 2)
                translationY = pan.y.coerceIn(-size.height * (zoom - 1) / 2, size.height * (zoom - 1) / 2) +
                    if (motion) displacement else 0f
            }, contentScale = ContentScale.Fit)
            else if (loaded) Text("This photo could not be decoded.", color = ink)
        }
        if (zoom > 1f) TextButton({ zoom = 1f; pan = Offset.Zero }, Modifier.align(Alignment.CenterHorizontally)) { Text("Reset zoom") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false }, title = { Text("Remove this photo?") },
        confirmButton = { TextButton({ confirming = false; model.removeMedia(photo) }) { Text("Remove photo") } },
        dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } },
    )
}

@Composable
internal fun PersonalControls(state: JournalState, model: JournalModel, accent: Color, muted: Color, pick: (MediaKind) -> Unit) {
    val options = state.options
    TextButton({pick(MediaKind.WALLPAPER)}, enabled=!state.busy) { Text("Import environment artwork", color=accent) }
    if(options.wallpaper != null) TextButton({ model.configure { it.copy(wallpaper = null) } }) { Text("Use built-in artwork", color=accent) }
    state.imports.filter { it.kind == MediaKind.WALLPAPER.name }.forEachIndexed { index, media ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ model.configure { it.copy(wallpaper = media.id) } }) { Text("Artwork ${index + 1}${if (options.wallpaper == media.id) " · active" else ""}", color=accent) }
            if(options.wallpaper != media.id) TextButton({model.removeMedia(media)}) { Text("Remove", color=muted) }
        }
    }
    OptionRow("Graphics", options.graphics, listOf("quiet" to "Battery saver", "full" to "Balanced", "cinematic" to "Cinematic")) { choice ->
        model.configure { it.copy(graphics = choice) }
    }
    OptionRow("Interface motion",options.motionLevel,listOf("full" to "Full","reduced" to "Reduced")) { choice ->
        model.configure { it.copy(motionLevel = choice) }
    }
    HorizontalDivider(Modifier.padding(vertical = 14.dp))
    Text("Writing", style = MaterialTheme.typography.titleLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("literary" to "Literary", "sans" to "Sans", "system" to "System").forEach { (key, label) ->
            FilterChip(options.writingFont == key, {model.configure { it.copy(writingFont = key) }}, { Text(label) })
        }
    }
    PreferenceSlider("Text size",options.writingSize,14..30) { value -> model.configure { it.copy(writingSize=value) } }
    PreferenceSlider("Line spacing",options.writingSpacing,110..200) { value -> model.configure { it.copy(writingSpacing=value) } }
    OptionRow("Lock if idle", options.idleMinutes, listOf(0 to "Off", 5 to "5 min", 15 to "15 min", 30 to "30 min")) { minutes ->
        model.configure { it.copy(idleMinutes = minutes) }
    }
    OptionRow("Revisions retained per entry", options.revisionLimit, listOf(10 to "10", 25 to "25", 50 to "50")) { count ->
        model.configure { it.copy(revisionLimit = count) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Show On this day", color = muted, modifier = Modifier.weight(1f))
        Switch(options.onThisDay, { enabled -> model.configure { it.copy(onThisDay = enabled) } })
    }
}

@Composable
internal fun BackupDetails(state: JournalState, model: JournalModel, muted: Color) {
    val options = state.options
    OptionRow("In-app backup reminder",options.reminderDays,listOf(0 to "Off",7 to "Weekly",30 to "Monthly")) { days ->
        model.configure { it.copy(reminderDays = days) }
    }
    if(options.reminderDays > 0 && (options.backupDates().firstOrNull()?.let {
            System.currentTimeMillis() - it >= options.reminderDays * 86_400_000L
        } ?: true)) Text("A fresh encrypted backup is due.",color=muted,fontSize=14.sp)
    var showHistory by remember { mutableStateOf(false) }
    TextButton({showHistory=true}) { Text("Backup history") }
    if(showHistory) AlertDialog(onDismissRequest={showHistory=false},title={Text("Verified exports")},text={
        Column {
            if(options.backupDates().isEmpty()) Text("No verified exports recorded in this vault.")
            options.backupDates().forEach { at ->
                val date = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
                Text(date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm")), modifier=Modifier.padding(vertical=4.dp))
            }
        }
    },confirmButton={TextButton({showHistory=false}){Text("Close")}})
    val context = LocalContext.current
    var showStorage by remember { mutableStateOf(false) }
    TextButton({showStorage=true}) { Text("Storage usage") }
    if(showStorage) {
        val usage by produceState<Pair<Long,Long>?>(null) { value = model.storageUsage() }
        AlertDialog(onDismissRequest={showStorage=false}, title={Text("Private storage")},text={
            val values=usage
            if(values==null) Text("Measuring vault…") else Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                val (allocated, media)=values
                Text("Vault on disk: ${android.text.format.Formatter.formatFileSize(context,allocated)}")
                Text("Media within the vault: ${android.text.format.Formatter.formatFileSize(context,media)}")
                Text("Exported backup files are managed separately.")
            }
        },confirmButton={TextButton({showStorage=false}) { Text("Close") }})
    }
}

@Composable
internal fun <T> OptionRow(label: String, active: T, options: List<Pair<T,String>>, choose: (T) -> Unit) {
    Text(label, fontSize=14.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        options.forEach { (key, text) -> FilterChip(key == active, { choose(key) }, { Text(text) }) }
    }
}

@Composable
internal fun PreferenceSlider(label: String, value: Int, range: IntRange, save: (Int) -> Unit) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Text("$label · ${draft.toInt()}", fontSize = 14.sp)
    Slider(draft, { draft = it }, onValueChangeFinished = { save(draft.toInt()) }, valueRange = range.first.toFloat()..range.last.toFloat())
}
