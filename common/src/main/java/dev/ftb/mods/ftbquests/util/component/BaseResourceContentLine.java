package dev.ftb.mods.ftbquests.util.component;

import com.mojang.datafixers.Products;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public abstract class BaseResourceContentLine<V> implements QuestDescriptionLine {
    private V resource;
    private int width;
    private int height;
    private Alignment align;

    protected static <P extends BaseResourceContentLine<?>> Products.P3<RecordCodecBuilder.Mu<P>, Integer, Integer, Alignment> baseParts(RecordCodecBuilder.Instance<P> pInstance) {
        return pInstance.group(
                Codec.INT.optionalFieldOf("width", 16).forGetter(BaseResourceContentLine::getWidth),
                Codec.INT.optionalFieldOf("height", 16).forGetter(BaseResourceContentLine::getHeight),
                Alignment.CODEC.optionalFieldOf("align", Alignment.LEFT).forGetter(BaseResourceContentLine::getAlign)
        );
    }

    protected BaseResourceContentLine(V resource, int width, int height, Alignment align) {
        this.resource = resource;
        this.width = width;
        this.height = height;
        this.align = align;
    }

    public boolean isFit() {
        return false;
    }

    public V getResource() {
        return resource;
    }

    public void setResource(V resource) {
        this.resource = resource;
    }

    public Alignment getAlign() {
        return align;
    }

    public void setAlign(Alignment align) {
        this.align = align;
    }

    public int getWidth() {
        return width;
    }

    public void setWidth(int width) {
        this.width = width;
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }
}
