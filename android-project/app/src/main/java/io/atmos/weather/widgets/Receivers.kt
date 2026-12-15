package io.atmos.weather.widgets
import androidx.glance.appwidget.GlanceAppWidget

/**
 * r20: only the Q-version (buddy) widgets remain. The 25 colour variants, the analog clock and
 * the plain safety widget were removed; three new buddy widgets take their place.
 */
class BuddyForecastWidget : CardWidget(CardKind.FORECAST)
class BuddyForecastWidgetReceiver : SyncedWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = BuddyForecastWidget() }
class BuddyOutingWidget : CardWidget(CardKind.OUTING)
class BuddyOutingWidgetReceiver : SyncedWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = BuddyOutingWidget() }
