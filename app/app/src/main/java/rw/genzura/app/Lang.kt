package rw.genzura.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** The language of the app: English or Kinyarwanda. Each text is written in both languages where it is used. */
object Lang {
    var kinyarwanda by mutableStateOf(false)
        private set

    /** Uses the saved choice, or the language of the phone the first time. */
    fun load(context: Context) {
        use(Storage.language(context) ?: Locale.getDefault().language)
    }

    fun switch(context: Context) {
        use(if (kinyarwanda) "en" else "rw")
        Storage.setLanguage(context, if (kinyarwanda) "rw" else "en")
    }

    fun use(code: String) { kinyarwanda = code == "rw" }
}

fun t(en: String, rw: String): String = if (Lang.kinyarwanda) rw else en
