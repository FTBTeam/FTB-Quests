package dev.ftb.mods.ftbquests.util.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.Map;

public class ContentTypes {
    public static final Map<String, ContentType<?>> MAP = Map.of(
            ItemContentLine.TYPE_ID, ItemContentLine.TYPE,
            FluidContentLine.TYPE_ID, FluidContentLine.TYPE,
            ImageContentLine.TYPE_ID, ImageContentLine.TYPE,
            TextContentLine.TYPE_ID, TextContentLine.TYPE,
            PageBreakContentLine.TYPE_ID, PageBreakContentLine.TYPE
    );

    public static final Codec<ContentType<?>> TYPE_CODEC = Codec.STRING.comapFlatMap(
            id -> {
                ContentType<?> t = MAP.get(id);
                return t != null ? DataResult.success(t) : DataResult.error(() -> "Unknown content type: " + id);
            },
            ContentType::id
    );
    public static final String FTB_CUSTOM_TYPE_KEY = "ftb:custom";

    public static final Codec<QuestDescriptionLine> CODEC = TYPE_CODEC.dispatch(FTB_CUSTOM_TYPE_KEY, QuestDescriptionLine::contentType, ContentType::codec);
}
