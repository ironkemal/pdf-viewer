package com.ironkemal.caki.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ironkemal.caki.AppInfo
import com.ironkemal.caki.DefaultApps

/** Ekrana her dönüldüğünde artan sayaç: ayarlardan geri gelince durumu yeniden okumak için. */
@Composable
private fun resumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

/**
 * Ana ekranın üstündeki kart: PDF'ler henüz Infinity File ile açılmıyorsa gösterilir.
 * Kapatılırsa bir daha çıkmaz (menüden yine ulaşılır).
 */
@Composable
fun DefaultAppBanner(onSetup: () -> Unit) {
    val ctx = LocalContext.current
    val tick = resumeTick()
    var dismissed by remember { mutableStateOf(DefaultApps.bannerDismissed(ctx)) }
    val isDefault = remember(tick) { DefaultApps.isDefaultFor(ctx, DefaultApps.types.first()) }
    if (dismissed || isDefault) return
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Dosyalar doğrudan ${AppInfo.NAME} ile açılsın", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Android yeni uygulamaları \"Birlikte aç\" penceresinde öne çıkarmıyor. " +
                    "Bir kez varsayılan yaparsanız PDF ve belgeler her seferinde burada açılır.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { DefaultApps.dismissBanner(ctx); dismissed = true }) { Text("Şimdi değil") }
                Button(onClick = onSetup) { Text("Varsayılan yap") }
            }
        }
    }
}

@Composable
fun DefaultAppsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val tick = resumeTick()
    val handlers = remember(tick) { DefaultApps.types.map { it to DefaultApps.handler(ctx, it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Varsayılan uygulama") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "\"Ayarla\"ya dokunun; açılan pencerede ${AppInfo.NAME}'ı seçip " +
                        "\"Her zaman\"a basın. Başka bir uygulama varsayılansa önce onun ayarından " +
                        "\"Varsayılanları temizle\" deyip geri dönün.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                for ((type, h) in handlers) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(type.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                when (h) {
                                    DefaultApps.Handler.Us -> AppInfo.NAME + " ile açılıyor"
                                    DefaultApps.Handler.None -> "Her seferinde soruluyor"
                                    is DefaultApps.Handler.Other -> h.label + " ile açılıyor"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when (h) {
                            DefaultApps.Handler.Us ->
                                Icon(Icons.Default.CheckCircle, "Tamam", tint = MaterialTheme.colorScheme.primary)
                            DefaultApps.Handler.None ->
                                Button(onClick = { DefaultApps.askSystem(ctx, type) }) { Text("Ayarla") }
                            is DefaultApps.Handler.Other ->
                                OutlinedButton(onClick = {
                                    toast(ctx, "\"Varsayılan olarak aç\" → \"Varsayılanları temizle\", sonra geri dönün")
                                    DefaultApps.openAppDefaults(ctx, h.packageName)
                                }) { Text("Temizle…") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}
