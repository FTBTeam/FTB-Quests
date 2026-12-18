package dev.ftb.mods.ftbquests.client.gui.quests;

import dev.ftb.mods.ftblibrary.config.NameMap;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.ui.*;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.ui.layout.*;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObject;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.theme.property.ThemeProperties;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Renders a list of quests, which are either dependencies or dependents of the view quests panel's current quest.
 * Can be filtered by completed/uncompleted, and clicking a quest opens it in the view quest panel.
 */
public class DepSidePanel extends Panel {
    private final boolean dependencies;
    private static final int MIN_WIDTH = 100;
    private static final int ICON_SIZE = 12;
    private static final int ROW_SPACING = 4;
    private static final int H_PADDING = 4;

    private final List<Quest> depQuests = new ArrayList<>();
    private boolean isOpen = false;
    private ShowWhat showWhat = ShowWhat.ALL;
    private ShowButton showButton;

    public DepSidePanel(ViewQuestPanel parent, boolean dependencies) {
        super(parent);
        this.dependencies = dependencies;

        // width is decided explicitly in alignWidgets(); height follows content
        setFitContent(false, true);
        // when taller than the screen, the panel is capped (see alignWidgets) and scrolls its content itself
        setOnlyRenderWidgetsInside(true);
        setOnlyInteractWithWidgetsInside(true);
    }

    @Override
    public void addWidgets() {
        updateDepQuests();

        Panel topPanel = new ManagedLayoutPanel(this, WidgetLayout.horizontal().crossAlign(Align.CENTER).build(), mlp -> {
            mlp.setFitContent(false, true);
            TextField titleField = new TextField(mlp).setText(Component.translatable(dependencies ? "ftbquests.dependencies" : "ftbquests.dependents"));
            titleField.setLayoutHints(LayoutHints.DEFAULT.withHFlex(Flex.RESIZE));
            mlp.add(titleField);
            SimpleButton closeBtn = new SimpleButton(mlp, Component.empty(), Icons.CANCEL, (b, mb) -> toggle());
            mlp.add(closeBtn);
            closeBtn.setSize(12, 12);
        });

        var listPanel = new ManagedLayoutPanel(this, WidgetLayout.vertical().fillCross().spacing(2).build(), mlp -> {
            depQuests.forEach(dep -> {
                if (showWhat.shouldShow(dep)) {
                    mlp.add(new DepElement(mlp, dep));
                }
            });
        }).fitContent(false, true);

        showButton = new ShowButton(this, val -> {
            showWhat = val;
            showButton.updateTitle();
            listPanel.refreshWidgets();
            alignWidgets();
        });
        showButton.setHeight(16);
        showButton.updateTitle();

        addAll(topPanel, showButton, listPanel);
    }

    public void updateDepQuests() {
        depQuests.clear();

        if (parent instanceof ViewQuestPanel vqp && vqp.getViewedQuest() != null) {
            TeamData data = ClientQuestFile.getInstance().selfTeamData;
            Stream<QuestObject> s = dependencies ? vqp.getViewedQuest().streamDependencies() : vqp.getViewedQuest().getDependants().stream();
            List<Quest> deps = s.filter(qo -> qo.isValid() && qo.isVisible(data) && qo instanceof Quest)
                    .map(qo -> (Quest) qo)
                    .toList();
            depQuests.addAll(deps);
        }
    }

    public void toggle() {
        isOpen = !isOpen;
    }

    public boolean isEmpty() {
        return depQuests.isEmpty();
    }

    public int uncompletedQuestCount() {
        return ShowWhat.UNCOMPLETED.count(depQuests);
    }

    @Override
    public boolean checkMouseOver(int mouseX, int mouseY) {
        if (!isOpen) {
            return false;
        }

        var ax = getX();
        var ay = getY();
        return mouseX >= ax && mouseY >= ay && mouseX < ax + width && mouseY < ay + height;
    }

    @Override
    public boolean shouldDraw() {
        return isOpen && !isEmpty();
    }

    @Override
    public void alignWidgets() {
        // width: wide enough for the longest title, but within [MIN_WIDTH, space to the left of the view quest panel]
        int max = Math.max(MIN_WIDTH, parent.getX() - 5);
        setWidth(Math.clamp(preferredWidth(), MIN_WIDTH, max));
        // relative to the view quest panel; right edge pinned beside it
        int screenHeight = parent.getParent().getHeight();
        setLayoutHints(LayoutHints.DEFAULT.withMaxSize(LayoutHints.UNBOUNDED, Math.max(0, screenHeight - 10)));
        setPos(dependencies ? -(width + 2) : parent.getWidth() + 2, 0);

        super.alignWidgets();

        // keep the whole panel on screen, scrolling its content if it doesn't fit
        int minY = 5 - parent.getY();
        int maxY = screenHeight - 5 - height - parent.getY();
        setY(Math.clamp(0, minY, Math.max(minY, maxY)));
    }

    private int preferredWidth() {
        Theme theme = getGui().getTheme();
        int widest = 0;
        for (Quest q : depQuests) {
            widest = Math.max(widest, theme.getStringWidth(q.getTitle()));
        }
        return widest + ICON_SIZE + ROW_SPACING + ROW_SPACING + ICON_SIZE + H_PADDING * 2;
    }

