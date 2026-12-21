// SPDX-License-Identifier: Apache-2.0
package example.hello;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/** Settings controls including lists, pickers, buttons, plugin choices and action settings, downloads into plugin storage, a floating window, kiosk links and the alarm list, native overlays, actions, live readings, a read-only chart, an Overview status tile, hardware keys, Voice Satellite state, a voice skin, intercom state, alarm state with Snooze and Stop, timers with Start, Pause and Stop, camera frames, barcode scans, a native screensaver of the kiosk's own stats and a music player with a library and a queue. */
public final class HelloWorldPlugin implements KioskPlugin {
    private final HomeAssistantDemo homeAssistant = new HomeAssistantDemo();
    private final StatusTileDemo statusTile = new StatusTileDemo();
    private final KeyDemo keys = new KeyDemo();
    private final VoiceDemo voice = new VoiceDemo();
    private final VoiceSkinDemo voiceSkin = new VoiceSkinDemo();
    private final IntercomDemo intercom = new IntercomDemo();
    private final AlarmDemo alarms = new AlarmDemo();
    private final TimerDemo timers = new TimerDemo();
    private final ListDemo lists = new ListDemo();
    private final ActionDemo actions = new ActionDemo();
    private final LinkDemo links = new LinkDemo();
    private final OverlayDemo overlays = new OverlayDemo(actions);
    private final SetupDemo setup = new SetupDemo();
    private final StorageDemo storage = new StorageDemo();
    private final CameraDemo camera = new CameraDemo();
    private final BarcodeDemo barcode = new BarcodeDemo();
    private final MusicAssistantDemo musicAssistant = new MusicAssistantDemo();
    private final ArchivePlayerDemo archivePlayer = new ArchivePlayerDemo();
    private final StatsDemo stats = new StatsDemo();
    private final ViewDemo views = new ViewDemo();
    private PluginHost host;
    private final ShizukuDemo shizuku = new ShizukuDemo();
    private Map<String, Object> savedSettings;
    private String message;
    private boolean visible;
    private Map<String, Object> screensaverOptions;
    private int greetings;
    private boolean showChart;
    private boolean compactChart;
    private String chartType;
    private double amplitude;
    private String pattern;
    private String seriesColor;
    private ScheduledExecutorService sampler;
    private final List<Long> times = new ArrayList<>();
    private final List<Double> wave = new ArrayList<>();
    private final List<Double> reference = new ArrayList<>();
    private int phase;

