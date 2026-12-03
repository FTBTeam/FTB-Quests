package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.ftb.mods.ftblibrary.client.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftbquests.api.FTBQuestsAPI;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.util.component.Alignment;
import dev.ftb.mods.ftbquests.util.component.BaseResourceContentLine;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.client.Minecraft;

public abstract class BaseContentsWidget<T extends BaseResourceContentLine<?>> extends Widget {
    protected final T content;
    private final QuestDescriptionLine.EditCallback editCallback;

    protected BaseContentsWidget(Panel parent, T content, QuestDescriptionLine.EditCallback editCallback) {
        super(parent);

        this.content = content;
        this.editCallback = editCallback;
    }

    public T getContent() {
        return content;
    }

    public void layout(int availableWidth) {
        int width = getWidth();
        if (content.isFit()) {
            double scale = availableWidth / (double) width;
            setSize((int) (width * scale), (int) (height * scale));
        } else if (content.getAlign() == Alignment.CENTER) {
            setX((availableWidth - width) / 2);
        } else if (content.getAlign() == Alignment.RIGHT) {
            setX(availableWidth - width);
        } else {
            setX(0);
        }
    }

    public EditableConfigGroup makeEditGroup(boolean forInline, ConfigCallback callback) {
        EditableConfigGroup config = new EditableConfigGroup(FTBQuestsAPI.MOD_ID + ".image", callback);

        if (!forInline) {
            config.addInt("width", content.getWidth(), content::setWidth, 0, 1, 1000).setOrder(-5);
            config.addInt("height", content.getHeight(), content::setHeight, 0, 1, 1000).setOrder(-5);
            config.addEnum("align", content.getAlign(), content::setAlign, Alignment.NAME_MAP, Alignment.CENTER).setOrder(-4);
        }

        return config;
    }

    protected final boolean maybeEditContent(MouseButton button) {
        if (ClientQuestFile.getInstance().canEdit() && button.isRight() || Minecraft.getInstance().hasAltDown() && button.isLeft()) {
            editCallback.edit(button.isRight(), this);
            return true;
        }
        return false;
    }
}
