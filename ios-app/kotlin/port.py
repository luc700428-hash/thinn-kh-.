#!/usr/bin/env python3
"""Takes the Android app's own sources and makes them ready for the iPhone: the same screens, the same logic.
Nothing is rewritten here but names a compiler for Apple cannot know. What Android itself provides comes from shim/."""
import re, shutil, sys
from pathlib import Path
HERE = Path(__file__).resolve().parent
AND = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE.parent.parent / 'android-project'
SRC = AND / 'app/src/main/java'; OUT = HERE / 'app/gen'
COMPAT = ['nativeCanvas', 'asImageBitmap', 'asAndroidBitmap', 'asAndroidPath', 'asComposePath', 'asComposeRenderEffect', 'asAndroidColorFilter', 'asComposeColorFilter', 'asComposeCanvas', 'toAndroidTileMode', 'asAndroidRenderEffect']
# What the source says about Android's own types that has no sense elsewhere.
FIX = {
 'io/atmos/weather/ui/AppTypography.kt': [('if(I18n.current==I18n.Lang.ZH_TW)text else remember(text,lang){I18n.t(text)}','remember(text,lang){I18n.t(text)}')],
 'io/atmos/weather/presentation/home/WeatherHomeScreen.kt': [('    // 即時通知: its hazard cards open','    LaunchedEffect(android.compat.Go.page) { android.compat.Go.page?.let { android.compat.Go.page = null; openWorkspaceDetail(it) } }\n    // 即時通知: its hazard cards open')],
 'io/atmos/weather/life/DisasterLogic.kt': [('t.isAfter(prev.second)', 't.isAfter(prev.second!!)')],
 'io/atmos/weather/earthquake/SeismicSettings.kt': [('val channel=nm.getNotificationChannel(id)\n', 'val channel=nm.getNotificationChannel(id)!!\n')],
 'com/kyant/backdrop/highlight/HighlightModifier.kt': [('                    runtimeShaderCache = runtimeShaderCache\n                )\n            }', '                    runtimeShaderCache = runtimeShaderCache\n                )?.skia()\n            }')],
 'com/kyant/backdrop/highlight/HighlightStyle.kt': [('import androidx.compose.ui.graphics.Shader\n', 'import android.graphics.Shader\n')],
 'io/atmos/weather/isle/IslePage.kt': [('android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap()', 'android.graphics.BitmapFactory.decodeStream(it)!! }.asImageBitmap()')],
}
SKIP = set((HERE / 'port_skip.txt').read_text().split()) if (HERE / 'port_skip.txt').exists() else set()
def port(text, rel):
    add = []
    text = re.sub(r'override fun <T:\s*ViewModel> create\(modelClass: Class<T>\): T \{\n[^\n]*isAssignableFrom[^\n]*\n', 'override fun <T: ViewModel> create(modelClass: kotlin.reflect.KClass<T>, extras: androidx.lifecycle.viewmodel.CreationExtras): T {\n', text)
    if 'requireView()' in text: text = re.sub(r'import androidx\.compose\.ui\.node\.requireView\n', 'import android.compat.requireView\n', text)
    text = text.replace('androidx.compose.ui.text.PlatformTextStyle(includeFontPadding=false)', 'android.compat.PlatformTextStyle(false)')
    text = text.replace('FontFamily(WidgetCustom.typeface', 'android.compat.FontFamily(WidgetCustom.typeface')
    for a, b in FIX.get(rel, []):
        if a not in text: raise SystemExit(f'{rel}: not found: {a}')
        text = text.replace(a, b)
    text = re.sub(r'override fun onReceive\((\w+:\s*Context),\s*(\w+:\s*)Intent\?\)', r'override fun onReceive(\1, \2Intent)', text)
    if '.asFrameworkPaint()' in text: text = text.replace('.asFrameworkPaint()', '.asAndroidPaint()'); add.append('import android.compat.asAndroidPaint')
    for n in COMPAT:
        text = text.replace(f'import androidx.compose.ui.graphics.{n}\n', '')
        if re.search(r'\b' + n + r'\b', text): add.append(f'import android.compat.{n}')
    m = re.search(r'^package .*$', text, re.M)
    if 'RuntimeShader' in text and 'ShaderBrush(' in text: text = text.replace('import androidx.compose.ui.graphics.ShaderBrush\n', '') ; add += ['android.compat.ShaderBrush'] if False else ['import android.compat.ShaderBrush', 'import androidx.compose.ui.graphics.ShaderBrush']
    if m and add: text = text[:m.end()] + '\n' + '\n'.join(add) + text[m.end():]
    return text
