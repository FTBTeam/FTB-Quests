package dev.ftb.mods.ftbquests.util.component;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.core.HolderLookup;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Represents one line of a quest's description text. This may be a straightforward vanilla Component ({@link TextContentLine})
 * or an embedded image, item, fluid or some other content.
 */
public interface QuestDescriptionLine {
    String FTB_CUSTOM_TYPE_KEY = "ftb:custom";

    Map<String, ContentType<?>> MAP = Map.of(
            ItemContentLine.TYPE_ID, ItemContentLine.TYPE,
            FluidContentLine.TYPE_ID, FluidContentLine.TYPE,
            ImageContentLine.TYPE_ID, ImageContentLine.TYPE,
            TextContentLine.TYPE_ID, TextContentLine.TYPE,
            PageBreakContentLine.TYPE_ID, PageBreakContentLine.TYPE
    );

    Codec<ContentType<?>> TYPE_CODEC = Codec.STRING.comapFlatMap(
            id -> {
                ContentType<?> t = MAP.get(id);
                return t != null ? DataResult.success(t) : DataResult.error(() -> "Unknown content type: " + id);
            },
            ContentType::id
    );

    Codec<QuestDescriptionLine> CODEC = TYPE_CODEC.dispatch(FTB_CUSTOM_TYPE_KEY, QuestDescriptionLine::contentType, ContentType::codec);

    ContentType<?> contentType();

    /**
     * @param provider registry access
     * @return this content as a JSON string for inserting as a block component on its own line
     */
    default String asBlockComponentJson(HolderLookup.Provider provider) {
        return CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), this)
                .mapOrElse(JsonElement::toString, err -> "Error: " + err);
    }

    /**
     * @param provider registry access
     * @return this content as a JSON string for inserting inline with other JSON text
     */
    default String asInlineComponentJson(HolderLookup.Provider provider) {
        return "";
    }

    /**
     * @param parent the panel this widget is being added to
     * @param quest the quest this is for
     * @param editCallback the edit callback if the widget is clicked (right-clicked for Edit/Delete context menu)
     * @param forPreview true if this is being added to the interactive preview, false for the normal quest view panel
     * @return a widget that can be used to display this description line with the option to edit
     */
    @Nullable
    Widget createWidget(Panel parent, Quest quest, EditCallback editCallback, boolean forPreview);

    @FunctionalInterface
    interface EditCallback {
        EditCallback NONE = (context, widget) -> {};

        /**
         * Called when a widget created by {@link #createWidget(Panel, Quest, EditCallback, boolean)} is alt-left-clicked
         * or right-clicked.
         * @param isContextMenu true if the Edit/Delete context menu should be shown, false to just open an edit GUI
         * @param clickedWidget the widget that was clicked
         */
        void edit(boolean isContextMenu, Widget clickedWidget);
    }
}
