package fr.saime.app.ui.settings.sources

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log

/**
 * Les écrans du téléphone où réparer une autorisation. Ceux de HyperOS ne sont pas documentés et peuvent disparaître à
 * une mise à jour : chacun a la fiche système de l'application en dernier recours.
 */
object PhoneScreens {
    private const val TAG = "SaimeSources"

    /** La liste des applications qui démarrent seules, avec un interrupteur pour Saime. */
    fun openAutostart(context: Context) = context.openFirst(
        Intent("miui.intent.action.OP_AUTO_START"),
    )

    /** La page de batterie de Saime, où choisir « Pas de restriction ». */
    @SuppressLint("BatteryLife") // Règle du Play Store ; Saime s'installe hors du Play Store.
    fun openBattery(context: Context) = context.openFirst(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, context.packageUri()),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    fun openExactAlarms(context: Context) = context.openFirst(
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri()),
    )

    /** Ouvre le premier de ces écrans qui existe et accepte d'être ouvert, sinon la fiche système de l'application. */
    private fun Context.openFirst(vararg screens: Intent) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri())
        (screens.toList() + fallback).firstOrNull { tryOpen(it) }
    }

    private fun Context.tryOpen(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Écran absent : ${intent.action}", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Écran réservé au système : ${intent.action}", e)
        false
    }

    private fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)
}
