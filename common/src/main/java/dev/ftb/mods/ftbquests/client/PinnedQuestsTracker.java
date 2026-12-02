package dev.ftb.mods.ftbquests.client;

import dev.ftb.mods.ftblibrary.client.gui.GuiHelper;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.client.util.ClientUtils;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.task.Task;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public enum PinnedQuestsTracker {
    INSTANCE;

    private static final int INTERVAL = 30;
    public static final int VERTICAL_SPACING = 3;
    // space kept free on each side of the title, for the quest screen's mode button (see PinnedQuestsWidget)
    private static final int TITLE_SIDE_RESERVE = 12;
    private static final int ICON_GAP = 2;

    private int ticker = 0;
    private boolean showChapterTitle;
    private boolean refreshNeeded = true;
    private PinnedQuestsTracker.@Nullable RenderData renderData;

    public void tick(ClientQuestFile file) {
        if (ticker < INTERVAL) {
            ticker++;
        }

        if (refreshNeeded && ticker >= INTERVAL) {
            collectPinnedQuests(file);
            refreshNeeded = false;
            ticker = 0;
        }
    }

    public void refresh() {
        refreshNeeded = true;
    }

    /**
     * Collect pinned quests right now if a refresh has been requested, bypassing the usual refresh interval. Intended
     * to be called by the quest screen, so the tracker responds immediately to anything that changes it.
     */
    public void refreshIfPending(ClientQuestFile file) {
        if (refreshNeeded) {
            collectPinnedQuests(file);
            refreshNeeded = false;
            ticker = 0;
        }
    }

    /** Refresh on the next tick, rather than waiting out the usual refresh interval */
    public void refreshImmediately() {
        refreshNeeded = true;
        ticker = INTERVAL;
    }

    /** Cycle between showing all tasks and showing quests only. (Hidden is deliberately not included, since
     *  the tracker, and thus the button, would no longer be visible to switch back) */
    public void toggleDetailLevel() {
        FTBQuestsClientConfig.PINNED_VISIBILITY.set(
                FTBQuestsClientConfig.PINNED_VISIBILITY.get() == PinnedTrackerVisibility.ALL ?
                        PinnedTrackerVisibility.QUESTS_ONLY : PinnedTrackerVisibility.ALL);
        FTBQuestsClientConfig.savePinnedVisibility();
        refreshImmediately();
    }

    private void collectPinnedQuests(ClientQuestFile file) {
        if (FTBQuestsClientConfig.PINNED_VISIBILITY.get() == PinnedTrackerVisibility.HIDDEN) {
            renderData = null;
            return;
        }

        TeamData data = FTBQuestsClient.getClientPlayerData();

        showChapterTitle = false;
        List<Quest> pinnedQuests = new ArrayList<>();
        LongSet pinnedIds = data.getPinnedQuestIds(ClientUtils.getClientPlayer());
        if (!pinnedIds.isEmpty()) {
            if (pinnedIds.contains(TeamData.AUTO_PIN_ID)) {
                // special auto-pin value: collect all quests which can be done now
                boolean wholeBook = FTBQuestsClientConfig.AUTO_PIN_FOLLOWS.get() == AutoPinTarget.QUEST_BOOK;
                file.forAllQuests(quest -> {
                    if (!quest.getTasks().isEmpty()  // a newly-created quest has no tasks and would show as "Unnamed"
                            && !data.isCompleted(quest)
                            && quest.isVisible(data)
                            && data.canStartTasks(quest, !FTBQuestsClientConfig.PINNED_EXCLUDE_FLEXIBLE.get())
                            && (wholeBook || file.isChapterSelected(quest.getChapter())))
                    {
                        pinnedQuests.add(quest);
                    }
                });
                showChapterTitle = !wholeBook;
            } else {
                for (long id : pinnedIds) {
                    var quest = file.getQuest(id);
                    if (quest != null) {
                        pinnedQuests.add(quest);
                    }
                }
            }
        }

        rebuildPinnedText(pinnedQuests, Minecraft.getInstance(), data);
    }

    private void rebuildPinnedText(List<Quest> pinnedQuests, Minecraft mc, TeamData data) {
        if (FTBQuestsClientConfig.PINNED_VISIBILITY.get() == PinnedTrackerVisibility.HIDDEN) {
            return;
        }

        List<FormattedCharSequence> lines = new ArrayList<>();
        LongList lineQuestIds = new LongArrayList();
        List<@Nullable Icon> lineIcons = new ArrayList<>();  // parallel to lines; null where no icon is drawn
        for (int i = 0; i < pinnedQuests.size(); i++) {
            Quest quest = pinnedQuests.get(i);

            if (i > 0) {
                lines.add(FormattedCharSequence.EMPTY);  // separator line between quests
                lineQuestIds.add(0L);
            }

            padIcons(lineIcons, lines.size());
            int titleLine = lines.size();
            lines.addAll(mc.font.split(FormattedText.composite(
                    mc.font.getSplitter().headByWidth(quest.getTitle(), 160, Style.EMPTY.withBold(true)),
                    Component.literal(" ")
                            .withStyle(ChatFormatting.DARK_AQUA)
                            .append(data.getRelativeProgress(quest) + "%")
            ), 500));
            padIds(lineQuestIds, quest.id, lines.size());
            padIcons(lineIcons, titleLine);
            lineIcons.add(quest.getIcon());  // icon goes on the first line of the quest's title only

            if (FTBQuestsClientConfig.PINNED_VISIBILITY.get() == PinnedTrackerVisibility.ALL) {
                for (Task task : quest.getTasks()) {
                    if (!data.isCompleted(task)) {
                        lines.addAll(mc.font.split(FormattedText.composite(
                                Component.literal("└").withStyle(ChatFormatting.GRAY),
                                mc.font.getSplitter().headByWidth(task.getMutableTitle().withStyle(ChatFormatting.GRAY), 160, Style.EMPTY.applyFormat(ChatFormatting.GRAY)),
                                Component.literal(" ")
                                        .withStyle(ChatFormatting.GREEN)
                                        .append(task.formatProgress(data, data.getProgress(task)))
                                        .append("/")
                                        .append(task.formatMaxProgress())
                        ), 500));
                        padIds(lineQuestIds, quest.id, lines.size());
                    }
                }
            }
        }

        padIcons(lineIcons, lines.size());
        renderData = RenderData.create(List.copyOf(lines), lineQuestIds, lineIcons, showChapterTitle, mc.font);
    }

    private static void padIcons(List<@Nullable Icon> icons, int total) {
        while (icons.size() < total) {
            icons.add(null);
        }
    }

    // keep lineQuestIds the same length as the lines list (a quest title/task can wrap to several lines)
    private static void padIds(LongList ids, long questId, int total) {
        while (ids.size() < total) {
            ids.add(questId);
        }
    }

    /** @return true if there is something to draw */
    public boolean hasContent() {
        return renderData != null && !renderData.pinnedQuestText().isEmpty();
    }

    /** @return unscaled width of the tracker box */
    public int getContentWidth() {
        return renderData == null ? 0 : renderData.width;
    }

    /** @return unscaled height of the tracker box */
    public int getContentHeight() {
        return renderData == null ? 0 : renderData.height;
    }

    /** @return unscaled height of the draggable title bar */
    public int getTitleBarHeight() {
        return Minecraft.getInstance().font.lineHeight + 5;
    }

    /**
     * Find the quest listed at the given y position
     * @param localY y offset (unscaled) from the top of the tracker box
     * @return the quest ID, or 0 if there is no quest at that position
     */
    public long getQuestIdAt(int localY) {
        if (renderData == null) return 0L;

        Font font = Minecraft.getInstance().font;
        int yPos = font.lineHeight + 8;
        for (int i = 0; i < renderData.pinnedQuestText.size(); i++) {
            int lineHeight = renderData.pinnedQuestText.get(i) == FormattedCharSequence.EMPTY ? VERTICAL_SPACING : font.lineHeight;
            if (localY >= yPos && localY < yPos + lineHeight) {
                return i < renderData.lineQuestIds.size() ? renderData.lineQuestIds.getLong(i) : 0L;
            }
            yPos += lineHeight;
        }
        return 0L;
    }

    void render(Minecraft mc, GuiGraphicsExtractor graphics) {
        if (!hasContent() || ClientUtils.getCurrentGuiAs(QuestScreen.class) != null) {
            return;  // in-screen version is drawn by the quest screen itself
        }
        assert renderData != null;

        int width = renderData.width;
        int height = renderData.height;

        float scale = FTBQuestsClientConfig.PINNED_QUESTS_SCALE.get().floatValue();
        int insetX = FTBQuestsClientConfig.PINNED_QUESTS_INSET_X.get();
        int insetY = FTBQuestsClientConfig.PINNED_QUESTS_INSET_Y.get();
        var pos = FTBQuestsClientConfig.PINNED_QUESTS_POS.get().getPanelPos(
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(),
                (int) (width * scale), (int) (height * scale),
                insetX, insetY
        );

        graphics.pose().pushMatrix();
        graphics.pose().translate(pos.x(), pos.y());
        graphics.pose().scale(scale, scale);

        drawContent(mc, graphics, -1);

        graphics.pose().popMatrix();
    }

    /**
     * Draw the tracker box at the current pose origin (caller is responsible for translate/scale).
     * @param hoverY unscaled y of the mouse relative to the box, to highlight the hovered quest; -1 for none
     */
    public void drawContent(Minecraft mc, GuiGraphicsExtractor graphics, int hoverY) {
        if (!hasContent()) return;
        assert renderData != null;

        int width = renderData.width;
        int height = renderData.height;

        GuiHelper.drawHollowRect(graphics, 0, 0, width, height, Color4I.BLACK.withAlpha(100), false);
        IconHelper.renderIcon(Color4I.BLACK.withAlpha(100), graphics, 0, 0, width, height);
        IconHelper.renderIcon(Color4I.GRAY.withAlpha(50), graphics, 1, 1, width - 2, mc.font.lineHeight + 4);
        IconHelper.renderIcon(Color4I.BLACK, graphics, 0, mc.font.lineHeight + 4, width, 1);

        graphics.text(mc.font, renderData.title, (width - renderData.titleWidth) / 2, 4, 0xFFFFFF00);
        long hoverQuest = hoverY >= 0 ? getQuestIdAt(hoverY) : 0L;
        int yPos = mc.font.lineHeight + 8;
        for (int i = 0; i < renderData.pinnedQuestText.size(); i++) {
            FormattedCharSequence fcs = renderData.pinnedQuestText.get(i);
            if (fcs == FormattedCharSequence.EMPTY) {
                yPos += VERTICAL_SPACING;
            } else {
                if (hoverQuest != 0L && renderData.lineQuestIds.getLong(i) == hoverQuest) {
                    IconHelper.renderIcon(Color4I.WHITE.withAlpha(30), graphics, 1, yPos - 1, width - 2, mc.font.lineHeight + 1);
                }
                Icon icon = renderData.lineIcons.get(i);
                int textX = 4;
                if (icon != null) {
                    // icon is no taller than the text, so scales with the tracker
                    IconHelper.renderIcon(icon, graphics, 4, yPos, mc.font.lineHeight, mc.font.lineHeight);
                    textX += mc.font.lineHeight + ICON_GAP;
                }
                graphics.text(mc.font, fcs, textX, yPos, 0xFFFFFFFF);
                yPos += mc.font.lineHeight;
            }
        }
    }

    private record RenderData(
            Component title,
            List<FormattedCharSequence> pinnedQuestText,
            LongList lineQuestIds,
            List<@Nullable Icon> lineIcons,
            int titleWidth,
            int width,
            int height
    )
    {
        static RenderData create(List<FormattedCharSequence> lines, LongList lineQuestIds, List<@Nullable Icon> lineIcons, boolean showChapterTitle, Font font) {
            MutableComponent title = Component.translatable("ftbquests.pinned");
            if (showChapterTitle) {
                ClientQuestFile.getInstance().getQuestScreen().flatMap(QuestScreen::getSelectedChapter)
                        .ifPresent(chapter -> title.append(": ").append(chapter.getTitle()));
            }
            int titleWidth = font.width(title);
            int width = titleWidth + 5 + 2 * TITLE_SIDE_RESERVE;
            int height = font.lineHeight + 10;
            for (int i = 0; i < lines.size(); i++) {
                FormattedCharSequence s = lines.get(i);
                int iconSpace = lineIcons.get(i) != null ? font.lineHeight + ICON_GAP : 0;
                width = Math.max(width, (int) font.getSplitter().stringWidth(s) + iconSpace);
                height += s == FormattedCharSequence.EMPTY ? VERTICAL_SPACING : font.lineHeight;
            }
            width += 8;

            return new RenderData(title, lines, lineQuestIds, lineIcons, titleWidth, width, height);
        }
    }
}
