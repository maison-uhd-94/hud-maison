// SPDX-License-Identifier: Apache-2.0
package maison.hud;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import java.util.Collections;
import java.util.Map;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.KsTheme;
import me.jxl.kiosk.plugins.OverlayFactory;
import me.jxl.kiosk.plugins.OverlaySpec;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Suit les échanges de Voice Satellite et montre l'habillage quand il est choisi.
 * Lecture seule : un seul capteur Home Assistant est suivi, et seulement pendant
 * que l'habillage est choisi.
 */
public final class HudPlugin implements KioskPlugin {
    private static final String KEY = "hud";
    private static final String DEFAULT_ENTITY = "sensor.jarvis_ecran";
    private static final String[] EVENTS = {"voice.overlay", "voice.state", "voice.level", "voice.text", "voice.appearance"};

    /**
     * Entre deux questions, l'appli ferme son écran vocal un court instant avant de rouvrir le micro.
     * On attend ce délai avant de disparaître : l'habillage reste en place d'une question à l'autre.
     */
    private static final long HOLD_MS = 1500;

    private final HudState state = new HudState();
    private final Handler later = new Handler(Looper.getMainLooper());
    private final Runnable close = new Runnable() { @Override public void run() {
        synchronized (HudPlugin.this) {
            if (host == null) return;
            overlay = "hidden";
            state.flush();
            update();
        }
    } };
    private PluginHost host;
    private int generation;
    private boolean selected, skinHeard, overlayHeard, following;
    private String overlay = "hidden", drawn;
    private boolean drawnOpaque;
    private String entity = DEFAULT_ENTITY, followedEntity;

    @Override public synchronized void start(PluginHost next, Map<String, Object> settings) {
        host = next;
        final int current = ++generation;
        entity = entityOf(settings);
        state.fonts(path("fonts/ChakraPetch-Light.ttf"), path("fonts/ChakraPetch-Medium.ttf"), path("fonts/ChakraPetch-SemiBold.ttf"), path("fonts/ShareTechMono-Regular.ttf"));
        host.subscribe("voice.skin");
        read("getVoiceState", new Reader() { @Override public void on(Map<?, ?> data) {
            if (current != generation) return;
            // Un événement déjà reçu est plus récent que cette lecture.
            if (!skinHeard) selected = Boolean.TRUE.equals(data.get("skinSelected"));
            if (!overlayHeard && data.get("overlay") instanceof String) overlay = (String) data.get("overlay");
            if (data.get("state") instanceof String && !state.voiceHeard) state.voice = (String) data.get("state");
            follow();
            update();
        } });
    }

    private interface Reader { void on(Map<?, ?> data); }

    private void read(String command, final Reader reader) {
        host.executeCommand(command, Collections.<String, Object>emptyMap(), new PluginHost.CommandCallback() {
            @Override public void onResult(boolean ok, Object data, String error) {
                synchronized (HudPlugin.this) {
                    if (host != null && ok && data instanceof Map) reader.on((Map<?, ?>) data);
                }
            }
        });
    }

    private String path(String asset) {
        try { return host.assetPath(asset); } catch (RuntimeException missing) { return null; }
    }

    private static String entityOf(Map<String, Object> settings) {
        Object value = settings == null ? null : settings.get("dataEntity");
        return value instanceof String && !((String) value).isEmpty() ? (String) value : DEFAULT_ENTITY;
    }

    @Override public synchronized void configure(Map<String, Object> settings) {
        entity = entityOf(settings);
        if (following) followEntity(entity);
    }

    /** Ne suit rien tant qu'un autre habillage est choisi. */
    private void follow() {
        if (host == null || selected == following) return;
        following = selected;
        for (String event : EVENTS) {
            try {
                if (following) host.subscribe(event); else host.unsubscribe(event);
            } catch (IllegalArgumentException olderHost) {
                host.log("Événement absent de cette version : " + event);
            }
        }
        followEntity(following ? entity : null);
        if (!following) return;
        final int current = generation;
        read("getVoiceAppearance", new Reader() { @Override public void on(Map<?, ?> data) {
            if (current == generation) { state.appearance(data); update(); }
        } });
        read("getVoiceText", new Reader() { @Override public void on(Map<?, ?> data) {
            if (current == generation && state.command.isEmpty() && state.answer.isEmpty()) state.words(data);
        } });
    }

