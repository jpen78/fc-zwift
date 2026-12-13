package fr.maison.fczwift

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import com.garmin.android.connectiq.ConnectIQ
import com.garmin.android.connectiq.IQApp
import com.garmin.android.connectiq.IQDevice

/**
 * Service qui tourne pendant la séance :
 *  1. reçoit la FC envoyée par l'appli montre via Garmin Connect (SDK Connect IQ) ;
 *  2. la renvoie en Bluetooth comme une ceinture cardio (BleHeartRateServer).
 */
class BridgeService : Service() {

    companion object {
        /** Doit être identique à l'id du manifest.xml de l'appli montre. */
        const val WATCH_APP_ID = "7c3b72e36d5c4bb6a1a316eb1eb6ac37"
        const val ACTION_STOP = "fr.maison.fczwift.STOP"
        private const val CHANNEL_ID = "fc_zwift"
        private const val NOTIF_ID = 1
        private const val HR_STALE_MS = 5_000L   // au-delà, la FC est considérée périmée
    }

    private lateinit var ble: BleHeartRateServer
    private var connectIQ: ConnectIQ? = null
    private val watchApp = IQApp(WATCH_APP_ID)
    private val registeredDevices = mutableSetOf<Long>()
    private val handler = Handler(Looper.getMainLooper())
    private var tick = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(
            NOTIF_ID,
            buildNotification("Démarrage…"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )
        BridgeState.running = true
        BridgeState.hr = null
        BridgeState.log("Pont démarré")

        ble = BleHeartRateServer(this)
        ble.start()
        initConnectIQ()
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        ble.stop()
        try {
            connectIQ?.unregisterAllForEvents()
            connectIQ?.shutdown(this)
        } catch (_: Exception) {
        }
        connectIQ = null
        registeredDevices.clear()
        BridgeState.running = false
        BridgeState.subscribers = 0
        BridgeState.log("Pont arrêté")
        super.onDestroy()
    }

    // ---------- Garmin Connect IQ ----------

    private fun initConnectIQ() {
        val ciq = ConnectIQ.getInstance(this, ConnectIQ.IQConnectType.WIRELESS)
        connectIQ = ciq
        ciq.initialize(this, false, object : ConnectIQ.ConnectIQListener {
            override fun onSdkReady() {
                BridgeState.log("Liaison avec Garmin Connect établie")
                registerWatches()
            }

            override fun onInitializeError(status: ConnectIQ.IQSdkErrorStatus) {
                BridgeState.log("Garmin Connect indisponible ($status) : installe-le et ouvre-le")
            }

            override fun onSdkShutDown() {}
        })
    }

    private fun registerWatches() {
        val ciq = connectIQ ?: return
        val devices: List<IQDevice> = try {
            ciq.knownDevices ?: emptyList()
        } catch (e: Exception) {
            BridgeState.log("Lecture des montres impossible : ${e.message}")
            emptyList()
        }
        if (devices.isEmpty()) {
            BridgeState.log("Aucune montre trouvée dans Garmin Connect, nouvel essai dans 5 s")
            handler.postDelayed({ registerWatches() }, 5_000)
            return
        }
        for (device in devices) {
            if (!registeredDevices.add(device.deviceIdentifier)) continue
            BridgeState.log("Montre trouvée : ${device.friendlyName}")
            try {
                ciq.registerForDeviceEvents(device) { dev, status ->
                    BridgeState.log("${dev.friendlyName} : $status")
                }
                ciq.registerForAppEvents(device, watchApp) { dev, _, message, status ->
                    onWatchMessage(dev, message, status)
                }
            } catch (e: Exception) {
                registeredDevices.remove(device.deviceIdentifier)
                BridgeState.log("Abonnement à la montre impossible : ${e.message}")
            }
        }
    }

    private fun onWatchMessage(device: IQDevice, message: List<Any?>?, status: ConnectIQ.IQMessageStatus) {
        if (status != ConnectIQ.IQMessageStatus.SUCCESS || message == null) return
        val bpm = parseHeartRate(message) ?: return
        if (BridgeState.hr == null) {
            BridgeState.log("Première FC reçue de ${device.friendlyName} : $bpm bpm")
        }
        BridgeState.hr = bpm
        BridgeState.lastHrAt = SystemClock.elapsedRealtime()
        BridgeState.watchName = device.friendlyName
        ble.sendHeartRate(bpm)
    }

    /** La montre envoie { "hr" => 123 } ; on accepte aussi un simple nombre. */
    private fun parseHeartRate(message: List<Any?>): Int? {
        for (item in message) {
            when (item) {
                is Map<*, *> -> (item["hr"] as? Number)?.toInt()?.let { return it }
                is Number -> return item.toInt()
            }
        }
        return null
    }

    // ---------- Boucle d'une seconde ----------

    private val ticker = object : Runnable {
        override fun run() {
            val hr = BridgeState.hr
            val fresh = hr != null &&
                SystemClock.elapsedRealtime() - BridgeState.lastHrAt < HR_STALE_MS
            // Zwift attend une valeur chaque seconde : on répète la dernière mesure récente
            if (fresh && hr != null) ble.sendHeartRate(hr)
            BridgeState.subscribers = ble.subscriberCount

            if (tick++ % 5 == 0) {
                val text = when {
                    fresh -> "$hr bpm → ${ble.subscriberCount} appareil(s) connecté(s)"
                    else -> "En attente de la montre…"
                }
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIF_ID, buildNotification(text))
            }
            handler.postDelayed(this, 1_000)
        }
    }

    // ---------- Notification (obligatoire pour tourner écran éteint) ----------

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Pont FC Zwift", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, BridgeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("FC Zwift actif")
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Arrêter", stop).build()
            )
            .build()
    }
}
