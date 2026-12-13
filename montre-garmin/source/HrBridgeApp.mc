// FC Zwift - appli montre (Forerunner 735XT)
// Lit la fréquence cardiaque du capteur poignet (1 mesure/seconde)
// et l'envoie au téléphone via Garmin Connect (Communications.transmit).
// L'appli Android la renvoie ensuite à Zwift comme une ceinture cardio Bluetooth.

using Toybox.Application;
using Toybox.WatchUi;
using Toybox.Sensor;
using Toybox.Communications;
using Toybox.System;

// État partagé (variables globales du module)
var gHr = null;          // dernière fréquence cardiaque lue
var gStatus = "Attente FC";
var gSent = 0;           // nombre d'envois réussis
var gSending = false;    // un envoi est-il en cours ?
var gSendStart = 0;      // heure (ms) du dernier envoi

class HrBridgeApp extends Application.AppBase {

    function initialize() {
        AppBase.initialize();
    }

    function onStart(state) {
        Sensor.setEnabledSensors([Sensor.SENSOR_HEARTRATE]);
        Sensor.enableSensorEvents(method(:onSensor));
    }

    function onStop(state) {
        Sensor.enableSensorEvents(null);
    }

    function getInitialView() {
        return [ new HrBridgeView(), new WatchUi.BehaviorDelegate() ];
    }

    // Appelée environ une fois par seconde par la montre
    function onSensor(info) {
        $.gHr = info.heartRate;

        // Sécurité : si un envoi n'a jamais répondu, on débloque après 10 s
        if ($.gSending && (System.getTimer() - $.gSendStart) > 10000) {
            $.gSending = false;
        }

        // On n'envoie qu'un message à la fois pour ne pas saturer la liaison
        if ($.gHr != null && !$.gSending) {
            $.gSending = true;
            $.gSendStart = System.getTimer();
            Communications.transmit({ "hr" => $.gHr }, null, new HrCommListener());
        }

        WatchUi.requestUpdate();
    }
}

// Reçoit le résultat de chaque envoi vers le téléphone
class HrCommListener extends Communications.ConnectionListener {

    function initialize() {
        ConnectionListener.initialize();
    }

    function onComplete() {
        $.gSending = false;
        $.gSent += 1;
        $.gStatus = "Envoi OK";
        WatchUi.requestUpdate();
    }

    function onError() {
        $.gSending = false;
        $.gStatus = "Tel. non joint";
        WatchUi.requestUpdate();
    }
}
