package dev.ftb.mods.ftbquests.util.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.mojang.serialization.JsonOps;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.core.HolderLookup;
import org.jspecify.annotations.Nullable;

/**
 * Represents one line of a quest's description text. This may be a straightforward vanilla Component ({@link TextContentLine})
 * or an embedded image, item, fluid or some other content.
 */
public interface QuestDescriptionLine {
    ContentType<?> contentType();

    /**
     * @param provider registry access
     * @return this content as a JSON string for inserting as a block component on its own line
     */
    default String asBlockComponentJson(HolderLookup.Provider provider) {
        return ContentTypes.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), this)
                .mapOrElse(JsonElement::toString, err -> "Error: " + err);
    }

    /**
     * @param provider registry access
     * @param replacing selected text being replaced, or null if no selection
     * @return this content as a JSON element for inserting inline with other JSON text
     */
    default JsonElement asInlineComponentJson(HolderLookup.Provider provider, @Nullable String replacing) {
        return JsonNull.INSTANCE;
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

    default int getIndent() {
        return 0;
    }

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
