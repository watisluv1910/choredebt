package tk.vhhg.choredebt.log

import io.github.oshai.kotlinlogging.KMarkerFactory
import io.github.oshai.kotlinlogging.Marker

/**
 * Feature markers for every log event. kotlin-logging maps these onto SLF4J
 * so Logback can print `%marker`.
 */
object AppMarkers {
    val AUTH: Marker = KMarkerFactory.getMarker("AUTH")
    val DEBT: Marker = KMarkerFactory.getMarker("DEBT")
    val HISTORY: Marker = KMarkerFactory.getMarker("HISTORY")
    val PERSONAL: Marker = KMarkerFactory.getMarker("PERSONAL")
    val CHORE: Marker = KMarkerFactory.getMarker("CHORE")
    val SETTINGS: Marker = KMarkerFactory.getMarker("SETTINGS")
    val TELEGRAM: Marker = KMarkerFactory.getMarker("TELEGRAM")
    val JOB: Marker = KMarkerFactory.getMarker("JOB")
    val LIVE: Marker = KMarkerFactory.getMarker("LIVE")
    val PUSH: Marker = KMarkerFactory.getMarker("PUSH")
}
