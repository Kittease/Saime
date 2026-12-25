package fr.saime.app.screentime

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import fr.saime.app.notif.FirstUnlockSource
import fr.saime.domain.source.DayListener

@Module
@InstallIn(SingletonComponent::class)
abstract class WatchModule {
    @Binds
    @IntoSet
    abstract fun dayListener(impl: WatchStarter): DayListener

    @Binds
    abstract fun firstUnlockSource(impl: WatchMemory): FirstUnlockSource

    @Binds
    abstract fun screenMonitor(impl: AndroidScreenMonitor): ScreenMonitor
}
