package fr.saime.app.ui.goal

import androidx.compose.runtime.Composable
import dagger.MapKey
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.domain.model.GoalId
import javax.inject.Inject

/**
 * Écran de détail d'un objectif. Chaque objectif fournit le sien depuis son paquet :
 *
 * ```
 * @Module
 * @InstallIn(SingletonComponent::class)
 * object WaterDetailModule {
 *     @Provides @IntoMap @GoalKey(GoalId.WATER)
 *     fun screen(): GoalDetailScreen = GoalDetailScreen { goal, navigator -> WaterScreen(navigator) }
 * }
 * ```
 */
fun interface GoalDetailScreen {
    @Composable
    fun Content(goal: GoalId, navigator: AppNavigator)
}

@MapKey
@Retention(AnnotationRetention.RUNTIME)
annotation class GoalKey(val value: GoalId)

/** Donne l'écran fourni par un objectif, ou l'écran provisoire s'il n'en fournit pas encore. */
class GoalDetailRegistry @Inject constructor(
    private val screens: Map<GoalId, @JvmSuppressWildcards GoalDetailScreen>,
) {
    fun screenFor(goal: GoalId): GoalDetailScreen = screens[goal] ?: DefaultGoalDetailScreen
}

@Module
@InstallIn(SingletonComponent::class)
interface GoalDetailModule {
    /** Déclare la table, pour que le graphe compile même quand aucun objectif n'y est inscrit. */
    @Multibinds
    fun screens(): Map<GoalId, GoalDetailScreen>
}
