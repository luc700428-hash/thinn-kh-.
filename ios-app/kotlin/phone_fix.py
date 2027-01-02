"""What an iPhone has no use for, or does in another way: settings that only exist on Android go, others say what holds here.
Each entry: the Android source's own text, and what stands there instead. The wording itself is in texts.tsv."""
P = 'io/atmos/weather/'
GAP = '                            HorizontalDivider(modifier=Modifier.padding(vertical=12.dp),color=divider)\n'
PHONE = {
 # No overlay windows, no full-screen notices, no battery exemption, no exact-alarm switch, no pass through Focus to be asked for.
 P+'permission/OnboardingPermissions.kt': [
  ('    fun applicable(item: Item, sdk: Int = Build.VERSION.SDK_INT): Boolean = when (item) {\n', '    fun applicable(item: Item, sdk: Int = Build.VERSION.SDK_INT): Boolean = when (item) {\n        Item.BATTERY, Item.FULL_SCREEN, Item.OVERLAY, Item.EXACT_ALARM, Item.DND -> false\n'),
  ('BACKGROUND_LOCATION("位置：一律允許", "App 關閉時，地震速報也能用你現在的位置", false)', 'BACKGROUND_LOCATION("位置：一律允許", "App 在背景時，也會繼續接收地震速報", true)')],
 P+'earthquake/SeismicDeliveryReadiness.kt': [
  ('    val ctx=LocalContext.current;val owner=LocalLifecycleOwner.current;val p=MaterialTheme.colorScheme\n    var revision by', '    if(android.compat.Isle.phone){PhoneReadiness();return}\n    val ctx=LocalContext.current;val owner=LocalLifecycleOwner.current;val p=MaterialTheme.colorScheme\n    var revision by'),
  ('    fun missing(ctx:Context):List<String> {\n', '    fun missing(ctx:Context):List<String> {\n        if(android.compat.Isle.phone)return phoneMissing(ctx)\n')],
 P+'earthquake/SeismicCriticalTest.kt': [('in 0..65_000L&&SeismicCriticalMode.enabled(ctx)&&', 'in 0..65_000L&&')],
 P+'earthquake/SeismicSettings.kt': [
  (GAP+'                            SettingsSwitch("鎖定畫面時全螢幕顯示", "達門檻時喚醒螢幕，需系統授權",fullscreen) {\n                                fullscreen=it;pref.edit().putBoolean("allow_seismic_full_screen",it).apply()\n                            }\n', ''),
  ('                        SettingsPanel("雲端推播（備援）") { io.atmos.weather.push.SeismicPushPanel() }\n', '')],
 P+'permission/QuakeSetup.kt': [
  ('                    QuakeLine()\n                    QuakeSwitch(Icons.Rounded.CloudQueue, IOSColors.cyan, "雲端推播（備援）",\n', '                    if (!android.compat.Isle.phone) QuakeSwitch(Icons.Rounded.CloudQueue, IOSColors.cyan, "雲端推播（備援）",\n'),
  ('                    QuakeSwitch(Icons.Rounded.PhonelinkRing, IOSColors.red, "鎖定畫面時全螢幕顯示", "達到門檻時點亮螢幕", fullScreen) {\n                        fullScreen = it; pref.edit().putBoolean("allow_seismic_full_screen", it).apply()\n                    }\n                    QuakeLine()\n', '')],
 # The phone's own Focus lets apps through in its settings, not here.
 P+'alerts/LiveNoticeSettings.kt': [('    if (!may) { Hair(); WheelRow("手機開勿擾時也要響"', '    if (!may && !android.compat.Isle.phone) { Hair(); WheelRow("手機開勿擾時也要響"')],
 # One voice for everything that is read aloud, chosen where it is heard.
 P+'alarm/SamsungTtsSelector.kt': [('        val lang=runCatching { tts.setLanguage(Locale.TAIWAN) }', '        if(android.compat.Isle.phone)return if(io.atmos.weather.voice.V25TaiwanVoice.configure(tts))tts.voice?.name ?: "zh-TW" else null\n        val lang=runCatching { tts.setLanguage(Locale.TAIWAN) }')],
 P+'alarm/R10AlarmDesign.kt': [
  ('    if(ttsOptions) Dialog(onDismissRequest={ttsOptions=false}) {\n', '    if(ttsOptions&&android.compat.Isle.phone) io.atmos.weather.voice.VoicePickerSheet {ttsOptions=false}\n    else if(ttsOptions) Dialog(onDismissRequest={ttsOptions=false}) {\n'),
  ('                GlassSetting("播報聲線／引擎",detail=ttsLabel,', '                GlassSetting(if(android.compat.Isle.phone)"播報聲音" else "播報聲線／引擎",detail=if(android.compat.Isle.phone)"" else ttsLabel,'),
  ('                Text("上次語音狀態："+', '                if(!android.compat.Isle.phone)Text("上次語音狀態："+')],
 P+'voice/VoicePicker.kt': [('        val rows = listOf<Voice?>(null) + voices.take(12)\n', '        if (android.compat.Isle.phone) SiriCard()\n        val rows = listOf<Voice?>(null) + voices.take(12)\n')],
 # The Dynamic Island: what it is for, and no switch for what never goes there.
 P+'ui/IOSDeviceSurfacesSettings.kt': [
  ('    else->"進行中的事件會出現在狀態列膠囊與鎖定畫面。"},', '    else->"有事發生才出現，結束就自動收起：地震速報、快下雨、駕車模式與鬧鐘。地震監測在背景進行，不會佔用動態島。"},'),
  ('filter{it.live||(xiaomi&&it.island)}', 'filter{it.live&&it!=SurfacePreferences.Group.MONITOR&&it!=SurfacePreferences.Group.UPDATE}'),
  ('  SettingsFootnote("關閉的事件仍會照常通知。")\n', '  SettingsFootnote("關閉的事件仍會照常通知。App 在背景時，iPhone 不允許新的即時動態，會先用通知提醒你。")\n')],
 P+'notifications/IslandSupport.kt': [('        return when {\n            m.contains("xiaomi")', '        return when {\n            m.contains("apple") -> Surface("Apple", if (android.compat.Isle.here) "動態島" else "鎖定畫面即時動態", "", true)\n            m.contains("xiaomi")')],
 # Nothing updates itself here: a new version is put over the old one.
 P+'update/UpdateCenterPage.kt': [
  ('        UpdateHero(state, installed, offered, sizeBytes, outsideStore, onCheck, onDownload, onInstall, onOpenStore)\n', '        val phone = android.compat.Isle.phone\n        UpdateHero(if (phone) NextOtaState.Idle else state, installed, offered, sizeBytes, outsideStore, onCheck, onDownload, onInstall, onOpenStore)\n'),
  ('        IOSV25SettingsGroup {\n            IconToggleRow(Icons.Rounded.Autorenew,', '        if (!phone) IOSV25SettingsGroup {\n            IconToggleRow(Icons.Rounded.Autorenew,'),
  ('            if (outsideStore) "這份 thinn-khì 不是', '            if (phone) "把新的版本用同樣的方式安裝在上面就好，不用先刪除，資料與遊戲進度都會保留。"\n            else if (outsideStore) "這份 thinn-khì 不是'),
  ('                else -> Triple("檢查更新", onCheck, false)\n', '                else -> if (android.compat.Isle.phone) Triple(null, null, false) else Triple("檢查更新", onCheck, false)\n')],
 # An upright phone: the cut stands below the little map and its words, and a little smaller, so that no name is hidden.
 P+'isle/Island.kt': [('.56f) * (if (w > h * 1.05f) 1.22f else 1f)', '.56f) * (if (w > h * 1.05f) 1.22f else if (android.compat.Isle.phone) 1.13f else 1f)')],
 P+'isle/IslePage.kt': [('(if (own) 58f else 100f) * density.density', '(if (own) 58f else if (android.compat.Isle.phone) 152f else 100f) * density.density')],
 # The record of stoppages: also the short ones one feels, with where the main thread stood and what the system itself did.
 P+'MainThreadWatch.kt': [
  ('STALL_MS = 700L', 'STALL_MS = 250L'),
  ('        started = true\n', '        started = true\n        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { p -> if (p.getString("stalls_of", "") != BuildConfig.VERSION_NAME) p.edit().remove(KEY).remove(FROZEN).putString("stalls_of", BuildConfig.VERSION_NAME).apply() }\n'),
  ('                try { Thread.sleep(200) } catch (_: InterruptedException) { return@Thread }\n                val now = SystemClock.uptimeMillis()\n',
   '                val before = SystemClock.uptimeMillis(); try { Thread.sleep(if (android.compat.Host.watched) 50 else 500) } catch (_: InterruptedException) { return@Thread }\n                val now = SystemClock.uptimeMillis(); android.compat.Health.look()\n'
   '                // Away, or the whole app was asleep: that is no stoppage.\n                if (!android.compat.Host.watched || now - before > 2_000L) { asked = now; answeredAt = now; stallStack = null; continue }\n'),
  ('"${java.time.Instant.now()} · ${durationMs} ms\\n$frames"', '"${java.time.Instant.now()} · ${durationMs} ms · ${android.compat.Health.place()}\\n$frames"'),
  ('.take(5)\n', '.take(12)\n'), ('return label() + "\\n\\n$raw"', 'return label() + "\\n" + android.compat.Health.told() + "\\n\\n$raw"'),
  (' · Android ${', ' · ${if (android.compat.Isle.phone) "iOS" else "Android"} ${'),
  ('?.count { it.isNotBlank() } ?: 0)', '?.count { it.isNotBlank() && durationOf(it) >= 700L } ?: 0)')],
 P+'presentation/home/SettingsDiagnosticsPage.kt': [('            HealthStatus("版本更新自動檢查",', '            if(!android.compat.Isle.phone)HealthStatus("版本更新自動檢查",')],
}
