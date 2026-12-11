package com.notebook.dlam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.notebook.dlam.ui.BrandWelcomeVideo
import com.notebook.dlam.ui.markBrandWelcomePlayed
import com.notebook.dlam.ui.shouldPlayBrandWelcome
import com.moyun.ui.core.log.MoyunLog
import com.notebook.dlam.ui.XinLiuRoot

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            MoyunLog.i("App", "通知权限：${if (granted) "已授予" else "被拒绝（本地通知兜底不可用）"}")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        setContent {
            var showBrandWelcome by remember {
                mutableStateOf(shouldPlayBrandWelcome(applicationContext))
            }
            Box(modifier = Modifier.fillMaxSize()) {
                XinLiuRoot()
                if (showBrandWelcome) {
                    BrandWelcomeVideo {
                        markBrandWelcomePlayed(applicationContext)
                        showBrandWelcome = false
                    }
                }
            }
        }
    }

    /** Android 13+ 上本地常驻通知需要 POST_NOTIFICATIONS；拒绝时静默降级。 */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}
