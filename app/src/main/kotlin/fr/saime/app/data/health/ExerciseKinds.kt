package fr.saime.app.data.health

import androidx.annotation.StringRes
import androidx.health.connect.client.records.ExerciseSessionRecord
import fr.saime.app.R
import fr.saime.domain.model.SportStepType

/** Ce que Saime retient d'un type d'exercice de Health Connect. */
internal data class ExerciseKind(
    /** `CARDIO` ou `STRENGTH`. */
    val type: SportStepType,
    /** Nom de l'activité, `null` si Health Connect ne le précise pas. */
    @param:StringRes val label: Int?,
)

/** `null` si ce n'est pas du sport : la respiration guidée. */
internal fun exerciseKind(exerciseType: Int): ExerciseKind? = when (exerciseType) {
    ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING -> null
    in STRENGTH_LABELS -> ExerciseKind(SportStepType.STRENGTH, STRENGTH_LABELS[exerciseType])
    in CARDIO_LABELS -> ExerciseKind(SportStepType.CARDIO, CARDIO_LABELS[exerciseType])
    // « Autre » : Mi Fitness y range surtout des exercices de salle (haltères, barre, abdominaux, fonctionnel).
    else -> ExerciseKind(SportStepType.STRENGTH, label = null)
}

private val STRENGTH_LABELS: Map<Int, Int> = mapOf(
    ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS to R.string.exercise_calisthenics,
    ExerciseSessionRecord.EXERCISE_TYPE_GYMNASTICS to R.string.exercise_gymnastics,
    ExerciseSessionRecord.EXERCISE_TYPE_PILATES to R.string.exercise_pilates,
    ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING to R.string.exercise_rock_climbing,
    ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING to R.string.exercise_strength_training,
    ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING to R.string.exercise_stretching,
    ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING to R.string.exercise_weightlifting,
    ExerciseSessionRecord.EXERCISE_TYPE_YOGA to R.string.exercise_yoga,
)

private val CARDIO_LABELS: Map<Int, Int> = mapOf(
    ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON to R.string.exercise_badminton,
    ExerciseSessionRecord.EXERCISE_TYPE_BASEBALL to R.string.exercise_baseball,
    ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL to R.string.exercise_basketball,
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING to R.string.exercise_biking,
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY to R.string.exercise_biking_stationary,
    ExerciseSessionRecord.EXERCISE_TYPE_BOOT_CAMP to R.string.exercise_boot_camp,
    ExerciseSessionRecord.EXERCISE_TYPE_BOXING to R.string.exercise_boxing,
    ExerciseSessionRecord.EXERCISE_TYPE_CRICKET to R.string.exercise_cricket,
    ExerciseSessionRecord.EXERCISE_TYPE_DANCING to R.string.exercise_dancing,
    ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL to R.string.exercise_elliptical,
    ExerciseSessionRecord.EXERCISE_TYPE_EXERCISE_CLASS to R.string.exercise_exercise_class,
    ExerciseSessionRecord.EXERCISE_TYPE_FENCING to R.string.exercise_fencing,
    ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_AMERICAN to R.string.exercise_football_american,
    ExerciseSessionRecord.EXERCISE_TYPE_FOOTBALL_AUSTRALIAN to R.string.exercise_football_australian,
    ExerciseSessionRecord.EXERCISE_TYPE_FRISBEE_DISC to R.string.exercise_frisbee_disc,
    ExerciseSessionRecord.EXERCISE_TYPE_GOLF to R.string.exercise_golf,
    ExerciseSessionRecord.EXERCISE_TYPE_HANDBALL to R.string.exercise_handball,
    ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to R.string.exercise_high_intensity_interval_training,
    ExerciseSessionRecord.EXERCISE_TYPE_HIKING to R.string.exercise_hiking,
    ExerciseSessionRecord.EXERCISE_TYPE_ICE_HOCKEY to R.string.exercise_ice_hockey,
    ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING to R.string.exercise_ice_skating,
    ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS to R.string.exercise_martial_arts,
    ExerciseSessionRecord.EXERCISE_TYPE_PADDLING to R.string.exercise_paddling,
    ExerciseSessionRecord.EXERCISE_TYPE_PARAGLIDING to R.string.exercise_paragliding,
    ExerciseSessionRecord.EXERCISE_TYPE_RACQUETBALL to R.string.exercise_racquetball,
    ExerciseSessionRecord.EXERCISE_TYPE_ROLLER_HOCKEY to R.string.exercise_roller_hockey,
    ExerciseSessionRecord.EXERCISE_TYPE_ROWING to R.string.exercise_rowing,
    ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE to R.string.exercise_rowing_machine,
    ExerciseSessionRecord.EXERCISE_TYPE_RUGBY to R.string.exercise_rugby,
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING to R.string.exercise_running,
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL to R.string.exercise_running_treadmill,
    ExerciseSessionRecord.EXERCISE_TYPE_SAILING to R.string.exercise_sailing,
    ExerciseSessionRecord.EXERCISE_TYPE_SCUBA_DIVING to R.string.exercise_scuba_diving,
    ExerciseSessionRecord.EXERCISE_TYPE_SKATING to R.string.exercise_skating,
    ExerciseSessionRecord.EXERCISE_TYPE_SKIING to R.string.exercise_skiing,
    ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING to R.string.exercise_snowboarding,
    ExerciseSessionRecord.EXERCISE_TYPE_SNOWSHOEING to R.string.exercise_snowshoeing,
    ExerciseSessionRecord.EXERCISE_TYPE_SOCCER to R.string.exercise_soccer,
    ExerciseSessionRecord.EXERCISE_TYPE_SOFTBALL to R.string.exercise_softball,
    ExerciseSessionRecord.EXERCISE_TYPE_SQUASH to R.string.exercise_squash,
    ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING to R.string.exercise_stair_climbing,
    ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE to R.string.exercise_stair_climbing_machine,
    ExerciseSessionRecord.EXERCISE_TYPE_SURFING to R.string.exercise_surfing,
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER to R.string.exercise_swimming_open_water,
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL to R.string.exercise_swimming_pool,
    ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS to R.string.exercise_table_tennis,
    ExerciseSessionRecord.EXERCISE_TYPE_TENNIS to R.string.exercise_tennis,
    ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL to R.string.exercise_volleyball,
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING to R.string.exercise_walking,
    ExerciseSessionRecord.EXERCISE_TYPE_WATER_POLO to R.string.exercise_water_polo,
    ExerciseSessionRecord.EXERCISE_TYPE_WHEELCHAIR to R.string.exercise_wheelchair,
)
