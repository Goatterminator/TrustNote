package hu.trustnote.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import hu.trustnote.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: MainViewModel) {
    val note = vm.draft ?: return
    var viewing by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        vm.addImages(uris)
    }

    BackHandler(enabled = viewing == null) { vm.closeEditor() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = vm::closeEditor) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza") }
                },
                actions = {
                    IconButton(onClick = vm::togglePinDraft) {
                        if (note.pinned) Icon(Icons.Filled.PushPin, "Kitűzés levétele", tint = MaterialTheme.colorScheme.primary)
                        else Icon(Icons.Outlined.PushPin, "Kitűzés")
                    }
                    IconButton(onClick = {
                        vm.externalActivityActive = true
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Icon(Icons.Filled.AddPhotoAlternate, "Kép hozzáadása") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Jegyzet törlése") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            PrivateTextField(
                value = note.title,
                onValueChange = { t -> vm.editDraft { it.copy(title = t) } },
                hint = "Cím",
                textSizeSp = 24f,
                bold = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Módosítva: ${formatDate(note.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (note.images.isNotEmpty() || vm.importing > 0) {
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(note.images, key = { it }) { id ->
                        Thumbnail(vm, id) { viewing = id }
                    }
                    if (vm.importing > 0) item {
                        Box(
                            Modifier.size(110.dp).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrivateTextField(
                value = note.content,
                onValueChange = { c -> vm.editDraft { it.copy(content = c) } },
                hint = "Írj ide bármit…",
                textSizeSp = 17f,
                bold = false,
                singleLine = false,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp),
            )
        }
    }

    viewing?.let { id ->
        ImageViewer(
            vm = vm,
            id = id,
            onClose = { viewing = null },
            onDelete = { vm.removeImage(id); viewing = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Jegyzet törlése?") },
            text = { Text("A jegyzet és a hozzá tartozó képek véglegesen törlődnek.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.deleteDraftNote() }) {
                    Text("Törlés", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Mégse") } },
        )
    }
}

@Composable
private fun rememberImage(vm: MainViewModel, id: String, full: Boolean): ImageBitmap? {
    val img by produceState<ImageBitmap?>(null, id, full) { value = vm.loadImage(id, full) }
    return img
}

@Composable
private fun Thumbnail(vm: MainViewModel, id: String, onClick: () -> Unit) {
    val img = rememberImage(vm, id, full = false)
    Box(
        Modifier.size(110.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    }
}

/** Teljes képernyős nézet ugyanabban az (FLAG_SECURE) ablakban – nem nyílik külön ablak. */
@Composable
private fun ImageViewer(vm: MainViewModel, id: String, onClose: () -> Unit, onDelete: () -> Unit) {
    val img = rememberImage(vm, id, full = true)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var confirm by remember { mutableStateOf(false) }

    BackHandler(onBack = onClose)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        if (img != null) {
            Image(
                img, null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale; scaleY = scale
                    translationX = offset.x; translationY = offset.y
                },
            )
        } else {
            CircularProgressIndicator()
        }
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Bezárás", tint = Color.White) }
            IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, "Kép törlése", tint = Color.White) }
        }
        Spacer(Modifier.navigationBarsPadding())
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Kép törlése?") },
            text = { Text("A kép véglegesen törlődik a jegyzetből.") },
            confirmButton = {
                TextButton(onClick = { confirm = false; onDelete() }) { Text("Törlés", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Mégse") } },
        )
    }
}
