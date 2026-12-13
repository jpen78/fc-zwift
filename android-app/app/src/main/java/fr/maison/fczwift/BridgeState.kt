package fr.maison.fczwift

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** État partagé entre le service (qui fait le travail) et l'écran (qui l'affiche). */
object BridgeState {
    @Volatile var running = false
    @Volatile var hr: Int? = null
    @Volatile var lastHrAt = 0L          // SystemClock.elapsedRealtime() de la dernière mesure
    @Volatile var watchName: String? = null
    @Volatile var subscribers = 0         // nombre d'appareils (Zwift) abonnés à la FC
    @Volatile var advertising = false

    private val logs = ArrayDeque<String>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

    @Synchronized
    fun log(message: String) {
        logs.addFirst("${timeFormat.format(Date())}  $message")
        while (logs.size > 40) logs.removeLast()
    }

    @Synchronized
    fun logText(): String = logs.joinToString("\n")
}
