package fr.saime.app.data.usage

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import fr.saime.domain.engine.screentime.UsageEvent
import fr.saime.domain.engine.screentime.UsageEventType
import fr.saime.domain.time.FixedClock.Companion.PARIS
import java.time.Instant
import java.time.LocalDateTime
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf

internal const val INSTA = "com.instagram.android"
internal const val CHROME = "com.android.chrome"

internal fun instant(localDateTime: String): Instant = LocalDateTime.parse(localDateTime).atZone(PARIS).toInstant()

internal fun resumed(at: String, app: String = INSTA) = UsageEvent(instant(at), UsageEventType.RESUMED, app, "Main")

internal fun paused(at: String, app: String = INSTA) = UsageEvent(instant(at), UsageEventType.PAUSED, app, "Main")

internal fun screenLeft(at: String) = UsageEvent(instant(at), UsageEventType.SCREEN_LEFT)

internal fun Context.setUsageAccess(granted: Boolean) {
    shadowOf(getSystemService(AppOpsManager::class.java)).setMode(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        packageName,
        if (granted) AppOpsManager.MODE_ALLOWED else AppOpsManager.MODE_DEFAULT,
    )
}

internal fun context(): Context = ApplicationProvider.getApplicationContext()

/**
 * Retire l'accès aux statistiques d'usage, que Robolectric accorde d'office. Sans cette règle, un rafraîchissement
 * lancé sous `runTest` lit le temps d'écran pendant que le délai maximal des sources s'écoule en temps virtuel :
 * selon la machine, la mesure est écrite ou non, et le test qui compare des données échoue une fois sur deux.
 */
class NoUsageAccess : ExternalResource() {
    override fun before() = context().setUsageAccess(granted = false)
}

/** Un journal d'usage en mémoire, qui note les lectures demandées. */
internal class FakeUsageEventLog(var events: List<UsageEvent>? = emptyList()) : UsageEventLog {
    val reads = mutableListOf<ClosedRange<Instant>>()
    var onRead: () -> Unit = {}

    override suspend fun read(from: Instant, to: Instant, packages: Set<String>?): List<UsageEvent>? {
        reads += from..to
        onRead()
        return events?.filter {
            it.at >= from && it.at < to &&
                (packages == null || it.type == UsageEventType.SCREEN_LEFT || it.packageName in packages)
        }
    }
}
