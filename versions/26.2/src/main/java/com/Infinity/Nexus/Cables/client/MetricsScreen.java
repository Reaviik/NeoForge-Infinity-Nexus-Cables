package com.Infinity.Nexus.Cables.client;

import com.Infinity.Nexus.Cables.components.CableType;
import com.Infinity.Nexus.Cables.metrics.MetricsSnapshot;
import com.Infinity.Nexus.Cables.networking.MetricsTeleportPacket;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MetricsScreen extends Screen {
    private static final String FEEDBACK_URL =
            "https://www.curseforge.com/minecraft/mc-mods/infinity-nexus-cables/comments";
    private static final int BG = 0xFF090C11;
    private static final int PANEL_BG = 0xFF111821;
    private static final int PANEL_LINE = 0xFF2A3340;
    private static final int TEXT = 0xFFE7ECF3;
    private static final int TEXT_DIM = 0xFF8A99AD;
    private static final int GOLD = 0xFFD5AE4B;
    private static final int GREEN = 0xFF6FD08C;
    private static final int RED = 0xFFFF6666;
    private static final int BLUE = 0xFF9CCFFF;
    private static final int[] HOP_COLORS = {0xFF4FC3A1, 0xFFD5AE4B, 0xFFE07A5F, 0xFFB07CFF};
    private static final long RESET_CONFIRM_MS = 5000L;

    private enum Mode { OPERATIONS, VOLUME, LATENCY }

    private record UiBtn(int x, int y, int w, int h, Component label, int color, Runnable action) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= this.x && mouseX < this.x + this.w
                    && mouseY >= this.y && mouseY < this.y + this.h;
        }
    }

    private record Layout(
            int x, int y, int w, int h,
            int headerH, int tabsY, int tabsH,
            int summaryY, int summaryH,
            int modeY, int modeH,
            int chartY, int chartH,
            int footerY, int footerH,
            int detailsW, int detailsH, int slowY, int slowH) {
    }

    private record ChartBar(
            Component label, Component range, long value,
            MetricsSnapshot.Stats stats, String unit, int color) {
    }

    private record ChartDataset(List<ChartBar> bars, long maxValue, boolean hasData, boolean needsChannel) {
    }

    private record ValueScale(String unit, double divisor, int decimals) {
        String format(long value) {
            return String.format(Locale.ROOT, "%." + this.decimals + "f",
                    Math.max(0L, value) / this.divisor);
        }
    }

    private final List<UiBtn> clickTargets = new ArrayList<>();
    private final int[] feedbackRect = new int[4];
    private CableType selected;
    private Mode mode = Mode.OPERATIONS;
    private List<Component> tooltip = List.of();
    private Component flash = Component.empty();
    private long flashUntil;
    private long resetArmedUntil;
    private boolean sessionOpened;
    private int slowX;
    private int slowY;
    private int slowW;
    private int slowH;
    private int slowVisibleRows;
    private int slowTotal;
    private int slowScroll;

    public MetricsScreen() {
        super(Component.translatable("metrics.gui.title"));
    }

    @Override
    protected void init() {
        super.init();
        if (!this.sessionOpened) {
            this.sessionOpened = true;
            MetricsClientHandler.openSession();
        }
    }

    @Override
    public void tick() {
        super.tick();
        MetricsClientHandler.tick();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_K
                || this.minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(event))) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0) {
            return false;
        }
        for (int index = this.clickTargets.size() - 1; index >= 0; index--) {
            UiBtn button = this.clickTargets.get(index);
            if (button.contains(event.x(), event.y())) {
                button.action().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.slowVisibleRows > 0 && scrollY != 0.0D
                && mouseX >= this.slowX && mouseX < this.slowX + this.slowW
                && mouseY >= this.slowY && mouseY < this.slowY + this.slowH) {
            int maxScroll = Math.max(0, this.slowTotal - this.slowVisibleRows);
            int step = (int) Math.signum(scrollY) * 2;
            this.slowScroll = Math.max(0, Math.min(maxScroll, this.slowScroll - step));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float partialTick) {
        this.clickTargets.clear();
        this.tooltip = List.of();
        this.slowVisibleRows = 0;
        this.slowTotal = 0;
        gfx.fill(0, 0, this.width, this.height, BG);

        Layout layout = this.layout();
        MetricsSnapshot snapshot = MetricsClientHandler.snapshot();
        this.drawHeader(gfx, layout, snapshot);
        this.drawChannelTabs(gfx, layout);
        if (layout.summaryH() > 0) {
            this.drawSummary(gfx, layout, snapshot, mouseX, mouseY);
        }
        this.drawModeTabs(gfx, layout);
        this.drawChartPanel(gfx, layout, snapshot, mouseX, mouseY);

        if (layout.detailsW() > 0) {
            int detailsX = layout.x() + layout.w() - layout.detailsW();
            if (layout.detailsH() > 0) {
                this.drawDetails(gfx, detailsX, layout.chartY(),
                        layout.detailsW(), layout.detailsH(), snapshot);
            }
            if (layout.slowH() > 0) {
                this.drawSlowProcesses(gfx, detailsX, layout.slowY(),
                        layout.detailsW(), layout.slowH(), snapshot, mouseX, mouseY);
            }
        }

        this.drawFooter(gfx, layout, snapshot, mouseX, mouseY);
        this.drawFlash(gfx, layout);

        if (!this.tooltip.isEmpty()) {
            gfx.setComponentTooltipForNextFrame(this.font, this.tooltip, mouseX, mouseY);
        }
        super.extractRenderState(gfx, mouseX, mouseY, partialTick);
    }

    private Layout layout() {
        int margin = this.width < 360 ? 6 : 8;
        int x = margin;
        int y = margin;
        int w = this.width - margin * 2;
        boolean compact = this.height < 240;
        int headerH = compact ? 18 : 24;
        int tabsY = y + headerH;
        int tabsH = 14;
        int summaryY = tabsY + tabsH + 4;
        int summaryH = compact ? 0 : 38;
        int modeY = summaryY + summaryH + (summaryH > 0 ? 4 : 0);
        int modeH = 14;
        int footerH = 20;
        int footerY = this.height - margin - footerH;
        int chartY = modeY + modeH + 4;
        int chartH = Math.max(24, footerY - 4 - chartY);
        int detailsW = w >= 360 && this.height >= 200
                ? Math.min(188, Math.max(128, w / 3))
                : 0;
        int detailsH = 0;
        int slowY = chartY;
        int slowH = 0;
        if (detailsW > 0) {
            detailsH = Math.min(188, chartH - 104 - 8);
            if (detailsH < 104) {
                detailsH = 0;
            }
            slowY = chartY + detailsH + (detailsH > 0 ? 8 : 0);
            slowH = chartH - detailsH - (detailsH > 0 ? 8 : 0);
            if (slowH < 44) {
                detailsH = chartH;
                slowY = chartY;
                slowH = 0;
            }
        }
        return new Layout(x, y, w, this.height - margin * 2,
                headerH, tabsY, tabsH, summaryY, summaryH,
                modeY, modeH, chartY, chartH, footerY, footerH,
                detailsW, detailsH, slowY, slowH);
    }

    private void drawHeader(GuiGraphicsExtractor gfx, Layout layout, MetricsSnapshot snapshot) {
        int titleY = layout.y() + (layout.headerH() - 9) / 2;
        gfx.text(this.font, tr("metrics.gui.title"), layout.x() + 3, titleY, TEXT);

        if (layout.w() < 360) {
            return;
        }

        Component status;
        int color;
        if (MetricsClientHandler.hasTimedOut()) {
            status = tr("metrics.gui.status.timeout");
            color = RED;
        } else if (MetricsClientHandler.isLoading()) {
            status = tr("metrics.gui.status.refreshing");
            color = GOLD;
        } else if (snapshot != null) {
            status = tr("metrics.gui.status.live");
            color = GREEN;
        } else {
            status = tr("metrics.gui.status.waiting");
            color = TEXT_DIM;
        }
        int statusWidth = this.font.width(status);
        gfx.text(this.font, status, layout.x() + layout.w() - statusWidth - 3, titleY, color);
    }

    private void drawChannelTabs(GuiGraphicsExtractor gfx, Layout layout) {
        int count = CableType.TRANSFER.size() + 1;
        int gap = 3;
        int tabWidth = (layout.w() - gap * (count - 1)) / count;
        for (int index = 0; index < count; index++) {
            CableType target = index == 0 ? null : CableType.TRANSFER.get(index - 1);
            int tabX = layout.x() + index * (tabWidth + gap);
            boolean active = this.selected == target;
            this.drawTab(gfx, tabX, layout.tabsY(), tabWidth, layout.tabsH(),
                    channelName(target), active);
            this.clickTargets.add(new UiBtn(tabX, layout.tabsY(), tabWidth, layout.tabsH(),
                    Component.empty(), TEXT, () -> {
                this.selected = target;
                this.resetArmedUntil = 0L;
            }));
        }
    }

    private void drawModeTabs(GuiGraphicsExtractor gfx, Layout layout) {
        int gap = 4;
        int tabWidth = Math.min(86, (layout.w() - gap * 2) / 3);
        for (int index = 0; index < Mode.values().length; index++) {
            Mode target = Mode.values()[index];
            int tabX = layout.x() + index * (tabWidth + gap);
            this.drawTab(gfx, tabX, layout.modeY(), tabWidth, layout.modeH(),
                    modeName(target), this.mode == target);
            this.clickTargets.add(new UiBtn(tabX, layout.modeY(), tabWidth, layout.modeH(),
                    Component.empty(), TEXT, () -> this.mode = target));
        }
    }

    private void drawSummary(
            GuiGraphicsExtractor gfx, Layout layout, MetricsSnapshot snapshot,
            int mouseX, int mouseY) {
        MetricsSnapshot.Stats stats = stats(snapshot);
        int gap = 4;
        int tileWidth = (layout.w() - gap * 3) / 4;
        int activeChannels = 0;
        if (snapshot != null) {
            for (MetricsSnapshot.ChannelStats channel : snapshot.channels()) {
                if (channel.stats().operations() > 0L) {
                    activeChannels++;
                }
            }
        }

        String[] labels = {
                tr("metrics.gui.summary.operations").getString(),
                tr("metrics.gui.summary.success").getString(),
                tr("metrics.gui.summary.latency").getString(),
                tr("metrics.gui.summary.active").getString()
        };
        String[] values = {
                formatCount(stats.operations()),
                formatPercent(stats.successRate(), stats.attempts()),
                stats.operations() > 0L ? formatLatency(stats.averageNanos()) : tr("metrics.gui.none").getString(),
                activeChannels + " / " + CableType.TRANSFER.size()
        };

        for (int index = 0; index < 4; index++) {
            int tileX = layout.x() + index * (tileWidth + gap);
            this.panelBox(gfx, tileX, layout.summaryY(), tileWidth, layout.summaryH());
            gfx.text(this.font, labels[index], tileX + 7, layout.summaryY() + 7, TEXT_DIM);
            gfx.text(this.font, values[index], tileX + 7, layout.summaryY() + 21, TEXT);
            if (index == 0 && mouseX >= tileX && mouseX < tileX + tileWidth
                    && mouseY >= layout.summaryY() && mouseY < layout.summaryY() + layout.summaryH()) {
                this.tooltip = List.of(tr("metrics.gui.summary.operations.tooltip"));
            }
        }
    }

    private void drawChartPanel(
            GuiGraphicsExtractor gfx, Layout layout, MetricsSnapshot snapshot,
            int mouseX, int mouseY) {
        int panelWidth = layout.w() - (layout.detailsW() > 0 ? layout.detailsW() + 8 : 0);
        int panelX = layout.x();
        int panelY = layout.chartY();
        int panelH = layout.chartH();
        this.panelBox(gfx, panelX, panelY, panelWidth, panelH);

        ChartDataset dataset = this.dataset(snapshot);
        double niceMax = dataset.hasData() && !dataset.needsChannel()
                ? niceMax(dataset.maxValue()) : 0.0D;
        Component title = this.chartTitle();
        String unitLabel = this.chartUnit(dataset, niceMax);
        Component unit = tr("metrics.gui.chart.unit", unitLabel);
        gfx.text(this.font, title, panelX + 7, panelY + 7, TEXT);
        int titleWidth = this.font.width(title);
        if (!unitLabel.isEmpty()) {
            gfx.text(this.font, unit, panelX + 7 + titleWidth + 4, panelY + 7, TEXT_DIM);
        }
        Component subtitle = this.selected == null ? channelName(null) : channelName(this.selected);
        int subtitleWidth = this.font.width(subtitle);
        int titleBlockWidth = titleWidth + (unitLabel.isEmpty() ? 0 : 4 + this.font.width(unit));
        if (panelWidth > titleBlockWidth + subtitleWidth + 16) {
            gfx.text(this.font, subtitle, panelX + panelWidth - subtitleWidth - 7, panelY + 7, TEXT_DIM);
        }

        int plotRight = panelX + panelWidth - 10;
        int plotTop = panelY + 24;
        int plotBottom = panelY + panelH - 30;
        int axisLabelWidth = this.axisLabelWidth(dataset, niceMax);
        int plotLeft = panelX + Math.max(44, axisLabelWidth + 9);
        if (plotBottom - plotTop < 16 || plotRight - plotLeft < 40) {
            gfx.centeredText(this.font, tr("metrics.gui.chart.empty"),
                    panelX + panelWidth / 2, panelY + panelH / 2 - 4, TEXT_DIM);
            return;
        }

        int gridColor = 0xFF202A36;
        for (int line = 0; line <= 3; line++) {
            int lineY = plotBottom - (plotBottom - plotTop) * line / 3;
            gfx.fill(plotLeft, lineY, plotRight, lineY + 1, gridColor);
        }

        if (dataset.needsChannel()) {
            gfx.centeredText(this.font, tr("metrics.gui.chart.select_channel"),
                    (plotLeft + plotRight) / 2, (plotTop + plotBottom) / 2 - 4, GOLD);
            return;
        }
        if (!dataset.hasData()) {
            gfx.centeredText(this.font, tr("metrics.gui.chart.empty"),
                    (plotLeft + plotRight) / 2, (plotTop + plotBottom) / 2 - 4, TEXT_DIM);
            return;
        }

        for (int line = 0; line <= 3; line++) {
            long value = Math.round(niceMax * line / 3.0D);
            String label = this.formatAxis(value, niceMax);
            int labelY = plotBottom - (plotBottom - plotTop) * line / 3 - 4;
            gfx.text(this.font, label,
                    plotLeft - this.font.width(label) - 5, labelY, TEXT_DIM);
        }

        List<ChartBar> bars = dataset.bars();
        int gap = 10;
        int available = plotRight - plotLeft;
        int barWidth = Math.min(92, (available - gap * (bars.size() - 1)) / bars.size());
        int totalWidth = barWidth * bars.size() + gap * (bars.size() - 1);
        int startX = plotLeft + (available - totalWidth) / 2;
        int plotHeight = plotBottom - plotTop;

        for (int index = 0; index < bars.size(); index++) {
            ChartBar bar = bars.get(index);
            int barX = startX + index * (barWidth + gap);
            int barHeight = (int) Math.round(plotHeight * ((double) bar.value() / niceMax));
            if (bar.value() > 0L) {
                barHeight = Math.max(2, barHeight);
            }
            int barTop = plotBottom - barHeight;
            boolean hovered = mouseX >= barX && mouseX < barX + barWidth
                    && mouseY >= plotTop - 2 && mouseY <= plotBottom + 20;

            if (bar.value() > 0L) {
                gfx.fill(barX, barTop, barX + barWidth, plotBottom, bar.color());
                gfx.fill(barX, barTop, barX + barWidth, barTop + 2,
                        mix(bar.color(), 0xFFFFFFFF, 0.35D));
                border(gfx, barX, barTop, barWidth, barHeight,
                        hovered ? 0xFFFFFFFF : PANEL_LINE);
            }
            if (hovered) {
                border(gfx, barX - 1, barTop - 1, barWidth + 2, barHeight + 2, 0xFFFFFFFF);
                this.tooltip = barTooltip(bar);
            }

            if (bar.value() > 0L) {
                String valueLabel = this.formatAxis(bar.value(), niceMax);
                int valueY = Math.max(plotTop + 2, barTop - 10);
                gfx.centeredText(this.font, valueLabel,
                        barX + barWidth / 2, valueY, TEXT);
            }
            int labelColor = hovered ? 0xFFFFFFFF : TEXT_DIM;
            gfx.centeredText(this.font, bar.label(), barX + barWidth / 2, plotBottom + 7, labelColor);
            gfx.centeredText(this.font, bar.range(), barX + barWidth / 2, plotBottom + 17, TEXT_DIM);
        }
    }

    private void drawDetails(
            GuiGraphicsExtractor gfx, int x, int y, int w, int h,
            MetricsSnapshot snapshot) {
        this.panelBox(gfx, x, y, w, h);
        MetricsSnapshot.Stats stats = stats(snapshot);
        Component channel = channelName(this.selected);
        gfx.text(this.font, channel, x + 8, y + 8,
                this.selected == null ? GOLD : channelColor(this.selected));

        int rowY = y + 26;
        rowY = this.detailRow(gfx, x, rowY, w,
                tr("metrics.gui.details.attempts").getString(), formatCount(stats.attempts()));
        rowY = this.detailRow(gfx, x, rowY, w,
                tr("metrics.gui.details.operations").getString(), formatCount(stats.operations()));
        rowY = this.detailRow(gfx, x, rowY, w,
                tr("metrics.gui.details.success").getString(),
                formatPercent(stats.successRate(), stats.attempts()));
        rowY = this.detailRow(gfx, x, rowY, w,
                tr("metrics.gui.details.volume").getString(), volumeText(stats));
        rowY = this.detailRow(gfx, x, rowY, w,
                tr("metrics.gui.details.latency").getString(),
                stats.operations() > 0L ? formatLatency(stats.averageNanos())
                        : tr("metrics.gui.none").getString());
        rowY = this.detailRow(gfx, x, rowY, w,
                tr("metrics.gui.details.activity").getString(),
                snapshot == null ? tr("metrics.gui.never").getString()
                        : relativeTime(snapshot.lastActivityEpochMillis()));

        int bottom = y + h - 6;
        if (rowY + 54 > bottom || snapshot == null) {
            return;
        }

        gfx.fill(x + 8, rowY + 2, x + w - 8, rowY + 3, PANEL_LINE);
        rowY += 12;
        gfx.text(this.font, tr("metrics.gui.details.hops"), x + 8, rowY, TEXT_DIM);
        rowY += 13;
        List<MetricsSnapshot.HopStats> hops = this.selected == null
                ? snapshot.hops()
                : snapshot.channel(this.selected).hops();
        for (int bucket = 0; bucket < MetricsSnapshot.HOP_BUCKETS; bucket++) {
            MetricsSnapshot.Stats hopStats = hopStats(hops, bucket);
            String label = tr("metrics.gui.hop.detail",
                    hopName(bucket), hopRange(bucket)).getString();
            rowY = this.detailRow(gfx, x, rowY, w, label,
                    formatCount(hopStats.operations()));
        }
    }

    private void drawSlowProcesses(
            GuiGraphicsExtractor gfx, int x, int y, int w, int h,
            MetricsSnapshot snapshot, int mouseX, int mouseY) {
        this.panelBox(gfx, x, y, w, h);
        this.slowX = x;
        this.slowY = y;
        this.slowW = w;
        this.slowH = h;
        gfx.text(this.font, tr("metrics.gui.slow.title"), x + 8, y + 7, TEXT);

        List<MetricsSnapshot.SlowProcess> processes = snapshot == null
                ? List.of() : snapshot.slowProcesses();
        this.slowTotal = processes.size();
        if (w > 150) {
            Component count = tr("metrics.gui.slow.count",
                    processes.size(), MetricsSnapshot.MAX_SLOW_PROCESSES);
            gfx.text(this.font, count, x + w - this.font.width(count) - 8, y + 7, TEXT_DIM);
        }

        int barX = x + 8;
        int barY = y + 18;
        int barW = Math.max(0, w - 16);
        gfx.fill(barX, barY, barX + barW, barY + 2, PANEL_LINE);
        if (!processes.isEmpty() && barW > 0) {
            long elapsed = MetricsClientHandler.slowWindowElapsedMillis();
            int filled = (int) Math.round(barW * (double) elapsed / MetricsSnapshot.SLOW_PROCESS_WINDOW_MS);
            if (filled > 0) {
                gfx.fill(barX, barY, barX + Math.min(barW, filled), barY + 2, GOLD);
            }
            int markerX = barX + barW / 2;
            gfx.fill(markerX, barY - 1, markerX + 1, barY + 3, TEXT_DIM);
            if (mouseX >= barX - 2 && mouseX < barX + barW + 2
                    && mouseY >= barY - 3 && mouseY < barY + 5) {
                this.tooltip = slowWindowTooltip();
            }
        }

        int listTop = y + 21;
        int listBottom = y + h - 6;
        int rowHeight = 14;
        int visibleRows = Math.max(0, (listBottom - listTop) / rowHeight);
        this.slowVisibleRows = visibleRows;
        if (processes.isEmpty() || visibleRows <= 0) {
            gfx.centeredText(this.font, tr("metrics.gui.slow.empty"),
                    x + w / 2, y + h / 2 - 4, TEXT_DIM);
            this.slowVisibleRows = 0;
            return;
        }

        int maxScroll = Math.max(0, processes.size() - visibleRows);
        this.slowScroll = Math.max(0, Math.min(maxScroll, this.slowScroll));
        int rowWidth = w - 18;
        for (int index = 0; index < visibleRows; index++) {
            int processIndex = this.slowScroll + index;
            if (processIndex >= processes.size()) {
                break;
            }
            MetricsSnapshot.SlowProcess process = processes.get(processIndex);
            int rowY = listTop + index * rowHeight;
            boolean hovered = mouseX >= x + 7 && mouseX < x + 7 + rowWidth
                    && mouseY >= rowY && mouseY < rowY + 12;

            gfx.fill(x + 7, rowY, x + 7 + rowWidth, rowY + 12,
                    hovered ? 0xFF2A3548 : 0xFF151C26);
            border(gfx, x + 7, rowY, rowWidth, 12, hovered ? TEXT_DIM : PANEL_LINE);
            gfx.fill(x + 7, rowY, x + 9, rowY + 12, channelColor(process.channel()));
            gfx.centeredText(this.font, formatMicros(process.nanos()),
                    x + 7 + rowWidth / 2 + 1, rowY + 2, TEXT);

            if (hovered) {
                this.tooltip = slowProcessTooltip(process);
            }
            this.clickTargets.add(new UiBtn(x + 7, rowY, rowWidth, 12,
                    Component.empty(), TEXT, () -> this.teleport(process)));
        }

        if (maxScroll > 0) {
            int trackX = x + w - 6;
            int trackHeight = listBottom - listTop;
            int thumbHeight = Math.max(8, trackHeight * visibleRows / processes.size());
            int thumbY = listTop + (trackHeight - thumbHeight) * this.slowScroll / maxScroll;
            gfx.fill(trackX, listTop, trackX + 2, listBottom, 0xFF202A36);
            gfx.fill(trackX, thumbY, trackX + 2, thumbY + thumbHeight, TEXT_DIM);
        }
    }

    private List<Component> slowProcessTooltip(MetricsSnapshot.SlowProcess process) {
        List<Component> lines = new ArrayList<>();
        lines.add(tr("metrics.gui.slow.tooltip.latency", formatLatency(process.nanos())));
        lines.add(tr("metrics.gui.slow.tooltip.channel", channelName(process.channel())));
        lines.add(tr("metrics.gui.slow.tooltip.face", process.face().getName()));
        lines.add(tr("metrics.gui.slow.tooltip.distance", process.distance()));
        lines.add(tr("metrics.gui.slow.tooltip.moved",
                formatCount(process.moved()), unit(process.channel())));
        lines.add(tr("metrics.gui.slow.tooltip.position",
                process.pos().getX(), process.pos().getY(), process.pos().getZ()));
        lines.add(tr("metrics.gui.slow.tooltip.dimension", process.dimension().toString()));
        lines.add(tr(MetricsClientHandler.canTeleport()
                ? "metrics.gui.slow.tooltip.teleport"
                : "metrics.gui.slow.tooltip.locked"));
        return lines;
    }

    private List<Component> slowWindowTooltip() {
        long remaining = Math.max(0L, MetricsSnapshot.SLOW_PROCESS_WINDOW_MS
                - MetricsClientHandler.slowWindowElapsedMillis());
        return List.of(
                tr("metrics.gui.slow.window.remaining", formatRemaining(remaining)),
                tr("metrics.gui.slow.window.marker"));
    }

    private void teleport(MetricsSnapshot.SlowProcess process) {
        if (!MetricsClientHandler.canTeleport()) {
            this.flash(tr("metrics.gui.teleport_unavailable"));
            return;
        }
        MetricsTeleportPacket.sendToServer(process.dimension(), process.pos());
        this.onClose();
    }

    private int detailRow(
            GuiGraphicsExtractor gfx, int x, int y, int w, String label, String value) {
        gfx.text(this.font, label, x + 8, y, TEXT_DIM);
        int maxValueWidth = w - 16 - this.font.width(label) - 6;
        String fitted = fit(value, maxValueWidth);
        gfx.text(this.font, fitted, x + w - 8 - this.font.width(fitted), y, TEXT);
        return y + 12;
    }

    private void drawFooter(
            GuiGraphicsExtractor gfx, Layout layout,
            MetricsSnapshot snapshot, int mouseX, int mouseY) {
        gfx.fill(layout.x(), layout.footerY() - 4,
                layout.x() + layout.w(), layout.footerY() - 3, PANEL_LINE);

        int buttonH = 16;
        int buttonY = layout.footerY() + 2;
        int gap = 4;
        int feedbackWidth = 20;
        int resetWidth = 62;
        int refreshWidth = 54;
        int feedbackX = layout.x() + layout.w() - feedbackWidth;
        int resetX = feedbackX - gap - resetWidth;
        int refreshX = resetX - gap - refreshWidth;

        boolean armed = System.currentTimeMillis() < this.resetArmedUntil;
        boolean canReset = MetricsClientHandler.canReset();
        Component resetLabel = armed ? tr("metrics.gui.button.confirm") : tr("metrics.gui.button.reset");
        int resetColor = armed ? RED : (canReset ? TEXT : TEXT_DIM);

        this.feedbackRect[0] = feedbackX;
        this.feedbackRect[1] = buttonY;
        this.feedbackRect[2] = feedbackWidth;
        this.feedbackRect[3] = buttonH;

        this.drawButton(gfx, refreshX, buttonY, refreshWidth, buttonH,
                tr("metrics.gui.button.refresh"), TEXT, mouseX, mouseY);
        this.drawButton(gfx, resetX, buttonY, resetWidth, buttonH,
                resetLabel, resetColor, mouseX, mouseY);
        this.drawButton(gfx, feedbackX, buttonY, feedbackWidth, buttonH,
                Component.empty(), TEXT_DIM, mouseX, mouseY);
        this.drawFeedbackIcon(gfx, mouseX, mouseY);

        this.clickTargets.add(new UiBtn(refreshX, buttonY, refreshWidth, buttonH,
                Component.empty(), TEXT, MetricsClientHandler::requestNow));
        this.clickTargets.add(new UiBtn(resetX, buttonY, resetWidth, buttonH,
                Component.empty(), resetColor, this::activateReset));
        this.clickTargets.add(new UiBtn(feedbackX, buttonY, feedbackWidth, buttonH,
                Component.empty(), TEXT_DIM, this::openFeedback));

        int leftWidth = refreshX - layout.x() - 12;
        String left = snapshot == null
                ? tr("metrics.gui.footer.hint").getString()
                : tr("metrics.gui.footer.updated",
                        relativeTime(MetricsClientHandler.lastUpdateMillis())).getString();
        gfx.text(this.font, fit(left, leftWidth), layout.x() + 2, layout.footerY() + 6, TEXT_DIM);
    }

    private void drawButton(
            GuiGraphicsExtractor gfx, int x, int y, int w, int h,
            Component label, int color, int mouseX, int mouseY) {
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        gfx.fill(x, y, x + w, y + h, hovered ? 0xFF2A3548 : 0xFF151C26);
        border(gfx, x, y, w, h, hovered ? TEXT_DIM : PANEL_LINE);
        if (label.getString().isEmpty()) {
            return;
        }
        gfx.centeredText(this.font, label, x + w / 2, y + (h - 9) / 2 + 1, color);
    }

    private void drawTab(
            GuiGraphicsExtractor gfx, int x, int y, int w, int h,
            Component label, boolean active) {
        gfx.fill(x, y, x + w, y + h, active ? 0xFF2A3548 : 0xFF151C26);
        border(gfx, x, y, w, h, active ? GOLD : PANEL_LINE);
        gfx.centeredText(this.font, label, x + w / 2, y + (h - 9) / 2 + 1,
                active ? GOLD : TEXT_DIM);
    }

    private void drawFeedbackIcon(GuiGraphicsExtractor gfx, int mouseX, int mouseY) {
        int fx = this.feedbackRect[0];
        int fy = this.feedbackRect[1];
        int fw = this.feedbackRect[2];
        int fh = this.feedbackRect[3];
        int envelopeWidth = 12;
        int envelopeHeight = 8;
        int ex = fx + (fw - envelopeWidth) / 2;
        int ey = fy + (fh - envelopeHeight) / 2;
        boolean hovered = mouseX >= fx && mouseX < fx + fw && mouseY >= fy && mouseY < fy + fh;
        int color = hovered ? 0xFFFFFFFF : BLUE;

        gfx.fill(ex, ey, ex + envelopeWidth, ey + envelopeHeight, color);
        gfx.fill(ex + 1, ey + 1, ex + envelopeWidth - 1, ey + envelopeHeight - 1, BG);
        for (int index = 0; index < 5; index++) {
            gfx.fill(ex + 1 + index, ey + 1 + index, ex + 2 + index, ey + 2 + index, color);
            gfx.fill(ex + envelopeWidth - 2 - index, ey + 1 + index,
                    ex + envelopeWidth - 1 - index, ey + 2 + index, color);
        }
        if (hovered) {
            List<Component> lines = new ArrayList<>();
            lines.add(tr("metrics.gui.feedback.l1"));
            lines.add(tr("metrics.gui.feedback.l2"));
            this.tooltip = lines;
        }
    }

    private void drawFlash(GuiGraphicsExtractor gfx, Layout layout) {
        if (System.currentTimeMillis() >= this.flashUntil || this.flash.getString().isEmpty()) {
            return;
        }
        int flashY = Math.max(layout.chartY() + 4, layout.footerY() - 14);
        gfx.centeredText(this.font, this.flash, this.width / 2, flashY, BLUE);
    }

    private ChartDataset dataset(MetricsSnapshot snapshot) {
        if (snapshot == null) {
            return new ChartDataset(List.of(), 0L, false, false);
        }
        if (this.mode == Mode.VOLUME && this.selected == null) {
            return new ChartDataset(List.of(), 0L, false, true);
        }

        List<MetricsSnapshot.HopStats> hops = this.selected == null
                ? snapshot.hops()
                : snapshot.channel(this.selected).hops();
        List<ChartBar> bars = new ArrayList<>(MetricsSnapshot.HOP_BUCKETS);
        long maxValue = 0L;
        boolean hasData = false;
        for (int bucket = 0; bucket < MetricsSnapshot.HOP_BUCKETS; bucket++) {
            MetricsSnapshot.Stats stats = hopStats(hops, bucket);
            long value = switch (this.mode) {
                case OPERATIONS -> stats.operations();
                case VOLUME -> stats.amount();
                case LATENCY -> stats.averageNanos();
            };
            if (stats.operations() > 0L) {
                hasData = true;
            }
            maxValue = Math.max(maxValue, value);
            bars.add(new ChartBar(
                    hopName(bucket),
                    hopRange(bucket),
                    value,
                    stats,
                    this.mode == Mode.VOLUME ? this.unit() : "",
                    HOP_COLORS[bucket]));
        }
        return new ChartDataset(bars, maxValue, hasData, false);
    }

    private List<Component> barTooltip(ChartBar bar) {
        List<Component> lines = new ArrayList<>();
        lines.add(tr("metrics.gui.chart.bar_title", bar.label(), bar.range()));
        lines.add(tr("metrics.gui.tooltip.operations", formatCount(bar.stats().operations())));
        lines.add(tr("metrics.gui.tooltip.attempts", formatCount(bar.stats().attempts())));
        lines.add(tr("metrics.gui.tooltip.success",
                formatPercent(bar.stats().successRate(), bar.stats().attempts())));
        if (bar.unit() != null && !bar.unit().isEmpty()) {
            lines.add(tr("metrics.gui.tooltip.volume",
                    formatCount(bar.stats().amount()), bar.unit()));
        }
        lines.add(tr("metrics.gui.tooltip.latency",
                bar.stats().operations() > 0L ? formatLatency(bar.stats().averageNanos())
                        : tr("metrics.gui.none")));
        return lines;
    }

    private MetricsSnapshot.Stats stats(MetricsSnapshot snapshot) {
        if (snapshot == null) {
            return MetricsSnapshot.Stats.EMPTY;
        }
        return this.selected == null ? snapshot.total() : snapshot.channel(this.selected).stats();
    }

    private String volumeText(MetricsSnapshot.Stats stats) {
        if (this.selected == null) {
            return tr("metrics.gui.mixed_units").getString();
        }
        return formatCount(stats.amount()) + " " + this.unit();
    }

    private String unit() {
        return unit(this.selected);
    }

    private String unit(CableType channel) {
        if (channel == null) {
            return "";
        }
        return switch (channel) {
            case ITEM -> tr("metrics.gui.unit.items").getString();
            case FLUID -> tr("metrics.gui.unit.fluid").getString();
            case ENERGY -> tr("metrics.gui.unit.energy").getString();
            case GAS, UNIVERSAL, REDSTONE -> tr("metrics.gui.unit.gas").getString();
            case ENTITY -> tr("metrics.gui.unit.entities").getString();
        };
    }

    private void activateReset() {
        long now = System.currentTimeMillis();
        if (!MetricsClientHandler.canReset()) {
            this.flash(tr("metrics.gui.reset_unavailable"));
            return;
        }
        if (now < this.resetArmedUntil) {
            this.resetArmedUntil = 0L;
            MetricsClientHandler.reset();
            this.flash(tr("metrics.gui.reset_requested"));
            return;
        }
        this.resetArmedUntil = now + RESET_CONFIRM_MS;
        this.flash(tr("metrics.gui.reset_confirm"));
    }

    private void openFeedback() {
        try {
            clickUrlAction(this.minecraft, this, new URI(FEEDBACK_URL));
        } catch (Exception exception) {
            this.flash(tr("metrics.gui.feedback.error"));
        }
    }

    private void flash(Component message) {
        this.flash = message;
        this.flashUntil = System.currentTimeMillis() + 2500L;
    }

    private Component channelName(CableType channel) {
        if (channel == null) {
            return tr("metrics.gui.channel.all");
        }
        return tr("metrics.gui.channel." + channel.name().toLowerCase(Locale.ROOT));
    }

    private Component modeName(Mode target) {
        return tr("metrics.gui.mode." + target.name().toLowerCase(Locale.ROOT));
    }

    private static Component hopName(int bucket) {
        return tr(switch (bucket) {
            case 0 -> "metrics.gui.hop.short";
            case 1 -> "metrics.gui.hop.medium";
            case 2 -> "metrics.gui.hop.long";
            default -> "metrics.gui.hop.extreme";
        });
    }

    private static Component hopRange(int bucket) {
        return tr(switch (bucket) {
            case 0 -> "metrics.gui.hop.short.range";
            case 1 -> "metrics.gui.hop.medium.range";
            case 2 -> "metrics.gui.hop.long.range";
            default -> "metrics.gui.hop.extreme.range";
        });
    }

    private static MetricsSnapshot.Stats hopStats(
            List<MetricsSnapshot.HopStats> hops, int bucket) {
        for (MetricsSnapshot.HopStats hop : hops) {
            if (hop.bucket() == bucket) {
                return hop.stats();
            }
        }
        return MetricsSnapshot.Stats.EMPTY;
    }

    private static int channelColor(CableType channel) {
        return switch (channel) {
            case ITEM -> GOLD;
            case FLUID -> BLUE;
            case ENERGY -> 0xFFFF8E64;
            case GAS -> GREEN;
            case ENTITY -> 0xFFC792EA;
            case REDSTONE, UNIVERSAL -> TEXT;
        };
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable(key, args);
    }

    private Component chartTitle() {
        return tr("metrics.gui.chart.title." + this.mode.name().toLowerCase(Locale.ROOT));
    }

    private String chartUnit(ChartDataset dataset, double niceMax) {
        if (!dataset.hasData() || dataset.needsChannel()) {
            return "";
        }
        return switch (this.mode) {
            case OPERATIONS -> "";
            case VOLUME -> this.unit();
            case LATENCY -> latencyScale(niceMax).unit();
        };
    }

    private String formatAxis(long value, double niceMax) {
        return switch (this.mode) {
            case LATENCY -> value <= 0L ? "0" : latencyScale(niceMax).format(value);
            case VOLUME, OPERATIONS -> formatCount(value);
        };
    }

    private int axisLabelWidth(ChartDataset dataset, double niceMax) {
        if (!dataset.hasData() || dataset.needsChannel()) {
            return 0;
        }
        int width = 0;
        for (int line = 0; line <= 3; line++) {
            long value = Math.round(niceMax * line / 3.0D);
            width = Math.max(width, this.font.width(this.formatAxis(value, niceMax)));
        }
        return width;
    }

    private static ValueScale latencyScale(double niceMax) {
        if (niceMax < 1_000.0D) {
            return new ValueScale("ns", 1.0D, 0);
        }
        if (niceMax < 1_000_000.0D) {
            double micros = niceMax / 1_000.0D;
            return new ValueScale("\u00b5s", 1_000.0D, micros < 10.0D ? 1 : 0);
        }
        if (niceMax < 1_000_000_000.0D) {
            double millis = niceMax / 1_000_000.0D;
            return new ValueScale("ms", 1_000_000.0D, millis < 10.0D ? 2 : 1);
        }
        return new ValueScale("s", 1_000_000_000.0D, 2);
    }

    private String formatPercent(double rate, long attempts) {
        if (attempts <= 0L) {
            return tr("metrics.gui.none").getString();
        }
        return String.format(Locale.ROOT, "%.1f%%", rate * 100.0D);
    }

    private static String formatMicros(long nanos) {
        return String.format(Locale.ROOT, "%.1f us", Math.max(0L, nanos) / 1_000.0D);
    }

    private String formatLatency(long nanos) {
        if (nanos <= 0L) {
            return tr("metrics.gui.none").getString();
        }
        if (nanos < 1_000L) {
            return nanos + " ns";
        }
        if (nanos < 1_000_000L) {
            return String.format(Locale.ROOT, "%.2f us", nanos / 1_000.0D);
        }
        if (nanos < 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.2f ms", nanos / 1_000_000.0D);
        }
        return String.format(Locale.ROOT, "%.2f s", nanos / 1_000_000_000.0D);
    }

    private static String formatCount(long value) {
        if (value < 0L) {
            return "0";
        }
        if (value < 1_000L) {
            return Long.toString(value);
        }
        if (value < 1_000_000L) {
            return trim(String.format(Locale.ROOT, "%.1fK", value / 1_000.0D));
        }
        if (value < 1_000_000_000L) {
            return trim(String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0D));
        }
        return trim(String.format(Locale.ROOT, "%.1fB", value / 1_000_000_000.0D));
    }

    private static String trim(String value) {
        return value.replace(".0K", "K").replace(".0M", "M").replace(".0B", "B");
    }

    private String relativeTime(long epochMillis) {
        if (epochMillis <= 0L) {
            return tr("metrics.gui.never").getString();
        }
        long seconds = Math.max(0L, (System.currentTimeMillis() - epochMillis) / 1_000L);
        if (seconds < 5L) {
            return tr("metrics.gui.relative.now").getString();
        }
        if (seconds < 60L) {
            return tr("metrics.gui.relative.seconds", seconds).getString();
        }
        long minutes = seconds / 60L;
        if (minutes < 60L) {
            return tr("metrics.gui.relative.minutes", minutes).getString();
        }
        long hours = minutes / 60L;
        if (hours < 24L) {
            return tr("metrics.gui.relative.hours", hours).getString();
        }
        return tr("metrics.gui.relative.days", hours / 24L).getString();
    }

    private String formatRemaining(long millis) {
        long seconds = Math.max(0L, (millis + 999L) / 1_000L);
        long minutes = seconds / 60L;
        long remainder = seconds % 60L;
        if (minutes <= 0L) {
            return tr("metrics.gui.duration.seconds", remainder).getString();
        }
        if (remainder <= 0L) {
            return tr("metrics.gui.duration.minutes", minutes).getString();
        }
        return tr("metrics.gui.duration.minutes_seconds", minutes, remainder).getString();
    }

    private String fit(String value, int maxWidth) {
        if (maxWidth <= 0 || this.font.width(value) <= maxWidth) {
            return value;
        }
        String suffix = "...";
        String fitted = value;
        while (!fitted.isEmpty() && this.font.width(fitted + suffix) > maxWidth) {
            fitted = fitted.substring(0, fitted.length() - 1);
        }
        return fitted + suffix;
    }

    private static double niceMax(long value) {
        if (value <= 0L) {
            return 1.0D;
        }
        double exponent = Math.floor(Math.log10(value));
        double base = Math.pow(10.0D, exponent);
        double fraction = value / base;
        double nice = fraction <= 1.0D ? 1.0D
                : fraction <= 2.0D ? 2.0D
                : fraction <= 5.0D ? 5.0D
                : 10.0D;
        return nice * base;
    }

    private static int mix(int first, int second, double amount) {
        int alpha = 0xFF;
        int red = (int) (((first >> 16) & 0xFF) * (1.0D - amount)
                + ((second >> 16) & 0xFF) * amount);
        int green = (int) (((first >> 8) & 0xFF) * (1.0D - amount)
                + ((second >> 8) & 0xFF) * amount);
        int blue = (int) ((first & 0xFF) * (1.0D - amount)
                + (second & 0xFF) * amount);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private void panelBox(GuiGraphicsExtractor gfx, int x, int y, int w, int h) {
        gfx.fill(x, y, x + w, y + h, PANEL_BG);
        border(gfx, x, y, w, h, PANEL_LINE);
    }

    private static void border(
            GuiGraphicsExtractor gfx, int x, int y, int w, int h, int color) {
        gfx.fill(x, y, x + w, y + 1, color);
        gfx.fill(x, y + h - 1, x + w, y + h, color);
        gfx.fill(x, y, x + 1, y + h, color);
        gfx.fill(x + w - 1, y, x + w, y + h, color);
    }
}
