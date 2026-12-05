package com.ironkemal.caki.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.ironkemal.caki.AppInfo
import com.ironkemal.caki.AppLock

/** Uygulama kilidi açıkken içeriği kilit ekranıyla örter (içeriğin durumu korunur). */
@Composable
fun LockGate(enabled: Boolean = true, content: @Composable () -> Unit) {
    val activity = LocalContext.current as FragmentActivity
    val locked = enabled && AppLock.locked.value
    Box(Modifier.fillMaxSize()) {
        content()
        if (locked) {
            LaunchedEffect(Unit) { AppLock.unlock(activity) }
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Default.Lock, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(16.dp))
                    Text("${AppInfo.NAME} kilitli", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { AppLock.unlock(activity) }) { Text("Kilidi aç") }
                }
            }
        }
    }
}
