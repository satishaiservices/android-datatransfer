package `in`.satishyadav.setulan.util

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

data class ParsedSharePayload(
    val uris: List<Uri>,
    val mimeType: String?
)

object ShareIntentParser {

    fun parse(intent: Intent?): ParsedSharePayload? {
        if (intent == null) return null

        val action = intent.action ?: return null
        val uris = when (action) {
            Intent.ACTION_SEND -> {
                val single = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (single != null) listOf(single) else extractClipDataUris(intent)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val multiple = IntentCompat.getParcelableArrayListExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                ).orEmpty()
                if (multiple.isNotEmpty()) multiple else extractClipDataUris(intent)
            }

            else -> return null
        }

        if (uris.isEmpty()) return null
        return ParsedSharePayload(
            uris = uris.distinct(),
            mimeType = intent.type
        )
    }

    private fun extractClipDataUris(intent: Intent): List<Uri> {
        val clipData = intent.clipData ?: return emptyList()
        return buildList {
            for (index in 0 until clipData.itemCount) {
                clipData.getItemAt(index)?.uri?.let(::add)
            }
        }
    }
}
