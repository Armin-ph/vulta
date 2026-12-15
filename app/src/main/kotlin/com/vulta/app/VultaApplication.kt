package com.vulta.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vulta.app.data.backup.BackupScheduler
import com.vulta.app.di.AppGraph

/**
 * نقطه ورود فرایند.
 *
 * منطق قفل خودکار اینجا سیم‌کشی می‌شود (نه در Activity)، چون قفل باید مستقل از
 * چرخه‌ی یک صفحه کار کند: پس‌زمینه رفتن اپ = رویداد فرایند، نه اکتیویتی.
 *
 * نکته: هیچ SDK تحلیلی، تبلیغاتی یا گزارش کرش در این کلاس ثبت نمی‌شود
 * (الزام «هیچ داده‌ای از دستگاه خارج نشود»).
 */
class VultaApplication : Application() {

    lateinit var graph: AppGraph
        private set

    private val appLifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            graph.lockController.onForeground()
        }

        override fun onStop(owner: LifecycleOwner) {
            graph.lockController.onBackground()
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                graph.lockController.onScreenOff()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        graph = AppGraph(this)

        registerScreenOffReceiver()
        ProcessLifecycleOwner.get().lifecycle.addObserver(appLifecycleObserver)

        // فاز ۹: کار دوره‌ای بکاپ خودکار. ثبت تکراری بی‌ضرر است (KEEP).
        BackupScheduler.ensureScheduled(this)
    }

    private fun registerScreenOffReceiver() {
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenOffReceiver, filter)
        }
    }

    companion object {
        lateinit var instance: VultaApplication
            private set
    }
}
