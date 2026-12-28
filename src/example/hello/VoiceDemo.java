// SPDX-License-Identifier: Apache-2.0
package example.hello;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Follows this kiosk's Voice Satellite turns and configured assistant profile,
 * and speaks or cancels announcements in the configured assistant voice.
 */
final class VoiceDemo {
    private PluginHost host;
    private boolean watching;
    private int generation;
    private boolean live;
    private boolean liveProfile;
    private boolean speechSubscribed;
    private String announcementText = "Hello from the plugin announcement demo.";
    private String assistantSlot = "1";
    private boolean chime;
    private String activeSpeechId;
    private String activeRun;

    synchronized void configure(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        Object rawText = settings.get("voiceAnnouncement");
        if (rawText instanceof String && !((String) rawText).trim().isEmpty()) {
            announcementText = ((String) rawText).trim();
        }
        assistantSlot = "Assistant 2".equals(settings.get("voiceAssistant")) ? "2" : "1";
        chime = Boolean.TRUE.equals(settings.get("voiceChime"));

        boolean next = Boolean.TRUE.equals(settings.get("showVoice"));
        if (next == watching) return;
        watching = next;
        generation++;
        live = false;
        liveProfile = false;
        if (!watching) {
            try { host.unsubscribe("voice.state"); } catch (IllegalArgumentException olderHost) {}
            try { host.unsubscribe("voice.profile"); } catch (IllegalArgumentException olderHost) {}
            host.removeTextSensor("voice_state");
            host.removeTextSensor("voice_profile");
            return;
        }
        try {
            host.subscribe("voice.state");
        } catch (IllegalArgumentException olderHost) {
            host.publishTextSensor("voice_state", "Voice Satellite state", "Needs a newer Kiosk Satellite");
            return;
        }
        host.publishTextSensor("voice_state", "Voice Satellite state", "Reading");
        int current = generation;
        host.executeCommand("getVoiceState", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
            synchronized (VoiceDemo.this) {
                // A later event is newer than this read, and a settings change makes it stale.
                if (this.host == null || current != generation || live) return;
                Map<?, ?> state = ok && data instanceof Map ? (Map<?, ?>) data : null;
                String value = state == null ? "Not available"
                    // A companion screen shows another kiosk's turns while its own Voice Satellite is off.
                    : Boolean.TRUE.equals(state.get("enabled")) || Boolean.TRUE.equals(state.get("companion"))
                        ? formatState(state)
                    : "Voice Satellite is off";
                this.host.publishTextSensor("voice_state", "Voice Satellite state", value);
            }
        });

