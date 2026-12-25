package fr.saime.domain.engine.day

import java.text.NumberFormat
import java.util.Locale

private const val ML_PER_LITRE = 1_000
private const val ML_PER_CL = 10

/** « 75 cL », « 1,25 L » : la seule écriture d'un volume, pour les écrans, les widgets et la notification permanente. */
fun volumeText(ml: Double): String {
    val format = NumberFormat.getNumberInstance(Locale.FRENCH)
    return if (ml < ML_PER_LITRE) {
        format.maximumFractionDigits = 0
        "${format.format(ml / ML_PER_CL)} cL"
    } else {
        format.maximumFractionDigits = 2
        "${format.format(ml / ML_PER_LITRE)} L"
    }
}
