package com.qalam.privatejournal

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun AttachmentStrip(photos: List<VaultMedia>, model: JournalModel, accent: Color, add: () -> Unit,
    shared: @Composable (String) -> Modifier) {
    LazyRow(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        item { TextButton(onClick = add, enabled = photos.size < MediaStore.PHOTO_COUNT_LIMIT) { Text("Add photo", color = accent) } }
        items(photos, key = { it.id }) { photo ->
            Box(shared(photo.id).size(56.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = .13f))
                .clickable(onClickLabel = "Open photo") { model.showImage(photo) }, contentAlignment = Alignment.Center) {
                val bitmap by produceState<Bitmap?>(null, photo.id) { value = model.mediaBitmap(photo, 160) }
                if (bitmap == null) Text("Photo", fontSize = 11.sp) else Image(requireNotNull(bitmap).asImageBitmap(), photo.label, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
internal fun PrivateImageViewer(photo: VaultMedia, isCover: Boolean, model: JournalModel, ink: Color, paper: Color, error: String?, shared: Modifier) {
    var confirming by remember(photo.id) { mutableStateOf(false) }
    var loaded by remember(photo.id) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, photo.id) { value = model.mediaBitmap(photo, 1500); loaded = true }
    var zoom by remember(photo.id) { mutableFloatStateOf(1f) }
    var pan by remember(photo.id) { mutableStateOf(Offset.Zero) }
    val gesture = rememberTransformableState { scale, shift, _ ->
        zoom = (zoom * scale).coerceIn(1f, 4f)
        pan = if (zoom <= 1f) Offset.Zero else pan + shift
    }
    Column(Modifier.fillMaxSize().background(paper).safeDrawingPadding().padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(model::back) { Text("‹ Entry", color = ink) }
            Text(photo.label, color = ink)
            TextButton({ confirming = true }) { Text("Remove", color = ink) }
        }
        Box(shared.weight(1f).fillMaxWidth().clipToBounds().transformable(gesture), contentAlignment = Alignment.Center) {
            bitmap?.let { Image(it.asImageBitmap(), photo.label, Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom; scaleY = zoom
                translationX = pan.x.coerceIn(-size.width * (zoom - 1) / 2, size.width * (zoom - 1) / 2)
                translationY = pan.y.coerceIn(-size.height * (zoom - 1) / 2, size.height * (zoom - 1) / 2)
            }, contentScale = ContentScale.Fit) } ?: Text(if(loaded) "This photo could not be decoded." else "Preparing photo…", color = ink)
        }
        if (zoom > 1f) TextButton({ zoom = 1f; pan = Offset.Zero }, Modifier.align(Alignment.CenterHorizontally)) { Text("Reset zoom") }
        TextButton({ model.toggleCover(photo) }, Modifier.align(Alignment.CenterHorizontally), enabled = bitmap != null) {
            Text(if (isCover) "Remove as cover" else "Use as cover", color = ink)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if(confirming) AlertDialog(onDismissRequest={confirming=false},title={Text("Remove this photo?")},
        text={Text("This removes the attachment from the current entry. Existing backup files are unchanged.")},
        confirmButton={TextButton({confirming=false; model.removeMedia(photo)}) { Text("Remove photo") }},
        dismissButton={TextButton({confirming=false}) { Text("Cancel") }})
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
    Text("Writing studio", fontSize = 20.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("literary" to "Literary", "sans" to "Sans", "system" to "System").forEach { (key, label) ->
            FilterChip(options.writingFont == key, {model.configure { it.copy(writingFont = key) }}, { Text(label) })
        }
    }
    PreferenceSlider("Text size",options.writingSize,14..30) { value -> model.configure { it.copy(writingSize=value) } }
    PreferenceSlider("Line spacing",options.writingSpacing,110..200) { value -> model.configure { it.copy(writingSpacing=value) } }
    HorizontalDivider(Modifier.padding(vertical = 14.dp))
    Text("Ambient sound", fontSize = 20.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("off" to "Off", "rain" to "Rain", "wind" to "Wind").forEach { (key, label) ->
            FilterChip(options.sound == key, {model.configure { it.copy(sound = key) }}, { Text(label) })
        }
    }
    Text("Optional and offline. Stops when you lock or leave Qalam.", color = muted, fontSize = 13.sp)
    TextButton({ pick(MediaKind.AUDIO) }, enabled = !state.busy) { Text("Import ambient audio", color = accent) }
    state.imports.filter { it.kind == MediaKind.AUDIO.name }.forEachIndexed { index, media ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ model.configure { it.copy(sound = media.id) } }) { Text("Recording ${index + 1}${if (options.sound == media.id) " · active" else ""}", color=accent) }
            if(options.sound != media.id) TextButton({model.removeMedia(media)}) { Text("Remove", color=muted) }
        }
    }
    PreferenceSlider("Volume", options.volume, 0..100) { value -> model.configure { it.copy(volume=value) } }
    HorizontalDivider(Modifier.padding(vertical = 14.dp))
    OptionRow("Lock if idle", options.idleMinutes, listOf(0 to "Off", 5 to "5 min", 15 to "15 min", 30 to "30 min")) { minutes ->
        model.configure { it.copy(idleMinutes = minutes) }
    }
    Text("Leaving the app always locks the vault immediately.",color=muted,fontSize=13.sp)
    OptionRow("Revisions retained per entry", options.revisionLimit, listOf(10 to "10", 25 to "25", 50 to "50")) { count ->
        model.configure { it.copy(revisionLimit = count) }
    }
    Text("Applies when new revisions are saved.",color=muted,fontSize=13.sp)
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
