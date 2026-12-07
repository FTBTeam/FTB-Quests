package dev.ftb.mods.ftbquests.client.gui.quests;

import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.ui.CursorType;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.TextField;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftblibrary.util.client.PositionedIngredient;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.FTBQuestsClientConfig;
import dev.ftb.mods.ftbquests.quest.ImageClickAction;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class QuestDescriptionTextField extends TextField {
    private final boolean canEdit;
    private final boolean xlateWarning;
    private final QuestDescriptionLine.EditCallback editCallback;
    private final TranslationKey key;

    public QuestDescriptionTextField(Panel panel, Quest quest, TranslationKey key, QuestDescriptionLine.EditCallback editCallback) {
        super(panel);

        this.canEdit = ClientQuestFile.getInstance().canEdit();
        this.editCallback = editCallback;
        this.key = key;

        xlateWarning = FTBQuestsClientConfig.HILITE_MISSING.get()
                && quest.getQuestFile().getTranslationManager().hasMissingTranslation(quest, key);
    }

    @Override
    public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
        if (xlateWarning) {
            Color4I.RED.withAlpha(40).draw(graphics, x, y, w, h);
        }
        super.draw(graphics, theme, x, y, w, h);
    }

    @Override
    public boolean mousePressed(MouseButton button) {
        if (isMouseOver()) {
            Optional<Style> style = getComponentStyleAt(getGui().getTheme(), getMouseX(), getMouseY());
            return style.map(value -> handleCustomClickEvent(value) || Minecraft.getInstance().screen.handleComponentClicked(value))
                    .orElseGet(() -> super.mousePressed(button));
        }
        return false;
    }

    private boolean handleCustomClickEvent(Style style) {
        if (style == null || style.isEmpty()) return false;

        ClickEvent clickEvent = style.getClickEvent();
        if (clickEvent == null) return false;
        String value = clickEvent.getValue();

        if (clickEvent.getAction() == ClickEvent.Action.CHANGE_PAGE) {
            new ImageClickAction(ImageClickAction.ActionType.OPEN_QUEST, value).run();
            return true;
        } else if (clickEvent.getAction() == ClickEvent.Action.OPEN_URL) {
            try {
                if (value.startsWith("docs:")) {
                    new ImageClickAction(ImageClickAction.ActionType.SHOW_DOCS, value.substring(5)).run();
                } else if (value.startsWith("recipe:")) {
                    new ImageClickAction(ImageClickAction.ActionType.SHOW_RECIPE, value.substring(7)).run();
                } else {
                    new ImageClickAction(ImageClickAction.ActionType.OPEN_URI, value).run();
                }
                return true;
            } catch (Exception e) {
                errorToPlayer("Can't open url for %s (%s)", value, e.getMessage());
            }
            return true;
        }
        return false;
    }

    private void errorToPlayer(String msg, Object... args) {
        QuestScreen.displayError(Component.literal(String.format(msg, args)).withStyle(ChatFormatting.RED));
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

        getComponentStyleAt(getGui().getTheme(), getMouseX(), getMouseY()).ifPresent(style -> {
            if (style.getHoverEvent() != null) {
                HoverEvent hoverevent = style.getHoverEvent();
                HoverEvent.ItemStackInfo stackInfo = hoverevent.getValue(HoverEvent.Action.SHOW_ITEM);
                Minecraft mc = Minecraft.getInstance();
                TooltipFlag flag = mc.options.advancedItemTooltips ? TooltipFlag.Default.ADVANCED : TooltipFlag.Default.NORMAL;
                if (stackInfo != null) {
                    stackInfo.getItemStack().getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, flag).forEach(list::add);
                } else {
                    HoverEvent.EntityTooltipInfo entityInfo = hoverevent.getValue(HoverEvent.Action.SHOW_ENTITY);
                    if (entityInfo != null) {
                        if (flag.isAdvanced()) {
                            entityInfo.getTooltipLines().forEach(list::add);
                        }
                    } else {
                        Component component = hoverevent.getValue(HoverEvent.Action.SHOW_TEXT);
                        if (component != null) {
                            list.add(component);
                        }
                    }
                }
            }
        });

        if (xlateWarning) {
            ClientQuestFile.addTranslationWarning(list, key);
        }
    }

    @Override
    public Optional<PositionedIngredient> getIngredientUnderMouse() {
        return getComponentStyleAt(getGui().getTheme(), getMouseX(), getMouseY()).flatMap(style -> {
            if (style.getHoverEvent() != null) {
                HoverEvent hoverevent = style.getHoverEvent();
                HoverEvent.ItemStackInfo stackInfo = hoverevent.getValue(HoverEvent.Action.SHOW_ITEM);
                if (stackInfo != null) {
                    return PositionedIngredient.of(stackInfo.getItemStack(), this, true);
                }
            }
            return Optional.empty();
        });
    }
}
