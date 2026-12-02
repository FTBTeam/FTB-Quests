package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.ftb.mods.ftblibrary.client.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.client.gui.GuiHelper;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TextComponentUtils;
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.util.component.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public abstract class BaseCraftableContentsWidget<C extends CraftableResourceContentLine<V>, V> extends BaseContentsWidget<C> {
    public static final int TEXT_OFFSET = 5;
    @Nullable
    private final Component text;
    private final Icon<?> icon;
    protected final String key;

    public BaseCraftableContentsWidget(Panel parent, C content, QuestDescriptionLine.EditCallback editCallback, String key) {
        super(parent, content, editCallback);
        this.key = key;

        icon = getIcon();
        text = getText();
        int w = content.getWidth() + (TextComponentUtils.isComponentEmpty(text) ? 0 : 2 + getGui().getTheme().getFont().width(text));
        setSize(w + 2, this.content.getHeight());
        if (hasBackground()) {
            // allows for outset border
            setSize(getWidth() + 6, getHeight() + 4);
        }
    }

    private boolean hasBackground() {
        return content.getBgColor().alphai() > 16;
    }

    protected abstract Icon<?> getIcon();

    protected abstract Component getText();

    protected abstract void showRecipes();

    protected abstract boolean showRecipesOfType(Identifier recipeType);

    public V getResource() {
        return content.getResource();
    }

    @Override
    public EditableConfigGroup makeEditGroup(ConfigCallback callback) {
        EditableConfigGroup config = super.makeEditGroup(callback).setNameKey("ftbquests.task.ftbquests." + key);

        config.addString("recipe_type", content.getRecipeType(), content::setRecipeType, "")
                .setNameKey("ftbquests.resource.recipe_type")
                .setOrder(1);
        config.addColor("bg_color", content.getBgColor(), content::setBgColor, Color4I.BLACK).withAlphaEditing()
                .setNameKey("ftbquests.resource.bg_color").setOrder(2);
        config.addColor("text_color", content.getTextColor(), content::setTextColor, Color4I.BLACK).withAlphaEditing()
                .setNameKey("ftbquests.resource.text_color").setOrder(2);

        return config.setNameKey("ftbquests.task.ftbquests." + key);
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
        if (hasBackground()) {
            IconHelper.renderIcon(content.getBgColor().withAlpha(64), graphics, x, y, w, h);
            GuiHelper.drawHollowRect(graphics, x, y, w, h, content.getBgColor(), true);
            graphics.pose().pushMatrix();
            graphics.pose().translate(2f, 2f);
            drawIconAndText(graphics, theme, x, y, h);
            graphics.pose().popMatrix();
        } else {
            drawIconAndText(graphics, theme, x, y, h);
        }
    }

    private void drawIconAndText(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int h) {
        IconHelper.renderIcon(icon, graphics, x, y, content.getWidth(), content.getHeight());
        if (text != null) {
            int y1 = y + (h - theme.getFontHeight()) / 2;
            theme.drawString(graphics, text, x + content.getWidth() + TEXT_OFFSET, y1, content.getTextColor(), 0);
        }
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (isMouseOver()) {
            if (maybeEditContent(button)) {
                return true;
            }

            String recipeType = getContent().getRecipeType();
            if (!recipeType.isEmpty()) {
                var type = Identifier.tryParse(recipeType);
                if (type != null) {
                    if (!showRecipesOfType(type)) {
                        FTBQuestsClient.showInfoToast(Component.literal("No such recipe"), Icons.BARRIER, Component.empty());
                    }
                }
            } else {
                showRecipes();
            }
            return true;
        }
        return false;
    }
}
