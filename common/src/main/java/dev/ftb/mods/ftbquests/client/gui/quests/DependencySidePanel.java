package dev.ftb.mods.ftbquests.client.gui.quests;

import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

// TODO not implemented yet
public class DependencySidePanel extends Panel {
    public DependencySidePanel(ViewQuestPanel parent) {
        super(parent);

        setSize(100, 100);
    }

    @Override
    public void addWidgets() {
    }

    @Override
    public void alignWidgets() {
        setPos(-120, 0);
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
    }
}
