package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import org.jspecify.annotations.Nullable;
import dev.ftb.mods.ftblibrary.platform.fluid.FluidStack;
import dev.ftb.mods.ftblibrary.client.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.util.ModUtils;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftblibrary.client.util.ClientUtils;
import dev.ftb.mods.ftblibrary.client.util.TextureAtlasSpriteRef;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.util.component.FluidContentLine;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

public class FluidContentsWidget extends BaseCraftableContentsWidget<FluidContentLine, FluidStack> {
    public FluidContentsWidget(Panel parent, FluidContentLine fluid, QuestDescriptionLine.EditCallback editCallback) {
        super(parent, fluid, editCallback, "fluid");
    }

    @Override
    protected Icon<?> getIcon() {
        return new TextureAtlasSpriteRef(ClientUtils.getStillTexture(getResource()))
                .createIcon(Color4I.rgb(ClientUtils.getFluidColor(getResource())));
    }

    @Override
    protected Component getText() {
        return getResource().name();
    }

    @Override
    public EditableConfigGroup makeEditGroup(boolean forInline, ConfigCallback callback) {
        var config = super.makeEditGroup(forInline, callback);

        config.addFluidStack(key, content.getResource(), content::setResource, FluidStack.empty(), FluidStack.bucketFluidAmount())
                .setNameKey("ftbquests.task.ftbquests.fluid").setOrder(-10);

        return config;
    }

    public static FluidContentsWidget createForEditing(Panel panel) {
        return new FluidContentsWidget(panel, FluidContentLine.createDefault(), QuestDescriptionLine.EditCallback.NONE);
    }

    @Override
    protected void showRecipes() {
        FTBQuests.getRecipeModHelper().showRecipes(getResource());
    }

    @Override
    protected boolean showRecipesOfType(@Nullable Identifier recipeType, @Nullable Identifier recipeId) {
        return FTBQuests.getRecipeModHelper().showRecipesOfType(getResource(), recipeType, recipeId);
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        super.addMouseOverText(list);
        list.add(getResource().name());
        String modName = ModUtils.getModName(getResource().fluid()).orElse("?");
        if (Minecraft.getInstance().options.advancedItemTooltips) {
            list.add(Component.literal(BuiltInRegistries.FLUID.getKey(getResource().fluid()).toString()).withStyle(ChatFormatting.DARK_GRAY));
            list.add(Component.translatable("item.components", getResource().getComponents().size()).withStyle(ChatFormatting.DARK_GRAY));
        }
        list.add(Component.literal(modName).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
    }
}
