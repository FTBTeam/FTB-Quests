package dev.ftb.mods.ftbquests.util.component;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestDescriptionTextField;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

public class TextContentLine implements QuestDescriptionLine {
    public static final MapCodec<TextContentLine> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            ComponentSerialization.CODEC.fieldOf("text").forGetter(TextContentLine::getComponent)
    ).apply(builder, TextContentLine::new));

    static final String TYPE_ID = "text";
    static final ContentType<TextContentLine> TYPE = new ContentType<>(TYPE_ID, CODEC);

    private final Component text;

    public TextContentLine(Component text) {
        this.text = text;
    }

    @Override
    public ContentType<?> contentType() {
        return TYPE;
    }

    @Override
    public int getIndent() {
        return 1;  // italic text can clip the edge of the panel otherwise
    }

    @Override
    public Widget createWidget(Panel parent, Quest quest, EditCallback editCallback, boolean forPreview) {
        var field = new QuestDescriptionTextField(parent, quest, TranslationKey.QUEST_DESC, editCallback)
                .setSpacing(Minecraft.getInstance().font.lineHeight)
                .setMaxWidth(parent.width)
                .setText(text);
        field.setX(1);  // avoids italic text getting clipped on the left edge
        field.setWidth(parent.width - 1);
        return field;
    }

    public Component getComponent() {
        return text;
    }

    @Override
    public String asBlockComponentJson(HolderLookup.Provider provider) {
        // special case for simple text: just write the component, don't serialize the whole type
        // see TextUtils.parseRawText for deserialization
        // (this shouldn't get called in practice since text lines are edited directly in the multiline editor)
        return ComponentSerialization.CODEC.encodeStart(provider.createSerializationContext(JsonOps.INSTANCE), text)
                .mapOrElse(JsonElement::toString, err -> "Error: " + err);
    }
}
