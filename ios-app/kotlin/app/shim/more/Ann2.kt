@file:Suppress("ALL")
package androidx.annotation
annotation class RequiresApi(val value: Int = 1, val api: Int = 1); annotation class RequiresPermission(val value: String = "", val anyOf: Array<String> = [], val allOf: Array<String> = []); annotation class DrawableRes; annotation class RawRes; annotation class StringRes; annotation class WorkerThread; annotation class Keep
@Target(AnnotationTarget.FILE, AnnotationTarget.CLASS, AnnotationTarget.FUNCTION) annotation class OptIn(vararg val markerClass: kotlin.reflect.KClass<out Annotation>)
