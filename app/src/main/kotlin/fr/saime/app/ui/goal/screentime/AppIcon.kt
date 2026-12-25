package fr.saime.app.ui.goal.screentime

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.data.usage.InstalledApps
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Icônes des applications, chargées une à une quand elles arrivent à l'écran, puis gardées pour le défilement. */
@Singleton
class AppIcons @Inject constructor(
    @ApplicationContext private val context: Context,
    private val installedApps: InstalledApps,
) {
    private val loaded = LruCache<String, ImageBitmap>(MAX_ICONS)

    /** `null` si l'application n'est plus installée. */
    suspend fun load(packageName: String): ImageBitmap? {
        loaded.get(packageName)?.let { return it }
        val drawable = installedApps.icon(packageName) ?: return null
        val size = (Dimens.iconLarge.value * context.resources.displayMetrics.density).roundToInt()
        return withContext(Dispatchers.Default) { drawable.toBitmap(size, size).asImageBitmap() }
            .also { loaded.put(packageName, it) }
    }

    private companion object {
        const val MAX_ICONS = 100
    }
}

/** Décorative : le nom de l'application l'accompagne toujours. Un carré neutre en attendant, ou si elle n'existe plus. */
@Composable
internal fun AppIcon(packageName: String, load: suspend (String) -> ImageBitmap?, modifier: Modifier = Modifier) {
    val icon by produceState<ImageBitmap?>(null, packageName) { value = load(packageName) }
    Box(modifier.size(Dimens.iconLarge)) {
        when (val image = icon) {
            null -> Box(Modifier.fillMaxSize().background(SaimeTheme.colors.outline, MaterialTheme.shapes.small))
            else -> Image(image, contentDescription = null, Modifier.fillMaxSize())
        }
    }
}
