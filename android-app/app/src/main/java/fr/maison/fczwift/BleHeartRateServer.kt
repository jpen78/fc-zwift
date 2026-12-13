package fr.maison.fczwift

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import java.util.Collections
import java.util.UUID

/**
 * Fait passer le téléphone pour une ceinture cardio Bluetooth standard
 * (service "Heart Rate" 0x180D), que Zwift sait détecter et appairer.
 */
@SuppressLint("MissingPermission") // les permissions sont demandées par MainActivity avant le démarrage
class BleHeartRateServer(private val context: Context) {

    companion object {
        val HR_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val BODY_SENSOR_LOCATION: UUID = UUID.fromString("00002a38-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val LOCATION_WRIST: Byte = 0x02
    }

    private val manager: BluetoothManager? = context.getSystemService(BluetoothManager::class.java)
    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var measurement: BluetoothGattCharacteristic? = null
    private var triedWithoutName = false
    private val subscribers: MutableSet<BluetoothDevice> =
        Collections.synchronizedSet(mutableSetOf())

    val subscriberCount: Int get() = subscribers.size

    fun start(): Boolean {
        val mgr = manager
        val adapter = mgr?.adapter
        if (mgr == null || adapter == null) {
            BridgeState.log("Ce téléphone n'a pas de Bluetooth utilisable")
            return false
        }
        if (!adapter.isEnabled) {
            BridgeState.log("Active le Bluetooth du téléphone puis relance")
            return false
        }
        val server = mgr.openGattServer(context, gattCallback)
        if (server == null) {
            BridgeState.log("Impossible d'ouvrir le serveur Bluetooth")
            return false
        }
        gattServer = server

        val service = BluetoothGattService(HR_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val hrChar = BluetoothGattCharacteristic(
            HR_MEASUREMENT,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            0
        )
        hrChar.addDescriptor(
            BluetoothGattDescriptor(
                CCCD,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
        )
        val location = BluetoothGattCharacteristic(
            BODY_SENSOR_LOCATION,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        service.addCharacteristic(hrChar)
        service.addCharacteristic(location)
        measurement = hrChar

        // L'annonce Bluetooth démarre une fois le service enregistré (onServiceAdded)
        server.addService(service)
        return true
    }

    fun stop() {
        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (_: Exception) {
        }
        advertiser = null
        BridgeState.advertising = false
        try {
            gattServer?.close()
        } catch (_: Exception) {
        }
        gattServer = null
        subscribers.clear()
    }

    /** Envoie une valeur de FC à tous les appareils abonnés (Zwift). */
    fun sendHeartRate(bpm: Int) {
        val server = gattServer ?: return
        val characteristic = measurement ?: return
        // Octet 0 = drapeaux (FC sur 8 bits), octet 1 = FC en bpm
        val value = byteArrayOf(0x00, bpm.coerceIn(0, 255).toByte())
        for (device in subscribers.toList()) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    server.notifyCharacteristicChanged(device, characteristic, false, value)
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = value
                    @Suppress("DEPRECATION")
                    server.notifyCharacteristicChanged(device, characteristic, false)
                }
            } catch (e: Exception) {
                BridgeState.log("Envoi Bluetooth échoué : ${e.message}")
            }
        }
    }

    private fun startAdvertising() {
        val adv = manager?.adapter?.bluetoothLeAdvertiser
        if (adv == null) {
            BridgeState.log("Ce téléphone ne peut pas émettre en Bluetooth LE")
            return
        }
        advertiser = adv
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(HR_SERVICE))
            .setIncludeDeviceName(false)
            .build()
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(!triedWithoutName)
            .build()
        adv.startAdvertising(settings, data, scanResponse, advertiseCallback)
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            BridgeState.advertising = true
            BridgeState.log("Ceinture cardio virtuelle visible en Bluetooth")
        }

        override fun onStartFailure(errorCode: Int) {
            BridgeState.advertising = false
            if (errorCode == AdvertiseCallback.ADVERTISE_FAILED_DATA_TOO_LARGE && !triedWithoutName) {
                // Nom Bluetooth du téléphone trop long : on réessaie sans le nom
                triedWithoutName = true
                startAdvertising()
                return
            }
            BridgeState.log("Échec de l'annonce Bluetooth (code $errorCode)")
        }
    }

    private val gattCallback = object : BluetoothGattServerCallback() {

        override fun onServiceAdded(status: Int, service: BluetoothGattService?) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                startAdvertising()
            } else {
                BridgeState.log("Échec d'ajout du service cardio (code $status)")
            }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                BridgeState.log("Appareil connecté : ${device.address}")
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                subscribers.remove(device)
                BridgeState.log("Appareil déconnecté : ${device.address}")
            }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            val server = gattServer ?: return
            if (characteristic.uuid == BODY_SENSOR_LOCATION) {
                server.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, byteArrayOf(LOCATION_WRIST))
            } else {
                server.sendResponse(device, requestId, BluetoothGatt.GATT_READ_NOT_PERMITTED, 0, null)
            }
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            descriptor: BluetoothGattDescriptor
        ) {
            val server = gattServer ?: return
            val value = if (subscribers.contains(device)) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            }
            server.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, value)
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (descriptor.uuid == CCCD) {
                if (value != null && value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)) {
                    subscribers.add(device)
                    BridgeState.log("Zwift reçoit la FC (${device.address})")
                } else {
                    subscribers.remove(device)
                    BridgeState.log("Abonnement FC arrêté (${device.address})")
                }
            }
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
        }
    }
}
