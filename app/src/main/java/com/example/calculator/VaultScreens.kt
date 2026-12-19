package com.example.calculator

import android.graphics.Bitmap
import android.provider.MediaStore
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun VaultScreen(onOpen: (File) -> Unit, onLock: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    val files = remember(refresh) { VaultStore.list(ctx) }
    var showCodeDialog by remember { mutableStateOf(false) }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { externalFlow = false }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        externalFlow = false
        if (uris.isNotEmpty()) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    uris.count { VaultStore.importUri(ctx, it) }
                }
                refresh++
                Toast.makeText(ctx, "$ok file(s) hidden", Toast.LENGTH_SHORT).show()
                // Ask Android to delete the originals from the gallery.
                try {
                    externalFlow = true
                    val request = MediaStore.createDeleteRequest(ctx.contentResolver, uris)
                    deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } catch (e: Exception) {
                    externalFlow = false
                    Toast.makeText(
                        ctx,
                        "Please delete the originals from your gallery yourself",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Vault", color = Color.White, fontSize = 24.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { showCodeDialog = true }) { Text("Change code") }
            TextButton(onClick = onLock) { Text("Lock") }
        }

        Button(
            onClick = {
                externalFlow = true
                picker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) { Text("+ Hide photos / videos") }

        if (files.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing hidden yet", color = Color.Gray)
            }
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(3)) {
                items(files, key = { it.name }) { f ->
                    Thumb(
                        file = f,
                        modifier = Modifier
                            .padding(2.dp)
                            .aspectRatio(1f)
                            .clickable { onOpen(f) }
                    )
                }
            }
        }
    }

    if (showCodeDialog) {
        var newCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCodeDialog = false },
            title = { Text("New secret code") },
            text = {
                OutlinedTextField(
                    value = newCode,
                    onValueChange = { v -> if (v.all { it.isDigit() }) newCode = v },
                    label = { Text("At least 4 digits") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newCode.length >= 4) {
                        VaultStore.setCode(ctx, newCode)
                        showCodeDialog = false
                        Toast.makeText(ctx, "Code changed", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(ctx, "Use at least 4 digits", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCodeDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun Thumb(file: File, modifier: Modifier) {
    val bmp by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { loadBitmap(file, 300) }
    }
    Box(modifier.background(Color(0xFF2A2A2A))) {
        bmp?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        if (VaultStore.isVideo(file)) {
            Text(
                "▶",
                color = Color.White,
                fontSize = 24.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
fun ViewerScreen(file: File, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                if (VaultStore.restore(ctx, file)) {
                    Toast.makeText(ctx, "Restored to your gallery", Toast.LENGTH_SHORT).show()
                    onBack()
                } else {
                    Toast.makeText(ctx, "Could not restore this file", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Restore") }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (VaultStore.isVideo(file)) {
                AndroidView(
                    factory = { c ->
                        VideoView(c).apply {
                            setVideoPath(file.path)
                            val controller = MediaController(c)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            start()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val bmp by produceState<Bitmap?>(null, file) {
                    value = withContext(Dispatchers.IO) { loadBitmap(file, 2048) }
                }
                bmp?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete permanently?") },
            text = { Text("This file will be gone for good.") },
            confirmButton = {
                TextButton(onClick = {
                    file.delete()
                    confirmDelete = false
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}
