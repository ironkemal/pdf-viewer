package com.ironkemal.caki

import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Google Play uygulama içi güncelleme: Play'de yeni sürüm varsa açılışta tam ekran "Güncelle" penceresi çıkar.
 * Yalnız Play'den kurulan uygulamada çalışır; başka kurulumda ve Play yoksa sessizce hiçbir şey yapmaz.
 * Activity'nin onCreate'inde oluşturulmalı (sonuç alıcısı o sırada kaydedilir).
 */
class AppUpdate(activity: FragmentActivity) {
    private val manager = AppUpdateManagerFactory.create(activity)
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }

    private companion object {
        /** Uygulama açık kaldıkça bir kez sorulur (her dosya açılışında değil). */
        var offered = false
    }

    /** onResume'da çağrılır. Kullanıcı vazgeçerse aynı açılışta tekrar sorulmaz. */
    fun check() {
        manager.appUpdateInfo.addOnSuccessListener { info ->
            // Yarıda kalmış güncelleme her zaman sürdürülür.
            val resume = info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            val fresh = !offered &&
                info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
            if (resume || fresh) {
                offered = true
                runCatching {
                    manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE))
                }
            }
        }
    }
}
