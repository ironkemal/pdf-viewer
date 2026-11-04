package com.ironkemal.caki.viewer

import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.ironkemal.caki.Doc
import com.ironkemal.caki.ui.ViewerScaffold
import com.ironkemal.caki.ui.rememberViewerController
import com.ironkemal.caki.ui.toast

/** Video ve ses dosyaları için basit oynatıcı. */
@Composable
fun MediaViewer(doc: Doc, onBack: () -> Unit, onDocChanged: (Doc) -> Unit, onDeleted: () -> Unit) {
    val (controller, busy) = rememberViewerController()
    var video by remember { mutableStateOf<VideoView?>(null) }

    ViewerScaffold(
        doc = doc, controller = controller, busy = busy,
        onBack = onBack, onDocChanged = onDocChanged, onDeleted = onDeleted,
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            factory = { c ->
                val frame = FrameLayout(c)
                val v = VideoView(c)
                frame.addView(v, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
                ))
                val mc = MediaController(c)
                mc.setAnchorView(frame)
                v.setMediaController(mc)
                v.setVideoURI(doc.uri)
                v.setOnPreparedListener { v.start(); mc.show(0) }
                v.setOnErrorListener { _, _, _ -> toast(c, "Bu dosya oynatılamadı"); true }
                frame.setOnClickListener { if (mc.isShowing) mc.hide() else mc.show(0) }
                video = v
                frame
            },
        )
    }

    DisposableEffect(Unit) {
        onDispose { video?.stopPlayback() }
    }
}
