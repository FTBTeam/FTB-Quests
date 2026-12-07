package dev.ftb.mods.ftbquests.client.gui.quests.embedded;

import dev.ftb.mods.ftblibrary.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.config.ConfigGroup;
import dev.ftb.mods.ftblibrary.config.ImageResourceConfig;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.WebPIcon;
import dev.ftb.mods.ftblibrary.ui.AnimatedImageWidget;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.quest.ImageClickAction;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import dev.ftb.mods.ftbquests.util.component.ImageContentLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public class ImageContentsWidget extends BaseContentsWidget<ImageContentLine> {
	// handles playback and the play/pause overlay for animated (WebP) images; null for all other image types
	private @Nullable AnimatedImageWidget animated;
	private @Nullable Icon animatedFor;
	// true while the size depends on an aspect ratio which isn't known yet (image still loading asynchronously)
	private boolean awaitingAspectRatio;
	private final Icon image;

	public ImageContentsWidget(Panel parent, ImageContentLine content, QuestDescriptionLine.EditCallback editCallback) {
		super(parent, content, editCallback);

		ImageContentLine.AspectRatioHint hint = content.getAspectRatioHint();
		image = Icon.getIcon(content.getResource());
		if (image.isAspectRatioKnown() && hint != ImageContentLine.AspectRatioHint.NONE) {
			awaitingAspectRatio = !image.isAspectRatioResolved();
			double ratio = image.aspectRatio();
			switch (hint) {
				case ADJUST_WIDTH -> setSize((int) (content.getHeight() * ratio), content.getHeight());
				case ADJUST_HEIGHT -> setSize(content.getWidth(), (int) (content.getWidth() / ratio));
			}
		} else {
			setSize(content.getWidth(), content.getHeight());
		}
	}

	public static ImageContentsWidget createForEditing(Panel parent) {
		return new ImageContentsWidget(parent, ImageContentLine.createDefault(), QuestDescriptionLine.EditCallback.NONE);
	}

	@Override
	public void addMouseOverText(TooltipList list) {
		super.addMouseOverText(list);
		if (!content.getTooltip().isEmpty()) {
			list.add(Component.translatable(content.getTooltip()));
		}
	}

	public void draw(GuiGraphics graphics, Theme theme, int x, int y, int w, int h) {
		if (awaitingAspectRatio && image.isAspectRatioResolved()) {
			// image has finished loading, so the real size is now known: rebuild the panel (outside of this draw call)
			awaitingAspectRatio = false;
			Minecraft.getInstance().tell(() -> ClientQuestFile.getInstance().getQuestScreen().ifPresent(QuestScreen::refreshViewQuestPanel));
		}

		if (image instanceof WebPIcon webp) {
			if (animated == null || animatedFor != image) {
				if (animated != null) {
					animated.release();
				}
				animated = new AnimatedImageWidget(parent, webp);
				animatedFor = image;
			}
			animated.setPosAndSize(posX, posY, width, height);
			animated.updateMouseOver(getMouseX(), getMouseY());
			animated.draw(graphics, theme, x, y, w, h);
		} else {
			image.draw(graphics, x, y, w, h);
		}
	}

	@Override
	public void onClosed() {
		if (animated != null) {
			animated.release();
		}
		super.onClosed();
	}

	@Override
	public boolean mousePressed(MouseButton button) {
		if (isMouseOver()) {
			if (animated != null && animated.mousePressed(button)) {
				// clicks on the animation's play/pause/restart overlay are handled there and never reach the click action
				return true;
			} else if (maybeEditContent(button)) {
				return true;
			} else if (button.isLeft()) {
				ImageClickAction clickAction = ImageClickAction.fromString(content.getClickAction());
				clickAction.run();
				return !clickAction.isNone();
			}
		}

		return false;
	}

	@Override
	public ConfigGroup makeEditGroup(boolean forInline, ConfigCallback callback) {
		ConfigGroup config = super.makeEditGroup(forInline, callback);

		ImageClickAction clickAction = ImageClickAction.fromString(content.getClickAction());

		config.add("image", new ImageResourceConfig(), ImageResourceConfig.getResourceLocation(image),
				v -> content.setResource(v.toString()), ImageResourceConfig.NONE).setOrder(-10);
		config.addEnum("aspect", content.getAspectRatioHint(), content::setAspectRatioHint, ImageContentLine.AspectRatioHint.NAME_MAP, ImageContentLine.AspectRatioHint.NONE);
		config.addBool("fit", content.isFit(), content::setFit, false);
		config.addEnum("click_action_type", clickAction.actionType(), v -> updateClickType(content, v), ImageClickAction.ActionType.NAME_MAP);
		config.addString("click_action_data", clickAction.actionData(), v -> updateClickData(content, v), "");
		config.addString("tooltip", content.getTooltip(), content::setTooltip, "").setNameKey("ftbquests.gui.hover_text");

		return config;
	}

	private static void updateClickType(ImageContentLine component, ImageClickAction.ActionType type) {
		ImageClickAction clickAction = ImageClickAction.fromString(component.getClickAction());
		component.setClickAction(clickAction.withType(type).toString());
	}

	private static void updateClickData(ImageContentLine component, String data) {
		ImageClickAction clickAction = ImageClickAction.fromString(component.getClickAction());
		component.setClickAction(clickAction.withData(data).toString());
	}
}

