@file:Suppress("ALL")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
package android.compat
import android.net.Uri
import android.webkit.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.*
import platform.CoreGraphics.CGRectMake
import platform.Foundation.*
import platform.WebKit.*
import platform.darwin.NSObject
@Composable internal fun WebPage(v: WebView, m: Modifier) { val nav = remember(v) { object : NSObject(), WKNavigationDelegateProtocol {
        override fun webView(webView: WKWebView, decidePolicyForNavigationAction: WKNavigationAction, decisionHandler: (WKNavigationActionPolicy) -> Unit) { val u = decidePolicyForNavigationAction.request.URL?.absoluteString; val stop = u != null && decidePolicyForNavigationAction.targetFrame?.mainFrame != false && v.webViewClient.shouldOverrideUrlLoading(v, WebResourceRequest(Uri.parse(u), true)); decisionHandler(if (stop) WKNavigationActionPolicy.WKNavigationActionPolicyCancel else WKNavigationActionPolicy.WKNavigationActionPolicyAllow) }
        @ObjCSignatureOverride override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) { v.webChromeClient?.onProgressChanged(v, 100); v.webViewClient.onPageFinished(v, webView.URL?.absoluteString) }; @ObjCSignatureOverride override fun webView(webView: WKWebView, didStartProvisionalNavigation: WKNavigation?) { v.webChromeClient?.onProgressChanged(v, 20); v.webViewClient.onPageStarted(v, webView.URL?.absoluteString, null) }
        @ObjCSignatureOverride override fun webView(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: NSError) { if (withError.code != -999L) v.webViewClient.onReceivedError(v, WebResourceRequest(Uri.parse(v.url ?: ""), true), WebResourceError()) } } }
    UIKitView(factory = { val w = WKWebView(CGRectMake(0.0, 0.0, 100.0, 100.0), WKWebViewConfiguration()); w.navigationDelegate = nav; v.real = object : WebView.Hands { override fun load(u: String) { NSURL.URLWithString(u)?.let { w.loadRequest(NSURLRequest.requestWithURL(it)) } }; override fun back() { w.goBack() }; override fun reload() { w.reload() }; override fun stop() = w.stopLoading(); override val canBack get() = w.canGoBack }; v.url?.let { v.real!!.load(it) }; w }, modifier = m, onRelease = { v.real = null }) }
