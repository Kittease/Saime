package fr.saime.app.screentime

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.notif.FirstUnlockSource
import fr.saime.domain.engine.screentime.LimitAlert
import fr.saime.domain.model.TrackedApp
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Ce que la veille doit retenir si son processus est tué : une alerte ne part qu'une fois par jour. */
@Singleton
class WatchMemory @Inject constructor(@ApplicationContext context: Context) : FirstUnlockSource {
    // Lazy : la première lecture attend le disque, et Hilt crée cet objet sur le fil principal.
    private val preferences by lazy { context.getSharedPreferences("live_watch", Context.MODE_PRIVATE) }

    /** La dernière alerte de ce jour-là ; `null` aussi quand la limite a changé depuis. */
    fun lastAlert(date: LocalDate, app: TrackedApp): LimitAlert? {
        val saved = preferences.getString(alertKey(app), null)?.split(SEPARATOR) ?: return null
        if (saved.dropLast(1) != listOf(date.toString(), app.limitMinutes.toString())) return null
        return LimitAlert.entries.find { it.name == saved.last() }
    }

    fun noteAlert(date: LocalDate, app: TrackedApp, alert: LimitAlert) = preferences.edit {
        putString(alertKey(app), listOf(date, app.limitMinutes, alert.name).joinToString(SEPARATOR))
    }

    override suspend fun firstUnlockAt(): Instant? =
        preferences.getLong(FIRST_UNLOCK, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    fun noteFirstUnlock(at: Instant) = preferences.edit { putLong(FIRST_UNLOCK, at.toEpochMilli()) }

    private fun alertKey(app: TrackedApp) = "alert:${app.packageName}"

    private companion object {
        const val FIRST_UNLOCK = "first_unlock"
        const val SEPARATOR = "|"
    }
}
