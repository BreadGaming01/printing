package com.boardified.printing

import android.app.Application
import android.content.Context
import com.boardified.printing.util.LocaleStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BoardifiedApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
        container = AppContainer(this)
        appScope.launch { container.bootstrap() }
        container.scheduleMaintenance()
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleStore.wrap(base))
    }
}
