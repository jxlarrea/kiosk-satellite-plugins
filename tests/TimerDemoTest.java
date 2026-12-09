// SPDX-License-Identifier: Apache-2.0
package me.jxl.kiosk.plugins.hello;

import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;

public final class TimerDemoTest {
    static final class Host implements PluginHost {
        final Set<String> subscriptions = new HashSet<>();
        final Map<String, String> values = new HashMap<>();
        final List<CommandCallback> reads = new ArrayList<>();
        final List<String> ran = new ArrayList<>();
        final List<String> results = new ArrayList<>();
        boolean older;
        String refuse;
        /** What getTimers answers at once. Null leaves the read waiting in reads. */
        Map<String, Object> timers;
        public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            if ("getTimers".equals(command)) {
                if (timers == null) reads.add(callback);
                else callback.onResult(true, timers, null);
                return;
            }
            ran.add(command + " " + new TreeMap<>(arguments));
            if (command.equals(refuse)) callback.onResult(false, null, "Voice Satellite is off");
            else callback.onResult(true, null, null);
        }
        public boolean setupResult(String run, String state, String message) { results.add(run + " " + state + " " + message); return true; }
        public void subscribe(String event) { if (older) throw new IllegalArgumentException("Unknown KS event"); subscriptions.add(event); }
        public void unsubscribe(String event) { if (older) throw new IllegalArgumentException("Unknown KS event"); subscriptions.remove(event); }
        public void publishTextSensor(String key, String name, String value) { assert value.length() <= 512; values.put(key, value); }
        public void removeTextSensor(String key) { values.remove(key); }
        public void showWindow(String title, String message, String button) {}
        public void hideWindow() {}
        public void log(String message) {}
    }

    static Map<String, Object> timer(String id, String name, int remaining, boolean active, boolean finished, String origin, boolean canEdit) {
        Map<String, Object> value = new HashMap<>();
        value.put("id", id); value.put("name", name); value.put("remaining", remaining); value.put("duration", 300);
        value.put("active", active); value.put("finished", finished); value.put("origin", origin); value.put("canEdit", canEdit);
        value.put("endsAt", active ? (Object) 1765000000000L : null);
        return value;
    }

    @SafeVarargs
    static Map<String, Object> state(Map<String, Object>... timers) {
        Map<String, Object> value = new HashMap<>();
        value.put("canStart", true); value.put("now", 1764999760000L); value.put("timers", Arrays.asList(timers));
        return value;
    }

    static Map<String, Object> settings(boolean show) {
        return Collections.<String, Object>singletonMap("showTimers", show);
    }

    static Map<String, Object> press(String id, String run) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("id", id); payload.put("run", run);
        return payload;
    }

    public static void main(String[] args) {
        Host host = new Host();
        TimerDemo demo = new TimerDemo();
        demo.start(host);
        demo.configure(settings(true));
        assert host.subscriptions.contains("timers.state");
        assert "Reading".equals(host.values.get("timers"));
        host.reads.get(0).onResult(true, state(), null);
        assert "No timers".equals(host.values.get("timers"));

        // Own and shared timers show with what they do, the ringing ones first as KS lists them.
        Map<String, Object> oven = timer("shared:k2/t9", "Oven", 0, false, true, "Kitchen", false);
        Map<String, Object> tea = timer("t1", "Tea", 240, true, false, "", true);
        Map<String, Object> eggs = timer("t2", "", 90, false, false, "", true);
        demo.onEvent("ks.timers.state", state(oven, tea, eggs));
        assert "Oven ringing from Kitchen, Tea running, Timer paused".equals(host.values.get("timers")) : host.values;

        // Start sends its seconds as text and answers on the settings page.
        demo.onEvent("settings.button", press("timerStart", "r1"));
        host.refuse = "startTimer";
        demo.onEvent("settings.button", press("timerStart", "r2"));
        assert host.ran.equals(Arrays.asList("startTimer {name=Hello World, seconds=60}", "startTimer {name=Hello World, seconds=60}")) : host.ran;
        assert host.results.equals(Arrays.asList("r1 success Done.", "r2 error Voice Satellite is off")) : host.results;

        // The other buttons read the list first. Stop ends a ring before it cancels, and the rest skip the ringing timer.
        host.ran.clear();
        host.results.clear();
        host.timers = state(oven, tea, eggs);
        demo.onEvent("settings.button", press("timerStop", "r3"));
        demo.onEvent("settings.button", press("timerToggle", "r4"));
        demo.onEvent("settings.button", press("timerAddMinute", "r5"));
        host.timers = state(eggs);
        demo.onEvent("settings.button", press("timerStop", "r6"));
        demo.onEvent("settings.button", press("timerToggle", "r7"));
        assert host.ran.equals(Arrays.asList(
            "controlTimer {action=dismiss, id=shared:k2/t9}",
            "controlTimer {action=pause, id=t1}",
            "setTimerRemaining {id=t1, seconds=300}",
            "controlTimer {action=cancel, id=t2}",
            "controlTimer {action=resume, id=t2}")) : host.ran;

        // With nothing to change, or only a ring, the button says so. Other buttons are left alone.
        host.ran.clear();
        host.results.clear();
        host.timers = state(oven);
        demo.onEvent("settings.button", press("timerToggle", "r8"));
        demo.onEvent("settings.button", press("timerAddMinute", "r9"));
        host.timers = state();
        demo.onEvent("settings.button", press("timerStop", "r10"));
        demo.onEvent("settings.button", press("alarmStop", "r11"));
        assert host.ran.isEmpty() : host.ran;
        assert host.results.equals(Arrays.asList("r8 error No timer for that", "r9 error No timer for that", "r10 error No timer for that")) : host.results;

        // A day less a second is the longest a timer runs.
        assert "86399".equals(TimerDemo.change("timerAddMinute", Arrays.asList(timer("t3", "", 86390, true, false, "", true))).get("seconds"));

        // A read from before a settings change is stale, and an event wins over an older read.
        host.timers = null;
        demo.configure(settings(false));
        assert host.subscriptions.isEmpty() && !host.values.containsKey("timers");
        demo.configure(settings(true));
        demo.onEvent("ks.timers.state", state(tea));
        host.reads.get(1).onResult(true, state(), null);
        assert "Tea running".equals(host.values.get("timers"));

        demo.stop();
        demo.onEvent("ks.timers.state", state());
        assert "Tea running".equals(host.values.get("timers"));

        Host older = new Host();
        older.older = true;
        TimerDemo legacy = new TimerDemo();
        legacy.start(older);
        legacy.configure(settings(true));
        assert older.reads.isEmpty();
        assert "Needs a newer Kiosk Satellite".equals(older.values.get("timers"));
    }
}
