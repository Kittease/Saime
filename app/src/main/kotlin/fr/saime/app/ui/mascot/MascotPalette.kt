package fr.saime.app.ui.mascot

import androidx.compose.ui.graphics.Color

/**
 * Couleurs de la mascotte, les mêmes dans les deux thèmes : un personnage garde ses couleurs, et une
 * notification ou un widget ne dit pas toujours sur quel fond il s'affiche. Chaque forme a un remplissage qui
 * ressort sur fond sombre et un contour qui ressort sur fond clair.
 */
internal object MascotPalette {
    val seed = Color(0xFFDDA268)
    val seedLight = Color(0xFFEDBF8C)
    val seedOutline = Color(0xFF8A5530)

    val soil = Color(0xFFA66F48)
    val soilOutline = Color(0xFF6F452A)

    /** La feuille en cœur, plus claire que le reste du feuillage pour s'en détacher. */
    val heart = Color(0xFF7ED796)
    val heartLight = Color(0xFFB4EDC1)
    val leaf = Color(0xFF4CAF6A)
    val leafLight = Color(0xFF6CC687)
    val leafOutline = Color(0xFF24703F)

    val wiltedHeart = Color(0xFFD6C768)
    val wiltedHeartLight = Color(0xFFE8DD96)
    val wiltedLeaf = Color(0xFFAFA24E)
    val wiltedLeafLight = Color(0xFFC4B866)
    val wiltedOutline = Color(0xFF756A2B)

    val ink = Color(0xFF33201A)
    val shine = Color(0xFFFFFFFF)
    val blush = Color(0xFFFF6B5E)
    val flower = Color(0xFFFF8F9C)
    val flowerOutline = Color(0xFFC94F60)
    val sun = Color(0xFFFFC53D)
    val sunOutline = Color(0xFFB97A00)
    val tear = Color(0xFF6CC5F8)
    val tearOutline = Color(0xFF2B7FB5)
    val sleep = Color(0xFF7B6CF6)
}
