package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class PageBreakWidget extends Widget {
    public PageBreakWidget(Panel parent) {
        super(parent);

        setWidth(parent.width - 8);
        setHeight(10);
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
        super.draw(graphics, theme, x, y, w, h);

        IconHelper.renderIcon(Color4I.GRAY, graphics, x, y + 4, w, 1);
        IconHelper.renderIcon(Color4I.GRAY.addBrightness(-0.25f), graphics, x, y + 5, w, 1);
    }
}
