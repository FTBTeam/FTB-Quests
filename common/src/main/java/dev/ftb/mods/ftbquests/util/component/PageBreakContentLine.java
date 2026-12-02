package dev.ftb.mods.ftbquests.util.component;

import com.mojang.serialization.MapCodec;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.PageBreakWidget;
import dev.ftb.mods.ftbquests.quest.Quest;

public enum PageBreakContentLine implements QuestDescriptionLine {
    INSTANCE;

    static final MapCodec<PageBreakContentLine> CODEC = MapCodec.unit(PageBreakContentLine.INSTANCE);

    static final String TYPE_ID = "pagebreak";
    static final ContentType<PageBreakContentLine> TYPE = new ContentType<>(TYPE_ID, CODEC);

    @Override
    public ContentType<?> contentType() {
        return TYPE;
    }

    @Override
    public Widget createWidget(Panel parent, Quest quest, EditCallback editCallback, boolean forPreview) {
        return forPreview ? new PageBreakWidget(parent) : null;
    }
}
