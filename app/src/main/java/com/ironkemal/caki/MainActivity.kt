package com.ironkemal.caki

import android.os.Bundle
import androidx.activity.ComponentActivity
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Açılış ekranı yalnızca soğuk açılışta; döndürme vb. sonrası tekrar gösterilmez.
        val firstStart = savedInstanceState == null
        setContent {
            CakiTheme {
                var splash by rememberSaveable { mutableStateOf(firstStart) }
                Box {
                    HomeScreen()
                    if (splash) BrandSplash { splash = false }
                }
            }
        }
    }
}
