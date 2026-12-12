package io.atmos.weather.ui

import android.content.Context
import io.atmos.weather.core.AndroidApp

// Temp itself is shared with the iPhone app (:core). These keep the Android calls that pass a Context.

fun Temp.init(context: Context) { AndroidApp.init(context); init() }
fun Temp.choice(context: Context): String { AndroidApp.init(context); return choice() }
fun Temp.choose(context: Context, choice: String) { AndroidApp.init(context); choose(choice) }
fun Temp.set(context: Context, useFahrenheit: Boolean, remember: Boolean = true) { AndroidApp.init(context); set(useFahrenheit, remember) }
