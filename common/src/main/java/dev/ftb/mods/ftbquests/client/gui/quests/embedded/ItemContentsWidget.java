package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.ftb.mods.ftblibrary.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.util.component.ItemContentLine;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class ItemContentsWidget extends BaseCraftableContentsWidget<ItemContentLine, ItemStack> {
    public ItemContentsWidget(Panel parent, ItemContentLine item, QuestDescriptionLine.EditCallback editCallback) {
        super(parent, item, editCallback, "item");
    }

    @Override
    protected Icon getIcon() {
        return ItemIcon.getItemIcon(getResource());
    }

    @Override
    protected Component getText() {
        return getResource().getHoverName();
    }

    @Override
    public ConfigGroup makeEditGroup(boolean forInline, ConfigCallback callback) {
        var config = super.makeEditGroup(forInline, callback);

        config.addItemStack(key, content.getResource(), content::setResource, ItemStack.EMPTY, 1)
                .setNameKey("ftbquests.task.ftbquests.item").setOrder(-10);

        return config;
    }

    public static ItemContentsWidget createForEditing(Panel panel) {
        return new ItemContentsWidget(panel, ItemContentLine.createDefault(), QuestDescriptionLine.EditCallback.NONE);
    }

    @Override
    protected void showRecipes() {
        FTBQuests.getRecipeModHelper().showRecipes(getResource());
    }

    @Override
    protected boolean showRecipesOfType(ResourceLocation recipeType, ResourceLocation recipeId) {
        return FTBQuests.getRecipeModHelper().showRecipesOfType(getResource(), recipeType, recipeId);
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        super.addMouseOverText(list);

        TooltipFlag flag = Minecraft.getInstance().options.advancedItemTooltips ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL;

        list.addAll(getResource().getTooltipLines(Item.TooltipContext.of(
                Minecraft.getInstance().level), Minecraft.getInstance().player, flag)
        );
    }
}
