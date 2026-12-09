// SPDX-License-Identifier: Apache-2.0
package me.jxl.kiosk.plugins.hello;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Follows the timers this kiosk shows, its own and the ones other kiosks share, with timers.state. The Start button
 * calls startTimer. Pause or resume, Add a minute and Stop read the list with getTimers and change a timer with
 * controlTimer and setTimerRemaining.
 */
final class TimerDemo {
    /** The longest a timer runs, a day less a second. */
    private static final int MAX_SECONDS = 86399;

    private PluginHost host;
    private boolean watching;
    private int generation;
    private boolean live;

    synchronized void start(PluginHost host) { this.host = host; }

    synchronized void configure(Map<String, Object> settings) {
        if (host == null) return;
        boolean next = Boolean.TRUE.equals(settings.get("showTimers"));
        if (next == watching) return;
        watching = next;
        generation++;
        live = false;
        if (!watching) {
            try { host.unsubscribe("timers.state"); } catch (IllegalArgumentException olderHost) {}
            host.removeTextSensor("timers");
            return;
        }
        try {
            host.subscribe("timers.state");
        } catch (IllegalArgumentException olderHost) {
            host.publishTextSensor("timers", "Timers", "Needs a newer Kiosk Satellite");
            return;
        }
        host.publishTextSensor("timers", "Timers", "Reading");
        int current = generation;
        host.executeCommand("getTimers", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
            synchronized (TimerDemo.this) {
                // A later event is newer than this read, and a settings change makes it stale.
                if (host == null || current != generation || live) return;
                if (ok && data instanceof Map) show((Map<?, ?>) data);
                else host.publishTextSensor("timers", "Timers", "Not available");
            }
        });
    }

    synchronized void onEvent(String event, Map<String, Object> payload) {
        if (host == null) return;
        if (watching && "ks.timers.state".equals(event)) {
            live = true;
            show(payload);
            return;
        }
        Object run = payload.get("run");
        Object id = payload.get("id");
        if (!"settings.button".equals(event) || !(run instanceof String)) return;
        PluginHost current = host;
        try {
            if ("timerStart".equals(id)) {
                // Seconds go as text, like setVolume's percent.
                Map<String, Object> minute = new HashMap<>();
                minute.put("seconds", "60");
                minute.put("name", "Hello World");
                current.executeCommand("startTimer", minute, (ok, data, error) -> report(current, (String) run, ok, error));
            } else if ("timerToggle".equals(id) || "timerAddMinute".equals(id) || "timerStop".equals(id)) {
                String button = (String) id;
                current.executeCommand("getTimers", Collections.<String, Object>emptyMap(), (ok, data, error) -> {
                    if (!ok || !(data instanceof Map)) { report(current, (String) run, false, error); return; }
                    Map<String, Object> change = change(button, ((Map<?, ?>) data).get("timers"));
                    if (change == null) { report(current, (String) run, false, "No timer for that"); return; }
                    current.executeCommand(change.containsKey("seconds") ? "setTimerRemaining" : "controlTimer", change,
                        (done, none, why) -> report(current, (String) run, done, why));
                });
            }
        } catch (UnsupportedOperationException | LinkageError olderHost) {
            current.setupResult((String) run, "error", "Needs a newer Kiosk Satellite");
        }
    }

    private static void report(PluginHost host, String run, boolean ok, String error) {
        host.setupResult(run, ok ? "success" : "error", ok ? "Done." : error);
    }

    /**
     * What a button sends for the first timer it applies to, or null when there is none. The list has the ringing
     * timers first, so Stop ends a ring before it cancels a running timer.
     */
    static Map<String, Object> change(String button, Object timers) {
        if (!(timers instanceof List)) return null;
        for (Object item : (List<?>) timers) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> timer = (Map<?, ?>) item;
            Object id = timer.get("id");
            if (!(id instanceof String)) continue;
            boolean finished = Boolean.TRUE.equals(timer.get("finished"));
            Map<String, Object> change = new HashMap<>();
            change.put("id", id);
            if ("timerStop".equals(button)) {
                change.put("action", finished ? "dismiss" : "cancel");
            } else if ("timerToggle".equals(button)) {
                if (finished) continue;
                change.put("action", Boolean.TRUE.equals(timer.get("active")) ? "pause" : "resume");
            } else {
                Object remaining = timer.get("remaining");
                if (!Boolean.TRUE.equals(timer.get("canEdit")) || !(remaining instanceof Number)) continue;
                change.put("seconds", String.valueOf(Math.min(MAX_SECONDS, ((Number) remaining).intValue() + 60)));
            }
            return change;
        }
        return null;
    }

    /** Shows each timer with what it does and the kiosk that shares it. */
    private void show(Map<?, ?> state) {
        StringBuilder value = new StringBuilder();
        Object timers = state.get("timers");
        if (timers instanceof List) {
            for (Object item : (List<?>) timers) {
                if (!(item instanceof Map)) continue;
                Map<?, ?> timer = (Map<?, ?>) item;
                Object name = timer.get("name");
                Object origin = timer.get("origin");
                if (value.length() > 0) value.append(", ");
                value.append(name instanceof String && !((String) name).isEmpty() ? name : "Timer")
                    .append(Boolean.TRUE.equals(timer.get("finished")) ? " ringing"
                        : Boolean.TRUE.equals(timer.get("active")) ? " running" : " paused");
                if (origin instanceof String && !((String) origin).isEmpty()) value.append(" from ").append(origin);
            }
        }
        if (value.length() == 0) value.append("No timers");
        host.publishTextSensor("timers", "Timers", value.substring(0, Math.min(512, value.length())));
    }

    synchronized void stop() {
        host = null;
        watching = false;
        live = false;
        generation++;
    }
}
