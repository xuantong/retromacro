package retromacro.app

import android.app.Application

class RetroMacroApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        MacroRuntime.init(this)
        ShizukuManager.init(this)
    }
}
