package io.atmos.weather.transit

import java.time.LocalTime

/**
 * Train mode runs on the phone alone: the line, the previous and next station and the arrival
 * estimate come from GPS and the speed along the railway (RailMode). No timetable service and no
 * keys are used; a timetable lookup can be added back here later.
 */
object TrainService {
    data class Stop(val station: String, val arrive: LocalTime?, val depart: LocalTime?)
    data class Train(val number: String, val type: String, val from: String, val to: String, val stops: List<Stop>)

    fun norm(name: String) = name.replace('台', '臺').removeSuffix("站").trim()

    fun arrival(train: Train?, station: String): LocalTime? = train?.stops?.firstOrNull { norm(it.station) == norm(station) }?.let { it.arrive ?: it.depart }
}
