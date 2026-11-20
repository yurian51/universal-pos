package space.altavox.universal_pos

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Base Application class annotated with @HiltAndroidApp for dependency injection
 * across the hybrid Flutter and Kotlin Android layers.
 */
@HiltAndroidApp
class UniversalPOSApplication : Application()
