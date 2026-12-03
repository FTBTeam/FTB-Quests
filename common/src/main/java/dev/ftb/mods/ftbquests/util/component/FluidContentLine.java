package dev.ftb.mods.ftbquests.util.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.architectury.fluid.FluidStack;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.FluidContentsWidget;
import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.Util;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;

import java.util.function.Function;

public class FluidContentLine extends CraftableResourceContentLine<FluidStack> {
    public static final MapCodec<FluidContentLine> CODEC = RecordCodecBuilder.mapCodec(
            instance -> craftableParts(instance).and(
                    FluidStack.CODEC.fieldOf("stack").forGetter(FluidContentLine::getResource)
            ).apply(instance, FluidContentLine::new));

    public static final String TYPE_ID = "fluid";
    static final ContentType<FluidContentLine> TYPE = new ContentType<>(TYPE_ID, CODEC);

    private FluidContentLine(int width, int height, Alignment align, String recipeType, String recipeId, Color4I bgColor, Color4I textColor, FluidStack stack) {
        super(stack, width, height, align, recipeType, recipeId, bgColor, textColor);
    }

    public static FluidContentLine createDefault() {
        return new FluidContentLine(16, 16, Alignment.LEFT, "", "", Color4I.BLACK, Color4I.WHITE, FluidStack.empty());
    }

    @Override
    public ContentType<?> contentType() {
        return TYPE;
    }

    @Override
    public void setResource(FluidStack resource) {
        super.setResource(resource.copy());
    }

    @Override
    public FluidStack getResource() {
        return super.getResource().copy();
    }

    @Override
    public Widget createWidget(Panel parent, Quest quest, EditCallback editCallback, boolean forPreview) {
        return new FluidContentsWidget(parent, this, editCallback);
    }

    @Override
    public JsonElement asInlineComponentJson(HolderLookup.Provider provider, String replacing) {
        String val = "recipe:id=" + BuiltInRegistries.FLUID.getKey(getResource().getFluid()) + "&type=fluid";
        if (!getRecipeType().isEmpty()) {
            val += "&recipe_type=" + getRecipeType();
        }
        if (!getRecipeId().isEmpty()) {
            val += "&recipe_id=" + getRecipeId();
        }

        MutableComponent c = replacing == null ? Component.translatable(getResource().getTranslationKey()) : Component.literal(replacing);
        c.withStyle(Style.EMPTY
                .withColor(getTextColor().rgb())
                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, val))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, getResource().getName()))
        );
        return ComponentSerialization.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), c)
                .mapOrElse(Function.identity(), err ->
                        Util.make(new JsonObject(), o -> o.addProperty("error", err.message())));
    }
}
