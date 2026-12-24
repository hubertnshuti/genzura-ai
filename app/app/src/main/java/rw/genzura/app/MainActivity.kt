package rw.genzura.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf

class MainActivity : ComponentActivity() {

    // a link that arrived from WhatsApp (Share) or from a warning notification
    private val incomingLink = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Lang.load(this)
        readIntent(intent)
        setContent {
            GenzuraApp(incomingLink = incomingLink.value, onIncomingHandled = { incomingLink.value = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            incomingLink.value = LinkChecker.findLinks(this, text).firstOrNull() ?: text.take(500)
        } else {
            intent.getStringExtra(EXTRA_URL)?.let { incomingLink.value = it }
        }
    }

    companion object {
        const val EXTRA_URL = "rw.genzura.app.URL"
    }
}