        try {
            host.subscribe("voice.profile");
        } catch (IllegalArgumentException olderHost) {
            return;
        }
        host.publishTextSensor("voice_profile", "Assistant profile", "Reading");
        host.executeCommand("getVoiceProfile", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
            synchronized (VoiceDemo.this) {
                if (this.host == null || current != generation || liveProfile) return;
                Map<?, ?> profile = ok && data instanceof Map ? (Map<?, ?>) data : null;
                this.host.publishTextSensor("voice_profile", "Assistant profile",
                    profile == null ? "Not available" : formatProfile(profile));
            }
        });
    }

    synchronized void onEvent(String event, Map<String, Object> payload) {
        if (host == null) return;
        if (watching && "ks.voice.state".equals(event)) {
            live = true;
            host.publishTextSensor("voice_state", "Voice Satellite state", formatState(payload));
            return;
        }
        if (watching && "ks.voice.profile".equals(event)) {
            liveProfile = true;
            host.publishTextSensor("voice_profile", "Assistant profile", formatProfile(payload));
            return;
        }
        if ("ks.voice.speech".equals(event)) {
            onSpeechEvent(payload);
            return;
        }
        Object run = payload.get("run");
        if (!"settings.button".equals(event) || !(run instanceof String)) return;
        Object id = payload.get("id");
        if ("voiceSpeak".equals(id)) {
            speak((String) run);
        } else if ("voiceCancelSpeech".equals(id)) {
            cancelSpeech((String) run);
        }
    }

    private void speak(String run) {
        PluginHost current = host;
        if (!speechSubscribed) {
            try {
                current.subscribe("voice.speech");
                speechSubscribed = true;
            } catch (IllegalArgumentException olderHost) {
                current.setupResult(run, "error", "Needs a newer Kiosk Satellite");
                return;
            }
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("text", announcementText);
        args.put("assistant", assistantSlot);
        if (chime) args.put("chime", Boolean.TRUE);
        current.setupResult(run, "running", "Starting Assistant " + assistantSlot + " speech...");
        current.executeCommand("speak", args, (ok, data, error) -> {
            synchronized (VoiceDemo.this) {
                if (this.host == null) return;
                if (!ok || !(data instanceof Map)) {
                    String msg = error != null ? error : "Speech failed";
                    this.host.publishTextSensor("voice_speech", "Plugin speech", "Error: " + msg);
                    this.host.setupResult(run, "error", msg);
                    return;
                }
                Object id = ((Map<?, ?>) data).get("id");
                activeSpeechId = id instanceof String ? (String) id : null;
                activeRun = run;
                this.host.publishTextSensor("voice_speech", "Plugin speech",
                    "Queued (" + activeSpeechId + ", Assistant " + assistantSlot + ")");
            }
        });
    }

    private void cancelSpeech(String run) {
        PluginHost current = host;
        Map<String, Object> args = activeSpeechId == null
            ? Collections.<String, Object>emptyMap()
            : Collections.<String, Object>singletonMap("id", activeSpeechId);
        current.executeCommand("cancelSpeech", args, (ok, data, error) -> {
            synchronized (VoiceDemo.this) {
                if (this.host == null) return;
                if (!ok) {
                    this.host.setupResult(run, "error", error != null ? error : "Cancel failed");
                    return;
                }
                boolean stopped = Boolean.TRUE.equals(data);
                this.host.setupResult(run, "success", stopped ? "Stopped." : "Nothing was playing.");
            }
        });
    }

    private void onSpeechEvent(Map<String, Object> payload) {
        String id = String.valueOf(payload.get("id"));
        String state = String.valueOf(payload.get("state"));
        Object slot = payload.get("assistant");
        String label = state + (slot instanceof Number ? " (Assistant " + ((Number) slot).intValue() + ")" : "");
        if ("error".equals(state) && payload.get("error") instanceof String) {
            label = label + ": " + payload.get("error");
        }
        host.publishTextSensor("voice_speech", "Plugin speech", label);
        if (activeSpeechId != null && !activeSpeechId.equals(id)) return;
        String run = activeRun;
        if ("speaking".equals(state)) {
            if (run != null) host.setupResult(run, "running", "Speaking...");
            return;
        }
        activeSpeechId = null;
        activeRun = null;
        if (run == null) return;
        if ("done".equals(state)) {
            host.setupResult(run, "success", "Spoken.");
        } else if ("canceled".equals(state)) {
            host.setupResult(run, "error", "Canceled.");
        } else {
            Object err = payload.get("error");
            host.setupResult(run, "error", err instanceof String ? (String) err : "Speech failed");
        }
    }

    private static String formatState(Map<?, ?> payload) {
        String state = String.valueOf(payload.get("state"));
        Object assistant = payload.get("assistant");
        if (assistant instanceof Number) {
            return state + " (Assistant " + ((Number) assistant).intValue() + ")";
        }
        return state;
    }

    private static String formatProfile(Map<?, ?> profile) {
        if (!Boolean.TRUE.equals(profile.get("enabled"))) {
            return "Voice Satellite is off";
        }
        Object raw = profile.get("assistants");
        if (!(raw instanceof List)) return "No assistants";
        StringBuilder out = new StringBuilder();
        for (Object item : (List<?>) raw) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> slot = (Map<?, ?>) item;
            if (out.length() > 0) out.append(" | ");
            out.append("#").append(slot.get("slot")).append(" ").append(slot.get("provider"));
            Object voice = slot.get("voice");
            if (voice instanceof String && !((String) voice).isEmpty()) {
                out.append(" (").append(voice).append(")");
            }
            Object wake = slot.get("wakeWord");
            if (wake instanceof Map && ((Map<?, ?>) wake).get("phrase") instanceof String) {
                out.append(" [").append(((Map<?, ?>) wake).get("phrase")).append("]");
            }
        }
        String text = out.toString();
        return text.substring(0, Math.min(512, text.length()));
    }

    synchronized void stop() {
        host = null;
        watching = false;
        live = false;
        liveProfile = false;
        speechSubscribed = false;
        activeSpeechId = null;
        activeRun = null;
        generation++;
    }
}
