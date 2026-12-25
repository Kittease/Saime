package fr.saime.app.notif

import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.DumpSection
import fr.saime.app.debug.required
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.repo.NotificationLogRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshDay
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** `NOTIFY --es kind STREAK_SAVER` : envoie tout de suite une notification de ce type. */
class NotifyAction @Inject constructor(
    private val center: NotificationCenter,
    private val access: NotificationAccess,
    private val today: TodayStateHolder,
    private val refreshDay: RefreshDay,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val name = extras.required("kind")
        val kind = requireNotNull(NotificationKind.entries.find { it.name == name }) {
            "type inconnu « $name », au choix : ${NotificationKind.entries}"
        }
        require(access.canNotify()) {
            "notifications refusées ; adb shell pm grant fr.saime.app android.permission.POST_NOTIFICATIONS"
        }
        val sent = requireNotNull(center.sendNow(kind, today.state.value ?: refreshDay())) {
            "rien à dire : la journée est déjà validée, ou perdue sans gel pour la couvrir"
        }
        return "$kind (${sent.variant}) : ${sent.title} — ${sent.text} ${sent.actions.map { it.label }}"
    }
}

/** Clé `notifications` de `DUMP` : prochaine alarme, notifications affichées, dernières lignes du journal. */
class NotificationsDump @Inject constructor(
    private val clock: Clock,
    private val alarm: PlannerAlarm,
    private val access: NotificationAccess,
    private val tray: NotificationTray,
    private val log: NotificationLogRepository,
) : DumpSection {
    override suspend fun read(): JsonElement = buildJsonObject {
        put("allowed", access.canNotify())
        put("nextAlarm", alarm.next?.local())
        // Celle que montre `dumpsys alarm` ; elle diffère de l'autre quand l'horloge est décalée.
        put("nextAlarmSystemTime", alarm.next?.let(clock::toSystemTime)?.local())
        putJsonArray("displayed") { tray.displayed().forEach { add(it.kind.name) } }
        putJsonArray("log") {
            log.getSince(Instant.EPOCH).takeLast(10).forEach {
                addJsonObject {
                    put("kind", it.kind.name)
                    put("variant", it.variant)
                    put("sentAt", it.sentAt.local())
                    put("openedAt", it.openedAt?.local())
                    put("actedAt", it.actedAt?.local())
                }
            }
        }
    }

    private fun Instant.local(): String =
        atZone(clock.zone()).toLocalDateTime().truncatedTo(ChronoUnit.SECONDS).toString()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NotifDebugModule {
    @Binds
    @IntoMap
    @StringKey("NOTIFY")
    abstract fun notify(impl: NotifyAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("notifications")
    abstract fun notifications(impl: NotificationsDump): DumpSection
}
