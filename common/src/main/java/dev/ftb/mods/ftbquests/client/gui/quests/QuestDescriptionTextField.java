package dev.ftb.mods.ftbquests.client.gui.quests;

import dev.ftb.mods.ftblibrary.client.gui.CursorType;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.TextField;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.client.util.PositionedIngredient;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.util.Lazy;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.FTBQuestsClientConfig;
import dev.ftb.mods.ftbquests.client.gui.MultilineTextEditorScreen;
import dev.ftb.mods.ftbquests.quest.ImageClickAction;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * A text field for displaying (and editing, via the edit callback) a line of quest text: title, subtitle or a
 * description line.
 */
public class QuestDescriptionTextField extends TextField {
    private final boolean canEdit;
    private final Lazy<Boolean> xlateWarning;
    private final QuestDescriptionLine.EditCallback editCallback;
    private final TranslationKey key;

    public QuestDescriptionTextField(Panel panel, Quest quest, TranslationKey key, QuestDescriptionLine.EditCallback editCallback) {
        super(panel);

        this.canEdit = ClientQuestFile.getInstance().canEdit();
        this.editCallback = editCallback;
        this.key = key;

        xlateWarning = Lazy.of(() -> FTBQuestsClientConfig.HILITE_MISSING.get()
                && quest.getQuestFile().getTranslationManager().hasMissingTranslation(quest, key));
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
        if (xlateWarning.get()) {
            IconHelper.renderIcon(Color4I.RED.withAlpha(40), graphics, x, y, w, h);
        }
        super.draw(graphics, theme, x, y, w, h);
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (isMouseOver()) {
            if (canEdit && button.isRight()) {
                editCallback.edit(true, this);
                return true;
            } else if (button.isLeft()) {
                return getClickableStyleAt(getGui().getTheme(), getMouseX(), getMouseY())
                        .map(this::handleCustomClickEvent).orElse(false);
            }
        }

        return super.mousePressed(button);
    }

    private boolean handleCustomClickEvent(Style style) {
        switch (style.getClickEvent()) {
            case ClickEvent.Custom customEvent -> {
                return customEvent.payload().map(tag -> {
                    if (customEvent.id().equals(MultilineTextEditorScreen.QUEST_LINK_ACTION)) {
                        tag.asCompound().ifPresent(compoundTag -> {
                            String idStr = compoundTag.getStringOr("quest_id", "0");
                            new ImageClickAction(ImageClickAction.ActionType.OPEN_QUEST, idStr).run();
                        });
                    } else if (customEvent.id().equals(MultilineTextEditorScreen.OPEN_DOCS_ACTION)) {
                        tag.asCompound()
                                .flatMap(c -> c.getString("location"))
                                .ifPresent(loc -> new ImageClickAction(ImageClickAction.ActionType.SHOW_DOCS, loc).run());
                    } else if (customEvent.id().equals(MultilineTextEditorScreen.SHOW_RECIPE_ACTION)) {
                        tag.asCompound()
                                .flatMap(c -> c.getString("recipe"))
                                .ifPresent(data -> new ImageClickAction(ImageClickAction.ActionType.SHOW_RECIPE, data).run());
                    }
                    return true;
                }).orElse(false);
            }
            case ClickEvent.OpenUrl openUrl -> {
                try {
                    new ImageClickAction(ImageClickAction.ActionType.OPEN_URI, openUrl.uri().toString()).run();
                } catch (Exception e) {
                    errorToPlayer("Can't open url for %s (%s)", openUrl.uri(), e.getMessage());
                }
                return true;
            }
            case null, default -> {
                return false;
            }
        }
    }

    private void errorToPlayer(String msg, Object... args) {
        QuestScreen.displayError(Component.literal(String.format(msg, args)).withStyle(ChatFormatting.RED));
    }

    @Override
    public boolean mouseDoubleClicked(MouseButton button) {
        if (isMouseOver() && canEdit) {
            editCallback.edit(false, this);
            return true;
        }

        return false;
    }

    @Override
    @Nullable
    public CursorType getCursor() {
        return canEdit ? CursorType.IBEAM : null;
    }

    @Override
    public void addMouseOverText(TooltipList list) {
        if (!isMouseOver()) return;

        super.addMouseOverText(list);

        getClickableStyleAt(getGui().getTheme(), getMouseX(), getMouseY()).ifPresent(style -> {
            Minecraft mc = Minecraft.getInstance();
            TooltipFlag flag = mc.options.advancedItemTooltips ? TooltipFlag.Default.ADVANCED : TooltipFlag.Default.NORMAL;
            switch (style.getHoverEvent()) {
                case HoverEvent.ShowItem showItem ->
                        showItem.item().create().getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, flag).forEach(list::add);
                case HoverEvent.ShowEntity showEntity when flag.isAdvanced() ->
                        showEntity.entity().getTooltipLines().forEach(list::add);
                case HoverEvent.ShowText showText ->
                        list.add(showText.value());
                case null, default -> {}
            }
        });

        if (xlateWarning.get()) {
            ClientQuestFile.addTranslationWarning(list, key);
        }
    }

    @Override
    public Optional<PositionedIngredient> getIngredientUnderMouse() {
        return getClickableStyleAt(getGui().getTheme(), getMouseX(), getMouseY()).flatMap(style ->
                style.getHoverEvent() instanceof HoverEvent.ShowItem showItem ?
                        PositionedIngredient.of(showItem.item().create(), this, true) :
                        Optional.empty());
    }
}
