// SPDX-License-Identifier: Apache-2.0
package example.hello;

import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;

public final class VoiceDemoTest {
    static final class CommandCall {
        final String command;
        final Map<String, Object> arguments;
        final PluginHost.CommandCallback callback;
        CommandCall(String command, Map<String, Object> arguments, PluginHost.CommandCallback callback) {
            this.command = command;
            this.arguments = arguments;
            this.callback = callback;
        }
    }

    static final class Host implements PluginHost {
        final Set<String> subscriptions = new HashSet<>();
        final Map<String, String> values = new HashMap<>();
        final List<CommandCallback> stateReads = new ArrayList<>();
        final List<CommandCallback> profileReads = new ArrayList<>();
        final List<CommandCall> calls = new ArrayList<>();
        final Map<String, String> setupStates = new HashMap<>();
        final Map<String, String> setupMessages = new HashMap<>();
        boolean older;

        public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            if ("getVoiceState".equals(command)) {
                assert arguments.isEmpty();
                stateReads.add(callback);
                return;
            }
            if ("getVoiceProfile".equals(command)) {
                assert arguments.isEmpty();
                profileReads.add(callback);
                return;
            }
            calls.add(new CommandCall(command, new LinkedHashMap<>(arguments), callback));
        }

        public void subscribe(String event) {
            if (older) throw new IllegalArgumentException("Unknown KS event");
            subscriptions.add(event);
        }

        public void unsubscribe(String event) {
            if (older) throw new IllegalArgumentException("Unknown KS event");
            subscriptions.remove(event);
        }

        public void publishTextSensor(String key, String name, String value) {
            assert key.matches("[a-z][a-z0-9_]{0,39}");
            assert value.length() <= 512;
            values.put(key, value);
        }

        public void removeTextSensor(String key) { values.remove(key); }

        public boolean setupResult(String run, String state, String message) {
            setupStates.put(run, state);
            setupMessages.put(run, message);
            return true;
        }

