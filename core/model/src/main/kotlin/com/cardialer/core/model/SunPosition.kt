package com.cardialer.core.model

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Altezza del sole sull'orizzonte (formule approssimate dell'almanacco, errore < 1°). */
object SunPosition {
    /** Sole sotto questa altezza: è buio abbastanza per il tema scuro (poco dopo il tramonto). */
    const val NIGHT_BELOW_DEGREES = -2.0

    fun elevationDegrees(latitude: Double, longitude: Double, epochMillis: Long): Double {
        val n = epochMillis / 86_400_000.0 + 2440587.5 - 2451545.0
        val meanLongitude = (280.460 + 0.9856474 * n).mod(360.0)
        val anomaly = Math.toRadians((357.528 + 0.9856003 * n).mod(360.0))
        val eclipticLongitude = Math.toRadians(meanLongitude + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly))
        val obliquity = Math.toRadians(23.439 - 0.0000004 * n)
        val rightAscension = atan2(cos(obliquity) * sin(eclipticLongitude), cos(eclipticLongitude))
        val declination = asin(sin(obliquity) * sin(eclipticLongitude))
        val siderealHours = (18.697374558 + 24.06570982441908 * n).mod(24.0)
        val hourAngle = Math.toRadians(siderealHours * 15 + longitude) - rightAscension
        val lat = Math.toRadians(latitude)
        return Math.toDegrees(asin(sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hourAngle)))
    }

    fun isNight(latitude: Double, longitude: Double, epochMillis: Long): Boolean =
        elevationDegrees(latitude, longitude, epochMillis) < NIGHT_BELOW_DEGREES
}
