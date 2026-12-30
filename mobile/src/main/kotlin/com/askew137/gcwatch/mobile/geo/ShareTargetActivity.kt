package com.askew137.gcwatch.mobile.geo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.askew137.gcwatch.core.model.Waypoint
import com.askew137.gcwatch.mobile.R
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * "Share → GC Watch" from Google Maps, Mapy.com and the like: finds the coordinates in the shared text
 * (following a short link if needed, which takes the internet) and sends them to the watch as the target.
 * A small card shows while it works; Back cancels.
 */
class ShareTargetActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.askew137.gcwatch.mobile.ui.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)
        val subject = intent?.getStringExtra(Intent.EXTRA_SUBJECT)
        if (text.isNullOrBlank()) return fail(R.string.geo_no_location)
        Timber.d("Shared to GC Watch: subject=%s text=%s", subject, text)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Text(stringResource(R.string.share_reading))
                    }
                }
            }
        }

        lifecycleScope.launch { handle(subject, text) }
    }

    private suspend fun handle(subject: String?, text: String) {
        var url = SharedLocationParser.urls(text).firstOrNull()
        var position = SharedLocationParser.fromText(text)
        var offline = false
        if (position == null && url != null) {
            try {
                ShortLinkResolver.resolve(url)?.let { (found, address) -> position = found; url = address }
            } catch (e: Exception) {
                Timber.w(e, "Could not open the shared link")
                offline = true
            }
        }
        // Google Maps titles a dropped pin with its coordinates; they still work without the internet.
        if (position == null) position = subject?.let { SharedLocationParser.fromText(it) }
        if (position == null && offline) return fail(R.string.share_no_network)
        val found = position ?: return fail(R.string.share_no_coords)
        val label = SharedLocationParser.label(subject, text, url)
        val code = gcCodeRegex.find("$label $text")?.value?.uppercase().orEmpty()
        val waypoint = Waypoint(lat = found.lat, lon = found.lon, label = label, code = code)
        Timber.i("Shared position %f,%f (approximate=%b) \"%s\"", found.lat, found.lon, found.approximate, label)
        withContext(NonCancellable) { WatchTargetSender.send(applicationContext, waypoint, found.approximate) }
        finish()
    }

    private fun fail(message: Int) {
        WatchTargetSender.toast(applicationContext, getString(message))
        finish()
    }

    private companion object {
        val gcCodeRegex = Regex("""(?<![/=\w])GC[A-HJKMNPQRTV-Z0-9]{2,6}\b""")
    }
}