BUILD = '''package io.atmos.weather
/** What Android's build writes in: here it comes with the app's own information file, so that no key is ever part of the source. */
object BuildConfig { private fun i(k: String) = android.compat.Host.info(k)
    val VERSION_NAME: String by lazy { i("CFBundleShortVersionString") }; val VERSION_CODE: Int by lazy { i("CFBundleVersion").toIntOrNull() ?: 0 }; const val APPLICATION_ID = "io.atmos.weather"; const val DEBUG = false; const val THINN_PLAY_STORE = true; const val THINN_OTA_CHANNEL = ""
    val THINN_BUILD_SHA: String by lazy { i("ThinnBuildSha") }; val THINN_CWA_API_KEY: String by lazy { i("ThinnCwaKey") }; val THINN_FIREBASE_APP_ID = ""; val THINN_FIREBASE_API_KEY = ""; val THINN_FIREBASE_SENDER_ID = ""; val THINN_FIREBASE_PROJECT_ID = ""; val THINN_PUSH_FUNCTIONS_REGION = "" }
'''
# What the shared part (core/) says itself: names of the other system in a text become this one's, after it has been translated.
FIT = """    fun t(s: String): String = fit(plain(s), s)
    private fun fit(o: String, s: String): String { if ("Google" !in o && "Android" !in o && "Play" !in o) return o; var r = o; for (n in stores) r = r.replace(n, "App Store"); r = r.replace("Android 16", "iOS").replace("Android", "iOS"); return if ("Google 帳戶" in s) r.replace("Google", "Apple") else r }
    private val stores = listOf("Google Play Store", "Google Play-Store", "Google Play ストア", "Google Play 스토어", "Google Play 商店", "Google Play", "Play Store", "Play-Store", "Play ストア", "Play 스토어", "Play 商店")
    private fun plain(s: String): String {
"""
def core():
    src = AND / 'core/src/commonMain/kotlin'; out = HERE / 'app/gen_core'; want = {}
    for f in src.rglob('*.kt'):
        t = f.read_text(encoding='utf-8'); rel = str(f.relative_to(src))
        if rel.endswith('ui/I18n.kt'):
            if '    fun t(s: String): String {\n' not in t: raise SystemExit('I18n.t not found')
            t = t.replace('    fun t(s: String): String {\n', FIT, 1)
        want[rel] = t
    for old in list(out.rglob('*.kt')):
        if str(old.relative_to(out)) not in want: old.unlink()
    for rel, t in want.items():
        o = out / rel
        if not o.exists() or o.read_text(encoding='utf-8') != t: o.parent.mkdir(parents=True, exist_ok=True); o.write_text(t, encoding='utf-8')
def main():
    import port_gen
    core(); files = {}
    for f in SRC.rglob('*.kt'):
        rel = str(f.relative_to(SRC))
        if rel in SKIP or any(rel.startswith(s) for s in SKIP if s.endswith('/')): continue
        files[rel] = port(f.read_text(encoding='utf-8'), rel)
    used = set(re.findall(r'\bR\.(\w+)\.(\w+)', '\n'.join(files.values()))); r, index = port_gen.resources(AND / 'app/src/main/res', used)
    files['io/atmos/weather/R.kt'] = r; files['io/atmos/weather/BuildConfig.kt'] = BUILD
    (HERE / 'res_index.txt').write_text(index, encoding='utf-8'); reg, kinds = port_gen.registry({k: v for k, v in files.items() if not k.endswith('R.kt')}); files['android/compat/Registry.kt'] = reg
    rem = 'io/atmos/weather/data/remote/'; apis = [files[rem + n + '.kt'] for n in ('OpenMeteoApi', 'OpenMeteoAirQualityApi', 'GeoSearchApi')]
    files[rem + 'ApiByHand.kt'] = (HERE / 'app/shim/Api.txt').read_text(encoding='utf-8').replace('//API//', port_gen.api(apis, apis))
    k = 'io/atmos/weather/AppContainer.kt'; files[k] = re.sub(r'import retrofit2.*\n', '', files[k]); files[k] = re.sub(r'    private fun retrofit\(.*?build\(\)\n', '', files[k], flags=re.S); files[k] = re.sub(r'retrofit\("([^"]+)"\)\.create\((\w+)::class\.java\)', r'io.atmos.weather.data.remote.\2ByHand(http, "\1")', files[k])
    print({a: len(b) for a, b in kinds.items()}, 'resources', index.count('\n'))
    # Written only where it differs, so that a compiler works on what changed.
    for old in OUT.rglob('*.kt'):
        if str(old.relative_to(OUT)) not in files: old.unlink()
    n = 0
    for rel, t in files.items():
        o = OUT / rel
        if not o.exists() or o.read_text(encoding='utf-8') != t: o.parent.mkdir(parents=True, exist_ok=True); o.write_text(t, encoding='utf-8'); n += 1
    print('ported', len(files), 'changed', n)
main()
