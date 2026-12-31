package com.biasnil.audioforge

import android.app.Application
import android.content.Context
import com.biasnil.audioforge.ui.MinigamePreviewAnalysis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AudioForgeApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** The app language on Android 12 (13+ applies it itself). */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLanguage.localized(base))
    }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        container = AppContainer(this)
        container.library.refresh()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            MinigamePreviewAnalysis.preload(this@AudioForgeApplication)
        }
    }
}
