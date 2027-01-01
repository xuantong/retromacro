package retromacro.app

import android.content.Intent
import retromacro.core.ArcadePack

object ArcadeLaunch {
    const val PACKAGE = "com.retroarch.aarch64"
    const val FOLDER = "/storage/emulated/0/ROMs/mame2003_plus"
    val games = mapOf("grdians" to "电精2") +
        ArcadePack.games.associate { it.romPatterns.single() to it.title }

    fun rom(id: String): String {
        require(id in games)
        return "$FOLDER/$id.zip"
    }

    fun intent(id: String) = Intent(Intent.ACTION_MAIN)
        .setClassName(PACKAGE, "com.retroarch.browser.retroactivity.RetroActivityFuture")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra("ROM", rom(id))
        .putExtra("LIBRETRO", "/data/data/$PACKAGE/cores/mame2003_plus_libretro_android.so")
        .putExtra("CONFIGFILE", MacroRuntime.CONFIG_PATH)
}
