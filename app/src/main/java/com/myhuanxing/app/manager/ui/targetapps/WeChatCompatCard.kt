package com.myhuanxing.app.manager.ui.targetapps

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.mock.ShizukuGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * Developer-mode helper for WeChat / Tencent Location SDK compatibility without Root.
 *
 * Tencent's SDK fuses Wi-Fi and cell triangulation on top of GPS. Restricting the app's
 * `coarse_location` and `wifi_scan` app-ops to `ignore` (keeping `fine_location` allowed) makes
 * GPS — our injected test provider — the only location source it can read. A force-stop clears
 * cached real fixes. Shizuku provides the shell identity without Root (Wireless debugging on
 * Android 11+); users without Shizuku can copy the equivalent adb commands.
 */
@Composable
fun WeChatCompatCard(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(ShizukuGate.status()) }
    var busy by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    val permissionListener = remember {
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == ShizukuGate.REQUEST_CODE) {
                status = ShizukuGate.status()
            }
        }
    }
    DisposableEffect(permissionListener) {
        var registered = false
        // The Shizuku binder is delivered asynchronously by ShizukuProvider after process start.
        val init = CoroutineScope(Dispatchers.Main.immediate).launch {
            delay(400)
            runCatching {
                Shizuku.addRequestPermissionResultListener(permissionListener)
                registered = true
            }
            status = ShizukuGate.status()
        }
        onDispose {
            init.cancel()
            if (registered) {
                runCatching { Shizuku.removeRequestPermissionResultListener(permissionListener) }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.compat_wechat_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    val statusText = when (status) {
                        ShizukuGate.Status.READY -> R.string.compat_shizuku_ready
                        ShizukuGate.Status.NEED_PERMISSION -> R.string.compat_shizuku_permission
                        ShizukuGate.Status.NOT_INSTALLED -> R.string.compat_shizuku_missing
                        ShizukuGate.Status.UNSUPPORTED -> R.string.compat_shizuku_unsupported
                    }
                    Text(
                        text = stringResource(statusText),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == ShizukuGate.Status.READY) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.compat_wechat_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.compat_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row {
                when (status) {
                    ShizukuGate.Status.READY -> {
                        Button(
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                busy = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        ShizukuGate.applyGpsOnly(ShizukuGate.WECHAT_PACKAGE)
                                    }
                                    busy = false
                                    if (result.ok) {
                                        onMessage(context.getString(R.string.compat_apply_ok))
                                    } else {
                                        onMessage(context.getString(R.string.compat_failed, result.output))
                                    }
                                }
                            }
                        ) {
                            Text(stringResource(R.string.compat_btn_apply))
                        }
                    }
                    ShizukuGate.Status.NEED_PERMISSION -> {
                        Button(onClick = { ShizukuGate.requestPermission() }) {
                            Text(stringResource(R.string.compat_btn_permission))
                        }
                    }
                    else -> Unit
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    enabled = !busy && status == ShizukuGate.Status.READY,
                    onClick = {
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                ShizukuGate.restore(ShizukuGate.WECHAT_PACKAGE)
                            }
                            busy = false
                            if (result.ok) {
                                onMessage(context.getString(R.string.compat_restore_ok))
                            } else {
                                onMessage(context.getString(R.string.compat_failed, result.output))
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.compat_btn_restore))
                }
            }

            TextButton(
                enabled = !busy,
                onClick = {
                    val script = ShizukuGate.adbScript(ShizukuGate.WECHAT_PACKAGE)
                    runCatching {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText("adb", script))
                    }
                    onMessage(context.getString(R.string.compat_adb_copied))
                }
            ) {
                Text(stringResource(R.string.compat_btn_adb))
            }
        }
    }
}
