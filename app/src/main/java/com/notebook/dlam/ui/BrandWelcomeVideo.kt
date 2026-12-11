package com.notebook.dlam.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.ViewGroup
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.notebook.dlam.R

private const val WELCOME_PREFS = "brand_welcome_video"
private const val WELCOME_KEY = "played_v2"

fun shouldPlayBrandWelcome(context: Context): Boolean =
    !context.getSharedPreferences(WELCOME_PREFS, Context.MODE_PRIVATE)
        .getBoolean(WELCOME_KEY, false)

fun markBrandWelcomePlayed(context: Context) {
    context.getSharedPreferences(WELCOME_PREFS, Context.MODE_PRIVATE)
        .edit().putBoolean(WELCOME_KEY, true).apply()
}

private tailrec fun Context.findWelcomeActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findWelcomeActivity()
    else -> null
}

@Composable
fun BrandWelcomeVideo(onFinished: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var ended by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val window = context.findWelcomeActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    fun finishOnce() {
        if (!ended) {
            ended = true
            onFinished()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VideoView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setVideoURI(
                        Uri.parse("android.resource://${ctx.packageName}/${R.raw.brand_welcome}")
                    )
                    setOnPreparedListener { it.isLooping = false; start() }
                    setOnCompletionListener { finishOnce() }
                    setOnErrorListener { _, _, _ -> finishOnce(); true }
                    isClickable = true
                    setOnClickListener { finishOnce() }
                }
            }
        )
    }
}
