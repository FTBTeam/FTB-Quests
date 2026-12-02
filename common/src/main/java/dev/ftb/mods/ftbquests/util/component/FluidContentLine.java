package dev.ftb.mods.ftbquests.util.component;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.ftb.mods.ftblibrary.platform.fluid.FluidStack;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.FluidContentsWidget;
import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import java.util.Optional;
import dev.ftb.mods.ftbquests.client.gui.MultilineTextEditorScreen;

public class FluidContentLine extends CraftableResourceContentLine<FluidStack> {
    public static final MapCodec<FluidContentLine> CODEC = RecordCodecBuilder.mapCodec(
            instance -> craftableParts(instance).and(
                    FluidStack.CODEC.fieldOf("stack").forGetter(FluidContentLine::getResource)
            ).apply(instance, FluidContentLine::new));

    public static final String TYPE_ID = "fluid";
    static final ContentType<FluidContentLine> TYPE = new ContentType<>(TYPE_ID, CODEC);

    private FluidContentLine(int width, int height, Alignment align, String recipeType, Color4I bgColor, Color4I textColor, FluidStack stack) {
        super(stack, width, height, align, recipeType, bgColor, textColor);
    }

    public static FluidContentLine createDefault() {
        return new FluidContentLine(16, 16, Alignment.LEFT, "", Color4I.BLACK, Color4I.WHITE, FluidStack.empty());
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
    public String asInlineComponentJson(HolderLookup.Provider provider) {
        String val = "id=" + BuiltInRegistries.FLUID.getKey(getResource().fluid()) + "&type=fluid";
        if (!getRecipeType().isEmpty()) {
            val += "&recipe_type=" + getRecipeType();
        }
        Component c = getResource().name().copy().withStyle(Style.EMPTY
                .withColor(getTextColor().rgb())
                .withClickEvent(new ClickEvent.Custom(MultilineTextEditorScreen.SHOW_RECIPE_ACTION, Optional.of(recipePayload(val))))
                .withHoverEvent(new HoverEvent.ShowText(getResource().name()))
        );
        return ComponentSerialization.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), c)
                .mapOrElse(JsonElement::toString, err -> "{error: \"" + err + "\"}");
    }
}
