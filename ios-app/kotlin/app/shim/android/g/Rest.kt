@file:Suppress("ALL")
package android.hardware.display
class DisplayManager { interface DisplayListener { fun onDisplayAdded(i: Int); fun onDisplayRemoved(i: Int); fun onDisplayChanged(i: Int) }; fun registerDisplayListener(l: DisplayListener, h: android.os.Handler?) {}; fun unregisterDisplayListener(l: DisplayListener) {}; val displays: Array<android.view.Display> get() = arrayOf(android.view.Display.main); fun getDisplay(i: Int): android.view.Display = android.view.Display.main; fun getDisplays(s: String?) = displays; companion object { const val DISPLAY_CATEGORY_PRESENTATION = "p" } }
