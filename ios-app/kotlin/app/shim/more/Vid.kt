@file:Suppress("ALL")
package io.atmos.weather.life
import android.content.Context
/** 8K has no counterpart on an iPhone (its cameras stop at 4K), so this one is never on offer; the choice in the camera's settings follows [find]. */
internal class HighResVideo(private val ctx: Context, private val onError: (String) -> Unit) { class Spec; val recording = false; fun close() {}; fun start(vararg a: Any?): Boolean = false; fun stop() {}; val aspect = 1f; fun open(view: android.view.TextureView, texture: android.graphics.SurfaceTexture, rotation: Int) {}; companion object { fun find(ctx: Context): Spec? = null } }
