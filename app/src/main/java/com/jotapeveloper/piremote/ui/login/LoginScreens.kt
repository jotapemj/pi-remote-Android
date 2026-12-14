package com.jotapeveloper.piremote.ui.login

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.ImageRequest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay

@Composable
fun LoginRoot(vm: LoginViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    AnimatedContent(
        targetState = ui.screen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "login",
    ) { screen ->
        when (screen) {
            LoginScreen.FORM -> FormScreen(ui, vm)
            LoginScreen.SCANNER -> ScannerScreen(vm)
            LoginScreen.PAIRING -> PairingScreen(ui, vm)
        }
    }
}

// --- form

@Composable
private fun FormScreen(ui: LoginUi, vm: LoginViewModel) {
    val c = Pi.colors
    var showToken by rememberSaveable { mutableStateOf(false) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.amber, unfocusedBorderColor = c.rule,
        focusedLabelColor = c.amber, unfocusedLabelColor = c.dim,
        cursorColor = c.amber, focusedTextColor = c.fieldInk, unfocusedTextColor = c.fieldInk,
        focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
    )
    Box(
        Modifier.fillMaxSize().background(c.panel).safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppMark()
            Spacer(Modifier.height(6.dp))
            Image(painterResource(R.drawable.pi_wordmark), stringResource(R.string.app_name),
                Modifier.width(150.dp), colorFilter = ColorFilter.tint(c.ink))
            Spacer(Modifier.height(36.dp))

            Button(
                onClick = vm::openScanner,
                enabled = !ui.busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.amber, contentColor = c.onAmber),
            ) {
                Icon(painterResource(R.drawable.ic_qr_scan), null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.login_scan), fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            var help by rememberSaveable { mutableStateOf(false) }
            Text(stringResource(R.string.login_help),
                Modifier.clip(RoundedCornerShape(6.dp)).clickable { help = true }.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.amber,
                textDecoration = TextDecoration.Underline)
            if (help) HelpDialog { help = false }

            Spacer(Modifier.height(28.dp))
            HorizontalDivider(color = c.rule)
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = ui.address, onValueChange = vm::onAddress,
                label = { Text(stringResource(R.string.login_address)) },
                placeholder = { Text("100.x.y.z:8770", style = MonoData, color = c.faint) },
                textStyle = MonoData.copy(fontSize = 15.sp),
                singleLine = true, enabled = !ui.busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                shape = RoundedCornerShape(12.dp), colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = ui.token, onValueChange = vm::onToken,
                label = { Text(stringResource(R.string.login_token)) },
                textStyle = MonoData.copy(fontSize = 15.sp),
                singleLine = true, enabled = !ui.busy,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password, imeAction = ImeAction.Go, autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onGo = { vm.connectManual() }),
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            painterResource(if (showToken) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                            stringResource(if (showToken) R.string.hide_token else R.string.show_token),
                            tint = c.dim,
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp), colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(visible = ui.error != null) {
                ErrorLine(ui.error)
            }
            Spacer(Modifier.height(20.dp))

            val canConnect = !ui.busy && ui.address.isNotBlank()
            OutlinedButton(
                onClick = vm::connectManual,
                enabled = canConnect,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (canConnect) c.amber else c.rule),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = c.amber),
            ) {
                if (ui.busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = c.amber, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.login_connecting), color = c.dim)
                } else {
                    Text(stringResource(R.string.login_connect), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** The pi cube alone, no plate. It is white: inverted on light themes. */
@Composable
private fun AppMark() {
    val invert = if (Pi.colors.isDark) null else ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        -1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
    Image(painterResource(R.drawable.pi_cube), null, Modifier.size(96.dp), colorFilter = invert)
}

/** How to pair: the PC animation and where to find the QR on the PC. */
@Composable
private fun HelpDialog(onDismiss: () -> Unit) {
    val c = Pi.colors
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.login_help_title), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, color = c.ink)
            HelpAnimation()
            Text(stringResource(R.string.login_scan_hint), style = MaterialTheme.typography.bodyMedium, color = c.dim)
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.amber, contentColor = c.onAmber),
            ) { Text(stringResource(R.string.ok), fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** The web's Settings → Connect device, looping. GIF decoder only here, not in the global loader. */
@Composable
private fun HelpAnimation() {
    val ctx = LocalContext.current
    val request = remember {
        ImageRequest.Builder(ctx).data("file:///android_asset/connect_help.gif")
            .decoderFactory(if (Build.VERSION.SDK_INT >= 28) AnimatedImageDecoder.Factory() else GifDecoder.Factory())
            .build()
    }
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AsyncImage(request, null,
            Modifier.heightIn(max = 460.dp).aspectRatio(540f / 960f).clip(shape).border(1.dp, Pi.colors.rule, shape),
            contentScale = ContentScale.Fit)
    }
}

@Composable
private fun ErrorLine(error: LoginError?) {
    val text = when (error) {
        LoginError.BAD_ADDRESS -> R.string.err_bad_address
        LoginError.NO_TOKEN -> R.string.err_no_token
        LoginError.UNREACHABLE -> R.string.err_unreachable
        LoginError.TOKEN_REFUSED -> R.string.err_token_refused
        LoginError.CODE_EXPIRED -> R.string.err_code_expired
        LoginError.NO_HOST -> R.string.err_no_host
        LoginError.DENIED -> R.string.err_denied
        LoginError.PAIR_EXPIRED -> R.string.err_pair_expired
        LoginError.NOT_A_CODE -> R.string.err_not_a_code
        LoginError.CAMERA_DENIED -> R.string.err_camera
        null -> return
    }
    val c = Pi.colors
    Text(
        stringResource(text),
        Modifier.fillMaxWidth().padding(top = 14.dp)
            .background(c.coralWash, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        style = MaterialTheme.typography.bodyMedium, color = c.coral,
    )
}

// --- scanner

@Composable
private fun ScannerScreen(vm: LoginViewModel) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) granted = true else vm.cameraDenied()
    }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = vm::closeScanner)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            QrCameraView(
                onCode = { text ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.onScanned(text)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        ViewFinder(Modifier.fillMaxSize())
        IconButton(
            onClick = vm::closeScanner,
            modifier = Modifier.statusBarsPadding().padding(8.dp),
        ) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back), tint = Color.White)
        }
        Text(
            stringResource(R.string.scan_title),
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 48.dp)
                .background(Color(0x99000000), RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            color = Color.White, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Dimmed surround with amber L-brackets at the corners of the scan square. */
@Composable
private fun ViewFinder(modifier: Modifier) {
    val amber = Pi.colors.amber
    Canvas(modifier) {
        val side = size.minDimension * 0.66f
        val x0 = (size.width - side) / 2
        val y0 = (size.height - side) / 2
        val veil = Color(0x88000000)
        drawRect(veil, Offset.Zero, Size(size.width, y0))
        drawRect(veil, Offset(0f, y0 + side), Size(size.width, size.height - y0 - side))
        drawRect(veil, Offset(0f, y0), Size(x0, side))
        drawRect(veil, Offset(x0 + side, y0), Size(size.width - x0 - side, side))
        val arm = side * 0.14f
        val r = 14.dp.toPx()
        val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        // corner point and the directions its two arms run in
        listOf(
            Triple(Offset(x0, y0), 1f, 1f), Triple(Offset(x0 + side, y0), -1f, 1f),
            Triple(Offset(x0, y0 + side), 1f, -1f), Triple(Offset(x0 + side, y0 + side), -1f, -1f),
        ).forEach { (p, dx, dy) ->
            val path = Path().apply {
                moveTo(p.x, p.y + dy * arm)
                lineTo(p.x, p.y + dy * r)
                quadraticTo(p.x, p.y, p.x + dx * r, p.y)
                lineTo(p.x + dx * arm, p.y)
            }
            drawPath(path, amber, style = stroke)
        }
    }
}

// --- pairing

@Composable
private fun PairingScreen(ui: LoginUi, vm: LoginViewModel) {
    val c = Pi.colors
    BackHandler(onBack = vm::cancelPairing)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ui.pairDeadline) {
        while (true) { now = System.currentTimeMillis(); delay(500) }
    }
    Box(Modifier.fillMaxSize().background(c.panel).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 440.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.pair_title), style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold, color = c.ink)
            Spacer(Modifier.height(28.dp))
            if (ui.pairDigits.isEmpty()) {
                CircularProgressIndicator(Modifier.size(28.dp), color = c.amber, strokeWidth = 2.dp)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.pair_requesting), color = c.dim, style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ui.pairDigits.forEach { d ->
                        Box(
                            Modifier.size(width = 56.dp, height = 72.dp)
                                .background(c.surface, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(d.toString(), style = MonoData.copy(fontSize = 38.sp, fontWeight = FontWeight.SemiBold),
                                color = c.amber)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.pair_body), color = c.dim, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                val left = ((ui.pairDeadline - now) / 1000).coerceAtLeast(0)
                Text(
                    stringResource(R.string.pair_waiting, "%d:%02d".format(left / 60, left % 60)),
                    style = MonoData, color = c.faint,
                )
            }
            Spacer(Modifier.height(32.dp))
            TextButton(onClick = vm::cancelPairing) {
                Text(stringResource(R.string.cancel), color = c.dim)
            }
        }
    }
}
