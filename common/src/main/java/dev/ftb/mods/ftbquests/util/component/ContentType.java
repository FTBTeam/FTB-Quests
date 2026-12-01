package dev.ftb.mods.ftbquests.util.component;

import com.mojang.serialization.MapCodec;

public record ContentType<C extends QuestDescriptionLine>(String id, MapCodec<C> codec) {
}
