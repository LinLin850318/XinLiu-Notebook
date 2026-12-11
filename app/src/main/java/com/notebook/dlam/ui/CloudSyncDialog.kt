package com.notebook.dlam.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moyun.ui.theme.MoyunTheme
import com.notebook.dlam.sync.SyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 蓝奏云同步对话框：登录用户自己的蓝奏云账号，上传/拉取加密快照。
 *
 * 首次使用需要设置同步口令；换设备时输入同一口令即可解密云端文件。
 * 口令仅用于本地派生 AES 密钥，不上传。
 */
@Composable
fun CloudSyncDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val colors = MoyunTheme.colors
    val scope = rememberCoroutineScope()

    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = colors.surface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("云同步 · 蓝奏云") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "同步文件保存在你蓝奏云网盘的 MoYun-Apps 目录，内容使用口令加密，只有输入同一口令才能解密。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.labelSecondary
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = account,
                    onValueChange = { account = it.trim() },
                    label = { Text("蓝奏云账号") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("蓝奏云密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("同步口令（自定义，换设备要一致）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Row { CircularProgressIndicator(strokeWidth = 2.dp); Spacer(Modifier.height(2.dp)) }
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(message, style = MaterialTheme.typography.bodySmall, color = colors.labelSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && account.isNotBlank() && password.isNotBlank() && passphrase.length >= 6,
                onClick = {
                    busy = true
                    message = ""
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            SyncManager.upload(ctx, account, password, passphrase)
                        }
                        message = result.message
                        busy = false
                    }
                }
            ) { Text("上传快照", color = colors.accent) }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = !busy && account.isNotBlank() && password.isNotBlank() && passphrase.length >= 6,
                    onClick = {
                        busy = true
                        message = ""
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                SyncManager.downloadAndMerge(ctx, account, password, passphrase)
                            }
                            message = result.message
                            busy = false
                        }
                    }
                ) { Text("拉取合并", color = colors.labelSecondary) }
                TextButton(onClick = onDismiss) { Text("关闭", color = colors.labelSecondary) }
            }
        }
    )
}
