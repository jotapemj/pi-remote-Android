package com.jotapeveloper.piremote.ui.composer

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.ui.chat.PiEase
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.Pi
import java.io.File

/** What the "+" offers (web: .plusmenu). */
enum class PlusAction { COMMANDS, MACROS, IMAGE, CAMERA, FILES }

/**
 * The pickers behind the menu. Returns the launcher for each action; the
 * results land in the model. The camera asks for permission first: the app
 * declares CAMERA (QR), and then the capture intent needs it granted.
 */
@Composable
fun rememberPickers(model: ComposerModel, onMacros: () -> Unit): (PlusAction) -> Unit {
    val context = LocalContext.current
    val images = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { model.addImages(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { model.addFiles(it) }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = shot?.let(Uri::parse)
        if (ok && u != null) model.addImages(listOf(u))
        shot = null
    }
    fun shoot() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        // old shots: their bytes were read when attached
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "shot-${System.currentTimeMillis()}.jpg")
        val u = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        shot = u.toString()
        camera.launch(u)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) shoot() }
    return { action ->
        when (action) {
            PlusAction.COMMANDS -> model.openCommands()
            PlusAction.MACROS -> onMacros()
            PlusAction.IMAGE -> images.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            PlusAction.CAMERA ->
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) shoot()
                else permission.launch(Manifest.permission.CAMERA)
            PlusAction.FILES -> files.launch(arrayOf("*/*"))
        }
    }
}

/** The popup over the "+" key, growing from its corner. */
@Composable
fun PlusMenu(open: Boolean, onDismiss: () -> Unit, onPick: (PlusAction) -> Unit) {
    val c = Pi.colors
    val state = remember { MutableTransitionState(false) }
    LaunchedEffect(open) { state.targetState = open }
    if (!state.currentState && !state.targetState) return
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    val place = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(anchorBounds.left - gap / 2, anchorBounds.top - popupContentSize.height - gap * 2)
        }
    }
    // not focusable: a focusable popup takes the window's focus and the keyboard closes
    Popup(place, onDismissRequest = onDismiss, properties = PopupProperties(focusable = false, dismissOnClickOutside = true)) {
        AnimatedVisibility(state,
            enter = fadeIn(tween(160)) + scaleIn(tween(180, easing = PiEase), 0.96f, TransformOrigin(0f, 1f)),
            exit = fadeOut(tween(140)) + scaleOut(tween(160, easing = PiEase), 0.96f, TransformOrigin(0f, 1f))) {
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier.width(196.dp).shadow(12.dp, shape).clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Item(R.drawable.ic_terminal2, stringResource(R.string.palette_commands)) { onDismiss(); onPick(PlusAction.COMMANDS) }
                Item(R.drawable.ic_code, stringResource(R.string.pm_macros)) { onDismiss(); onPick(PlusAction.MACROS) }
                Item(R.drawable.ic_image, stringResource(R.string.pm_image)) { onDismiss(); onPick(PlusAction.IMAGE) }
                Item(R.drawable.ic_camera, stringResource(R.string.pm_camera)) { onDismiss(); onPick(PlusAction.CAMERA) }
                Item(R.drawable.ic_file_up, stringResource(R.string.pm_files)) { onDismiss(); onPick(PlusAction.FILES) }
            }
        }
    }
}

@Composable
private fun Item(icon: Int, label: String, onClick: () -> Unit) {
    val c = Pi.colors
    Row(
        Modifier.clip(RoundedCornerShape(9.dp)).pressable(label, onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = c.dim)
        // first letter up in every language (web: ::first-letter)
        Text(label.replaceFirstChar { it.titlecase() }, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.ink,
            modifier = Modifier.weight(1f, fill = false))
    }
}
