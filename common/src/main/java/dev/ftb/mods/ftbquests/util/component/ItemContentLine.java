package dev.ftb.mods.ftbquests.util.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.ItemContentsWidget;
import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.util.Util;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import java.util.Optional;
import dev.ftb.mods.ftbquests.client.gui.MultilineTextEditorScreen;

import java.util.function.Function;

public class ItemContentLine extends CraftableResourceContentLine<ItemStack> {
    public static final MapCodec<ItemContentLine> CODEC = RecordCodecBuilder.mapCodec(instance ->
            craftableParts(instance).and(
                    ItemStack.CODEC.fieldOf("stack").forGetter(ItemContentLine::getResource)
            ).apply(instance, ItemContentLine::new));

    static final String TYPE_ID = "item";
    static final ContentType<ItemContentLine> TYPE = new ContentType<>(TYPE_ID, CODEC);

    private ItemContentLine(int width, int height, Alignment align, String recipeType, String recipeId, Color4I bgColor, Color4I textColor, ItemStack stack) {
        super(stack, width, height, align, recipeType, recipeId, bgColor, textColor);
    }

    public static ItemContentLine createDefault() {
        return new ItemContentLine(16, 16, Alignment.LEFT, "", "", Color4I.BLACK, Color4I.WHITE, ItemStack.EMPTY);
    }

    public ItemStack getResource() {
        return super.getResource().copy();
    }

    public void setResource(ItemStack resource) {
        super.setResource(resource.copy());
    }

    @Override
    public ContentType<?> contentType() {
        return TYPE;
    }

    @Override
    public Widget createWidget(Panel parent, Quest quest, EditCallback editCallback, boolean forPreview) {
        return new ItemContentsWidget(parent, this, editCallback);
    }

    @Override
    public JsonElement asInlineComponentJson(HolderLookup.Provider provider, String replacing) {
        String val = "id=" + BuiltInRegistries.ITEM.getKey(getResource().getItem()) + "&type=item";
        if (!getRecipeType().isEmpty()) {
            val += "&recipe_type=" + getRecipeType();
        }
        if (!getRecipeId().isEmpty()) {
            val += "&recipe_id=" + getRecipeId();
        }

        MutableComponent c = replacing == null ? getResource().getHoverName().copy() : Component.literal(replacing);
        c.withStyle(Style.EMPTY
                .withColor(getTextColor().rgb())
                .withClickEvent(new ClickEvent.Custom(MultilineTextEditorScreen.SHOW_RECIPE_ACTION, Optional.of(recipePayload(val))))
                .withHoverEvent(new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(getResource())))
        );
        return ComponentSerialization.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), c)
                .mapOrElse(Function.identity(), err ->
                        Util.make(new JsonObject(), o -> o.addProperty("error", err.message())));
    }
}