    @Override
    public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        actions.start(host);
        links.start(host);
        alarms.start(host);
        timers.start(host);
        overlays.start(host);
        voiceSkin.start(host);
        setup.start(host);
        storage.start(host);
        camera.start(host);
        barcode.start(host);
        musicAssistant.start(host);
        archivePlayer.start(host);
        stats.start(host);
        views.start(host, settings);
        configure(settings);
        shizuku.start(host, settings);
        host.log("Hello World started");
        host.status("Chart readings use simulated data. Shizuku readings come from this device.", false);
        if (Boolean.TRUE.equals(settings.get("showOnStart"))) show();
        // Seed a short simulated history so the chart is useful immediately.
        long now = System.currentTimeMillis();
        for (int i = 39; i >= 0; i--) sample(now - i * 2000L);
        if (showChart) publishChart();
        publishEntities();
        sampler = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "hello-world-demo");
            thread.setDaemon(true);
            return thread;
        });
        sampler.scheduleWithFixedDelay(this::tick, 2, 2, TimeUnit.SECONDS);
    }

    @Override
    public synchronized void configure(Map<String, Object> settings) {
        savedSettings = new LinkedHashMap<>(settings);
        homeAssistant.configure(host, settings);
        message = (String) settings.get("message");
        boolean nextChart = Boolean.TRUE.equals(settings.get("showChart"));
        if (showChart && !nextChart) host.removeSeries("demo");
        showChart = nextChart;
        chartType = "Bar".equals(settings.get("chartType")) ? "bar" : "line";
        compactChart = "Mini".equals(settings.get("chartSize"));
        amplitude = ((Number) settings.get("amplitude")).doubleValue();
        pattern = (String) settings.get("pattern");
        seriesColor = (String) settings.get("seriesColor");
        shizuku.configure(settings);
        statusTile.configure(host, settings);
        keys.configure(host, settings);
        voice.configure(host, settings);
        intercom.configure(host, settings);
        alarms.configure(settings);
        timers.configure(settings);
        lists.configure(host, settings);
        actions.configure(settings);
        links.configure(settings);
        setup.configure(settings);
        stats.configure(settings);
        archivePlayer.configure(settings);
        musicAssistant.configure(settings);
        views.configure(settings);
        Map<String, Object> nextScreensaver = DvdScreensaver.options(settings);
        if (!nextScreensaver.equals(screensaverOptions)) {
            host.publishScreensaverAsset("dvd", "DVD Logo", "dvd/index.html", nextScreensaver);
            screensaverOptions = nextScreensaver;
        }
        // The next tick publishes chart edits without creating extra update bursts.
        if (visible) show();
        publishEntities();
    }

    private synchronized void tick() {
        if (host == null) return;
        shizuku.tick();
        if (!showChart) return;
        try {
            long now = System.currentTimeMillis();
            if (!times.isEmpty() && now <= times.get(times.size() - 1)) return;
            sample(now);
            publishChart();
            publishEntities();
        } catch (RuntimeException error) {
            host.status("Could not update the demo chart: " + error.getMessage(), true);
        }
    }

    private void sample(long time) {
        double position = (phase++ % 40) / 40.0;
        double value = "Triangle".equals(pattern)
            ? 1 - Math.abs(2 * position - 1)
            : (Math.sin(position * Math.PI * 2) + 1) / 2;
        times.add(time);
        double sampleValue = amplitude * value;
        wave.add(sampleValue);
        reference.add(amplitude * .5);
        if (times.size() > 120) { times.remove(0); wave.remove(0); reference.remove(0); }
        views.updateWaveSample(sampleValue, times.size());
    }

    private void publishEntities() {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("unit", "%"); metadata.put("stateClass", "measurement"); metadata.put("accuracyDecimals", 2);
        Double value = showChart && !wave.isEmpty() ? wave.get(wave.size() - 1) : null;
        host.publishSensor("wave", "Simulated wave", metadata, value);
        host.publishTextSensor("status", "Demo status", showChart ? "Chart running" : "Chart hidden");
        host.publishBinarySensor("chart_active", "Demo chart active", "", showChart);
        host.publishSwitch("chart", "Demo chart", showChart);
        host.publishSelect("pattern", "Demo pattern", new String[] {"Sine", "Triangle"}, pattern);
        host.publishNumber("amplitude", "Demo amplitude", amplitudeMetadata(), amplitude);
        // The same entities appear as local readings, even without Home Assistant.
        Map<String, Object> countMetadata = new LinkedHashMap<>();
        countMetadata.put("accuracyDecimals", 0);
        host.publishSensor("samples", "Samples in history", countMetadata, (double) times.size());
        host.publishTextSensor("summary", "Sample details",
            "Pattern: " + pattern + "\nHistory: up to 120 samples\nInterval: 2 seconds");
    }

    /** The same range as the Amplitude setting, so Home Assistant shows the same slider. */
    private static Map<String, Object> amplitudeMetadata() {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("min", 0); metadata.put("max", 100); metadata.put("step", 5);
        metadata.put("unit", "%"); metadata.put("mode", "slider");
        return metadata;
    }

    private void publishChart() {
        Map<String, Object> chart = new LinkedHashMap<>();
        chart.put("title", "Simulated activity");
        chart.put("unit", "%");
        chart.put("compact", compactChart);
        chart.put("type", chartType);
        chart.put("timestamps", new ArrayList<>(times));
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("name", "Wave"); first.put("color", seriesColor); first.put("values", new ArrayList<>(wave));
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("name", "Reference"); second.put("values", new ArrayList<>(reference));
        chart.put("series", Arrays.asList(first, second));
        host.publishSeries("demo", chart);
    }

    @Override
    public synchronized void execute(String command, Map<String, Object> arguments) {
        if ("show".equals(command)) show();
        else if ("showOverlayBar".equals(command)) overlays.showBar();
        else if ("hideOverlayBar".equals(command)) overlays.hideBar();
        else if ("showFullOverlay".equals(command)) overlays.showFull();
        else if ("showGlow".equals(command)) overlays.showGlow();
        else if ("hideGlow".equals(command)) overlays.hideGlow();
        else if ("toggleEntity".equals(command)) homeAssistant.toggle();
        else if ("showCameraPreview".equals(command)) camera.show();
        else if ("hideCameraPreview".equals(command)) camera.hide();
        else if ("scanCode".equals(command)) barcode.scan();
        else if ("playPauseMusicAssistant".equals(command)) musicAssistant.playPause();
        else if ("useStatsScreensaver".equals(command)) stats.useScreensaver();
        else if ("restoreScreensaver".equals(command)) stats.restoreScreensaver();
        else if ("openNextAlarm".equals(command)) links.openNextAlarm();
        else if ("hideAlarms".equals(command)) links.hideAlarms();
        else if ("openHelloBoard".equals(command)) views.openView(ViewDemo.BOARD_ID, commandArgs(arguments), null);
        else if ("openHelloCanvas".equals(command)) views.openView(ViewDemo.CANVAS_ID, commandArgs(arguments), null);
        else if ("openHelloPulse".equals(command)) views.openView(ViewDemo.TEMPLATE_ID, commandArgs(arguments), null);
        else if ("pulseBoost".equals(command)) views.boostPulse();
        else if ("hide".equals(command)) {
            visible = false;
            host.hideWindow();
        } else throw new IllegalArgumentException("Unknown command: " + command);
    }

    @Override
    public synchronized void onEvent(String event, Map<String, Object> payload) {
        homeAssistant.onEvent(event, payload);
        keys.onEvent(event, payload);
        voice.onEvent(event, payload);
        voiceSkin.onEvent(event, payload);
        intercom.onEvent(event, payload);
        alarms.onEvent(event, payload);
        timers.onEvent(event, payload);
        setup.onEvent(event, payload);
        storage.onEvent(event, payload);
        actions.onEvent(event, payload);
        links.onEvent(event, payload);
        camera.onEvent(event, payload);
        musicAssistant.onEvent(event, payload);
        stats.onEvent(event, payload);
        views.onEvent(event, payload);
        if ("shizuku.state".equals(event)) {
            shizuku.stateChanged();
        } else if ("window.action".equals(event)) {
            greetings++;
            show();
        } else if ("window.closed".equals(event)) visible = false;
        else if ("switch.chart".equals(event)) {
            Object on = payload.get("on");
            if (!(on instanceof Boolean)) throw new IllegalArgumentException("Chart switch requires a boolean");
            Map<String, Object> next = new LinkedHashMap<>(savedSettings);
            next.put("showChart", on);
            configure(next);
            host.saveSettings(next);
        } else if ("number.amplitude".equals(event)) {
            Object value = payload.get("value");
            if (!(value instanceof Number)) throw new IllegalArgumentException("Amplitude requires a number");
            // An automation can set any value in the range, so snap it to the setting's step.
            long applied = Math.max(0, Math.min(100, Math.round(((Number) value).doubleValue() / 5) * 5));
            Map<String, Object> next = new LinkedHashMap<>(savedSettings);
            next.put("amplitude", applied);
            configure(next);
            host.saveSettings(next);
        } else if ("select.pattern".equals(event)) {
            Object option = payload.get("option");
            if (!"Sine".equals(option) && !"Triangle".equals(option)) throw new IllegalArgumentException("Unknown pattern");
            Map<String, Object> next = new LinkedHashMap<>(savedSettings);
            next.put("pattern", option);
            configure(next);
            host.saveSettings(next);
        }
    }

    private void show() {
        visible = true;
        host.showWindow("Hello World", message + (greetings == 0 ? "" : "\nGreetings: " + greetings), "Say hello");
    }

    private static List<String> commandArgs(Map<String, Object> arguments) {
        if (arguments == null) return java.util.Collections.emptyList();
        Object raw = arguments.get("args");
        if (!(raw instanceof List<?>)) return java.util.Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (Object item : (List<?>) raw) {
            if (item instanceof String && !((String) item).isEmpty()) out.add((String) item);
        }
        return out;
    }

    @Override
    public synchronized void stop() {
        // KS revokes the host and removes its windows, charts and entities before stop.
        shizuku.stop();
        homeAssistant.stop();
        statusTile.stop();
        keys.stop();
        voice.stop();
        voiceSkin.stop();
        intercom.stop();
        alarms.stop();
        timers.stop();
        overlays.stop();
        actions.stop();
        links.stop();
        setup.stop();
        storage.stop();
        camera.stop();
        barcode.stop();
        musicAssistant.stop();
        archivePlayer.stop();
        stats.stop();
        views.stop();
        if (sampler != null) { sampler.shutdownNow(); sampler = null; }
        times.clear(); wave.clear(); reference.clear(); phase = 0;
        visible = false;
        showChart = false;
        screensaverOptions = null;
        host = null;
    }
}
