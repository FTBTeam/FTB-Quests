package dev.ftb.mods.ftbquests.client.gui.quests;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Pair;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableDouble;
import dev.ftb.mods.ftblibrary.client.config.gui.EditStringConfigOverlay;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.widget.Button;
import dev.ftb.mods.ftblibrary.client.gui.widget.ContextMenuItem;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.gui.widget.Widget;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.client.util.ClientUtils;
import dev.ftb.mods.ftblibrary.client.util.PositionedIngredient;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.math.PixelBuffer;
import dev.ftb.mods.ftblibrary.platform.network.Play2ServerNetworking;
import dev.ftb.mods.ftblibrary.util.Lazy;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftblibrary.util.Vec2d;
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.client.FTBQuestsClientConfig;
import dev.ftb.mods.ftbquests.client.gui.ContextMenuBuilder;
import dev.ftb.mods.ftbquests.net.CreateObjectMessage;
import dev.ftb.mods.ftbquests.net.DeleteObjectMessage;
import dev.ftb.mods.ftbquests.net.EditObjectMessage;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.RewardType;
import dev.ftb.mods.ftbquests.quest.reward.RewardTypes;
import dev.ftb.mods.ftbquests.quest.theme.property.ThemeProperties;
import dev.ftb.mods.ftbquests.util.TextUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public class QuestButton extends Button implements QuestPositionableButton {
	protected final QuestScreen questScreen;
	final Quest quest;

	// bezier control points, mapped to screen coords
	private final Long2ObjectMap<Pair<Vec2d, Vec2d>> controlPoints = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectMap<List<Vec2d>> bezierCache; // caches points for connection lines/curves
	private double exactCenterX, exactCenterY; // unrounded center, relative to parent panel
	private boolean hasExactCenter = false;

	private final Lazy<Long2ObjectMap<QuestButton>> dependencies = Lazy.of(this::buildDependencies);
	private final Lazy<QuestShape> shape = Lazy.of(() -> QuestShape.get(getShape()));

	public QuestButton(Panel panel, Quest quest) {
		super(panel, quest.getTitle(), quest.getIcon());
		questScreen = (QuestScreen) panel.getGui();
		setSize(20, 20);
		this.quest = quest;
		this.bezierCache = new Long2ObjectOpenHashMap<>();
	}

	@Override
	public boolean isEnabled() {
		return questScreen.file.canEdit() || theQuestObject().isVisible(FTBQuestsClient.getClientPlayerData());
	}

	@Override
	public boolean shouldDraw() {
		return isEnabled();
	}

	@Override
	public boolean checkMouseOver(int mouseX, int mouseY) {
		if (!shouldDraw() || questScreen.movingObjects || questScreen.viewQuestPanel.isMouseOver() || questScreen.chapterPanel.isMouseOver()) {
			return false;
		}

		return super.checkMouseOver(mouseX, mouseY);
	}

	@Override
	public void updateMouseOver(int mouseX, int mouseY) {
		super.updateMouseOver(mouseX, mouseY);

		if (questScreen.questPanel.mouseOverQuest != null && questScreen.questPanel.mouseOverQuest != this) {
			isMouseOver = false;
		}

		if (isMouseOver) {
			QuestShape shape = QuestShape.get(quest.getShape());

			int ax = getX();
			int ay = getY();

			double relX = (mouseX - ax) / (double) width;
			double relY = (mouseY - ay) / (double) height;

			PixelBuffer pixelBuffer = shape.getShapePixels();

			int rx = (int) (relX * pixelBuffer.getWidth());
			int ry = (int) (relY * pixelBuffer.getHeight());

			if (rx < 0 || ry < 0 || rx >= pixelBuffer.getWidth() || ry >= pixelBuffer.getHeight()) {
				isMouseOver = false;
			} else {
				int a = (pixelBuffer.getRGB(rx, ry) >> 24) & 0xFF;

				if (a < 5) {
					isMouseOver = false;
				}
			}
		}

		if (isMouseOver && questScreen.questPanel.mouseOverQuest == null) {
			questScreen.questPanel.mouseOverQuest = this;
		}
	}

	private Long2ObjectMap<QuestButton> buildDependencies() {
		Long2ObjectMap<QuestButton> deps = new Long2ObjectOpenHashMap<>();
		quest.streamDependencies().forEach(dependency -> {
			if (dependency.isValid() && dependency instanceof Quest depQuest) {
				for (Widget widget : questScreen.questPanel.getWidgets()) {
					if (widget instanceof QuestButton qb && qb.isForQuest(depQuest)) {
						deps.put(qb.theQuestObject().getId(), qb);
					}
				}
			}
		});
		return deps;
	}

	public Long2ObjectMap<QuestButton> getDependencies() {
		return dependencies.get();
	}

	@Override
	public void onClicked(MouseButton button) {
		if (questScreen.questPanel.isInteractiveEditActive()) {
			return;
		}

		playClickSound();

		boolean canEdit = questScreen.file.canEdit();
		if (canEdit && button.isRight()) {
			Collection<Quest> selected = questScreen.getSelectedQuests();
			if (!selected.isEmpty()) {
				List<ContextMenuItem> contextMenu = new ArrayList<>();
				addMultiselectionContextMenuItems(contextMenu, selected);
				getGui().openContextMenu(contextMenu);
			} else {
				ContextMenuBuilder.create(theQuestObject(), questScreen, this)
						.withDeletionFocus(moveAndDeleteFocus()).openContextMenu(getGui());
			}
		} else if (button.isLeft()) {
			if (isCtrlKeyDown() && canEdit) {
				if (questScreen.isViewingQuest()) {
					questScreen.closeQuest();
				}
				questScreen.toggleSelected(moveAndDeleteFocus());
			} else if (isKeyDown(InputConstants.KEY_LALT) && canEdit) {
				theQuestObject().onEditButtonClicked(questScreen);
			} else if (isKeyDown(InputConstants.KEY_RALT) && canEdit) {
				quest.copyToClipboard();
				FTBQuestsClient.showInfoToast(Component.translatable("ftbquests.quest.copied"), Component.literal(moveAndDeleteFocus().getTitle().getString()));
			} else if (!quest.getGuidePage().isEmpty() && quest.getTasks().isEmpty() && quest.getRewards().isEmpty() && quest.getDescription().isEmpty()) {
				handleClick("guide", quest.getGuidePage());
			} else if (canEdit || !quest.hideDetailsUntilStartable() || FTBQuestsClient.getClientPlayerData().canStartTasks(quest)) {
				questScreen.open(theQuestObject(), false);
			}
		} else if (canEdit && button.isMiddle()) {
			if (!questScreen.selectedObjects.contains(moveAndDeleteFocus())) {
				questScreen.toggleSelected(moveAndDeleteFocus());
			}
			questScreen.movingObjects = true;
		} else if (button.isRight()) {
			questScreen.movingObjects = false;

			if (questScreen.getViewedQuest() != quest) {
				questScreen.open(theQuestObject(), false);
			} else {
				questScreen.closeQuest();
			}
		}
	}

	private void addMultiselectionContextMenuItems(List<ContextMenuItem> contextMenu, Collection<Quest> selected) {
		// when one or more quest objects are currently selected
		if (!selected.contains(quest)) {
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.add_dependencies"),
					ThemeProperties.ADD_ICON.get(),
					_ -> selected.forEach(q -> editDependency(quest, q, true)))
			);
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.remove_dependencies"),
					ThemeProperties.DELETE_ICON.get(),
					_ -> selected.forEach(q -> editDependency(quest, q, false)))
			);
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.add_dependencies_self"),
					ThemeProperties.ADD_ICON.get(),
					_ -> selected.forEach(q -> editDependency(q, quest, true)))
			);
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.remove_dependencies_self"),
					ThemeProperties.DELETE_ICON.get(),
					_ -> selected.forEach(q -> editDependency(q, quest, false)))
			);
		} else {
			contextMenu.add(new ContextMenuItem(Component.translatable("gui.move"),
					ThemeProperties.MOVE_UP_ICON.get(quest),
					_ -> questScreen.movingObjects = true));
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.add_reward_all"),
					ThemeProperties.ADD_ICON.get(quest),
					_ -> openAddRewardContextMenu()));
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.clear_reward_all"),
					ThemeProperties.CLOSE_ICON.get(quest),
					_ -> selected.forEach(q -> Play2ServerNetworking.send(
							new DeleteObjectMessage(q.getRewards().stream().map(QuestObjectBase::getId).toList())
					))));
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.bulk_change_size"),
					Icons.SETTINGS,
					_ -> bulkChangeSize()));
			contextMenu.add(new ContextMenuItem(Component.translatable("selectServer.delete"),
					ThemeProperties.DELETE_ICON.get(quest),
                    _ -> questScreen.deleteSelectedObjects())
					.setYesNoText(Component.translatable("delete_item", Component.translatable("ftbquests.quests").append(" [" + questScreen.selectedObjects.size() + "]")), Icons.BIN, Icons.UNDO));
		}

		contextMenu.add(ContextMenuItem.SEPARATOR);
		contextMenu.add(new ContextMenuItem(Component.translatable(
				"ftbquests.gui.info.ctrl_a_select_all").withStyle(ChatFormatting.GRAY),
				Icons.INFO, null).setCloseMenu(false));
		contextMenu.add(new ContextMenuItem(Component.translatable(
				"ftbquests.gui.info.ctrl_d_deselect_all").withStyle(ChatFormatting.GRAY),
				Icon.empty(), null).setCloseMenu(false));
		contextMenu.add(new ContextMenuItem(Component.translatable(
				"ftbquests.gui.info.ctrl_arrow_move").withStyle(ChatFormatting.GRAY),
				Icon.empty(), null).setCloseMenu(false));
	}

	private void bulkChangeSize() {
		Collection<Quest> quests = questScreen.getSelectedQuests();
		if (quests.isEmpty()) return;

		var editable = new EditableDouble(0.0625D, 8D);
		editable.setValue(quests.stream().findFirst().map(Quest::getSize).orElse(1.0));

		EditStringConfigOverlay<Double> overlay = new EditStringConfigOverlay<>(getGui(), editable, accepted -> {
			if (accepted) {
				quests.forEach(q -> q.setSize(editable.getValue()));
				Play2ServerNetworking.send(EditObjectMessage.forQuestObjects(quests));
			}
			run();
		}, Component.translatable("ftbquests.quest.appearance.size")).atMousePosition();
		overlay.setExtraZlevel(600);
		getGui().pushModalPanel(overlay);
	}

	private void openAddRewardContextMenu() {
		List<ContextMenuItem> contextMenu2 = new ArrayList<>();

		for (RewardType type : RewardTypes.TYPES.values()) {
			type.ifGuiProvider(rewardGuiProvider ->
					contextMenu2.add(new ContextMenuItem(type.getDisplayName(), type.getIcon(), _ -> {
						playClickSound();
						rewardGuiProvider.openCreationGui(parent, quest, reward -> questScreen.getSelectedQuests().forEach(quest -> {
							Reward newReward = QuestObjectBase.copy(reward, () -> type.create(0L, quest));
							Play2ServerNetworking.send(CreateObjectMessage.requestCreation(newReward));
						}));
					})));
		}

		getGui().openContextMenu(contextMenu2);
	}

	private void editDependency(Quest quest, QuestObject object, boolean add) {
		List<QuestObject> prevDeps = quest.streamDependencies().toList();

		if (add != quest.hasDependency(object)) {
			if (add) {
				quest.addDependency(object);
			} else {
				quest.removeDependency(object);
			}
		}

		quest.removeInvalidDependencies();

		if (quest.verifyDependencies(false)) {
			Play2ServerNetworking.send(EditObjectMessage.forQuestObject(quest));
			questScreen.questPanel.refreshWidgets();
		} else {
			quest.clearDependencies();
			prevDeps.forEach(quest::addDependency);
			QuestScreen.displayError(Component.translatable("ftbquests.gui.looping_dependencies"));
		}
	}

	@Override
	public Optional<PositionedIngredient> getIngredientUnderMouse() {
		return quest.getTasks().size() == 1 ? quest.getTasks().stream().findFirst().orElseThrow().getIngredient(this) : Optional.empty();
	}

	@Override
	public void addMouseOverText(TooltipList list) {
		questScreen.addInfoTooltip(list, quest);

		Component title = getTitle();

		TeamData teamData = questScreen.file.selfTeamData;

		if (teamData.isStarted(quest) && !teamData.isCompleted(quest)) {
			title = title.copy().append(Component.literal(" " + teamData.getRelativeProgress(quest) + "%").withStyle(ChatFormatting.DARK_GRAY));
		}

		TextUtils.processComponentWithPossibleNewlines(title, list::add);

		Component subtitle = quest.getSubtitle();
		if (!TextUtils.isComponentEmpty(subtitle)) {
			list.add(subtitle.copy().withStyle(ChatFormatting.GRAY));
		}

		if (quest.isOptional()) {
			list.add(ComponentUtils.wrapInSquareBrackets(Component.translatable("ftbquests.quest.misc.optional")).withStyle(ChatFormatting.GRAY));
		}
		if (quest.canBeRepeated()) {
			list.add(ComponentUtils.wrapInSquareBrackets(Component.translatable("ftbquests.quest.misc.can_repeat")).withStyle(ChatFormatting.GRAY));
			int completionCount = teamData.getCompletionCount(quest);
			if (completionCount > 0) {
				String key = completionCount > 1 ? "ftbquests.quest.misc.completion_count.plural" : "ftbquests.quest.misc.completion_count";
				list.add(Component.translatable(key, completionCount).withStyle(ChatFormatting.GRAY));
			}
		}
		if (!teamData.canStartTasks(quest)) {
			Component reason = teamData.getCannotStartReason(this.quest);
			list.add(ComponentUtils.wrapInSquareBrackets(reason).withStyle(ChatFormatting.DARK_GRAY));
		}
		if (quest.isExclusiveQuest()) {
			list.add(Component.translatable("ftbquests.quest.misc.exclusive").withStyle(ChatFormatting.GOLD));
			list.add(Component.translatable("ftbquests.quest.misc.exclusive.desc").withColor(0xFFC08000));
		}
	}

	@Override
	public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		Color4I outlineColor = ThemeProperties.QUEST_NOT_STARTED_COLOR.get(quest);
		Icon<?> questIcon = Color4I.empty() ;
		Icon<?> hiddenIcon = Color4I.empty();
		Icon<?> lockIcon = Color4I.empty();

		TeamData teamData = FTBQuestsClient.getClientPlayerData();
		boolean isCompleted = teamData.isCompleted(quest);
		boolean isStarted = isCompleted || teamData.isStarted(quest);
		boolean canStart = teamData.canStartTasks(quest);
		Player player = ClientUtils.getClientPlayer();

		if (canStart) {
			if (isCompleted) {
				if (teamData.hasUnclaimedRewards(player.getUUID(), quest)) {
					questIcon = ThemeProperties.ALERT_ICON.get(quest);
				} else if (teamData.isQuestPinned(player, quest.id)) {
					questIcon = ThemeProperties.PIN_ICON_ON.get();
				} else {
					questIcon = ThemeProperties.CHECK_ICON.get(quest);
				}

				outlineColor = ThemeProperties.QUEST_COMPLETED_COLOR.get(quest);
			} else if (isStarted) {
				if (teamData.areDependenciesComplete(quest)) {
					outlineColor = ThemeProperties.QUEST_STARTED_COLOR.get(quest);
				}
				if (quest.getProgressionMode() == ProgressionMode.FLEXIBLE && quest.allTasksCompleted(teamData)) {
					questIcon = ThemeProperties.CHECK_ICON_GRAY.get(quest);
				}
			}
		} else {
			outlineColor = ThemeProperties.QUEST_LOCKED_COLOR.get(quest);
		}

		if (questIcon == Color4I.empty() && teamData.isQuestPinned(player, quest.id)) {
			questIcon = ThemeProperties.PIN_ICON_ON.get();
		}
		if (questScreen.file.canEdit() && !quest.isVisible(teamData)) {
			hiddenIcon = ThemeProperties.HIDDEN_ICON.get();
		}

		QuestShape questShape = shape.get();

		if (questShape.shouldDraw()) {
			IconHelper.renderIcon(questShape.getShape().withColor(Color4I.DARK_GRAY), graphics, x, y, w, h);
			graphics.nextStratum();
			IconHelper.renderIcon(questShape.getBackground().withColor(Color4I.WHITE.withAlpha(150)), graphics, x, y, w, h);
			IconHelper.renderIcon(questShape.getOutline().withColor(outlineColor), graphics, x, y, w, h);
		}

		Matrix3x2fStack poseStack = graphics.pose();

		if (!icon.isEmpty()) {
			int s = (int) (w * (2F / 3F) * (float) quest.getIconScale());
			poseStack.pushMatrix();
			poseStack.translate((float) (x + (w - s) / 2D), (float) (y + (h - s) / 2D));
			IconHelper.renderIcon(icon, graphics, 0, 0, s, s);
			poseStack.popMatrix();
		}

		if (questScreen.getViewedQuest() == quest || questScreen.selectedObjects.contains(moveAndDeleteFocus())) {
			Color4I col = Color4I.WHITE.withAlpha((int) (190D + Math.sin(System.currentTimeMillis() * 0.003D) * 50D));
			IconHelper.renderIcon(questShape.getOutline().withColor(col), graphics, x, y, w, h);
			IconHelper.renderIcon(questShape.getBackground().withColor(col), graphics, x, y, w, h);
		}

		if (!canStart || !teamData.areDependenciesComplete(quest)) {
			if (questShape.shouldDraw()) {
				IconHelper.renderIcon(questShape.getShape().withColor(Color4I.BLACK.withAlpha(100)), graphics, x, y, w, h);
			}
			if (quest.getQuestFile().showLockIcons() && FTBQuestsClientConfig.SHOW_LOCK_ICON.get()) {
				lockIcon = ThemeProperties.LOCK_ICON.get();
			}
		}

		graphics.nextStratum();

		if (isMouseOver()) {
			IconHelper.renderIcon(questShape.getShape().withColor(Color4I.WHITE.withAlpha(100)), graphics, x, y, w, h);
		}

		if (!questIcon.isEmpty()) {
			int s = (int) (w / 8F * 3F);
			IconHelper.renderIcon(questIcon, graphics, x + w - s, y, s, s);
		}

		if (!hiddenIcon.isEmpty()) {
			int s = (int) (w / 8F * 3F);
			IconHelper.renderIcon(hiddenIcon, graphics, x, y, s, s);
		}

		if (!lockIcon.isEmpty() && !quest.shouldHideLockIcon()) {
			int s = (int) (w / 8F * 3F);
			IconHelper.renderIcon(lockIcon, graphics, x + w - s, y + h - 1 - s, s, s);
		}
	}

	protected String getShape() {
		return quest.getShape();
	}

	/**
	 * Get the position at which the GUI button should be added, along with its size
	 * @return the GUI position and size
	 */
	@Override
	public Position getPosition() {
		return new Position(quest.getX(), quest.getY(), quest.getWidth(), quest.getHeight());
	}

	/**
	 * This is the quest for regular quests, but the quest link (not the quest it links to) for quest links
	 * @return the object which should be moved or deleted via a GUI operation
	 */
	protected QuestObject theQuestObject() {
		return quest;
	}

	/**
	 * The focus object as a Movable (which will definitely be the case, so the cast is safe)
	 * @return a Movable; can be used for moving the button, and also deleting the quest object
	 */
	@Override
	public Movable moveAndDeleteFocus() {
		return (Movable) theQuestObject();
	}

	/**
	 * Record the unrounded center of this widget, relative to its parent panel. Widget position and size are
	 * rounded to whole pixels, so the center derived from them can be off by up to a pixel; connection lines need the
	 * exact value to stay perfectly horizontal/vertical.
	 */
	public void setExactCenter(double cx, double cy) {
		exactCenterX = cx;
		exactCenterY = cy;
		hasExactCenter = true;
	}

	/** Exact horizontal center in screen space (panel scroll offset included) */
	public double getCenterX() {
		return hasExactCenter ? getX() + (exactCenterX - getPosX()) : getX() + getWidth() / 2.0;
	}

	/** Exact vertical center in screen space (panel scroll offset included) */
	public double getCenterY() {
		return hasExactCenter ? getY() + (exactCenterY - getPosY()) : getY() + getHeight() / 2.0;
	}

	public List<Vec2d> getConnectionPoints(QuestButton other, double dist) {
		Vec2d ourPos = new Vec2d((float) getCenterX(), (float) getCenterY());
		Vec2d otherPos = new Vec2d((float) other.getCenterX(), (float) other.getCenterY());

		List<Vec2d> list = bezierCache.get(other.theQuestObject().getId());
		if (list == null) {
			// links never use Bézier curves; only real quests do
			var controlPts = other.supportsCurvedConnections() ? controlPoints.get(other.quest.getId()) : null;
			if (controlPts == null) {
				// simple case - no control points, just a straight line from them to us
				list = List.of(Vec2d.ZERO, otherPos.sub(ourPos));
			} else {
				// do a bezier calculation
				int nPoints = Math.max(20, (int) (2.0 + dist / 20.0));
				float incr = 1f / nPoints;
				Vec2d panelOff = new Vec2d(questScreen.questPanel.getX(), questScreen.questPanel.getY());
				Vec2d ctrl1 = controlPts.getFirst().add(panelOff);
				Vec2d ctrl2 = controlPts.getSecond().add(panelOff);
				list = new ArrayList<>();
				for (float t = 0f; t <= 1f; t += incr) {
					Vec2d point = ourPos.scale((1f - t) * (1f - t) * (1f - t))
							.add(ctrl2.scale(3 * (1f - t) * (1f - t) * t))
							.add(ctrl1.scale(3 * (1f - t) * t * t))
							.add(otherPos.scale(t * t * t));
					list.add((point.sub(ourPos)));
				}
				list.add(otherPos.sub(ourPos));  // ensure connection doesn't stop short
			}
			bezierCache.put(other.theQuestObject().getId(), list);
		}
		return list;
	}

	@Nullable
	public Pair<Vec2d, Vec2d> getControlPoints(QuestObject qo) {
		return controlPoints.get(qo.getId());
	}

	public void positionControlPoints() {
		// convert control point data in the quest to coordinates in the widget's screen space
		controlPoints.clear();
		bezierCache.clear();

		if (!supportsCurvedConnections()) {
			return;
		}

		var questControlPoints = quest.getBezierControlPoints();
		if (questControlPoints.isEmpty()) {
			return;
		}
		double questMinX = questScreen.questPanel.questMinX;
		double questMinY = questScreen.questPanel.questMinY;
		double bs = questScreen.getQuestButtonSize();
		double bp = questScreen.getQuestButtonSpacing();
		double qw = getPosition().w();
		double qh = getPosition().h();
		questControlPoints.forEach((id, points) -> {
			Vec2d p0 = points.getFirst();
			float x0 = (float) ((p0.x() - questMinX - qw / 2D) * (bs + bp) + bp / 2D + bp * (qw - 1D) / 2D);
			float y0 = (float) ((p0.y() - questMinY - qh / 2D) * (bs + bp) + bp / 2D + bp * (qh - 1D) / 2D);

			Vec2d p1 = points.getSecond();
			float x1 = (float) ((p1.x() - questMinX - qw / 2D) * (bs + bp) + bp / 2D + bp * (qw - 1D) / 2D);
			float y1 = (float) ((p1.y() - questMinY - qh / 2D) * (bs + bp) + bp / 2D + bp * (qh - 1D) / 2D);

			controlPoints.put(id.longValue(), Pair.of(new Vec2d(x0, y0), new Vec2d(x1, y1)));
		});
	}

	/** Whether connections to/from this button may use the quest's bezier control points (false for quest links) */
	protected boolean supportsCurvedConnections() {
		return true;
	}

	public DependencyLineSettings getDependencyLineSettings() {
		return quest;
	}

	public boolean isForQuest(Quest quest) {
		return quest == this.quest;
	}
}
