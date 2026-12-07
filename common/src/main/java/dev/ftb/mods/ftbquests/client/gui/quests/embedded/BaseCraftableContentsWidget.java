package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.ftb.mods.ftblibrary.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.ConfigValue;
import dev.ftb.mods.ftblibrary.config.NameMap;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.ui.GuiHelper;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TextComponentUtils;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.util.TextUtils;
import dev.ftb.mods.ftbquests.util.component.CraftableResourceContentLine;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.stream.Stream;

public abstract class BaseCraftableContentsWidget<C extends CraftableResourceContentLine<V>, V> extends BaseContentsWidget<C> {
    public static final int TEXT_OFFSET = 5;
    @Nullable
    private final Component text;
    private final Icon icon;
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

    protected abstract Icon getIcon();

    protected abstract Component getText();

    protected abstract void showRecipes();

    protected abstract boolean showRecipesOfType(@Nullable ResourceLocation recipeType, @Nullable ResourceLocation recipeId);

    public V getResource() {
        return content.getResource();
    }

    protected List<String> getKnownRecipeTypeIds() {
        return Stream.concat(Stream.of(""), FTBQuests.getRecipeModHelper().getKnownRecipeTypeIds().stream().map(ResourceLocation::toString))
                .sorted().toList();
    }

    protected List<String> getKnownRecipeIds() {
        return Stream.concat(Stream.of(""), ClientQuestFile.INSTANCE.getKnownRecipeIds().stream())
                .sorted().toList();
    }

    @Override
    public ConfigGroup makeEditGroup(boolean forInline, ConfigCallback callback) {
        ConfigGroup config = super.makeEditGroup(forInline, callback).setNameKey("ftbquests.task.ftbquests." + key);

        NameMap<String> typeMap = NameMap.of("", getKnownRecipeTypeIds()).create();
        ConfigValue<String> type = typeMap.size() == 0 ?
                config.addString("recipe_type", content.getRecipeType(), content::setRecipeType, "") :
                config.addEnum("recipe_type", content.getRecipeType(), content::setRecipeType, typeMap);
        type.setNameKey("ftbquests.resource.recipe_type").setOrder(1);

        NameMap<String> idMap = NameMap.of("", getKnownRecipeIds()).create();
        ConfigValue<String> id = idMap.size() == 0 ?
                config.addString("recipe_id", content.getRecipeId(), content::setRecipeId, "") :
                config.addEnum("recipe_id", content.getRecipeId(), content::setRecipeId, idMap);

        id.setNameKey("ftbquests.resource.recipe_id").setCanEdit(() -> !type.getValue().isEmpty()).setOrder(2);

        if (!forInline) {
            config.addColor("bg_color", content.getBgColor(), content::setBgColor, Color4I.BLACK).withAlphaEditing()
                    .setNameKey("ftbquests.resource.bg_color").setOrder(3);
        }
        config.addColor("text_color", content.getTextColor(), content::setTextColor, Color4I.BLACK).withAlphaEditing()
                .setNameKey("ftbquests.resource.text_color").setOrder(3);

        return config.setNameKey("ftbquests.task.ftbquests." + key);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        if (hasBackground()) {
            content.getBgColor().withAlpha(64).draw(graphics, x, y, w, h);
            GuiHelper.drawHollowRect(graphics, x, y, w, h, content.getBgColor(), true);
            graphics.pose().pushPose();
            graphics.pose().translate(2, 2, 0);
            drawIconAndText(graphics, theme, x, y, h);
            graphics.pose().popPose();
        } else {
            drawIconAndText(graphics, theme, x, y, h);
        }
    }

    private void drawIconAndText(GuiGraphics graphics, Theme theme, int x, int y, int h) {
        icon.draw(graphics, x, y, content.getWidth(), content.getHeight());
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

            ResourceLocation type = TextUtils.maybeResourceLocation(getContent().getRecipeType());
            ResourceLocation id = TextUtils.maybeResourceLocation(getContent().getRecipeId());
            if (!showRecipesOfType(type, id)) {
                FTBQuestsClient.showInfoToast(Component.literal("No matching recipes"), Icons.BARRIER, Component.empty());
            }

            return true;
        }
        return false;
    }
}