    private void followEntity(String next) {
        if (next == null ? followedEntity == null : next.equals(followedEntity)) return;
        if (followedEntity != null) host.unsubscribe("ha.entity." + followedEntity);
        followedEntity = next;
        if (next == null) return;
        try {
            host.subscribe("ha.entity." + next);
        } catch (IllegalArgumentException refused) {
            followedEntity = null;
            host.status("Capteur refusé : " + next, true);
        }
    }

    @Override public synchronized void onEvent(String event, Map<String, Object> payload) {
        if (host == null) return;
        if ("ks.voice.level".equals(event)) {
            Object level = payload.get("level");
            state.level = level instanceof Number ? ((Number) level).floatValue() : 0;
        } else if ("ks.voice.text".equals(event)) {
            state.words(payload);
        } else if ("ks.voice.state".equals(event)) {
            state.voiceHeard = true;
            state.voice = String.valueOf(payload.get("state"));
            if ("listening".equals(state.voice)) state.flush();
        } else if ("ks.voice.skin".equals(event)) {
            selected = Boolean.TRUE.equals(payload.get("selected"));
            skinHeard = true;
            follow();
            update();
        } else if ("ks.voice.overlay".equals(event)) {
            String next = String.valueOf(payload.get("overlay"));
            overlayHeard = true;
            later.removeCallbacks(close);
            if ("hidden".equals(next) && drawn != null) {
                state.level = 0;
                later.postDelayed(close, HOLD_MS);
            } else {
                overlay = next;
                update();
            }
        } else if ("ks.voice.appearance".equals(event)) {
            state.appearance(payload);
            update();
        } else if (followedEntity != null && event.equals("ks.ha.entity." + followedEntity)) {
            Object value = payload.get("state");
            // Coupure de Home Assistant : garder les dernières valeurs connues, le temps de la reconnexion.
            if ("available".equals(payload.get("status")) && value instanceof String) state.data(HudData.parse((String) value));
            else if (!"connecting".equals(payload.get("status")) && !"disconnected".equals(payload.get("status"))) state.data(HudData.parse(""));
        }
    }

    private void update() {
        if (host == null) return;
        String want = selected && ("full".equals(overlay) || "docked".equals(overlay)) ? overlay : null;
        boolean opaque = "full".equals(want) && state.background >= 1;
        boolean same = want == null ? drawn == null : want.equals(drawn);
        if (same && opaque == drawnOpaque) return;
        drawn = want;
        drawnOpaque = opaque;
        if (want == null) {
            state.level = 0;
            host.hideOverlay(KEY);
            return;
        }
        final boolean docked = "docked".equals(want);
        OverlaySpec spec = (docked ? OverlaySpec.at(OverlaySpec.BOTTOM).inset(24) : OverlaySpec.fullScreen())
            .onTop(true).touchable(false).closeOnBack(false)
            .enter(same ? OverlaySpec.NONE : OverlaySpec.FADE).exit(OverlaySpec.FADE).transitionDuration(250);
        if (opaque) {
            try { spec.opaque(true); } catch (LinkageError olderHost) { host.log("Fond opaque indisponible sur cette version."); }
        }
        host.showOverlay(KEY, spec, new OverlayFactory() {
            @Override public View create(Context context, KsTheme theme) { return new HudView(context, state, docked); }
        });
    }

    @Override public void execute(String command, Map<String, Object> arguments) {}

    @Override public synchronized void stop() {
        generation++;
        later.removeCallbacks(close);
        host = null;
        selected = skinHeard = overlayHeard = following = false;
        overlay = "hidden";
        drawn = null;
        drawnOpaque = false;
        followedEntity = null;
        state.clear();
        HudView.release();
    }
}
