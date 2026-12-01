package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.architectury.fluid.FluidStack;
import dev.ftb.mods.ftblibrary.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.util.ModUtils;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftblibrary.util.client.ClientUtils;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.util.component.FluidContentLine;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class FluidContentsWidget extends BaseCraftableContentsWidget<FluidContentLine, FluidStack> {
    public FluidContentsWidget(Panel parent, FluidContentLine fluid, QuestDescriptionLine.EditCallback editCallback) {
        super(parent, fluid, editCallback, "fluid");
    }

    @Override
    protected Icon getIcon() {
        return Icon.getIcon(ClientUtils.getStillTexture(getResource())).withTint(Color4I.rgb(ClientUtils.getFluidColor(getResource())));
    }

    @Override
    protected Component getText() {
        return getResource().getName();
    }

    @Override
    public ConfigGroup makeEditGroup(ConfigCallback callback) {
        var config = super.makeEditGroup(callback);

        config.addFluidStack(key, content.getResource(), content::setResource, FluidStack.empty(), FluidStack.bucketAmount())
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
    protected boolean showRecipesOfType(ResourceLocation recipeType) {
        return FTBQuests.getRecipeModHelper().showRecipesOfType(getResource(), recipeType);
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        super.addMouseOverText(list);
        list.add(getResource().getName());
        String modName = ModUtils.getModName(getResource().getFluid()).orElse("?");
        list.add(Component.literal(modName).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
    }
}
