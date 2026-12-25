import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Le Kotlin Android est intégré à AGP 9 : ne pas appliquer org.jetbrains.kotlin.android.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

/**
 * Charge l'agent de MockK au lancement de la JVM de test. Sinon MockK l'attache en cours de route en lançant un second
 * processus Java, ce qui échoue par moments (« Could not self-attach to current VM ») et fait tomber tous les tests qui
 * s'en servent. L'agent vient du classpath des tests : sa version suit celle de MockK.
 */
class MockKAgent(@get:Classpath val testClasspath: FileCollection) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> =
        listOf("-javaagent:${testClasspath.first { it.name.startsWith("byte-buddy-agent-") }.path}")
}

android {
    namespace = "fr.saime.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "fr.saime.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        // La version vient du tag pour une release du CI (propriété Gradle saimeVersionName), sinon de la valeur ci-dessous,
        // à monter à chaque release. Le code de version en découle (0.3.0 → 300) : Android refuse d'installer un code plus
        // petit que celui en place, donc une release plus récente remplace toujours une plus ancienne.
        val saimeVersion = providers.gradleProperty("saimeVersionName").getOrElse("0.3.0")
        val (major, minor, patch) = saimeVersion.split(".").map { it.toInt() }
        versionName = saimeVersion
        versionCode = major * 10_000 + minor * 100 + patch
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
        targetCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // Seules les erreurs font échouer lintDebug ; les avertissements restent dans le rapport.
        abortOnError = true
        warningsAsErrors = false
    }

    testOptions {
        unitTests {
            // Nécessaire à Robolectric (ressources et manifeste dans les tests unitaires).
            isIncludeAndroidResources = true
            all { it.jvmArgumentProviders += MockKAgent(it.classpath) }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(libs.versions.jvmTarget.get())
    }
}

// Schéma exporté et versionné : il servira de point de départ aux migrations.
room {
    schemaDirectory("$projectDir/schemas")
}

// Toutes les bibliothèques prévues sont branchées dès l'amorçage : les tickets suivants n'ont pas à
// modifier ce fichier partagé.
dependencies {
    implementation(project(":domain"))

    // Kotlin
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Socle AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.service)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore.preferences)

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // Glance
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Health Connect
    implementation(libs.androidx.health.connect.client)

    // Tests unitaires (JVM, Robolectric)
    testImplementation(testFixtures(project(":domain")))
    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    kspTest(libs.kotlin.metadata.jvm)
}
