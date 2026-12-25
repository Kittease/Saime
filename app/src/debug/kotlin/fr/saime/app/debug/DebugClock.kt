package fr.saime.app.debug

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.domain.time.Clock
import fr.saime.domain.time.SystemClock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** L'heure du téléphone, plus un décalage qui survit au redémarrage de l'application. Elle continue d'avancer. */
@Singleton
class DebugClock @Inject constructor(@ApplicationContext context: Context) : Clock {
    private val preferences = context.getSharedPreferences("debug_clock", Context.MODE_PRIVATE)

    @Volatile
    var offset: Duration = Duration.ofMillis(preferences.getLong(OFFSET_MILLIS, 0))
        private set

    override fun now(): Instant = SystemClock.now() + offset

    override fun zone(): ZoneId = SystemClock.zone()

    fun setTo(time: LocalDateTime) = shift(Duration.between(SystemClock.now(), time.atZone(zone()).toInstant()))

    fun reset() = shift(Duration.ZERO)

    private fun shift(offset: Duration) {
        this.offset = offset
        preferences.edit(commit = true) { putLong(OFFSET_MILLIS, offset.toMillis()) }
    }

    private companion object {
        const val OFFSET_MILLIS = "offset_millis"
    }
}
