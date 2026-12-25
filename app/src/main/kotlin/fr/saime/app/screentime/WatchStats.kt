package fr.saime.app.screentime

import android.os.Process
import fr.saime.domain.time.Clock
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class WatchEvent {
    /** Lecture de l'application à l'écran. */
    PROBE,

    /** Alarme de garde reçue. */
    GUARD,

    /** Rafraîchissement de la journée, quel que soit celui qui l'a demandé. */
    REFRESH,
}

/**
 * Ce que la veille a fait depuis le lancement du processus, et le processeur consommé écran éteint, où elle ne devrait
 * presque rien coûter. Lu par `DUMP`.
 */
@Singleton
class WatchStats @Inject constructor(private val clock: Clock) {
    data class Tally(val count: Int = 0, val last: Instant? = null)

    private val tallies = ConcurrentHashMap<WatchEvent, Tally>()

    /** Processeur du processus à l'extinction de l'écran ; `null` écran allumé. */
    private var cpuAtScreenOff: Long? = null
    private var pastScreenOffCpu = 0L

    fun count(event: WatchEvent) {
        tallies.compute(event) { _, tally -> Tally((tally?.count ?: 0) + 1, clock.now()) }
    }

    operator fun get(event: WatchEvent): Tally = tallies[event] ?: Tally()

    @Synchronized
    fun noteScreen(on: Boolean, cpu: Long = Process.getElapsedCpuTime()) {
        if (on) {
            pastScreenOffCpu = screenOffCpuMillis(cpu)
            cpuAtScreenOff = null
        } else if (cpuAtScreenOff == null) {
            cpuAtScreenOff = cpu
        }
    }

    /** Extinction en cours comprise. */
    @Synchronized
    fun screenOffCpuMillis(cpu: Long = Process.getElapsedCpuTime()): Long =
        pastScreenOffCpu + (cpuAtScreenOff?.let { cpu - it } ?: 0)
}
