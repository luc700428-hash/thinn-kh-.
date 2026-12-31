@file:Suppress("ALL")
package androidx.webkit
class WebViewFeature { companion object { const val ALGORITHMIC_DARKENING = "a"; fun isFeatureSupported(s: String) = false } }; class WebSettingsCompat { companion object { fun setAlgorithmicDarkeningAllowed(s: android.webkit.WebSettings, b: Boolean) {} } }
