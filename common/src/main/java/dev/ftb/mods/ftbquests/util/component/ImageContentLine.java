package dev.ftb.mods.ftbquests.util.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.ftb.mods.ftblibrary.config.NameMap;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftblibrary.util.StringUtils;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.ImageContentsWidget;
import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.util.StringRepresentable;

import java.util.Map;

/**
 * Represents an image by its stringified ID (as passed to Item.getIcon())
 */
public class ImageContentLine extends BaseResourceContentLine<String> {
    public static final MapCodec<ImageContentLine> CODEC = RecordCodecBuilder.mapCodec(instance ->
            baseParts(instance).and(instance.group(
                            Codec.STRING.fieldOf("image_id").forGetter(ImageContentLine::getResource),
                            AspectRatioHint.CODEC.optionalFieldOf("aspect_ratio_hint", AspectRatioHint.NONE).forGetter(ImageContentLine::getAspectRatioHint),
                            Codec.BOOL.optionalFieldOf("fit", false).forGetter(ImageContentLine::isFit),
                            Codec.STRING.optionalFieldOf("click_action", "").forGetter(ImageContentLine::getClickAction),
                            Codec.STRING.optionalFieldOf("tooltip", "").forGetter(ImageContentLine::getTooltip)
                    )
            ).apply(instance, ImageContentLine::new));

    static final String TYPE_ID = "image";
    static final ContentType<ImageContentLine> TYPE = new ContentType<>(TYPE_ID, CODEC);

    private static final ImageContentLine INVALID = new ImageContentLine(
            16, 16, Alignment.LEFT, "missing", AspectRatioHint.NONE, false, "", ""
    );

    private AspectRatioHint aspectRatioHint;
    private boolean fit;
    private String clickAction;
    private String tooltip;

    private ImageContentLine(int width, int height, Alignment align, String id, AspectRatioHint aspectRatioHint, boolean fit, String clickAction, String tooltip) {
        super(id, width, height, align);

        this.aspectRatioHint = aspectRatioHint;
        this.fit = fit;
        this.clickAction = clickAction;
        this.tooltip = tooltip;
    }

    public static ImageContentLine createDefault() {
        return new ImageContentLine(100, 100, Alignment.CENTER,"",  AspectRatioHint.NONE, false, "", "");
    }

    public static ImageContentLine fromLegacy(String str) {
        Map<String, String> map = StringUtils.splitProperties(str);
        try {
            return new ImageContentLine(
                    Integer.parseInt(map.getOrDefault("width", "100")),
                    Integer.parseInt(map.getOrDefault("height", "100")),
                    Alignment.byName(map.getOrDefault("align", "center")),
                    map.get(TYPE_ID),
                    AspectRatioHint.byId(map.getOrDefault("aspect_ratio_hint", "none")),
                    map.getOrDefault("fit", "false").equals("true"),
                    map.getOrDefault("click_action", ""),
                    ""
            );
        } catch (IllegalArgumentException e) {
            return INVALID;
        }
    }

    public AspectRatioHint getAspectRatioHint() {
        return aspectRatioHint;
    }

    public void setAspectRatioHint(AspectRatioHint aspectRatioHint) {
        this.aspectRatioHint = aspectRatioHint;
    }

    @Override
    public boolean isFit() {
        return fit;
    }

    public void setFit(boolean fit) {
        this.fit = fit;
    }

    public String getClickAction() {
        return clickAction;
    }

    public void setClickAction(String clickAction) {
        this.clickAction = clickAction;
    }

    public String getTooltip() {
        return tooltip;
    }

    public void setTooltip(String tooltip) {
        this.tooltip = tooltip;
    }

    @Override
    public ContentType<?> contentType() {
        return TYPE;
    }

    @Override
    public Widget createWidget(Panel parent, Quest quest, EditCallback editCallback, boolean forPreview) {
        return new ImageContentsWidget(parent, this, editCallback);
    }

    public enum AspectRatioHint implements StringRepresentable {
        NONE("none"),
        ADJUST_WIDTH("adjust_width"),
        ADJUST_HEIGHT("adjust_height");

        public static final Codec<AspectRatioHint> CODEC = StringRepresentable.fromEnum(AspectRatioHint::values);
        public static final NameMap<AspectRatioHint> NAME_MAP = NameMap.of(NONE, values()).id(AspectRatioHint::getId).create();

        private final String id;

        AspectRatioHint(String id) {
            this.id = id;
        }

        public static AspectRatioHint byId(String id) {
            return NAME_MAP.get(id);
        }

        public String getId() {
            return id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }
}