    @Override
    protected @Nullable WidgetLayout getLayout() {
        return WidgetLayout.vertical().padding(new Insets(2, 4, 4, 4)).fillCross().spacing(5).build();
    }

    @Override
    public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        if (isOpen) {
            ThemeProperties.QUEST_VIEW_BACKGROUND.get().draw(graphics, x, y, w, h);
        }
    }

    private static boolean isCompleted(Quest q) {
        if (ClientQuestFile.INSTANCE == null || ClientQuestFile.INSTANCE.selfTeamData.isLocked()) {
            return false;
        }
        return ClientQuestFile.INSTANCE.selfTeamData.isCompleted(q);
    }

    @Override
    public void drawOffsetBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        // drawn with the scroll offset applied, so the separator scrolls along with the widgets
        ThemeProperties.QUEST_VIEW_BORDER.get().draw(graphics, x, y + getWidgets().getFirst().getHeight() + 4, w, 1);
    }

    public boolean isOpen() {
        return isOpen;
    }

    private enum ShowWhat {
        ALL("all"),
        COMPLETED("completed"),
        UNCOMPLETED("uncompleted");

        static final NameMap<ShowWhat> NAME_MAP = NameMap.of(ALL, ShowWhat.values()).create();
        private final String id;

        ShowWhat(String id) {
            this.id = id;
        }

        boolean shouldShow(Quest q) {
            return switch (this) {
                case ALL -> true;
                case COMPLETED -> isCompleted(q);
                case UNCOMPLETED -> !isCompleted(q);
            };
        }

        int count(List<Quest> deps) {
            if (this == ALL) return deps.size();
            int completed = (int) deps.stream().filter(DepSidePanel::isCompleted).count();
            if (this == COMPLETED) {
                return completed;
            } else {
                return deps.size() - completed;
            }
        }

        public Component getComponent(int count) {
            return Component.translatable("ftbquests.dependencies.show." + id, count);
        }
    }

    private class ShowButton extends SimpleTextButton {
        private final Consumer<ShowWhat> onCycled;

        ShowButton(Panel panel, Consumer<ShowWhat> onCycled) {
            super(panel, Component.empty(), Color4I.empty());
            this.onCycled = onCycled;
        }

        void updateTitle() {
            setTitle(showWhat.getComponent(showWhat.count(depQuests)));
        }

        @Override
        public void onClicked(MouseButton button) {
            playClickSound();
            onCycled.accept(button.isLeft() ? ShowWhat.NAME_MAP.getNext(showWhat) : ShowWhat.NAME_MAP.getPrevious(showWhat));
        }

        @Override
        public boolean renderTitleInCenter() {
            return false;
        }
    }

    private static class DepElement extends Panel {
        private final Quest depQuest;

        public DepElement(Panel parent, Quest depQuest) {
            super(parent);
            this.depQuest = depQuest;

            setFitContent(false, true);
        }

        @Override
        public void addWidgets() {
            add(new ManagedLayoutPanel(this, WidgetLayout.horizontal().padding(1).spacing(ROW_SPACING).crossAlign(Align.CENTER).build(), mlp -> {
                Button icon = Button.builder(mlp, mb -> openTheQuest()).withIcon(depQuest.getIcon()).drawBackground(false).build();
                icon.setSize(16, 16);
                mlp.add(icon);

                TextField titleField = new TextField(mlp).setWrapToWidth().setText(depQuest.getTitle());
                titleField.setLayoutHints(LayoutHints.DEFAULT.withHFlex(Flex.RESIZE));
                mlp.add(titleField);

                 if (isCompleted(depQuest)) {
                    IconWidget check = new IconWidget(mlp, Icons.ACCEPT);
                    check.setSize(ICON_SIZE, ICON_SIZE);
                    mlp.add(check);
                }
            }).fitContent(false, true));

            if (!isCompleted(depQuest)) {
                add(new ManagedLayoutPanel(this, WidgetLayout.flow().padding(new Insets(0, 0, 3, 20)).lineAlign(Align.START).build(), mlp -> {
                   depQuest.getTasks().forEach(task -> {
                       TaskButton btn = new TaskButton(mlp, task).forSidePanel();
                       btn.setSize(ICON_SIZE, ICON_SIZE);
                       mlp.add(btn);
                   });
                }).fitContent(false, true));
            }
        }

        @Override
        protected @Nullable WidgetLayout getLayout() {
            return WidgetLayout.vertical().padding(2).spacing(0).fillCross().build();
        }

        @Override
        public void drawBackground(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
            GuiHelper.drawHollowRect(graphics, x, y, w, h, Color4I.GRAY.withAlpha(isMouseOver() ? 192 : 40), false);
        }

        @Override
        public boolean mousePressed(MouseButton button) {
            if (super.mousePressed(button)) {
                return true;
            }
            if (isMouseOver()) {
                openTheQuest();
                return true;
            }
            return false;
        }

        private void openTheQuest() {
            ClientQuestFile.getInstance().getQuestScreen().ifPresent(s -> s.open(depQuest, true));
        }
    }
}
