package com.ironkemal.caki

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ironkemal.caki.ui.BrandSplash
import com.ironkemal.caki.ui.CakiTheme
import com.ironkemal.caki.ui.HomeScreen

/** Ana ekrana dışarıdan gelen istek (kısayol, "klasörü aç"). */
sealed class HomeRequest {
    data class OpenFolder(val path: String) : HomeRequest()
    data object Scan : HomeRequest()
    data object Recents : HomeRequest()
    data object Trash : HomeRequest()
    data object Qr : HomeRequest()
}

class MainActivity : FragmentActivity() {
    companion object {
        const val EXTRA_OPEN_FOLDER = "com.ironkemal.caki.OPEN_FOLDER"
        const val ACTION_SCAN = "com.ironkemal.caki.SCAN"
        const val ACTION_RECENTS = "com.ironkemal.caki.RECENTS"
        const val ACTION_TRASH = "com.ironkemal.caki.TRASH"
        const val ACTION_QR = "com.ironkemal.caki.QR"
    }

    private val request = mutableStateOf<HomeRequest?>(null)
    private lateinit var update: AppUpdate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        update = AppUpdate(this)
        AppLock.init(this)
        if (savedInstanceState == null) handle(intent)
        Trash.purgeOldAsync(this)
        // Açılış ekranı yalnızca soğuk açılışta; döndürme vb. sonrası tekrar gösterilmez.
        val firstStart = savedInstanceState == null
        setContent {
            CakiTheme {
                var splash by rememberSaveable { mutableStateOf(firstStart) }
                Box {
                    com.ironkemal.caki.ui.LockGate { HomeScreen(request) }
                    if (splash) BrandSplash { splash = false }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        update.check()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        request.value = when {
            intent.getStringExtra(EXTRA_OPEN_FOLDER) != null -> HomeRequest.OpenFolder(intent.getStringExtra(EXTRA_OPEN_FOLDER)!!)
            intent.action == ACTION_SCAN -> HomeRequest.Scan
            intent.action == ACTION_RECENTS -> HomeRequest.Recents
            intent.action == ACTION_TRASH -> HomeRequest.Trash
            intent.action == ACTION_QR -> HomeRequest.Qr
            else -> request.value
        }
    }
}
