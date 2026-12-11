package com.jotapeveloper.piremote.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay

/** Sites the user said not to ask about again (web: TRUST_KEY in localStorage). */
private class TrustedHosts(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("links", Context.MODE_PRIVATE)
    fun has(host: String) = host in prefs.getStringSet("trusted", emptySet())!!
    fun add(host: String) = prefs.edit().putStringSet("trusted", prefs.getStringSet("trusted", emptySet())!! + host).apply()
}

private fun browse(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Links in the chat ask first (web: linkConfirm): where it goes, the full
 * address (tap copies), and "don't ask again for this site".
 */
@Composable
fun LinkGate(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val trusted = remember { TrustedHosts(ctx.applicationContext) }
    var asking by remember { mutableStateOf<String?>(null) }
    val handler = remember {
        object : UriHandler {
            override fun openUri(uri: String) {
                val host = runCatching { Uri.parse(uri).host }.getOrNull() ?: return
                if (trusted.has(host)) browse(ctx, uri) else asking = uri
            }
        }
    }
    CompositionLocalProvider(LocalUriHandler provides handler) { content() }
    asking?.let { url -> LinkDialog(url, onDismiss = { asking = null }) { trust ->
        asking = null
        if (trust) Uri.parse(url).host?.let(trusted::add)
        browse(ctx, url)
    } }
}

@Composable
private fun LinkDialog(url: String, onDismiss: () -> Unit, onOpen: (Boolean) -> Unit) {
    val c = Pi.colors
    var trust by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }
    val clip = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surface,
        title = { Text(stringResource(R.string.link_title), color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.link_to), fontSize = 13.sp, color = c.dim)
                Text(Uri.parse(url).host.orEmpty(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                Text(stringResource(R.string.link_full), Modifier.padding(top = 8.dp), fontSize = 12.sp, color = c.faint)
                val shape = RoundedCornerShape(8.dp)
                Row(Modifier.fillMaxWidth().clip(shape).background(c.panel).border(1.dp, c.rule, shape)
                    .pressable(stringResource(R.string.copy)) { clip.setText(AnnotatedString(url)); copied = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(url, Modifier.weight(1f), style = MonoData.copy(fontSize = 12.sp, lineHeight = 17.sp), color = c.ink, maxLines = 6)
                    Icon(painterResource(if (copied) R.drawable.ic_check else R.drawable.ic_copy), null, Modifier.size(16.dp),
                        tint = if (copied) c.mint else c.dim)
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).pressable { trust = !trust },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(trust, { trust = it }, colors = CheckboxDefaults.colors(checkedColor = c.amber, checkmarkColor = c.onAmber, uncheckedColor = c.dim))
                    Text(stringResource(R.string.link_trust), fontSize = 13.sp, color = c.ink)
                }
            }
        },
        confirmButton = { TextButton({ onOpen(trust) }) { Text(stringResource(R.string.link_open), color = c.amber, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = c.dim) } },
    )
}
