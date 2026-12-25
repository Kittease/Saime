package fr.saime.app.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/**
 * Galerie du système de design, dans le thème du système, ou dans celui demandé par `--ez dark` :
 *
 * ```
 * adb shell am start -S -n fr.saime.app/.debug.GalleryActivity --es page Boutons --ez dark false
 * ```
 */
@AndroidEntryPoint
class GalleryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val requested = intent.getStringExtra(EXTRA_PAGE)
        val initialPage = galleryPages.indexOfFirst { it.title.equals(requested, ignoreCase = true) }
        setContent {
            SaimeTheme(darkTheme = intent.getBooleanExtra(EXTRA_DARK, isSystemInDarkTheme())) {
                Gallery(initialPage.coerceAtLeast(0))
            }
        }
    }

    companion object {
        /** Titre d'une page de [galleryPages] ; la première par défaut. */
        const val EXTRA_PAGE = "page"
        const val EXTRA_DARK = "dark"
    }
}

@Composable
private fun Gallery(initialPage: Int) {
    var selected by rememberSaveable { mutableIntStateOf(initialPage) }
    Column(
        Modifier
            .fillMaxSize()
            .background(SaimeTheme.colors.background)
            .safeDrawingPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            galleryPages.forEachIndexed { index, page ->
                SaimeChip(page.title, selected = index == selected, onClick = { selected = index })
            }
        }
        val page = galleryPages[selected]
        key(selected) {
            if (page.fullScreen) {
                page.content()
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                ) {
                    page.content()
                }
            }
        }
    }
}
