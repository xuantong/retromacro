package retromacro.app

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ProbeLog {
    const val FILE_NAME = "probe-events.log"
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun append(filesDir: File, message: String) {
        val line = "${timeFormat.format(Date())} $message"
        Log.i("RetroMacroProbe", message)
        runCatching {
            val file = File(filesDir, FILE_NAME)
            if (file.length() > 512 * 1024) {
                File(filesDir, "$FILE_NAME.previous").writeText(file.readText())
                file.writeText("")
            }
            file.appendText(line + "\n")
        }
    }
}
