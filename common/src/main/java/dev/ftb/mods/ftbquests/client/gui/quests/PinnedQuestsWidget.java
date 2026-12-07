package dev.ftb.mods.ftbquests.client.gui.quests;

import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.ui.GuiHelper;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.client.PinnedTrackerVisibility;
import net.minecraft.network.chat.Component;
import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftbquests.client.FTBQuestsClientConfig;
import dev.ftb.mods.ftbquests.client.PinnedQuestsTracker;
import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Shows the pinned quests tracker on the quest screen. The title bar can be dragged to move the tracker (position
 * is saved in the client config), and clicking a quest in the list opens that quest.
 */
public class PinnedQuestsWidget extends Widget {
	// display mode button in the title bar (unscaled units)
	private static final int BUTTON_SIZE = 9;
	private static final int BUTTON_MARGIN = 3;

	private final QuestScreen questScreen;

	// position relative to the screen; Integer.MIN_VALUE = not yet determined
	private int screenX = Integer.MIN_VALUE;
	private int screenY = Integer.MIN_VALUE;
	private boolean dragging = false;
	private int grabOffsetX, grabOffsetY;

	public PinnedQuestsWidget(QuestScreen panel) {
		super(panel);
		questScreen = panel;
	}

	private float scale() {
		return FTBQuestsClientConfig.PINNED_QUESTS_SCALE_WIDGET.get().floatValue();
	}

	@Override
	public boolean shouldDraw() {
		// shouldDraw() is checked before every draw; use it to pick up any pending refresh without waiting for the tick interval
		PinnedQuestsTracker.INSTANCE.refreshIfPending(questScreen.file);
		return PinnedQuestsTracker.INSTANCE.hasContent();
	}

	private void syncLayout() {
		var tracker = PinnedQuestsTracker.INSTANCE;
		float scale = scale();
		int w = (int) (tracker.getContentWidth() * scale);
		int h = (int) (tracker.getContentHeight() * scale);

		if (screenX == Integer.MIN_VALUE) {
			if (FTBQuestsClientConfig.PINNED_SCREEN_X.get() >= 0 && FTBQuestsClientConfig.PINNED_SCREEN_Y.get() >= 0) {
				screenX = FTBQuestsClientConfig.PINNED_SCREEN_X.get();
				screenY = FTBQuestsClientConfig.PINNED_SCREEN_Y.get();
			} else {
				var pos = FTBQuestsClientConfig.PINNED_QUESTS_POS.get().getPanelPos(
						questScreen.width, questScreen.height, w, h,
						FTBQuestsClientConfig.PINNED_QUESTS_INSET_X.get(),
						FTBQuestsClientConfig.PINNED_QUESTS_INSET_Y.get());
				screenX = pos.x();
				screenY = pos.y();
			}
		}

		// keep fully on screen, e.g. after a resize or when the tracker grows
		screenX = Math.clamp(screenX, 0, Math.max(0, questScreen.width - w));
		screenY = Math.clamp(screenY, 0, Math.max(0, questScreen.height - h));

		setPosAndSize(screenX, screenY, w, h);
	}

	@Override
	public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
		syncLayout();
		x = getX();
		y = getY();

		float scale = scale();
		int hoverY = isMouseOver() || dragging ? (int) ((getMouseY() - y) / scale) : -1;
		if (dragging || (hoverY >= 0 && hoverY < PinnedQuestsTracker.INSTANCE.getTitleBarHeight())) {
			hoverY = -1;  // no quest highlight while over/dragging the title bar
		}

		graphics.pose().pushPose();
		graphics.pose().translate(x, y, QuestScreen.Z_LEVEL);
		graphics.pose().scale(scale, scale, 1F);
		PinnedQuestsTracker.INSTANCE.drawContent(Minecraft.getInstance(), graphics, hoverY);
		drawModeButton(graphics, PinnedQuestsTracker.INSTANCE.getContentWidth() - BUTTON_SIZE - BUTTON_MARGIN, BUTTON_MARGIN, isOverModeButton());
		graphics.pose().popPose();
	}

	private void drawModeButton(GuiGraphics graphics, int x, int y, boolean hovered) {
		Color4I.WHITE.withAlpha(hovered ? 70 : 25).draw(graphics, x, y, BUTTON_SIZE, BUTTON_SIZE);
		GuiHelper.drawHollowRect(graphics, x, y, BUTTON_SIZE, BUTTON_SIZE, Color4I.WHITE.withAlpha(hovered ? 160 : 90), false);
		// three bars when showing all tasks; a single bar when showing quests only
		Color4I c = Color4I.WHITE.withAlpha(220);
		c.draw(graphics, x + 2, y + 2, 5, 1);
		if (FTBQuestsClientConfig.PINNED_VISIBILITY.get() == PinnedTrackerVisibility.ALL) {
			c.draw(graphics, x + 4, y + 4, 3, 1);
			c.draw(graphics, x + 4, y + 6, 3, 1);
		}
	}

	private boolean isOverModeButton() {
		if (!isMouseOver() || dragging) {
			return false;
		}
		int localX = (int) ((getMouseX() - getX()) / scale());
		int localY = (int) ((getMouseY() - getY()) / scale());
		int bx = PinnedQuestsTracker.INSTANCE.getContentWidth() - BUTTON_SIZE - BUTTON_MARGIN;
		return localX >= bx && localX < bx + BUTTON_SIZE && localY >= BUTTON_MARGIN && localY < BUTTON_MARGIN + BUTTON_SIZE;
	}

	@Override
	public void addMouseOverText(TooltipList list) {
		if (isOverModeButton()) {
			list.add(Component.translatable("key.ftbquests.cycle_pinned_tracker").append(": ")
					.append(PinnedTrackerVisibility.NAME_MAP.getDisplayName(FTBQuestsClientConfig.PINNED_VISIBILITY.get())));
		}
	}

	@Override
	public boolean mousePressed(MouseButton button) {
		if (!isMouseOver()) {
			return false;
		}

		int localY = (int) ((getMouseY() - getY()) / scale());
		if (button.isLeft() && isOverModeButton()) {
			playClickSound();
			PinnedQuestsTracker.INSTANCE.toggleDetailLevel();
		} else if (localY < PinnedQuestsTracker.INSTANCE.getTitleBarHeight() || !button.isLeft()) {
			dragging = true;
			grabOffsetX = getMouseX() - getX();
			grabOffsetY = getMouseY() - getY();
		} else if (button.isLeft()) {
			long id = PinnedQuestsTracker.INSTANCE.getQuestIdAt(localY);
			if (id != 0L && questScreen.file.getQuest(id) instanceof Quest quest) {
				playClickSound();
				questScreen.open(quest, true);
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(int button, double dragX, double dragY) {
		if (dragging) {
			screenX = getMouseX() - grabOffsetX;
			screenY = getMouseY() - grabOffsetY;
			return true;
		}
		return false;
	}

	@Override
	public void mouseReleased(MouseButton button) {
		if (dragging) {
			dragging = false;
			syncLayout();
			FTBQuestsClientConfig.setPinnedScreenPos(screenX, screenY);
		}
	}
}
