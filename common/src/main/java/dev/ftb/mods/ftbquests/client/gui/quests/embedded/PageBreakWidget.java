package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.Widget;
import net.minecraft.client.gui.GuiGraphics;

public class PageBreakWidget extends Widget {
    public PageBreakWidget(Panel parent) {
        super(parent);

        setWidth(parent.width - 8);
        setHeight(10);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        super.draw(graphics, theme, x, y, w, h);

        Color4I.GRAY.draw(graphics, x, y + 4, w, 1);
        Color4I.GRAY.addBrightness(-0.25f).draw(graphics, x, y + 5, w, 1);
    }
}
