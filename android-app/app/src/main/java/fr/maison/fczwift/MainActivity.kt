package fr.maison.fczwift

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Écran simple : FC en direct, état de la connexion, bouton Démarrer/Arrêter, journal. */
class MainActivity : Activity() {

    private lateinit var hrText: TextView
    private lateinit var statusText: TextView
    private lateinit var toggleButton: Button
    private lateinit var logText: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val requiredPermissions: Array<String>
        get() {
            val list = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                list += Manifest.permission.BLUETOOTH_ADVERTISE
                list += Manifest.permission.BLUETOOTH_CONNECT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                list += Manifest.permission.POST_NOTIFICATIONS
            }
            return list.toTypedArray()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
        toggleButton.setOnClickListener {
            if (BridgeState.running) stopBridge() else startBridgeWithPermissions()
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresher)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    private fun startBridgeWithPermissions() {
        val missing = requiredPermissions.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 42)
        } else {
            startBridge()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 42) return
        val btDenied = permissions.indices.any { i ->
            permissions[i] != Manifest.permission.POST_NOTIFICATIONS &&
                grantResults.getOrNull(i) != PackageManager.PERMISSION_GRANTED
        }
        if (btDenied) {
            BridgeState.log("Autorisation Bluetooth refusée : impossible de démarrer")
        } else {
            startBridge()
        }
    }

    private fun startBridge() {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            BridgeState.log("Active le Bluetooth du téléphone puis réessaie")
            return
        }
        startForegroundService(Intent(this, BridgeService::class.java))
    }

    private fun stopBridge() {
        stopService(Intent(this, BridgeService::class.java))
    }

    private val refresher = object : Runnable {
        override fun run() {
            val hr = BridgeState.hr
            val fresh = hr != null && SystemClock.elapsedRealtime() - BridgeState.lastHrAt < 5_000
            hrText.text = if (fresh) "$hr" else "--"

            statusText.text = when {
                !BridgeState.running -> "Arrêté"
                !BridgeState.advertising -> "Démarrage du Bluetooth…"
                !fresh -> "En attente de la montre (lance l'appli FC Zwift sur la 735XT)"
                BridgeState.subscribers == 0 -> "FC reçue de ${BridgeState.watchName ?: "la montre"}. " +
                    "Dans Zwift : Appairage > Fréquence cardiaque"
                else -> "Zwift reçoit ta FC (${BridgeState.subscribers} appareil connecté)"
            }
            toggleButton.text = if (BridgeState.running) "Arrêter" else "Démarrer"
            logText.text = BridgeState.logText()
            handler.postDelayed(this, 500)
        }
    }

    private fun buildLayout(): ScrollView {
        val pad = (16 * resources.displayMetrics.density).toInt()

        hrText = TextView(this).apply {
            text = "--"
            textSize = 96f
            setTextColor(Color.rgb(230, 40, 50))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val unit = TextView(this).apply {
            text = "bpm"
            textSize = 18f
            gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, pad, 0, pad)
        }
        toggleButton = Button(this).apply {
            text = "Démarrer"
            textSize = 20f
        }
        val logTitle = TextView(this).apply {
            text = "Journal"
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, pad, 0, pad / 2)
        }
        logText = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            addView(hrText, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(unit, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(statusText, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(toggleButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(logTitle, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(logText, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        return ScrollView(this).apply { addView(column) }
    }
}