        public void showWindow(String title, String message, String button) {}
        public void hideWindow() {}
        public void log(String message) {}
        public void status(String message, boolean error) {}
    }

    static Map<String, Object> state(boolean enabled, String state) {
        Map<String, Object> value = new HashMap<>();
        value.put("enabled", enabled);
        value.put("state", state);
        return value;
    }

    static Map<String, Object> profile(boolean enabled) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enabled", enabled);
        Map<String, Object> wake = new LinkedHashMap<>();
        wake.put("model", "ok_nabu");
        wake.put("phrase", "Okay Nabu");
        Map<String, Object> a1 = new LinkedHashMap<>();
        a1.put("slot", 1);
        a1.put("provider", "gemini");
        a1.put("family", "gemini");
        a1.put("voice", "Puck");
        a1.put("wakeWord", wake);
        Map<String, Object> a2 = new LinkedHashMap<>();
        a2.put("slot", 2);
        a2.put("provider", "assist");
        a2.put("family", null);
        a2.put("voice", null);
        a2.put("wakeWord", null);
        out.put("assistants", Arrays.asList(a1, a2));
        return out;
    }

    public static void main(String[] args) {
        Host host = new Host();
        VoiceDemo demo = new VoiceDemo();
        Map<String, Object> on = new LinkedHashMap<>();
        on.put("showVoice", true);
        on.put("voiceAnnouncement", "Waste collection is tomorrow.");
        on.put("voiceAssistant", "Assistant 2");
        on.put("voiceChime", true);
        Map<String, Object> off = Collections.singletonMap("showVoice", false);

        demo.configure(host, on);
        assert host.subscriptions.contains("voice.state");
        assert host.subscriptions.contains("voice.profile");
        assert "Reading".equals(host.values.get("voice_state"));
        assert "Reading".equals(host.values.get("voice_profile"));
        host.stateReads.get(0).onResult(true, state(true, "idle"), null);
        assert "idle".equals(host.values.get("voice_state"));
        host.profileReads.get(0).onResult(true, profile(true), null);
        assert "#1 gemini (Puck) [Okay Nabu] | #2 assist".equals(host.values.get("voice_profile"))
            : host.values.get("voice_profile");

        Map<String, Object> turn = new LinkedHashMap<>();
        turn.put("state", "listening");
        turn.put("assistant", 2);
        demo.onEvent("ks.voice.state", turn);
        assert "listening (Assistant 2)".equals(host.values.get("voice_state"));
        demo.onEvent("ks.voice.interaction", Collections.singletonMap("state", "wrong"));
        assert "listening (Assistant 2)".equals(host.values.get("voice_state"));

        // A read that lands after an event is older than it.
        demo.configure(host, off);
        assert host.subscriptions.isEmpty() && host.values.isEmpty();
        demo.configure(host, on);
        demo.onEvent("ks.voice.state", Collections.singletonMap("state", "responding"));
        host.stateReads.get(1).onResult(true, state(true, "idle"), null);
        assert "responding".equals(host.values.get("voice_state"));

        // A read from before a settings change is stale.
        demo.configure(host, off);
        demo.configure(host, on);
        host.stateReads.get(1).onResult(true, state(true, "processing"), null);
        assert "Reading".equals(host.values.get("voice_state"));
        host.stateReads.get(2).onResult(true, state(false, "idle"), null);
        assert "Voice Satellite is off".equals(host.values.get("voice_state"));

        // A companion screen has no Voice Satellite of its own and still follows the turn it shows.
        demo.configure(host, off);
        demo.configure(host, on);
        Map<String, Object> companion = state(false, "listening");
        companion.put("companion", true);
        companion.put("assistant", 1);
        host.stateReads.get(3).onResult(true, companion, null);
        assert "listening (Assistant 1)".equals(host.values.get("voice_state"));

        // Speak button starts speech, tracks speaking/done events and supports cancelSpeech.
        Map<String, Object> speakBtn = new LinkedHashMap<>();
        speakBtn.put("id", "voiceSpeak");
        speakBtn.put("run", "run-1");
        demo.onEvent("settings.button", speakBtn);
        assert host.subscriptions.contains("voice.speech");
        assert host.calls.size() == 1;
        CommandCall speakCall = host.calls.get(0);
        assert "speak".equals(speakCall.command);
        assert "Waste collection is tomorrow.".equals(speakCall.arguments.get("text"));
        assert "2".equals(speakCall.arguments.get("assistant"));
        assert Boolean.TRUE.equals(speakCall.arguments.get("chime"));
        Map<String, Object> accepted = new LinkedHashMap<>();
        accepted.put("id", "speech_1");
        accepted.put("assistant", 2);
        speakCall.callback.onResult(true, accepted, null);
        assert "Queued (speech_1, Assistant 2)".equals(host.values.get("voice_speech"));

        Map<String, Object> speaking = new LinkedHashMap<>();
        speaking.put("id", "speech_1");
        speaking.put("assistant", 2);
        speaking.put("state", "speaking");
        demo.onEvent("ks.voice.speech", speaking);
        assert "speaking (Assistant 2)".equals(host.values.get("voice_speech"));
        assert "running".equals(host.setupStates.get("run-1"));

        Map<String, Object> cancelBtn = new LinkedHashMap<>();
        cancelBtn.put("id", "voiceCancelSpeech");
        cancelBtn.put("run", "run-2");
        demo.onEvent("settings.button", cancelBtn);
        assert host.calls.size() == 2;
        assert "cancelSpeech".equals(host.calls.get(1).command);
        assert "speech_1".equals(host.calls.get(1).arguments.get("id"));
        host.calls.get(1).callback.onResult(true, Boolean.TRUE, null);
        assert "success".equals(host.setupStates.get("run-2"));

        Map<String, Object> done = new LinkedHashMap<>();
        done.put("id", "speech_1");
        done.put("assistant", 2);
        done.put("state", "done");
        demo.onEvent("ks.voice.speech", done);
        assert "done (Assistant 2)".equals(host.values.get("voice_speech"));
        assert "success".equals(host.setupStates.get("run-1"));

        demo.configure(host, off);
        demo.configure(host, on);
        host.stateReads.get(4).onResult(true, state(false, "idle"), null);
        demo.stop();
        demo.onEvent("ks.voice.state", Collections.singletonMap("state", "listening"));
        assert "Voice Satellite is off".equals(host.values.get("voice_state"));

        Host older = new Host();
        older.older = true;
        VoiceDemo legacy = new VoiceDemo();
        legacy.configure(older, on);
        assert older.stateReads.isEmpty();
        assert "Needs a newer Kiosk Satellite".equals(older.values.get("voice_state"));
        legacy.configure(older, off);
        assert older.values.isEmpty();
    }
}
