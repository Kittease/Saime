package fr.saime.app.debug

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.Multibinds
import dagger.multibindings.StringKey
import fr.saime.app.time.ClockOverride
import fr.saime.domain.time.Clock

/** À part, pour qu'un test puisse la retirer. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DebugClockModule {
    @Binds
    @ClockOverride
    abstract fun clock(impl: DebugClock): Clock
}

/** Les actions de base. Les autres se déclarent dans le module de leur fonctionnalité : voir [DebugAction]. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DebugActionsModule {
    @Multibinds
    abstract fun dumpSections(): Map<String, DumpSection>

    @Binds
    @IntoMap
    @StringKey("RESET")
    abstract fun reset(impl: ResetAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("SEED")
    abstract fun seed(impl: SeedAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("SET_TIME")
    abstract fun setTime(impl: SetTimeAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("REFRESH")
    abstract fun refresh(impl: RefreshAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("FAKE")
    abstract fun fake(impl: FakeAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("DUMP")
    abstract fun dump(impl: DumpAction): DebugAction
}
