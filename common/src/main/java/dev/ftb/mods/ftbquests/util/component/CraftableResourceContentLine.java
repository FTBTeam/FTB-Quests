package dev.ftb.mods.ftbquests.util.component;

import com.mojang.datafixers.Products;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftbquests.util.FTBQCodecs;
import net.minecraft.nbt.CompoundTag;

public abstract class CraftableResourceContentLine<V> extends BaseResourceContentLine<V> {
    private String recipeType;
    private String recipeId;
    private Color4I bgColor;
    private Color4I textColor;

    protected static <P extends CraftableResourceContentLine<?>> Products.P7<RecordCodecBuilder.Mu<P>, Integer, Integer, Alignment, String, String, Color4I, Color4I> craftableParts(RecordCodecBuilder.Instance<P> builder) {
        return baseParts(builder).and(builder.group(
                Codec.STRING.optionalFieldOf("recipe_type", "").forGetter(CraftableResourceContentLine::getRecipeType),
                Codec.STRING.optionalFieldOf("recipe_id", "").forGetter(CraftableResourceContentLine::getRecipeId),
                FTBQCodecs.COLOR_4I_STRING_CODEC.optionalFieldOf("bg_color", Color4I.BLACK).forGetter(p -> p.getBgColor()),
                FTBQCodecs.COLOR_4I_STRING_CODEC.optionalFieldOf("text_color", Color4I.WHITE).forGetter(p -> p.getTextColor())
        ));
    }

    protected CraftableResourceContentLine(V stack, int width, int height, Alignment align, String recipeType, String recipeId, Color4I bgColor, Color4I textColor) {
        super(stack, width, height, align);

        this.recipeType = recipeType;
        this.recipeId = recipeId;
        this.bgColor = bgColor;
        this.textColor = textColor;
    }

    protected static CompoundTag recipePayload(String recipeData) {
        CompoundTag tag = new CompoundTag();
        tag.putString("recipe", recipeData);
        return tag;
    }

    public String getRecipeType() {
        return recipeType;
    }

    public void setRecipeType(String recipeType) {
        this.recipeType = recipeType;
    }

    public String getRecipeId() {
        return recipeId;
    }

    public void setRecipeId(String recipeId) {
        this.recipeId = recipeId;
    }

    public Color4I getBgColor() {
        return bgColor;
    }

    public void setBgColor(Color4I bgColor) {
        this.bgColor = bgColor;
    }

    public Color4I getTextColor() {
        return textColor;
    }

    public void setTextColor(Color4I textColor) {
        this.textColor = textColor;
    }
}
