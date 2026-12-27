// SPDX-License-Identifier: Apache-2.0
package maison.hud;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Ce que la vue lit. Écrit par le module, lu par le fil d'affichage. */
final class HudState {
    volatile String voice = "idle", command = "", answer = "";
    volatile boolean voiceHeard, reactive = true;
    volatile float level, textScale = 1, background = 1;
    volatile HudData data = HudData.parse("");
    volatile int dataVersion;
    /** Relevés dont parle l'échange : un bit par bloc. */
    volatile int topics;
    volatile String light, medium, bold, mono;

    void fonts(String light, String medium, String bold, String mono) { this.light = light; this.medium = medium; this.bold = bold; this.mono = mono; }

    void data(HudData next) { data = next; dataVersion++; }

    void appearance(Map<?, ?> map) {
        Object b = map.get("background"), t = map.get("textScale");
        background = b instanceof Number ? ((Number) b).floatValue() : 1;
        textScale = t instanceof Number ? ((Number) t).floatValue() : 1;
        reactive = !Boolean.FALSE.equals(map.get("reactive"));
    }

    /** L'appli a effacé le texte, mais on garde la dernière réponse jusqu'à la prochaine écoute. */
    private boolean emptied;

    synchronized void words(Map<?, ?> map) {
        String said = text(map.get("command")), reply = text(map.get("answer"));
        emptied = said.isEmpty() && reply.isEmpty() && !"listening".equals(voice);
        if (!emptied) set(said, reply);
    }

    /** Efface l'échange précédent s'il ne restait affiché que pour patienter. */
    synchronized void flush() {
        if (emptied) set("", "");
        emptied = false;
    }

    private void set(String said, String reply) {
        command = said;
        answer = reply;
        topics = answer.isEmpty() ? 0 : topicsOf(command + " " + answer);
    }

    private static String text(Object value) {
        // Une réponse peut contenir du Markdown : on garde les mots.
        return value instanceof String ? ((String) value).replaceAll("[*_#`]+", "").replaceAll("\\s+", " ").trim() : "";
    }

    static int topicsOf(String text) {
        String plain = Normalizer.normalize(text.toLowerCase(Locale.FRENCH), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        Set<String> w = new HashSet<String>(Arrays.asList(plain.split("[^a-z0-9]+")));
        int bits = 0;
        if (any(w, "voiture", "208", "e208", "autonomie", "peugeot")) bits |= 1;
        if (any(w, "volet", "volets")) bits |= 2;
        boolean inside = any(w, "salon", "cuisine", "poele", "interieur", "interieure", "maison");
        if (inside && any(w, "temperature", "temperatures", "degre", "degres", "chaud", "froid")) bits |= 4;
        if (any(w, "dehors", "exterieur", "exterieure", "meteo", "pluie", "vent", "soleil", "humidite", "nuageux")) bits |= 8;
        if (any(w, "piscine", "ph", "redox", "chlore", "filtration")) bits |= 16;
        if (any(w, "surveiller", "alerte", "alertes", "pile", "piles", "entretien")) bits |= 32;
        return bits;
    }

    private static boolean any(Set<String> words, String... wanted) {
        for (String word : wanted) if (words.contains(word)) return true;
        return false;
    }

    void clear() {
        voice = "idle"; command = answer = ""; voiceHeard = emptied = false; level = 0; topics = 0;
        textScale = background = 1; reactive = true; data(HudData.parse(""));
    }
}
