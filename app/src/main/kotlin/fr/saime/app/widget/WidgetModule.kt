package fr.saime.app.widget

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import fr.saime.app.widget.today.TodayWidget
import fr.saime.app.widget.water.WaterWidget
import fr.saime.domain.source.DayListener

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetModule {
    @Binds
    @IntoSet
    abstract fun dayListener(impl: WidgetRefresher): DayListener

    @Binds
    @IntoSet
    abstract fun water(impl: WaterWidget): SaimeWidget

    @Binds
    @IntoSet
    abstract fun today(impl: TodayWidget): SaimeWidget
}
