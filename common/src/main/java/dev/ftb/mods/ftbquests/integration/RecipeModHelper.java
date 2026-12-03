package dev.ftb.mods.ftbquests.integration;

import dev.ftb.mods.ftblibrary.client.config.Tristate;
import dev.ftb.mods.ftblibrary.client.gui.input.Key;
import dev.ftb.mods.ftblibrary.client.gui.widget.Button;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.platform.fluid.FluidStack;
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;

public interface RecipeModHelper {
    RecipeModHelper NONE = new NoOp();

    String getHelperName();

    default void refreshAll(Components component) {
    }

    default void refreshRecipes(QuestObjectBase object) {
    }

    default void showRecipes(ItemStack object) {
    }

    default void showRecipes(FluidStack fluid) {
    }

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
    default boolean showRecipesOfType(ItemStack stack, @Nullable Identifier recipeType, @Nullable Identifier recipeId) {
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
    default boolean showRecipesOfType(FluidStack stack, @Nullable Identifier recipeType, @Nullable Identifier recipeId) {
        return true;
    }

    default Collection<Identifier> getKnownRecipeTypeIds() {
        return List.of();
    }

    /**
     * {@return all recipe IDs known to the recipe mod, for use in selection lists; may be empty}
     */
    default Collection<Identifier> getKnownRecipeIds() {
        return List.of();
    }

    default boolean isRecipeModAvailable() {
        return false;
    }

    default Tristate toggleBookmark(ItemStack stack) {
        return Tristate.DEFAULT;
    }

    /**
     * For supporting dynamic addition & removal of loot crates at runtime, based on reward table settings
     * @param toRemove items to remove
     * @param toAdd items to add
     */
    default void updateItemsDynamic(Collection<ItemStack> toRemove, Collection<ItemStack> toAdd) {
    }

    default boolean isBookmarkKey(Key key) {
        return false;
    }

    @ApiStatus.NonExtendable
    default boolean tryToggleBookmark(Button button, Key key, @Nullable Object ingredient) {
        if (button.isMouseOver() && isBookmarkKey(key) && ingredient instanceof ItemStack stack) {
            var result = toggleBookmark(stack);
            if (!result.isDefault()) {
                Component msg = Component.translatable((result.isTrue() ? "ftbquests.bookmark_added" : "ftbquests.bookmark_removed"), getHelperName());
                FTBQuestsClient.showInfoToast(msg, ItemIcon.ofItemStack(stack), stack.getItemName());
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
        public String getHelperName() {
            return "<NONE>";
        }
    }
}
