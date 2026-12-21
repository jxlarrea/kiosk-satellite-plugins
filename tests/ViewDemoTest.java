// SPDX-License-Identifier: Apache-2.0
package example.hello;

import java.util.*;
import me.jxl.kiosk.plugins.KsViewHeader;
import me.jxl.kiosk.plugins.PluginHost;
import me.jxl.kiosk.plugins.PluginViewFactory;

/** Checks view registration, live template data, header builders and open commands without a device. */
public final class ViewDemoTest {
    static final class Host implements PluginHost {
        final Map<String, PluginViewFactory> views = new LinkedHashMap<>();
        final Map<String, Map<String, Object>> cardData = new LinkedHashMap<>();
        final Map<String, String> textSensors = new LinkedHashMap<>();
        String lastCommand;
        Map<String, Object> lastParams;
        String setupRun;
        String setupState;
        String setupMessage;
        boolean older;

        @Override
        public void registerView(String key, PluginViewFactory factory) {
            if (older) throw new UnsupportedOperationException("Plugin views are unavailable");
            assert key != null && factory != null;
            views.put(key, factory);
        }

        @Override
        public void unregisterView(String key) {
            views.remove(key);
        }

        @Override
        public void publishCardData(String key, Map<String, Object> data) {
            cardData.put(key, new LinkedHashMap<>(data));
        }

        @Override
        public void publishTextSensor(String key, String name, String state) {
            textSensors.put(key, state);
        }

        @Override
        public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            lastCommand = command;
            lastParams = new LinkedHashMap<>(arguments);
            if (callback != null) callback.onResult(true, null, null);
        }

        @Override
        public boolean setupResult(String run, String state, String message) {
            setupRun = run;
            setupState = state;
            setupMessage = message;
            return true;
        }

        @Override public void showWindow(String title, String message, String button) {}
        @Override public void hideWindow() {}
        @Override public void log(String message) {}
        @Override public void status(String message, boolean error) {}
    }

    public static void main(String[] args) {
        Host host = new Host();
        ViewDemo demo = new ViewDemo();
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("viewHeadline", "Kitchen hub");
        settings.put("viewAccentColor", "#00BFA5");
        settings.put("viewTargetSpeed", 75);

        demo.start(host, settings);
        assert host.views.containsKey(ViewDemo.BOARD);
        assert host.views.containsKey(ViewDemo.CANVAS);
        assert host.views.size() == 2;

        Map<String, Object> pulse = host.cardData.get("pulse");
        assert pulse != null;
        assert "Kitchen hub".equals(pulse.get("headline"));
        assert Integer.valueOf(75).equals(pulse.get("targetSpeed"));
        assert Integer.valueOf(4).equals(pulse.get("tasksTotal"));
        assert Integer.valueOf(1).equals(pulse.get("tasksDone"));
        assert "3 views ready".equals(host.textSensors.get("view_state"));

        demo.updateWaveSample(82.44, 48);
        pulse = host.cardData.get("pulse");
        assert Double.valueOf(82.4).equals(pulse.get("wave"));
        assert Integer.valueOf(48).equals(pulse.get("samples"));

        demo.boostPulse();
        pulse = host.cardData.get("pulse");
        assert Integer.valueOf(1).equals(pulse.get("boosts"));
        assert host.textSensors.get("view_activity").contains("Pulse boost #1");

        Map<String, Object> btn = new LinkedHashMap<>();
        btn.put("id", "openBoardView");
        btn.put("run", "run-1");
        demo.onEvent("settings.button", btn);
        assert "openPluginView".equals(host.lastCommand);
        assert ViewDemo.BOARD_ID.equals(host.lastParams.get("id"));
        assert "run-1".equals(host.setupRun) && "success".equals(host.setupState);

        demo.openView(ViewDemo.CANVAS_ID, Arrays.asList("waves"), null);
        assert ViewDemo.CANVAS_ID.equals(host.lastParams.get("id"));
        assert Arrays.asList("waves").equals(host.lastParams.get("args"));

        KsViewHeader header = KsViewHeader.create()
            .trail("Solar balance")
            .canGoBack(true)
            .addTab("overview", "Overview", "mdi:compass-outline")
            .addAction("add", "Add item", "mdi:plus", true);
        assert "Solar balance".equals(header.trail());
        assert header.canGoBack();
        assert header.tabs() != null && header.tabs().size() == 1;
        assert header.actions() != null && header.actions().size() == 1;
        assert Boolean.TRUE.equals(header.actions().get(0).get("primary"));

        demo.stop();

        Host older = new Host();
        older.older = true;
        ViewDemo fallback = new ViewDemo();
        fallback.start(older, settings);
        assert older.views.isEmpty();
        assert older.textSensors.get("view_state").contains("newer Kiosk Satellite");

        System.out.println("View demo tests passed.");
    }
}
