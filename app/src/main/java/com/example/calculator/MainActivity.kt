package com.example.calculator

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.MessageDigest
import java.util.UUID

// True while an external screen (photo picker, delete prompt) is open,
// so the app does not lock itself when it goes to the background.
var externalFlow = false

sealed class Screen {
    object Calc : Screen()
    object Vault : Screen()
    data class Viewer(val file: File) : Screen()
}

class MainActivity : ComponentActivity() {

    private var screen by mutableStateOf<Screen>(Screen.Calc)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Blocks screenshots, screen recording and the recent-apps preview.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        setContent {
            MaterialTheme {
                BackHandler(enabled = screen !is Screen.Calc) {
                    screen = if (screen is Screen.Viewer) Screen.Vault else Screen.Calc
                }
                when (val s = screen) {
                    Screen.Calc -> CalculatorScreen(
                        isSecret = { VaultStore.isCode(this@MainActivity, it) },
                        onOpenVault = { screen = Screen.Vault }
                    )
                    Screen.Vault -> VaultScreen(
                        onOpen = { screen = Screen.Viewer(it) },
                        onLock = { screen = Screen.Calc }
                    )
                    is Screen.Viewer -> ViewerScreen(s.file) { screen = Screen.Vault }
                }
            }
        }
    }

    // Leaving the app brings you back to the plain calculator.
    override fun onStop() {
        super.onStop()
        if (!externalFlow) screen = Screen.Calc
    }
}

object VaultStore {
    private const val PREFS = "vault_prefs"
    private const val KEY = "code_hash"
    private const val DEFAULT_CODE = "1234"

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun isCode(ctx: Context, input: String): Boolean {
        val stored = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: sha(DEFAULT_CODE)
        return sha(input) == stored
    }

    fun setCode(ctx: Context, code: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, sha(code)).apply()
    }

    private fun dir(ctx: Context): File = File(ctx.filesDir, "vault").apply { mkdirs() }

    fun list(ctx: Context): List<File> =
        dir(ctx).listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun isVideo(f: File): Boolean =
        f.extension.lowercase() in setOf("mp4", "3gp", "webm", "mkv", "mov")

    fun importUri(ctx: Context, uri: android.net.Uri): Boolean {
        val mime = ctx.contentResolver.getType(uri)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            ?: if (mime?.startsWith("video") == true) "mp4" else "jpg"
        val out = File(dir(ctx), "${UUID.randomUUID()}.$ext")
        return try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            out.exists() && out.length() > 0
        } catch (e: Exception) {
            out.delete()
            false
        }
    }

    // Moves a file back to the gallery (Pictures/Restored or Movies/Restored).
    fun restore(ctx: Context, f: File): Boolean {
        val video = isVideo(f)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase())
            ?: if (video) "video/mp4" else "image/jpeg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                if (video) "Movies/Restored" else "Pictures/Restored"
            )
        }
        val collection =
            if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = ctx.contentResolver.insert(collection, values) ?: return false
        return try {
            ctx.contentResolver.openOutputStream(uri)?.use { output ->
                f.inputStream().use { it.copyTo(output) }
            }
            f.delete()
            true
        } catch (e: Exception) {
            false
        }
    }
}

fun loadBitmap(f: File, maxSize: Int): Bitmap? = try {
    if (VaultStore.isVideo(f)) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(f.path)
            r.getFrameAtTime(0)
        } finally {
            r.release()
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
} catch (e: Exception) {
    null
}
