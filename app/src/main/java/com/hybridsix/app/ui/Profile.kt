package com.hybridsix.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.hybridsix.app.App
import com.hybridsix.app.R
import com.hybridsix.app.data.Settings
import java.io.File

/** Copies a picked image into the app's files as a 256 px square JPEG; returns the file name. */
fun saveAvatar(ctx: Context, uri: Uri): String? = runCatching {
    val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) } ?: return null
    val s = minOf(src.width, src.height); val sq = Bitmap.createBitmap(src, (src.width - s) / 2, (src.height - s) / 2, s, s)
    val out = Bitmap.createScaledBitmap(sq, 1024, 1024, true)
    val name = "avatar_${System.currentTimeMillis()}.jpg"
    File(ctx.filesDir, name).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    ctx.filesDir.listFiles()?.filter { it.name.startsWith("avatar_") && it.name != name }?.forEach { it.delete() }
    name
}.getOrNull()

@Composable
fun Avatar(s: Settings, size: Int, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(s.avatarFile) { s.avatarFile.takeIf { it.isNotBlank() }?.let { File(ctx.filesDir, it) }?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }
    if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = s.profileName, contentScale = ContentScale.Crop, modifier = modifier.size(size.dp).clip(CircleShape))
    else Image(painterResource(if (s.theme == "light") R.drawable.wolf_white else R.drawable.wolf), contentDescription = s.profileName, contentScale = ContentScale.Crop, modifier = modifier.size(size.dp).clip(CircleShape))
}

/** Name and photo editor, used in onboarding and Setup. */
@Composable
fun ProfileEditor(s: Settings, name: String, onName: (String) -> Unit) {
    val ctx = LocalContext.current; val app = App.instance
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) saveAvatar(ctx, uri)?.let { f -> app.save { it.copy(avatarFile = f) } } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Avatar(s, 72)
        Column(Modifier.weight(1f)) {
            Labeled("Your name") { Field(name, onName, mono = false, placeholder = "e.g. Alex") }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("Choose photo", small = true) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (s.avatarFile.isNotBlank()) Btn("Use the mascot", small = true) { app.save { it.copy(avatarFile = "") } }
            }
        }
    }
}
