using Toybox.WatchUi;
using Toybox.Graphics;

// Écran : titre, fréquence cardiaque en gros, état de l'envoi
class HrBridgeView extends WatchUi.View {

    function initialize() {
        View.initialize();
    }

    function onUpdate(dc) {
        var w = dc.getWidth();
        var h = dc.getHeight();

        dc.setColor(Graphics.COLOR_BLACK, Graphics.COLOR_BLACK);
        dc.clear();

        dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * 12 / 100, Graphics.FONT_SMALL, "FC > Zwift",
                    Graphics.TEXT_JUSTIFY_CENTER);

        var txt = "--";
        if ($.gHr != null) {
            txt = $.gHr.format("%d");
        }
        dc.setColor(Graphics.COLOR_RED, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h / 2, Graphics.FONT_NUMBER_HOT, txt,
                    Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);

        dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_TRANSPARENT);
        dc.drawText(w / 2, h * 74 / 100, Graphics.FONT_XTINY,
                    $.gStatus + " (" + $.gSent + ")",
                    Graphics.TEXT_JUSTIFY_CENTER);
    }
}
