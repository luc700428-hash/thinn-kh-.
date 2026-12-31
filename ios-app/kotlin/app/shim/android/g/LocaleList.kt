@file:Suppress("ALL")
package android.os
class LocaleList(vararg l: java.util.Locale) : Parcelable { private val a = l.toList(); operator fun get(i: Int): java.util.Locale = a[i]; fun size() = a.size; val isEmpty get() = a.isEmpty(); fun toLanguageTags() = a.joinToString(",") { it.toLanguageTag() }; companion object { fun getDefault() = LocaleList(java.util.Locale.getDefault()); fun forLanguageTags(s: String) = LocaleList(*s.split(',').map { java.util.Locale.forLanguageTag(it) }.toTypedArray()) } }
