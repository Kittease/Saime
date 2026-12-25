package fr.saime.app.notif

import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import fr.saime.domain.source.DayListener

@Module
@InstallIn(SingletonComponent::class)
abstract class NotifModule {
    @Binds
    @IntoSet
    abstract fun dayListener(impl: NotificationCenter): DayListener

    @BindsOptionalOf
    abstract fun firstUnlockSource(): FirstUnlockSource
}
