package dev.ftb.mods.ftbquests.integration;

import dev.architectury.fluid.FluidStack;
import dev.ftb.mods.ftblibrary.config.Tristate;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftblibrary.ui.input.Key;
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;

public interface RecipeModHelper {
    void refreshAll(Components component);

    void refreshRecipes(QuestObjectBase object);

    /**
     * Show all recipes for the given item.
     * @param itemStack the item stack
     */
    void showRecipes(ItemStack itemStack);

    /**
     * Show all recipes for the given item.
     * @param fluidStack the Architectury fluid stack
     */
    void showRecipes(FluidStack fluidStack);

    /**
     * Show a recipes for an item, limiting to recipes of a specific JEI recipe type and/or a specific recipe ID.  If
     * the {@code recipeType} is null (regardless of the value of {@code recipeId}), this must behave like
     * {@link #showRecipes(ItemStack)}, and return true.
     *
     * @param stack the item
     * @param recipeType the JEI recipe type ID; if null, don't limit by recipe type
     * @param recipeId if non-null, limit display to this one recipe ID
     * @return true if such a recipe exists and was successfully shown, false otherwise
     */
    default boolean showRecipesOfType(ItemStack stack, @Nullable ResourceLocation recipeType, @Nullable ResourceLocation recipeId) {
        return true;
    }

    /**
     * Show a recipes for a fluid, limiting to recipes of a specific JEI recipe type and/or a specific recipe ID.  If
     * the {@code recipeType} is null (regardless of the value of {@code recipeId}), this must behave like
     * {@link #showRecipes(ItemStack)}, and return true.
     *
     * @param stack the fluid
     * @param recipeType the JEI recipe type ID; if null, don't limit by recipe type
     * @param recipeId if non-null, limit display to this one recipe ID
     * @return true if such a recipe exists and was successfully shown, false otherwise
     */
    default boolean showRecipesOfType(FluidStack stack, @Nullable ResourceLocation recipeType, @Nullable ResourceLocation recipeId) {
        return true;
    }

    default Collection<ResourceLocation> getKnownRecipeTypeIds() {
        return List.of();
    }

    default boolean isRecipeModAvailable() {
        return false;
    }

    Tristate toggleBookmark(ItemStack stack);

    /**
     * For supporting dynamic addition & removal of loot crates at runtime, based on reward table settings
     * @param toRemove items to remove
     * @param toAdd items to add
     */
    default void updateItemsDynamic(Collection<ItemStack> toRemove, Collection<ItemStack> toAdd) {
    }

    boolean isBookmarkKey(Key key);

    String getHelperName();

    @ApiStatus.NonExtendable
    default boolean tryToggleBookmark(Button button, Key key, Object ingredient) {
        if (button.isMouseOver() && isBookmarkKey(key) && ingredient instanceof ItemStack stack) {
            var result = toggleBookmark(stack);
            if (!result.isDefault()) {
                Component msg = Component.translatable((result.isTrue() ? "ftbquests.bookmark_added" : "ftbquests.bookmark_removed"), getHelperName());
                FTBQuestsClient.showInfoToast(msg, ItemIcon.getItemIcon(stack), stack.getItem().getDescription());
                return true;
            }
        }
        return false;
    }

    enum Components {
        QUESTS,
        LOOT_CRATES
    }

    class NoOp implements RecipeModHelper {
        @Override
        public void refreshAll(Components component) {
        }

        @Override
        public void refreshRecipes(QuestObjectBase object) {
        }

        @Override
        public void showRecipes(ItemStack itemStack) {
        }

        @Override
        public void showRecipes(FluidStack fluidStack) {
        }

        @Override
        public Tristate toggleBookmark(ItemStack stack) {
            return Tristate.DEFAULT;
        }

        @Override
        public boolean isBookmarkKey(Key key) {
            return false;
        }

        @Override
        public String getHelperName() {
            return "NO-OP";
        }
    }
}
