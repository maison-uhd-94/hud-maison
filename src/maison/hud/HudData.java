// SPDX-License-Identifier: Apache-2.0
package maison.hud;

/** Les 25 champs du capteur, séparés par une barre. Un champ vide veut dire « inconnu ». */
final class HudData {
    static final int KM = 0, BATTERY = 1, PLUG = 2, CHARGING = 3, ODOMETER = 4, SHUTTERS = 5, INSIDE = 9, OUTSIDE = 12,
        HUMIDITY = 13, WIND = 14, PRESSURE = 15, WEATHER = 16, SUNRISE = 17, SUNSET = 18, POOL = 19, PH = 20, REDOX = 21,
        FILTER_ON = 22, FILTER_OFF = 23, ALERTS = 24;
    private final String[] fields;

    private HudData(String[] fields) { this.fields = fields; }

    static HudData parse(String text) { return new HudData(text.split("\\|", -1)); }

    String raw(int i) { return i < fields.length ? fields[i].trim() : ""; }
    boolean has(int i) { return !raw(i).isEmpty(); }
    /** Le texte à montrer, avec la virgule française, ou un tiret. */
    String show(int i) { return has(i) ? raw(i).replace('.', ',') : "–"; }
    String show(int i, String unit) { return has(i) ? show(i) + " " + unit : "–"; }
    float number(int i, float missing) {
        try { return Float.parseFloat(raw(i)); } catch (NumberFormatException unknown) { return missing; }
    }
    /** 07:42 devient 7 h 42. */
    String hour(int i) {
        String[] p = raw(i).split(":");
        if (p.length != 2) return "–";
        try { return Integer.parseInt(p[0]) + " h" + ("00".equals(p[1]) ? "" : " " + p[1]); } catch (NumberFormatException bad) { return "–"; }
    }
    /** Heure décimale, pour la courbe du soleil. */
    float clock(int i, float missing) {
        String[] p = raw(i).split(":");
        if (p.length != 2) return missing;
        try { return Integer.parseInt(p[0]) + Integer.parseInt(p[1]) / 60f; } catch (NumberFormatException bad) { return missing; }
    }
    String thousands(int i) {
        float value = number(i, -1);
        if (value < 0) return "–";
        String s = String.valueOf((long) number(i, 0));
        return s.length() > 3 ? s.substring(0, s.length() - 3) + " " + s.substring(s.length() - 3) : s;
    }
    String[] alerts() { return has(ALERTS) ? raw(ALERTS).split(";") : new String[0]; }

    String weather() {
        switch (raw(WEATHER)) {
            case "sunny": return "ensoleillé";
            case "clear-night": return "nuit claire";
            case "partlycloudy": return "éclaircies";
            case "cloudy": return "nuageux";
            case "rainy": return "pluie";
            case "pouring": return "forte pluie";
            case "fog": return "brouillard";
            case "snowy": case "snowy-rainy": return "neige";
            case "hail": return "grêle";
            case "lightning": case "lightning-rainy": return "orage";
            case "windy": case "windy-variant": return "venteux";
            default: return "";
        }
    }
}
