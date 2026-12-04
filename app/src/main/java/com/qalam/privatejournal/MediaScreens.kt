package com.qalam.privatejournal

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
internal fun PrivateImageViewer(photo: VaultMedia, model: JournalModel, ink: Color, paper: Color, shared: Modifier) {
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Low-power graphics", color = muted)
        Switch(options.graphics == "quiet", { quiet -> model.configure { it.copy(graphics = if (quiet) "quiet" else "full") } })
    }
    HorizontalDivider(Modifier.padding(vertical = 14.dp))
    Text("Writing studio", fontSize = 20.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
}

@Composable
internal fun PreferenceSlider(label: String, value: Int, range: IntRange, save: (Int) -> Unit) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Text("$label · ${draft.toInt()}", fontSize = 14.sp)
    Slider(draft, { draft = it }, onValueChangeFinished = { save(draft.toInt()) }, valueRange = range.first.toFloat()..range.last.toFloat())
}
