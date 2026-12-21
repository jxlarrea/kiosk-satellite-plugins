// SPDX-License-Identifier: Apache-2.0
package example.hello;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import me.jxl.kiosk.plugins.KsTheme;
import me.jxl.kiosk.plugins.KsViewContext;
import me.jxl.kiosk.plugins.KsViewHeader;
import me.jxl.kiosk.plugins.PluginHost;
import me.jxl.kiosk.plugins.PluginViewFactory;

/**
 * Full-screen plugin views registered for Compass navigation, Quick Controls,
 * gestures and ks://view links:
 *
 * - hello-board: standard host chrome with centered mode tabs, header actions,
 *   live active-user switching, responsive roomy/short/narrow layout, a
 *   scrollable checklist with a sub-step detail page (trail + Back button) and
 *   horizontal controls that claim touches so Compass swipes stay clean.
 * - hello-canvas: full-bleed animated canvas rendered behind translucent
 *   floating header pills, using headerInsetDp to clear the floating header and
 *   claiming touches only on its center interactive pad.
 * - hello-template: declarative JSON template view (assets/views/hello-template.json)
 *   fed with live data through publishCardData("pulse", ...).
 */
final class ViewDemo {
    static final String BOARD = "hello-board";
    static final String CANVAS = "hello-canvas";
    static final String TEMPLATE = "hello-template";
    static final String BOARD_ID = "hello-world/" + BOARD;
    static final String CANVAS_ID = "hello-world/" + CANVAS;
    static final String TEMPLATE_ID = "hello-world/" + TEMPLATE;

    static final class TaskItem {
        final String id;
        final String title;
        final String area;
        final String notes;
        boolean done;

        TaskItem(String id, String title, String area, String notes, boolean done) {
            this.id = id;
            this.title = title;
            this.area = area;
            this.notes = notes;
            this.done = done;
        }
    }

    private PluginHost host;
    private String headline = "Household hub";
    private String accentHex = "#1976D2";
    private int targetSpeed = 60;
    private int boosts;
    private double latestWave = 50.0;
    private int sampleCount;
    private String activeViewSummary = "Idle";
    private String lastActivity = "Open Hello Board, Hello Canvas or Hello Pulse";
    private final List<TaskItem> tasks = new ArrayList<>();
    private int addedCounter = 1;
    private int controlSlider = 65;
    private int scrubPercent = 40;

    private BoardHolder liveBoard;
    private CanvasHolder liveCanvas;

    ViewDemo() {
        resetTasksLocked();
    }

    private void resetTasksLocked() {
        tasks.clear();
        tasks.add(new TaskItem(
            "morning",
            "Check morning scenes",
            "Living room",
            "Verify blinds, climate schedule and kitchen brightness for the active household profile.",
            true));
        tasks.add(new TaskItem(
            "garden",
            "Inspect patio irrigation",
            "Garden",
            "Review moisture readings and confirm the evening watering window.",
            false));
        tasks.add(new TaskItem(
            "energy",
            "Review solar balance",
            "Utility",
            "Check battery reserve before peak tariff hours start.",
            false));
        tasks.add(new TaskItem(
            "security",
            "Verify entry sensors",
            "Perimeter",
            "Confirm garage, patio and front entry contact sensors report closed.",
            false));
        addedCounter = 1;
        controlSlider = 65;
        scrubPercent = 40;
    }

    synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        applySettingsLocked(settings);
        try {
            host.registerView(BOARD, new BoardFactory());
            host.registerView(CANVAS, new CanvasFactory());
            activeViewSummary = "3 views ready";
        } catch (UnsupportedOperationException | LinkageError olderHost) {
            activeViewSummary = "Plugin views need a newer Kiosk Satellite";
        }
        publishTelemetryLocked();
        publishPulseDataLocked();
    }

    synchronized void configure(Map<String, Object> settings) {
        applySettingsLocked(settings);
        publishPulseDataLocked();
        final BoardHolder board = liveBoard;
        final CanvasHolder canvas = liveCanvas;
        if (board != null) board.postRefresh();
        if (canvas != null) canvas.postRefresh();
    }

    private void applySettingsLocked(Map<String, Object> settings) {
        if (settings == null) return;
        Object rawHeadline = settings.get("viewHeadline");
        if (rawHeadline instanceof String && !((String) rawHeadline).trim().isEmpty()) {
            headline = ((String) rawHeadline).trim();
        } else {
            headline = "Household hub";
        }
        Object rawAccent = settings.get("viewAccentColor");
        if (rawAccent instanceof String && ((String) rawAccent).startsWith("#")) {
            accentHex = (String) rawAccent;
        } else {
            accentHex = "#1976D2";
        }
        Object rawSpeed = settings.get("viewTargetSpeed");
        if (rawSpeed instanceof Number) {
            targetSpeed = Math.max(10, Math.min(100, ((Number) rawSpeed).intValue()));
        } else {
            targetSpeed = 60;
        }
    }

    synchronized void updateWaveSample(double waveValue, int samples) {
        latestWave = Math.round(waveValue * 10.0) / 10.0;
        sampleCount = samples;
        publishPulseDataLocked();
    }

    synchronized void boostPulse() {
        boosts++;
        lastActivity = "Pulse boost #" + boosts;
        publishTelemetryLocked();
        publishPulseDataLocked();
    }

    synchronized void openView(String viewId, List<String> args, String runId) {
        PluginHost current = host;
        if (current == null) return;
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("id", viewId);
        if (args != null && !args.isEmpty()) {
            params.put("args", new ArrayList<>(args));
        }
        try {
            current.executeCommand("openPluginView", params, (ok, data, error) -> {
                recordActivity("Open " + viewId + ": " + (ok ? "shown" : error));
                if (runId != null) {
                    current.setupResult(runId, ok ? "success" : "error", ok ? "Opened " + viewId + "." : error);
                }
            });
        } catch (UnsupportedOperationException | LinkageError olderHost) {
            if (runId != null) {
                current.setupResult(runId, "error", "This Kiosk Satellite version does not support plugin views.");
            }
        }
    }

    synchronized void onEvent(String event, Map<String, Object> payload) {
        if ("settings.button".equals(event) && payload != null) {
            Object id = payload.get("id");
            Object run = payload.get("run");
            String runId = run instanceof String ? (String) run : null;
            if ("openBoardView".equals(id)) {
                openView(BOARD_ID, Collections.emptyList(), runId);
            } else if ("openCanvasView".equals(id)) {
                openView(CANVAS_ID, Collections.emptyList(), runId);
            } else if ("openPulseView".equals(id)) {
                openView(TEMPLATE_ID, Collections.emptyList(), runId);
            }
        } else if ("view.action".equals(event) && payload != null) {
            recordActivity("Template action: " + payload.get("action"));
        }
    }

    synchronized void stop() {
        liveBoard = null;
        liveCanvas = null;
        host = null;
    }

    private synchronized void recordViewState(String state, String activity) {
        if (state != null) activeViewSummary = state;
        if (activity != null) lastActivity = activity;
        publishTelemetryLocked();
        publishPulseDataLocked();
    }

    private synchronized void recordActivity(String activity) {
        lastActivity = activity;
        publishTelemetryLocked();
        publishPulseDataLocked();
    }

    private void publishTelemetryLocked() {
        if (host == null) return;
        try {
            host.publishTextSensor("view_state", "Active view state", activeViewSummary);
            host.publishTextSensor("view_activity", "Last view interaction", lastActivity);
        } catch (RuntimeException ignored) {}
    }

    private void publishPulseDataLocked() {
        if (host == null) return;
        try {
            int doneCount = 0;
            List<Map<String, Object>> taskRows = new ArrayList<>();
            for (TaskItem item : tasks) {
                if (item.done) doneCount++;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", item.id);
                row.put("title", item.title);
                row.put("area", item.area);
                row.put("done", item.done);
                taskRows.add(row);
            }
            Map<String, Object> pulse = new LinkedHashMap<>();
            pulse.put("headline", headline);
            pulse.put("wave", latestWave);
            pulse.put("waveRatio", Math.max(0.0, Math.min(1.0, latestWave / 100.0)));
            pulse.put("samples", sampleCount);
            pulse.put("boosts", boosts);
            pulse.put("targetSpeed", targetSpeed);
            pulse.put("speedRatio", targetSpeed / 100.0);
            pulse.put("tasksDone", doneCount);
            pulse.put("tasksTotal", tasks.size());
            pulse.put("tasksRatio", tasks.isEmpty() ? 0.0 : ((double) doneCount / tasks.size()));
            pulse.put("tasks", taskRows);
            pulse.put("activeView", activeViewSummary);
            pulse.put("lastActivity", lastActivity);
            host.publishCardData("pulse", pulse);
        } catch (LinkageError | RuntimeException ignored) {}
    }

    synchronized void openKioskLink(String url) {
        PluginHost current = host;
        if (current == null) return;
        try {
            current.executeCommand("openKioskLink", Collections.singletonMap("url", url),
                (ok, data, error) -> recordActivity("Link " + url + ": " + (ok ? "opened" : error)));
        } catch (LinkageError | RuntimeException ignored) {}
    }

    private static BoardHolder boardFrom(View view) {
        Object tag = view != null ? view.getTag() : null;
        return tag instanceof BoardHolder ? (BoardHolder) tag : null;
    }

    private static CanvasHolder canvasFrom(View view) {
        Object tag = view != null ? view.getTag() : null;
        return tag instanceof CanvasHolder ? (CanvasHolder) tag : null;
    }

    static int parseHexColor(String hex, int fallback) {
        if (hex == null) return fallback;
        try {
            return Color.parseColor(hex);
        } catch (IllegalArgumentException bad) {
            return fallback;
        }
    }

    private static Drawable icon(KsTheme theme, String name, String role) {
        try {
            return theme.icon(name, role);
        } catch (LinkageError | RuntimeException ignored) {
            return null;
        }
    }

    private static String userField(Map<String, Object> user, String key, String fallback) {
        if (user == null) return fallback;
        Object v = user.get(key);
        return v instanceof String && !((String) v).trim().isEmpty() ? ((String) v).trim() : fallback;
    }

    private static void safeTap(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ignored) {}
    }

    // ── View 1: Hello Board (standard chrome, Java View) ───────────────────

    private final class BoardFactory implements PluginViewFactory {
        @Override
        public View create(Context context, KsTheme theme, KsViewContext viewContext) {
            BoardHolder holder = new BoardHolder(context, theme, viewContext);
            synchronized (ViewDemo.this) {
                liveBoard = holder;
            }
            holder.rebuild();
            return holder.root;
        }

        @Override
        public void onShow(View view, List<String> args) {
            BoardHolder holder = boardFrom(view);
            if (holder == null) return;
            holder.onShow(args);
        }

        @Override
        public void onHide(View view) {
            recordViewState("Hello Board hidden", null);
        }

        @Override
        public void onThemeChanged(View view, KsTheme theme) {
            BoardHolder holder = boardFrom(view);
            if (holder != null) holder.onThemeChanged(theme);
        }

        @Override
        public void onUserChanged(View view, Map<String, Object> user) {
            BoardHolder holder = boardFrom(view);
            if (holder != null) holder.onUserChanged(user);
        }

        @Override
        public void onLayoutChanged(View view, KsViewContext viewContext) {
            BoardHolder holder = boardFrom(view);
            if (holder != null) holder.rebuild();
        }

        @Override
        public void onTabSelected(View view, String tabId) {
            BoardHolder holder = boardFrom(view);
            if (holder != null) holder.onTabSelected(tabId);
        }

        @Override
        public void onAction(View view, String actionId) {
            BoardHolder holder = boardFrom(view);
            if (holder != null) holder.onAction(actionId);
        }

        @Override
        public boolean onBack(View view) {
            BoardHolder holder = boardFrom(view);
            return holder != null && holder.onBack();
        }

        @Override
        public void onDestroy(View view) {
            synchronized (ViewDemo.this) {
                if (liveBoard != null && liveBoard.root == view) {
                    liveBoard = null;
                }
            }
        }
    }

    private final class BoardHolder {
        final Context context;
        final FrameLayout root;
        final KsViewContext viewContext;
        KsTheme theme;
        String activeTab;
        Map<String, Object> activeUser;
        List<String> lastArgs = Collections.emptyList();
        TaskItem inspectedTask;

        BoardHolder(Context context, KsTheme theme, KsViewContext viewContext) {
            this.context = context;
            this.theme = theme;
            this.viewContext = viewContext;
            this.activeTab = viewContext.activeTab() != null ? viewContext.activeTab() : "overview";
            this.activeUser = viewContext.activeUser();
            this.root = new FrameLayout(context);
            this.root.setTag(this);
        }

        void postRefresh() {
            root.post(this::rebuild);
        }

        void onShow(List<String> args) {
            lastArgs = args != null ? new ArrayList<>(args) : Collections.emptyList();
            if (!lastArgs.isEmpty()) {
                String first = lastArgs.get(0);
                if ("tasks".equals(first) || "controls".equals(first) || "overview".equals(first)) {
                    activeTab = first;
                } else {
                    synchronized (ViewDemo.this) {
                        for (TaskItem item : tasks) {
                            if (item.id.equalsIgnoreCase(first)) {
                                activeTab = "tasks";
                                inspectedTask = item;
                                viewContext.setHeader(KsViewHeader.create().trail(item.title).canGoBack(true));
                                break;
                            }
                        }
                    }
                }
            }
            recordViewState(
                "Hello Board (" + activeTab + ", " + viewContext.layoutClass() + ")",
                lastArgs.isEmpty() ? "Shown Hello Board" : "Shown Hello Board with args " + lastArgs);
            rebuild();
        }

        void onThemeChanged(KsTheme nextTheme) {
            this.theme = nextTheme;
            recordActivity("Theme switched to " + (nextTheme.isDark() ? "dark" : "light"));
            rebuild();
        }

        void onUserChanged(Map<String, Object> nextUser) {
            this.activeUser = nextUser;
            recordActivity("Active user switched to " + userField(nextUser, "name", "Guest"));
            rebuild();
        }

        void onTabSelected(String tabId) {
            this.activeTab = tabId != null ? tabId : "overview";
            if (inspectedTask != null) {
                inspectedTask = null;
                viewContext.setHeader(KsViewHeader.create());
            }
            recordViewState(
                "Hello Board (" + activeTab + ", " + viewContext.layoutClass() + ")",
                "Selected tab " + activeTab);
            rebuild();
        }

        void onAction(String actionId) {
            if ("add".equals(actionId)) {
                TaskItem created;
                synchronized (ViewDemo.this) {
                    int idx = addedCounter++;
                    created = new TaskItem(
                        "custom-" + idx,
                        "Quick check #" + idx,
                        userField(activeUser, "name", "Household"),
                        "Added from the shared header primary action button while "
                            + userField(activeUser, "name", "Guest") + " was active.",
                        false);
                    tasks.add(0, created);
                    publishPulseDataLocked();
                }
                activeTab = "tasks";
                inspectedTask = null;
                viewContext.setHeader(KsViewHeader.create());
                recordActivity("Added item: " + created.title);
                rebuild();
            } else if ("reset".equals(actionId)) {
                synchronized (ViewDemo.this) {
                    resetTasksLocked();
                    publishPulseDataLocked();
                }
                inspectedTask = null;
                viewContext.setHeader(KsViewHeader.create());
                recordActivity("Reset Hello Board items and controls");
                rebuild();
            }
        }

        boolean onBack() {
            if (inspectedTask != null) {
                String closedTitle = inspectedTask.title;
                inspectedTask = null;
                viewContext.setHeader(KsViewHeader.create());
                recordActivity("Returned from sub-step " + closedTitle);
                rebuild();
                return true;
            }
            return false;
        }

        private void inspectTask(TaskItem item) {
            inspectedTask = item;
            viewContext.setHeader(KsViewHeader.create().trail(item.title).canGoBack(true));
            recordActivity("Inspected sub-step " + item.title);
            rebuild();
        }

        void rebuild() {
            root.removeAllViews();
            root.setBackgroundColor(theme.groundColor());

            String layoutClass = viewContext.layoutClass();
            boolean narrow = "narrow".equals(layoutClass);
            boolean compact = !"roomy".equals(layoutClass);
            int outerH = theme.px(narrow ? 14 : (compact ? 18 : 28));
            int outerV = theme.px(compact ? 10 : 16);

            ScrollView scroller = new ScrollView(context);
            scroller.setFillViewport(true);
            scroller.setClipToPadding(false);
            scroller.setPadding(outerH, outerV, outerH, theme.px(narrow ? 84 : 24));

            LinearLayout page = new LinearLayout(context);
            page.setOrientation(LinearLayout.VERTICAL);

            if (inspectedTask != null) {
                page.addView(buildDetailSubstep(inspectedTask, compact));
            } else if ("tasks".equals(activeTab)) {
                page.addView(buildUserBanner(compact));
                addGap(page, 12);
                page.addView(buildTasksSection(compact));
            } else if ("controls".equals(activeTab)) {
                page.addView(buildUserBanner(compact));
                addGap(page, 12);
                page.addView(buildControlsSection(compact));
            } else {
                if (narrow) {
                    page.addView(buildUserBanner(true));
                    addGap(page, 12);
                    page.addView(buildOverviewCards(true));
                    addGap(page, 12);
                    page.addView(buildNavigationCard(true));
                } else {
                    LinearLayout columns = new LinearLayout(context);
                    columns.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout leftCol = new LinearLayout(context);
                    leftCol.setOrientation(LinearLayout.VERTICAL);
                    leftCol.addView(buildUserBanner(compact));
                    addGap(leftCol, 12);
                    leftCol.addView(buildNavigationCard(compact));

                    LinearLayout rightCol = new LinearLayout(context);
                    rightCol.setOrientation(LinearLayout.VERTICAL);
                    rightCol.addView(buildOverviewCards(compact));

                    LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    lpLeft.setMarginEnd(theme.px(14));
                    LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f);
                    columns.addView(leftCol, lpLeft);
                    columns.addView(rightCol, lpRight);
                    page.addView(columns);
                }
            }

            scroller.addView(page, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));
            root.addView(scroller, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        }

        private View buildUserBanner(boolean compact) {
            LinearLayout card = makeRaisedCard(compact ? 16 : 20);
            String currentHeadline;
            int doneCount = 0;
            int totalCount;
            synchronized (ViewDemo.this) {
                currentHeadline = headline;
                totalCount = tasks.size();
                for (TaskItem item : tasks) {
                    if (item.done) doneCount++;
                }
            }

            LinearLayout topRow = new LinearLayout(context);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            View dot = new View(context);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            String userColor = userField(activeUser, "color", "");
            dotBg.setColor(parseHexColor(userColor, theme.color("primary")));
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(theme.px(14), theme.px(14));
            dotLp.setMarginEnd(theme.px(10));
            topRow.addView(dot, dotLp);

            TextView title = new TextView(context);
            title.setText(currentHeadline);
            theme.styleText(title, compact ? 18 : 21, 600, "onSurface");
            topRow.addView(title, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView badge = new TextView(context);
            boolean isAdmin = activeUser != null && Boolean.TRUE.equals(activeUser.get("isAdmin"));
            badge.setText(userField(activeUser, "roleName", isAdmin ? "Admin" : "Role"));
            theme.stylePill(badge, isAdmin);
            topRow.addView(badge);
            card.addView(topRow);

            addGap(card, 8);
            TextView subtitle = new TextView(context);
            String userName = userField(activeUser, "name", "Guest");
            String person = userField(activeUser, "personEntity", "no HA person linked");
            subtitle.setText("Active profile: " + userName + " (" + person + ")");
            theme.styleText(subtitle, 14, 500, "onSurfaceVariant");
            card.addView(subtitle);

            addGap(card, 6);
            TextView meta = new TextView(context);
            String argsSummary = lastArgs.isEmpty() ? "none" : TextUtils.join("/", lastArgs);
            meta.setText(
                "Layout: " + viewContext.layoutClass()
                    + "  |  Theme: " + (theme.isDark() ? "dark" : "light")
                    + "  |  Tasks: " + doneCount + "/" + totalCount
                    + "  |  Link args: " + argsSummary);
            theme.styleText(meta, 13, 400, "onSurfaceVariant");
            card.addView(meta);
            return card;
        }

        private View buildNavigationCard(boolean compact) {
            LinearLayout card = makeRaisedCard(compact ? 16 : 20);
            TextView heading = new TextView(context);
            heading.setText("Cross-view links & host actions");
            theme.styleText(heading, 16, 600, "onSurface");
            card.addView(heading);

            addGap(card, 6);
            TextView hint = new TextView(context);
            hint.setText(
                "Switch users from the eyebrow pill above, swipe to neighboring Compass views or jump directly with ks://view links:");
            theme.styleText(hint, 13, 400, "onSurfaceVariant");
            card.addView(hint);

            addGap(card, 12);
            LinearLayout pills = new LinearLayout(context);
            pills.setOrientation(LinearLayout.HORIZONTAL);
            pills.addView(makeActionPill("Open Hello Canvas", true, () ->
                openKioskLink("ks://view/hello-world/hello-canvas")));
            addHorizontalGap(pills, 8);
            pills.addView(makeActionPill("Open Hello Pulse", false, () ->
                openKioskLink("ks://view/hello-world/hello-template")));
            card.addView(pills);

            addGap(card, 8);
            LinearLayout pillsRow2 = new LinearLayout(context);
            pillsRow2.setOrientation(LinearLayout.HORIZONTAL);
            pillsRow2.addView(makeActionPill("Deep-link sub-step", false, () ->
                onShow(Arrays.asList("energy", "from-pill"))));
            addHorizontalGap(pillsRow2, 8);
            pillsRow2.addView(makeActionPill("Return to center", false, viewContext::close));
            card.addView(pillsRow2);
            return card;
        }

        private View buildOverviewCards(boolean compact) {
            LinearLayout card = makeRaisedCard(compact ? 16 : 20);
            TextView heading = new TextView(context);
            heading.setText("What this view demonstrates");
            theme.styleText(heading, 16, 600, "onSurface");
            card.addView(heading);
            addGap(card, 10);

            card.addView(makeFeatureRow(
                "mdi:account-switch-outline",
                "Shared eyebrow & profile switcher",
                "Switch household profiles in the top-left eyebrow and watch onUserChanged update this view live.",
                () -> onTabSelected("tasks")));
            addGap(card, 8);
            card.addView(makeFeatureRow(
                "mdi:arrow-left-circle-outline",
                "Sub-step trail & Back navigation",
                "Tap any checklist item in Tasks to set a breadcrumb trail and reveal the shared Back button.",
                () -> {
                    TaskItem first;
                    synchronized (ViewDemo.this) {
                        first = tasks.isEmpty() ? null : tasks.get(0);
                    }
                    activeTab = "tasks";
                    if (first != null) inspectTask(first);
                    else rebuild();
                }));
            addGap(card, 8);
            card.addView(makeFeatureRow(
                "mdi:gesture-swipe-horizontal",
                "Touch claims inside Compass",
                "Open Controls to drag horizontal sliders and custom scrub pads without fighting Compass swipes.",
                () -> onTabSelected("controls")));
            return card;
        }

        private View makeFeatureRow(String iconName, String titleText, String bodyText, Runnable onTap) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(theme.tappableRow(false));
            int pad = theme.px(12);
            row.setPadding(pad, pad, pad, pad);
            row.setOnClickListener(v -> safeTap(onTap));

            ImageView glyph = new ImageView(context);
            Drawable d = icon(theme, iconName, "primary");
            if (d != null) glyph.setImageDrawable(d);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(theme.px(24), theme.px(24));
            iconLp.setMarginEnd(theme.px(12));
            row.addView(glyph, iconLp);

            LinearLayout copy = new LinearLayout(context);
            copy.setOrientation(LinearLayout.VERTICAL);
            TextView t = new TextView(context);
            t.setText(titleText);
            theme.styleText(t, 14, 600, "onSurface");
            copy.addView(t);

            TextView b = new TextView(context);
            b.setText(bodyText);
            theme.styleText(b, 13, 400, "onSurfaceVariant");
            copy.addView(b);

            row.addView(copy, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            return row;
        }

        private View buildTasksSection(boolean compact) {
            LinearLayout card = makeRaisedCard(compact ? 16 : 20);
            TextView heading = new TextView(context);
            heading.setText("Household checklist");
            theme.styleText(heading, 16, 600, "onSurface");
            card.addView(heading);

            addGap(card, 4);
            TextView hint = new TextView(context);
            hint.setText("Tap a row to toggle completion, or tap Inspect to test KsViewHeader trail and Back.");
            theme.styleText(hint, 13, 400, "onSurfaceVariant");
            card.addView(hint);
            addGap(card, 12);

            List<TaskItem> snapshot;
            synchronized (ViewDemo.this) {
                snapshot = new ArrayList<>(tasks);
            }
            for (int i = 0; i < snapshot.size(); i++) {
                final TaskItem item = snapshot.get(i);
                if (i > 0) addGap(card, 8);
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(theme.tappableRow(item.done));
                int pad = theme.px(12);
                row.setPadding(pad, pad, pad, pad);

                ImageView check = new ImageView(context);
                Drawable d = icon(
                    theme,
                    item.done ? "mdi:checkbox-marked-circle" : "mdi:checkbox-blank-circle-outline",
                    item.done ? "primary" : "onSurfaceVariant");
                if (d != null) check.setImageDrawable(d);
                LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(theme.px(22), theme.px(22));
                checkLp.setMarginEnd(theme.px(12));
                row.addView(check, checkLp);

                LinearLayout textCol = new LinearLayout(context);
                textCol.setOrientation(LinearLayout.VERTICAL);
                TextView title = new TextView(context);
                title.setText(item.title);
                theme.styleText(title, 15, 600, item.done ? "onSecondaryContainer" : "onSurface");
                textCol.addView(title);

                TextView sub = new TextView(context);
                sub.setText(item.area + "  |  " + (item.done ? "Completed" : "Open"));
                theme.styleText(sub, 13, 400, "onSurfaceVariant");
                textCol.addView(sub);

                row.addView(textCol, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView inspectBtn = makeActionPill("Inspect", false, () -> inspectTask(item));
                row.addView(inspectBtn);

                row.setOnClickListener(v -> safeTap(() -> {
                    synchronized (ViewDemo.this) {
                        item.done = !item.done;
                        publishPulseDataLocked();
                    }
                    recordActivity((item.done ? "Completed " : "Reopened ") + item.title);
                    rebuild();
                }));
                card.addView(row);
            }
            return card;
        }

        private View buildDetailSubstep(final TaskItem item, boolean compact) {
            LinearLayout card = makeRaisedCard(compact ? 18 : 24);
            TextView overline = new TextView(context);
            overline.setText("SUB-STEP DETAIL  |  " + item.area.toUpperCase(Locale.US));
            theme.styleText(overline, 12, 600, "primary");
            card.addView(overline);

            addGap(card, 8);
            TextView title = new TextView(context);
            title.setText(item.title);
            theme.styleText(title, 22, 600, "onSurface");
            card.addView(title);

            addGap(card, 10);
            TextView notes = new TextView(context);
            notes.setText(item.notes);
            theme.styleText(notes, 15, 400, "onSurfaceVariant");
            card.addView(notes);

            addGap(card, 16);
            LinearLayout panel = new LinearLayout(context);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackground(theme.panel());
            int p = theme.px(14);
            panel.setPadding(p, p, p, p);
            TextView statusLine = new TextView(context);
            statusLine.setText(
                "Status: " + (item.done ? "Completed" : "Pending")
                    + "\nHeader trail is set via KsViewHeader.trail(\"" + item.title + "\").canGoBack(true)."
                    + "\nUse the Back arrow in the top-right header or the button below to return.");
            theme.styleText(statusLine, 13, 400, "onSurfaceVariant");
            panel.addView(statusLine);
            card.addView(panel);

            addGap(card, 16);
            LinearLayout actions = new LinearLayout(context);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.addView(makeActionPill(
                item.done ? "Mark pending" : "Mark complete",
                true,
                () -> {
                    synchronized (ViewDemo.this) {
                        item.done = !item.done;
                        publishPulseDataLocked();
                    }
                    recordActivity((item.done ? "Completed " : "Reopened ") + item.title);
                    rebuild();
                }));
            addHorizontalGap(actions, 10);
            actions.addView(makeActionPill("Back to list", false, this::onBack));
            card.addView(actions);
            return card;
        }

        private View buildControlsSection(boolean compact) {
            LinearLayout card = makeRaisedCard(compact ? 16 : 20);
            TextView heading = new TextView(context);
            heading.setText("Touch-claimed horizontal controls");
            theme.styleText(heading, 16, 600, "onSurface");
            card.addView(heading);

            addGap(card, 6);
            TextView desc = new TextView(context);
            desc.setText(
                "Android SeekBar widgets and custom views registered via viewContext.claimTouch(..., true, false) "
                    + "keep horizontal drags inside the plugin view while drags elsewhere swipe Compass.");
            theme.styleText(desc, 13, 400, "onSurfaceVariant");
            card.addView(desc);

            addGap(card, 16);
            final TextView sliderLabel = new TextView(context);
            int currentSlider;
            int currentScrub;
            synchronized (ViewDemo.this) {
                currentSlider = controlSlider;
                currentScrub = scrubPercent;
            }
            sliderLabel.setText("Ambient target: " + currentSlider + "%");
            theme.styleText(sliderLabel, 14, 600, "onSurface");
            card.addView(sliderLabel);

            addGap(card, 6);
            SeekBar slider = new SeekBar(context);
            slider.setMax(100);
            slider.setProgress(currentSlider);
            theme.styleSlider(slider);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    synchronized (ViewDemo.this) {
                        controlSlider = progress;
                    }
                    sliderLabel.setText("Ambient target: " + progress + "%");
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    recordActivity("Adjusted SeekBar to " + seekBar.getProgress() + "%");
                }
            });
            card.addView(slider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

            addGap(card, 18);
            final TextView scrubLabel = new TextView(context);
            scrubLabel.setText("Custom claimTouch scrub strip: " + currentScrub + "%");
            theme.styleText(scrubLabel, 14, 600, "onSurface");
            card.addView(scrubLabel);

            addGap(card, 8);
            ScrubStripView strip = new ScrubStripView(context, theme, currentScrub, pct -> {
                synchronized (ViewDemo.this) {
                    scrubPercent = pct;
                }
                scrubLabel.setText("Custom claimTouch scrub strip: " + pct + "%");
                recordActivity("Scrubbed custom strip to " + pct + "%");
            });
            viewContext.claimTouch(strip, true, false);
            card.addView(strip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                theme.px(52)));
            return card;
        }

        private LinearLayout makeRaisedCard(int padDp) {
            LinearLayout box = new LinearLayout(context);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(theme.raisedCard());
            int p = theme.px(padDp);
            box.setPadding(p, p, p, p);
            return box;
        }

        private TextView makeActionPill(String label, boolean filled, Runnable onTap) {
            TextView pill = new TextView(context);
            pill.setText(label);
            theme.stylePill(pill, filled);
            pill.setOnClickListener(v -> safeTap(onTap));
            return pill;
        }

        private void addGap(LinearLayout parent, int dp) {
            parent.addView(new View(context), new LinearLayout.LayoutParams(1, theme.px(dp)));
        }

        private void addHorizontalGap(LinearLayout parent, int dp) {
            parent.addView(new View(context), new LinearLayout.LayoutParams(theme.px(dp), 1));
        }
    }

    interface IntConsumer {
        void accept(int value);
    }

    private static final class ScrubStripView extends View {
        private final KsTheme theme;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final IntConsumer onSettled;
        private int percent;

        ScrubStripView(Context context, KsTheme theme, int initial, IntConsumer onSettled) {
            super(context);
            this.theme = theme;
            this.percent = initial;
            this.onSettled = onSettled;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN
                || action == MotionEvent.ACTION_MOVE
                || action == MotionEvent.ACTION_UP) {
                float w = Math.max(1f, getWidth());
                percent = Math.max(0, Math.min(100, Math.round((event.getX() / w) * 100f)));
                invalidate();
                if (action == MotionEvent.ACTION_UP && onSettled != null) {
                    onSettled.accept(percent);
                }
                return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float r = theme.px(16);
            rect.set(0, 0, w, h);
            trackPaint.setColor(theme.color("surfaceContainerHigh"));
            canvas.drawRoundRect(rect, r, r, trackPaint);

            float fillW = Math.max(r * 2f, (w * percent) / 100f);
            rect.set(0, 0, Math.min(w, fillW), h);
            fillPaint.setColor(theme.color("primaryContainer"));
            canvas.drawRoundRect(rect, r, r, fillPaint);

            knobPaint.setColor(theme.color("primary"));
            float cx = Math.max(r, Math.min(w - r, (w * percent) / 100f));
            canvas.drawCircle(cx, h / 2f, theme.px(10), knobPaint);
        }
    }

    // ── View 2: Hello Canvas (full-bleed chrome, Java View) ────────────────

    private final class CanvasFactory implements PluginViewFactory {
        @Override
        public View create(Context context, KsTheme theme, KsViewContext viewContext) {
            CanvasHolder holder = new CanvasHolder(context, theme, viewContext);
            synchronized (ViewDemo.this) {
                liveCanvas = holder;
            }
            return holder.root;
        }

        @Override
        public void onShow(View view, List<String> args) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null) holder.setRunning(true);
            recordViewState(
                "Hello Canvas (" + (holder != null ? holder.mode : "orbit") + ", full_bleed)",
                "Shown Hello Canvas");
        }

        @Override
        public void onHide(View view) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null) holder.setRunning(false);
        }

        @Override
        public void onThemeChanged(View view, KsTheme theme) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null) holder.applyTheme(theme);
        }

        @Override
        public void onUserChanged(View view, Map<String, Object> user) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null) {
                holder.user = user;
                holder.updateHud();
            }
        }

        @Override
        public void onLayoutChanged(View view, KsViewContext viewContext) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null) holder.applyInsets();
        }

        @Override
        public void onTabSelected(View view, String tabId) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null) {
                holder.mode = tabId != null ? tabId : "orbit";
                holder.updateHud();
                holder.surface.invalidate();
                recordViewState("Hello Canvas (" + holder.mode + ", full_bleed)", "Canvas mode: " + holder.mode);
            }
        }

        @Override
        public void onAction(View view, String actionId) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null && "pulse".equals(actionId)) {
                holder.triggerPulse();
                recordActivity("Triggered canvas pulse ring");
            }
        }

        @Override
        public void onDestroy(View view) {
            CanvasHolder holder = canvasFrom(view);
            if (holder != null) holder.setRunning(false);
            synchronized (ViewDemo.this) {
                if (liveCanvas != null && liveCanvas.root == view) {
                    liveCanvas = null;
                }
            }
        }
    }

    private final class CanvasHolder {
        final FrameLayout root;
        final CanvasSurface surface;
        final LinearLayout hudCard;
        final TextView hudTitle;
        final TextView hudMeta;
        final FrameLayout touchPad;
        final TextView padLabel;
        final KsViewContext viewContext;
        KsTheme theme;
        String mode;
        Map<String, Object> user;
        float focusX = 0.5f;
        float focusY = 0.54f;
        long pulseAtMs;
        int pulses;

        CanvasHolder(Context context, KsTheme theme, KsViewContext viewContext) {
            this.theme = theme;
            this.viewContext = viewContext;
            this.mode = viewContext.activeTab() != null ? viewContext.activeTab() : "orbit";
            this.user = viewContext.activeUser();

            this.root = new FrameLayout(context);
            this.root.setTag(this);

            this.surface = new CanvasSurface(context, this);
            this.root.addView(surface, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

            this.hudCard = new LinearLayout(context);
            hudCard.setOrientation(LinearLayout.VERTICAL);
            this.hudTitle = new TextView(context);
            this.hudMeta = new TextView(context);
            hudCard.addView(hudTitle);
            hudCard.addView(hudMeta);
            FrameLayout.LayoutParams hudLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
            this.root.addView(hudCard, hudLp);

            this.touchPad = new FrameLayout(context) {
                @Override
                public boolean onTouchEvent(MotionEvent event) {
                    int action = event.getActionMasked();
                    if (action == MotionEvent.ACTION_DOWN
                        || action == MotionEvent.ACTION_MOVE
                        || action == MotionEvent.ACTION_UP) {
                        focusX = Math.max(0.1f, Math.min(0.9f, event.getX() / Math.max(1f, getWidth())));
                        focusY = Math.max(0.15f, Math.min(0.88f, event.getY() / Math.max(1f, getHeight())));
                        if (action == MotionEvent.ACTION_DOWN) {
                            triggerPulse();
                        }
                        updateHud();
                        surface.invalidate();
                        return true;
                    }
                    return super.onTouchEvent(event);
                }
            };
            this.padLabel = new TextView(context);
            padLabel.setGravity(Gravity.CENTER);
            touchPad.addView(padLabel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

            FrameLayout.LayoutParams padLp = new FrameLayout.LayoutParams(
                theme.px(280),
                theme.px(190),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            padLp.bottomMargin = theme.px(22);
            this.root.addView(touchPad, padLp);
            viewContext.claimTouch(touchPad, true, true);

            applyTheme(theme);
            applyInsets();
        }

        void postRefresh() {
            root.post(() -> {
                updateHud();
                surface.invalidate();
            });
        }

        void triggerPulse() {
            pulses++;
            pulseAtMs = SystemClock.uptimeMillis();
            updateHud();
            surface.invalidate();
        }

        void setRunning(boolean running) {
            surface.setRunning(running);
        }

        void applyInsets() {
            int topInsetDp = Math.max(56, viewContext.headerInsetDp());
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) hudCard.getLayoutParams();
            lp.topMargin = theme.px(topInsetDp + 6);
            lp.leftMargin = theme.px("narrow".equals(viewContext.layoutClass()) ? 14 : 22);
            lp.rightMargin = theme.px(14);
            hudCard.setLayoutParams(lp);
            updateHud();
        }

        void applyTheme(KsTheme next) {
            this.theme = next;
            GradientDrawable hudBg = new GradientDrawable();
            hudBg.setCornerRadius(next.px(18));
            int base = next.color("surfaceContainerHigh");
            hudBg.setColor(Color.argb(210, Color.red(base), Color.green(base), Color.blue(base)));
            hudBg.setStroke(next.px(1), next.color("outlineVariant"));
            hudCard.setBackground(hudBg);
            int p = next.px(14);
            hudCard.setPadding(p, next.px(10), p, next.px(10));

            GradientDrawable padBg = new GradientDrawable();
            padBg.setCornerRadius(next.px(24));
            int padFill = next.color("surfaceContainer");
            padBg.setColor(Color.argb(120, Color.red(padFill), Color.green(padFill), Color.blue(padFill)));
            padBg.setStroke(next.px(1), next.color("primary"));
            touchPad.setBackground(padBg);
            touchPad.setPadding(p, p, p, next.px(12));

            next.styleText(hudTitle, 15, 600, "onSurface");
            next.styleText(hudMeta, 12, 400, "onSurfaceVariant");
            next.styleText(padLabel, 12, 500, "onSurface");
            padLabel.setText("Touch-claimed pad: drag here to steer  |  swipe outside for Compass");
            updateHud();
            surface.invalidate();
        }

        void updateHud() {
            int speed;
            synchronized (ViewDemo.this) {
                speed = targetSpeed;
            }
            hudTitle.setText("Full-bleed " + mode + "  |  " + userField(user, "name", "Guest"));
            hudMeta.setText(
                "headerInsetDp=" + viewContext.headerInsetDp()
                    + "  |  layout=" + viewContext.layoutClass()
                    + "  |  speed=" + speed + "%"
                    + "  |  pulses=" + pulses
                    + String.format(Locale.US, "  |  focus=(%.2f, %.2f)", focusX, focusY));
        }
    }

    private final class CanvasSurface extends View implements Runnable {
        private final CanvasHolder holder;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wavePath = new Path();
        private boolean running = true;

        CanvasSurface(Context context, CanvasHolder holder) {
            super(context);
            this.holder = holder;
        }

        void setRunning(boolean next) {
            if (this.running == next) return;
            this.running = next;
            if (next) postOnAnimation(this);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (running) postOnAnimation(this);
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(this);
            super.onDetachedFromWindow();
        }

        @Override
        public void run() {
            if (!running || !isAttachedToWindow()) return;
            invalidate();
            postOnAnimation(this);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            KsTheme t = holder.theme;
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            canvas.drawColor(t.groundColor());

            int accent;
            int speed;
            synchronized (ViewDemo.this) {
                accent = parseHexColor(accentHex, t.color("primary"));
                speed = targetSpeed;
            }
            int secondary = t.color("tertiary");
            long now = SystemClock.uptimeMillis();
            double time = (now / 1000.0) * (0.4 + speed / 75.0);
            float cx = w * holder.focusX;
            float cy = h * holder.focusY;

            if ("waves".equals(holder.mode)) {
                drawWaves(canvas, w, h, time, accent, secondary);
            } else if ("grid".equals(holder.mode)) {
                drawVectorField(canvas, w, h, cx, cy, time, accent, secondary, t);
            } else {
                drawOrbit(canvas, w, h, cx, cy, time, accent, secondary, t);
            }

            if (holder.pulseAtMs > 0) {
                float age = (now - holder.pulseAtMs) / 900f;
                if (age >= 0f && age <= 1f) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(t.px(3));
                    paint.setColor(Color.argb(
                        Math.round((1f - age) * 210),
                        Color.red(accent),
                        Color.green(accent),
                        Color.blue(accent)));
                    canvas.drawCircle(cx, cy, age * Math.min(w, h) * 0.46f, paint);
                }
            }
        }

        private void drawOrbit(
            Canvas canvas, int w, int h, float cx, float cy, double time, int accent, int secondary, KsTheme t
        ) {
            float base = Math.min(w, h) * 0.12f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(t.px(1));
            for (int ring = 1; ring <= 4; ring++) {
                float r = base * ring;
                paint.setColor(Color.argb(52, Color.red(accent), Color.green(accent), Color.blue(accent)));
                canvas.drawCircle(cx, cy, r, paint);

                double angle = time * (1.2 - ring * 0.18) + ring * 1.3;
                float bx = cx + (float) Math.cos(angle) * r;
                float by = cy + (float) Math.sin(angle) * r;
                paint.setStyle(Paint.Style.FILL);
                int c = (ring % 2 == 0) ? secondary : accent;
                paint.setColor(Color.argb(220, Color.red(c), Color.green(c), Color.blue(c)));
                canvas.drawCircle(bx, by, t.px(6 + ring * 2), paint);
                paint.setStyle(Paint.Style.STROKE);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(accent);
            canvas.drawCircle(cx, cy, t.px(10), paint);
        }

        private void drawWaves(Canvas canvas, int w, int h, double time, int accent, int secondary) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(holder.theme.px(3));
            for (int band = 0; band < 5; band++) {
                wavePath.reset();
                int c = (band % 2 == 0) ? accent : secondary;
                paint.setColor(Color.argb(170 - band * 22, Color.red(c), Color.green(c), Color.blue(c)));
                float midY = h * (0.30f + band * 0.11f) + (holder.focusY - 0.5f) * h * 0.25f;
                float amp = h * (0.045f + band * 0.012f);
                for (int x = 0; x <= w; x += 18) {
                    double phase = (x / (double) Math.max(1, w)) * Math.PI * (3.0 + holder.focusX * 3.0)
                        + time * (1.1 + band * 0.22) + band;
                    float y = midY + (float) Math.sin(phase) * amp;
                    if (x == 0) wavePath.moveTo(x, y);
                    else wavePath.lineTo(x, y);
                }
                canvas.drawPath(wavePath, paint);
            }
        }

        private void drawVectorField(
            Canvas canvas, int w, int h, float cx, float cy, double time, int accent, int secondary, KsTheme t
        ) {
            int step = t.px(44);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(t.px(2));
            for (int y = step; y < h - step / 2; y += step) {
                for (int x = step; x < w - step / 2; x += step) {
                    double dx = cx - x;
                    double dy = cy - y;
                    double dist = Math.hypot(dx, dy);
                    double angle = Math.atan2(dy, dx) + Math.sin(time + dist * 0.015) * 0.55;
                    float len = t.px(12);
                    float x2 = x + (float) Math.cos(angle) * len;
                    float y2 = y + (float) Math.sin(angle) * len;
                    int c = dist < Math.min(w, h) * 0.26 ? accent : secondary;
                    paint.setColor(Color.argb(150, Color.red(c), Color.green(c), Color.blue(c)));
                    canvas.drawLine(x, y, x2, y2, paint);
                }
            }
        }
    }
}
