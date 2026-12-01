package dev.ftb.mods.ftbquests.util.component;

import com.mojang.serialization.Codec;
import dev.ftb.mods.ftblibrary.config.NameMap;
import net.minecraft.util.StringRepresentable;

public enum Alignment implements StringRepresentable {
    LEFT("left"),
    CENTER("center"),
    RIGHT("right");

    public static final Codec<Alignment> CODEC = StringRepresentable.fromEnum(Alignment::values);
    public static final NameMap<Alignment> NAME_MAP = NameMap.of(CENTER, values()).id(v -> v.name).create();

    private final String name;

    Alignment(String name) {
        this.name = name;
    }

    public static Alignment byName(String name) {
        return NAME_MAP.get(name);
    }

    public String getName() {
        return name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
