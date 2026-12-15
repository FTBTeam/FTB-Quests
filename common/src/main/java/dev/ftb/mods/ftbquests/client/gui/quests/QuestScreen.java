package dev.ftb.mods.ftbquests.client.gui.quests;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Pair;
import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableConfigValue;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableVariantConfig;
import dev.ftb.mods.ftblibrary.client.gui.GuiHelper;
import dev.ftb.mods.ftblibrary.client.gui.input.Key;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.widget.BaseScreen;
import dev.ftb.mods.ftblibrary.client.gui.widget.Button;
import dev.ftb.mods.ftblibrary.client.gui.widget.ContextMenuItem;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.client.util.ClientUtils;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.math.MathUtils;
import dev.ftb.mods.ftblibrary.platform.network.Play2ServerNetworking;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.api.FTBQuestsAPI;
import dev.ftb.mods.ftbquests.client.*;
import dev.ftb.mods.ftbquests.client.config.EditableDepLineVisibility;
import dev.ftb.mods.ftbquests.client.config.EditableQuestObject;
import dev.ftb.mods.ftbquests.client.gui.CustomToast;
import dev.ftb.mods.ftbquests.client.gui.FTBQuestsTheme;
import dev.ftb.mods.ftbquests.client.gui.RewardTablesScreen;
import dev.ftb.mods.ftbquests.client.gui.SelectQuestObjectScreen;
import dev.ftb.mods.ftbquests.net.*;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.RandomReward;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.theme.QuestTheme;
import dev.ftb.mods.ftbquests.quest.theme.ThemeLoader;
import dev.ftb.mods.ftbquests.quest.theme.property.ThemeProperties;
import it.unimi.dsi.fastutil.doubles.DoubleDoublePair;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.text.DateFormat;
import java.util.*;

public class QuestScreen extends BaseScreen {
	// A fairly large z-offset is needed to ensure various GUI elements render above drawn block items,
	//   which can extend quite some way out of the screen if the quest button is scaled up...
	// Note: can't be larger than this, apparently, or tooltips end up underneath
	public static final int Z_LEVEL = 900;

	final ClientQuestFile file;

	double scrollWidth, scrollHeight;
	int prevMouseX, prevMouseY;
	@Nullable
	MouseButton grabbed = null;
	@Nullable
	Chapter selectedChapter;
	final List<Movable> selectedObjects;
	final ExpandChaptersButton expandChaptersButton;
	final ChapterPanel chapterPanel;
	boolean movingObjects = false;
	int zoom = 16;
	static boolean grid = false;
	private boolean firstTick = true;
	@Nullable
	private PersistedData pendingPersistedData;
	private final Deque<Long> questViewHistory = new ArrayDeque<>();
	private final Set<Panel> refreshPending = Collections.newSetFromMap(new IdentityHashMap<>());
	private boolean showExtendedInfo;
	private final Long2ObjectMap<DoubleDoublePair> lastScrollPos = new Long2ObjectOpenHashMap<>();

	public final QuestPanel questPanel;
	public final OtherButtonsPanelBottom otherButtonsBottomPanel;
	public final OtherButtonsPanelTop otherButtonsTopPanel;
	public final ViewQuestPanel viewQuestPanel;
	final PinnedQuestsWidget pinnedQuestsWidget;

	public QuestScreen(ClientQuestFile clientQuestFile, @Nullable PersistedData persistedData) {
		file = clientQuestFile;
		selectedObjects = new ArrayList<>();

		expandChaptersButton = new ExpandChaptersButton(this);
		chapterPanel = new ChapterPanel(this);
		selectedChapter = file.getFirstVisibleChapter(file.selfTeamData);

		questPanel = new QuestPanel(this);
		otherButtonsBottomPanel = new OtherButtonsPanelBottom(this);
		otherButtonsTopPanel = new OtherButtonsPanelTop(this);
		viewQuestPanel = new ViewQuestPanel(this);
		pinnedQuestsWidget = new PinnedQuestsWidget(this);

		// defer restoring data till the first tick; things like scroll pos etc. are dependent
		// on all the widgets being present
		this.pendingPersistedData = persistedData;
	}

	public static QuestScreen reopen(ClientQuestFile file, PersistedData persistedData) {
		double mx = Minecraft.getInstance().mouseHandler.xpos();
		double my = Minecraft.getInstance().mouseHandler.ypos();
		Minecraft.getInstance().setScreen(null);  // ensures prevScreen is null, so we can close correctly
		QuestScreen questScreen = new QuestScreen(file, persistedData);
		questScreen.openGui();
		InputConstants.grabOrReleaseMouse(Minecraft.getInstance().getWindow(), GLFW.GLFW_CURSOR_NORMAL, mx, my);
		return questScreen;
	}

	@Nullable
	public Quest getViewedQuest() {
		return viewQuestPanel.getViewedQuest();
	}

	public boolean isViewingQuest() {
		return getViewedQuest() != null;
	}

	public void refreshChapterPanel() {
		refreshPending.add(chapterPanel);
	}

	public void refreshQuestPanel() {
		refreshPending.add(questPanel);
	}

	public void refreshViewQuestPanel() {
		refreshPending.add(viewQuestPanel);
	}

	public int getChapterPanelRight() {
		return chapterPanel.isExpanded() ? chapterPanel.width : 20;
	}

	@Override
	public boolean doesGuiPauseGame() {
		return file.isPauseGame();
	}

	@Override
	public int getMaxZLevel() {
		return 2000;  // to keep tooltips above context menus with a possibly high Z translation
	}

	@Override
	public void addWidgets() {
		QuestTheme.setFallbackQuestObject(selectedChapter);
		add(questPanel);
		add(chapterPanel);
		add(expandChaptersButton);
		add(otherButtonsBottomPanel);
		add(otherButtonsTopPanel);
		add(pinnedQuestsWidget);
	}

	@Override
	public void alignWidgets() {
		QuestTheme.setFallbackQuestObject(selectedChapter);
		otherButtonsBottomPanel.alignWidgets();
		otherButtonsTopPanel.alignWidgets();
		chapterPanel.alignWidgets();
		expandChaptersButton.setPosAndSize(0, 0, 20, height);
	}

	@Override
	public boolean onInit() {
		return setFullscreen();
	}

	@Override
	public void onClosed() {
		file.setPersistedScreenInfo(getPersistedScreenData());
		PinnedQuestsTracker.INSTANCE.refresh();
		QuestTheme.setFallbackQuestObject(null);
		storeScrollPos();

		super.onClosed();
	}

	private void storeScrollPos() {
		if (selectedChapter != null) {
            //noinspection SuspiciousNameCombination
            lastScrollPos.put(selectedChapter.getId(), DoubleDoublePair.of(questPanel.centerQuestX, questPanel.centerQuestY));
		}
	}

	public void selectChapter(@Nullable Chapter chapter) {
		if (selectedChapter != chapter) {
			closeQuest();
			storeScrollPos();
			selectedChapter = chapter;
			questPanel.refreshWidgets();
			if (selectedChapter != null && lastScrollPos.containsKey(selectedChapter.id)) {
				var savedPos = lastScrollPos.get(selectedChapter.id);
				questPanel.scrollTo(savedPos.firstDouble(), savedPos.secondDouble());
			} else if (selectedChapter != null && selectedChapter.getAutofocus().isPresent()) {
				scrollTo(selectedChapter.getAutofocus().get());
			} else {
				questPanel.resetScroll();
			}
			questPanel.bezierController.deactivate(false);
			questPanel.resizeController.cancelQuietly();
			questPanel.rotationController.cancelQuietly();
			chapterPanel.keepChapterInView(selectedChapter);
			PinnedQuestsTracker.INSTANCE.refresh();
		}
	}

	public void scrollTo(Movable movable) {
		questPanel.scrollTo(movable.getX(), movable.getY());
	}

	public void viewQuest(@Nullable Quest quest) {
		viewQuest(quest, true);
	}

	private void viewQuest(@Nullable Quest quest, boolean addHistory) {
		Quest current = viewQuestPanel.getViewedQuest();
		if (current != quest) {
			viewQuestPanel.setViewedQuest(quest);
			if (addHistory && quest != null) {
				questViewHistory.addFirst(quest.id);
				if (questViewHistory.size() > 50) {
					questViewHistory.removeLast();
				}
			}
			if (current == null) {
				pushModalPanel(viewQuestPanel);
			} else if (quest == null) {
				closeModalPanel(viewQuestPanel);
			}
			viewQuestPanel.updateMouseOver(getMouseX(), getMouseY());
		}
	}

	@Override
	public void onBack() {
		if (isViewingQuest()) {
			if (FTBQuestsClientConfig.BACKSPACE_HISTORY.get() && !questViewHistory.isEmpty()) {
				questViewHistory.removeFirst();
				Long prevId = questViewHistory.peekFirst();
				if (prevId != null && file.getBase(prevId) instanceof Quest q) {
					viewQuest(q, false);
				} else {
					closeQuest();
				}
			} else {
				closeQuest();
			}
		} else {
			super.onBack();
		}
	}

	public void closeQuest() {
		viewQuest(null);
	}

	public void toggleSelected(Movable movable) {
		closeQuest();

		if (selectedObjects.contains(movable)) {
			selectedObjects.remove(movable);
		} else {
			selectedObjects.add(movable);
		}
	}

	/**
	 * Add any relevant context menu entries for the given quest object
	 *
	 * @param contextMenu the menu to add to
	 * @param button the button that was clicked to open the context menu
	 * @param gui the gui to return to from any screens that might be opened
	 * @param object the quest object to add menu operations for
	 * @param deletionFocus the object to be deleted by the delete operation (which could be different from the quest object...)
	 */
	public void addObjectMenuItems(List<ContextMenuItem> contextMenu, Button button, Runnable gui, QuestObjectBase object, @Nullable Movable deletionFocus) {
		EditableConfigGroup group = new EditableConfigGroup(FTBQuestsAPI.MOD_ID);
		EditableConfigGroup subGroup = object.createSubGroup(group);
		object.fillConfigGroup(subGroup);

		contextMenu.add(new TooltipContextMenuItem(Component.translatable("selectServer.edit"),
				ThemeProperties.EDIT_ICON.get(),
				_ -> object.onEditButtonClicked(gui),
				Component.translatable("ftbquests.gui.edit_tooltip").withStyle(ChatFormatting.DARK_GRAY))
		);

		if (object instanceof Movable movable) {
			contextMenu.add(new TooltipContextMenuItem(Component.translatable("gui.move"),
					ThemeProperties.MOVE_UP_ICON.get(),
					_ -> initiateMoving(movable),
					Component.translatable("ftbquests.gui.move_tooltip").withStyle(ChatFormatting.DARK_GRAY))
			);
			if (movable.isResizable()) {
				contextMenu.add(questPanel.createResizeMenuItem(movable));
			}
		}

		if (object instanceof QuestLink link) {
			link.getQuest().ifPresent(quest -> contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.edit_linked_quest"),
					ThemeProperties.EDIT_ICON.get(),
					_ -> quest.onEditButtonClicked(gui))
			));
		}

		if (!subGroup.getValues().isEmpty()) {
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.copy_id.quick_properties"),
					Icons.SETTINGS,
					_ -> openPropertiesSubMenu(object, subGroup))
			);
		}

		if (object instanceof RandomReward rr && !QuestObjectBase.isNull(rr.getTable())) {
            //noinspection DataFlowIssue
            contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.reward_table.edit"),
					ThemeProperties.EDIT_ICON.get(),
					_ -> rr.getTable().onEditButtonClicked(gui))
			);
		}

		long delId = deletionFocus == null ? object.id : deletionFocus.getMovableID();
		QuestObjectBase delObject = file.getBase(delId);
		if (delObject != null) {
			var delete = new TooltipContextMenuItem(Component.translatable("selectServer.delete"),
					ThemeProperties.DELETE_ICON.get(),
					_ -> file.deleteObjects(List.of(delId)),
					FTBQuestsKeyMappings.KEY_GUI_DELETE);
			if (!isShiftKeyDown()) {
				delete.setYesNoText(Component.translatable("delete_item", delObject.getTitle()), Icons.BIN, Icons.UNDO);
			}
			contextMenu.add(delete);
		}

		if (object instanceof QuestObject qo) {
			if (file.selfTeamData.isStarted(qo)) {
				contextMenu.add(new TooltipContextMenuItem(Component.translatable("ftbquests.gui.reset_progress"),
						ThemeProperties.UNDO_ICON.get(),
						_ -> sendProgressChange(qo, true),
						FTBQuestsKeyMappings.KEY_GUI_RESET_OBJ
				).setYesNoText(Component.translatable("ftbquests.gui.reset_progress_q"), Icons.BIN, Icons.UNDO));
			}
			if (!file.selfTeamData.isCompleted(qo)) {
				contextMenu.add(new TooltipContextMenuItem(Component.translatable("ftbquests.gui.complete_instantly"),
						ThemeProperties.CHECK_ICON.get(),
						_ -> sendProgressChange(qo, false),
						FTBQuestsKeyMappings.KEY_GUI_COMPLETE_OBJ
				).setYesNoText(Component.translatable("ftbquests.gui.complete_instantly_q"), Icons.BIN, Icons.UNDO));
			}
		}

		if (selectedChapter != null) {
			final var sel = selectedChapter;
			if (selectedChapter.isAutofocus(object.id)) {
				contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.clear_autofocused"),
						Icons.MARKER,
						_ -> setAutofocusedId(sel,0L)));
			} else if (object instanceof Quest || object instanceof QuestLink) {
				contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.set_autofocused"),
						Icons.MARKER,
						_ -> setAutofocusedId(sel, object.id)));
			}
		}

		if (button instanceof QuestButton qb) {
			if (qb.quest.streamDependencies().findFirst().isPresent()) {
				contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.dependency_line_visibility").append("..."),
						Icons.VISIBILITY_SHOW,
						_ -> openDepLineVisibilityScreen(qb)));
			}
			if (!(button instanceof QuestLinkButton)) {
				addBezierControlEntries(contextMenu, qb);
			}
		}

		Component[] tooltip = object instanceof Quest ?
				new Component[] {
						Component.literal(QuestObjectBase.getCodeString(object)),
						Component.translatable("ftbquests.gui.copy_id.paste_hint").withStyle(ChatFormatting.GRAY)
				} :
				new Component[] {
						Component.literal(QuestObjectBase.getCodeString(object))
				};
		contextMenu.add(new TooltipContextMenuItem(Component.translatable("ftbquests.gui.copy_id"),
				ThemeProperties.WIKI_ICON.get(),
				_ -> setClipboardString(object.getCodeString()),
				tooltip)
		);
	}

	private static void openDepLineVisibilityScreen(QuestButton qb) {
		DependencyLineSettings provider = qb.getDependencyLineSettings();
		var editable = new EditableDepLineVisibility(provider.depLineVisibilityAsTristateMap());
		editable.onClicked(qb, MouseButton.LEFT, accepted -> {
			if (accepted) {
				provider.updateDepLineVisibilityFromGui(editable.getValue());
			}
		});
	}

	private void addBezierControlEntries(List<ContextMenuItem> contextMenu, QuestButton qb) {
		var depQuests = qb.quest.streamDependencies()
				.filter(qo -> qo instanceof Quest && qo.getQuestChapter().id == qb.quest.getChapter().id)
				.map(qo -> (Quest) qo).toList();

		if (depQuests.size() == 1) {
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.edit_bezier_points"), Icons.STAR,
					_ -> questPanel.editBezierControlPoints(qb, depQuests.getFirst())));
			if (qb.quest.getBezierControlPoints(depQuests.getFirst()).isPresent()) {
				contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.clear_bezier_points"), Icons.BIN,
						_ -> questPanel.clearBezierControlPoints(qb, depQuests.getFirst())));
			}
		} else if (depQuests.size() > 1) {
			contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.edit_bezier_points").append(" ▶"), Icons.STAR, _ -> {
				List<ContextMenuItem> submenu = depQuests.stream()
						.map(depQuest -> new ContextMenuItem(depQuest.getTitle(), Icons.MARKER,
								_ -> questPanel.editBezierControlPoints(qb, depQuest))
						).toList();
				openContextMenu(submenu);
			}).setCloseMenu(false));

			List<Quest> questsWithPoints = depQuests.stream().filter(depQuest -> qb.quest.getBezierControlPoints(depQuest).isPresent()).toList();
			if (questsWithPoints.size() > 1) {
				List<ContextMenuItem> submenu = questsWithPoints.stream()
						.map(depQuest -> new ContextMenuItem(depQuest.getTitle(), Icons.MARKER,
								_ -> questPanel.clearBezierControlPoints(qb, depQuest))
						).toList();
				contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.clear_bezier_points").append(" ▶"), Icons.BIN,
						_ -> openContextMenu(submenu)).setCloseMenu(false));
			} else if (!questsWithPoints.isEmpty()) {
				contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.clear_bezier_points"), Icons.BIN,
						_ -> questPanel.clearBezierControlPoints(qb, questsWithPoints.getFirst())));
			}
		}
	}

	private void setAutofocusedId(Chapter chapter, long id) {
		chapter.setAutofocus(id);
		Play2ServerNetworking.send(EditObjectMessage.forQuestObject(chapter));
	}

	private List<ContextMenuItem> scanForConfigEntries(List<ContextMenuItem> res, QuestObjectBase object, EditableConfigGroup g) {
		for (EditableConfigValue<?> value : g.getValues()) {
			if (value instanceof EditableVariantConfig<?>) {
				MutableComponent name = Component.translatable(value.getNameKey());
				if (!value.getCanEdit()) {
					name.withStyle(ChatFormatting.GRAY);
				}

				res.add(new ContextMenuItem(name, Icons.SETTINGS, null) {
					@Override
					public void addMouseOverText(TooltipList list) {
						list.add(value.getStringForGUI());
					}

					@Override
					public void onClicked(Button button, Panel panel, MouseButton mouseButton) {
						value.onClicked(button, mouseButton, accepted -> {
							if (accepted) {
								value.applyValue();
								Play2ServerNetworking.send(EditObjectMessage.forQuestObject(object));
							}
						});
					}

					@Override
					public void drawIcon(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
						IconHelper.renderIcon(value.getIcon(), graphics, x, y, w, h);
					}
				});
			}
		}
		for (EditableConfigGroup sub : g.getSubgroups()) {
			scanForConfigEntries(res, object, sub);
		}
		return res;
	}

	private void openPropertiesSubMenu(QuestObjectBase object, EditableConfigGroup g) {
		List<ContextMenuItem> subMenu = new ArrayList<>();

		subMenu.add(new ContextMenuItem(object.getTitle(), Color4I.empty(), null).setCloseMenu(false));
		subMenu.add(ContextMenuItem.SEPARATOR);
		subMenu.addAll(scanForConfigEntries(new ArrayList<>(), object, g));

		getGui().openContextMenu(subMenu);
	}

	public static void displayError(Component error) {
		FTBQuestsClient.showErrorToast(Component.translatable("ftbquests.gui.error"), error);
	}

	public static void displayError(String msg, Object... args) {
		displayError(Component.literal(String.format(msg, args)).withStyle(ChatFormatting.RED));
	}

	private boolean moveSelectedQuests(double x, double y) {
		if (getViewedQuest() == null) {
			for (Movable movable : selectedObjects) {
				if (movable.getChapter() == selectedChapter) {
					movable.requestMove(selectedChapter, movable.getX() + x, movable.getY() + y);
				}
			}

			return true;
		}
		return false;
	}

	private boolean copyObjectsToClipboard() {
		Movable toCopy = null;

		if (selectedObjects.size() > 1) {
			displayError(Component.translatable("ftbquests.quest.cannot_copy_many"));
		} else if (selectedObjects.isEmpty()) {
			// no objects selected: copy hovered object if there is one
			toCopy = getHoveredObject().orElse(null);
		} else {
			// one object selected
			toCopy = selectedObjects.getFirst();
		}

		if (toCopy != null) {
			toCopy.copyToClipboard();
			Minecraft.getInstance().getToastManager().addToast(new CustomToast(Component.translatable("ftbquests.quest.copied"),
					Icons.INFO, Component.literal(toCopy.getTitle().getString())));
			return true;
		}

		return false;
	}

	private boolean pasteSelectedQuest(boolean withDeps, Chapter chapter) {
		return QuestObjectBase.parseHexId(getClipboardString()).map(id -> {
			Pair<Double, Double> qxy = getSnappedXY();
			return switch (file.getBase(id)) {
				case Quest quest -> {
					Play2ServerNetworking.send(new CopyQuestMessage(quest.getId(), chapter.getId(), qxy.getFirst(), qxy.getSecond(), withDeps));
					yield true;
				}
				case ChapterImage img -> {
					Play2ServerNetworking.send(new CopyChapterImageMessage(img.getId(), chapter.getId(), qxy.getFirst(), qxy.getSecond()));
					yield true;
				}
				case null, default -> false;
			};
		}).orElse(false);
	}

	private boolean pasteSelectedQuestLinks(Chapter chapter) {
		String clip = getClipboardString();
		if (clip.isEmpty()) return false;

		return QuestObjectBase.parseHexId(clip).map(id -> {
			if (file.getQuest(id) == null) return false;
			Pair<Double,Double> qxy = getSnappedXY();
			QuestLink link = new QuestLink(0L, chapter, id);
			link.setPosition(qxy.getFirst(), qxy.getSecond());
			Play2ServerNetworking.send(CreateObjectMessage.requestCreation(link, false));
			return true;
		}).orElse(false);
	}

	private Pair<Double,Double> getSnappedXY() {
		double snap = 1D / file.getGridScale();
		double qx = Mth.floor(questPanel.questX * snap + 0.5D) / snap;
		double qy = Mth.floor(questPanel.questY * snap + 0.5D) / snap;
		return Pair.of(qx,qy);
	}

	private boolean handleDeletion(boolean force) {
		if (!selectedObjects.isEmpty()) {
			if (force) {
				deleteSelectedObjects();
			} else {
				Component title = Component.translatable("delete_item", Component.translatable("ftbquests.objects", selectedObjects.size()));
				getGui().openConfirmationModal(title, this::deleteSelectedObjects).withButtonIcons(Icons.BIN, Icons.UNDO);
			}
		} else {
			getHoveredObject().ifPresent(m -> {
				if (force) {
					file.deleteObjects(List.of(m.getMovableID()));
				} else {
					Component title = Component.translatable("delete_item", Component.literal("'").append(m.getTitle()).append("'"));
					getGui().openConfirmationModal(title, () -> file.deleteObjects(List.of(m.getMovableID()))).withButtonIcons(Icons.BIN, Icons.UNDO);
				}
			});
		}
		return true;
	}

	private Optional<Movable> getHoveredObject() {
		if (questPanel.mouseOverQuest != null) {
			return Optional.of(questPanel.mouseOverQuest.moveAndDeleteFocus());
		}

		return questPanel.getWidgets().stream()
				.filter(w -> w instanceof QuestPositionableButton && w.isMouseOver())
				.map(w -> ((QuestPositionableButton) w).moveAndDeleteFocus())
				.findFirst();
	}

	void deleteSelectedObjects() {
		List<Long> toDelete = selectedObjects.stream().map(Movable::getMovableID).toList();
		file.deleteObjects(toDelete);
		selectedObjects.clear();
	}

	double moveStep() {
		return Minecraft.getInstance().hasShiftDown() ? 0.1 : 0.5;
	}

	@Override
	public boolean keyPressed(Key key) {
		if (super.keyPressed(key)) {
			return true;
		}

		if (key.matches(FTBQuestsKeyMappings.KEY_GUI_RELOAD_THEME)) {
			reloadTheme(!isShiftKeyDown());
			return true;
		}

		if (file.canEdit()) {
			if (questPanel.bezierController.isActive()) {
				if (key.enter()) {
					questPanel.finishEditingBezierControlPoints(true);
					return true;
				} else if (key.esc()) {
					questPanel.finishEditingBezierControlPoints(false);
					return true;
				}
			}
			if (questPanel.isGeometryEditActive()) {
				if (key.enter() || key.esc()) {
					questPanel.finishInteractiveEdit(key.enter());
					return true;
				}
			}

			if (key.matches(FTBQuestsKeyMappings.KEY_GUI_RELOAD_THEME)) {
				reloadTheme(!isShiftKeyDown());
				return true;
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_DELETE)) {
				return handleDeletion(false);
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_FORCE_DELETE)) {
				return handleDeletion(true);
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_SELECT_ALL)) {
				if (selectedChapter != null) {
					selectedObjects.addAll(selectedChapter.getQuests());
					selectedObjects.addAll(selectedChapter.getQuestLinks());
					selectedObjects.addAll(selectedChapter.getImages());
				}
				return true;
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_SELECT_NONE)) {
				selectedObjects.clear();
				return true;
			} else if (movingObjects) {
				if (key.matches(FTBQuestsKeyMappings.KEY_GUI_DOWN)) {
					return moveSelectedQuests(0D, moveStep());
				} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_UP)) {
					return moveSelectedQuests(0D, -moveStep());
				} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_LEFT)) {
					return moveSelectedQuests(-moveStep(), 0D);
				} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_RIGHT)) {
					return moveSelectedQuests(moveStep(), 0D);
				}
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_COPY)) {
				return copyObjectsToClipboard();
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_PASTE)) {
				if (selectedChapter != null) {
					if (key.modifiers().alt()) {
						return pasteSelectedQuestLinks(selectedChapter);
					} else {
						return pasteSelectedQuest(!key.modifiers().shift(), selectedChapter);
					}
				}
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_REWARD_TABLES)) {
				new RewardTablesScreen(this).openGui();
				return true;
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_UNDO)) {
				Play2ServerNetworking.send(UndoRedoRequestMessage.undo());
				return true;
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_REDO)) {
				Play2ServerNetworking.send(UndoRedoRequestMessage.redo());
				return true;
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_COMPLETE_OBJ)) {
				getHoveredObject().ifPresent(m -> handleProgressChange(m, false));
				return true;
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_RESET_OBJ)) {
				getHoveredObject().ifPresent(m -> handleProgressChange(m, true));
				return true;
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_SAVE)) {
				if (BaseScreen.isShiftKeyDown()) {
					FTBQuestsClient.saveLocally();
				} else {
					Play2ServerNetworking.send(ForceSaveMessage.INSTANCE);
				}
				return true;
			}
		}

		if (key.esc() && !selectedObjects.isEmpty() && !anyModalPanelOpen() && !questPanel.isInteractiveEditActive()) {
			selectedObjects.clear();
			return true;
		} else if (super.keyPressed(key)) {
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_QUESTS)) {
			closeGui(true);
			return true;
		}

		if (getViewedQuest() != null) {
			return false;
		}

		if (key.matches(FTBQuestsKeyMappings.KEY_GUI_NEXT_CHAPTER)) {
			return cycleChapter(1);
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_PREV_CHAPTER)) {
			return cycleChapter(-1);
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_RECENTER)) {
			questPanel.resetScroll();
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_TOGGLE_CROSSHAIRS)) {
			grid = !grid;
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_ZOOM_RESET)) {
			addZoom((16 - zoom) / 4.0);
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_PLAYER_PREFS)) {
			FTBQuestsClientConfig.openSettings(doesGuiPauseGame());
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_EXT_INFO)) {
			showExtendedInfo = true;
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_DOWN)) {
			questPanel.setScrollY(questPanel.getScrollY() + questPanel.getScrollStep() * moveStep());
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_UP)) {
			questPanel.setScrollY(questPanel.getScrollY() - questPanel.getScrollStep() * moveStep());
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_LEFT)) {
			questPanel.setScrollX(questPanel.getScrollX() - questPanel.getScrollStep() * moveStep());
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_RIGHT)) {
			questPanel.setScrollX(questPanel.getScrollX() + questPanel.getScrollStep() * moveStep());
			return true;
		}

		return false;
	}

	@Override
	public boolean keyReleased(Key key) {
		if (key.matches(FTBQuestsKeyMappings.KEY_GUI_EXT_INFO)) {
			showExtendedInfo = false;
			return true;
		} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_SEARCH)) {
			openQuestSelectionGUI();
			return true;
		}

		return super.keyReleased(key);
	}

	private void handleProgressChange(Movable movable, boolean resetting) {
		QuestObject qob = file.get(movable.getMovableID());
		if (qob != null) {
			handleProgressChange(qob, resetting);
		}
	}

	private void handleProgressChange(QuestObject qo, boolean resetting) {
		int progress = file.selfTeamData.getRelativeProgress(qo);
		if (resetting && progress == 0 || !resetting && progress == 100) {
			return;
		}

		getGui().openConfirmationModal(List.of(
						Component.translatable(resetting ? "ftbquests.gui.reset_progress_q" : "ftbquests.gui.complete_instantly_q"),
						qo.getTitle()
				),
				() -> sendProgressChange(qo, resetting));
	}

	private void sendProgressChange(QuestObject qo, boolean resetting) {
		ChangeProgressMessage.sendToServer(FTBQuestsClient.getClientPlayerData(), qo,
				progressChange -> progressChange.setReset(resetting));
	}

	private boolean cycleChapter(int offset) {
		List<Chapter> visibleChapters = file.getVisibleChapters(file.selfTeamData);
		int index = visibleChapters.indexOf(selectedChapter) + offset;
		if (selectedChapter != null && visibleChapters.size() > 1) {
			selectChapter(visibleChapters.get(MathUtils.mod(index, visibleChapters.size())));
		}
		return true;
	}

	private void openQuestSelectionGUI() {
		EditableQuestObject<QuestObject> c = new EditableQuestObject<>(QuestObjectType.CHAPTER.or(QuestObjectType.QUEST).or(QuestObjectType.QUEST_LINK));
		new SelectQuestObjectScreen<>(c, accepted -> {
			if (accepted && c.getValue() != null) {
				open(c.getValue(), true);
			}
			QuestScreen.this.openGui();
		}).openGui();
	}

	@Override
	public void tick() {
		if (firstTick) {
			questPanel.resetScroll();
			firstTick = false;
		}

		if (!refreshPending.isEmpty()) {
			refreshPending.forEach(Panel::refreshWidgets);
			refreshPending.clear();
		}

		if (pendingPersistedData != null) {
			restorePersistedScreenData(file, pendingPersistedData);
			pendingPersistedData = null;
		}

		if (selectedChapter != null && !selectedChapter.isValid()) {
			selectChapter(null);
		}

		if (selectedChapter == null) {
			selectChapter(file.getFirstVisibleChapter(file.selfTeamData));
		}

		super.tick();
	}

	public int getZoom() {
		return zoom;
	}

	public double getQuestButtonSize() {
		return getZoom() * 3D / 2D;
	}

	public double getQuestButtonSpacing() {
		return getZoom() * ThemeProperties.QUEST_SPACING.get(selectedChapter) / 4D;
	}

	public void addZoom(double up) {
		int z = zoom;
		zoom = (int) Mth.clamp(zoom + up * 4, 4, 28);

		if (zoom != z) {
			grabbed = null;
			questPanel.withPreservedPos(QuestPanel::resetScroll);
		}
	}

	@Override
	public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		QuestTheme.setFallbackQuestObject(selectedChapter);

		super.drawBackground(graphics, theme, x, y, w, h);

		int pw = 20;

		Color4I borderColor = ThemeProperties.WIDGET_BORDER.get(selectedChapter);
		Color4I backgroundColor = ThemeProperties.WIDGET_BACKGROUND.get(selectedChapter);

		if (!chapterPanel.isExpanded()) {
			IconHelper.renderIcon(borderColor, graphics, x + pw - 1, y + 1, 1, h - 2);
			IconHelper.renderIcon(backgroundColor, graphics, x + 1, y + 1, pw - 2, h - 2);
		}

		IconHelper.renderIcon(borderColor, graphics, x + w - pw, y + 1, 1, h - 2);
		IconHelper.renderIcon(backgroundColor, graphics, x + w - pw + 1, y + 1, pw - 2, h - 2);

		if (grabbed != null) {
			int mx = getMouseX();
			int my = getMouseY();
			if (questPanel.isDraggingSelectionBox()) {
				int boxX = Math.min(prevMouseX, mx);
				int boxY = Math.min(prevMouseY, my);
				int boxW = Math.abs(mx - prevMouseX);
				int boxH = Math.abs(my - prevMouseY);
				GuiHelper.drawHollowRect(graphics, boxX, boxY, boxW, boxH, Color4I.DARK_GRAY, false);
				IconHelper.renderIcon(Color4I.DARK_GRAY.withAlpha(40), graphics, boxX, boxY, boxW, boxH);
			} else if (grabbed.isLeft()) {
				if (scrollWidth > questPanel.width) {
					questPanel.setScrollX(Math.clamp(questPanel.getScrollX() + (prevMouseX - mx), 0, scrollWidth - questPanel.width));
				} else {
					questPanel.setScrollX((scrollWidth - questPanel.width) / 2);
				}

				if (scrollHeight > questPanel.height) {
					questPanel.setScrollY(Math.clamp(questPanel.getScrollY() + (prevMouseY - my), 0, scrollHeight - questPanel.height));
				} else {
					questPanel.setScrollY((scrollHeight - questPanel.height) / 2);
				}

				prevMouseX = mx;
				prevMouseY = my;
			}
		}
	}

	void selectAllQuestsInBox(int mouseX, int mouseY, double scrollX, double scrollY) {
		int x1 = Math.min(prevMouseX, mouseX);
		int x2 = Math.max(prevMouseX, mouseX);
		int y1 = Math.min(prevMouseY, mouseY);
		int y2 = Math.max(prevMouseY, mouseY);
		Rect2i rect = new Rect2i(x1, y1, x2 - x1, y2 - y1);

		if (!Minecraft.getInstance().hasControlDown()) selectedObjects.clear();

		questPanel.getWidgets().forEach(w -> {
			if (w instanceof QuestPositionableButton qb && rect.contains((int) (w.getX() - scrollX), (int) (w.getY() - scrollY))) {
				toggleSelected(qb.moveAndDeleteFocus());
			}
		});
	}

	@Override
	public void drawForeground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		Color4I borderColor = ThemeProperties.WIDGET_BORDER.get(selectedChapter);
		GuiHelper.drawHollowRect(graphics, x, y, w, h, borderColor, false);
	}

	@Override
	public Theme getTheme() {
		return FTBQuestsTheme.INSTANCE;
	}

	@Override
	public boolean drawDefaultBackground(GuiGraphicsExtractor graphics) {
		return false;
	}

	public void open(@Nullable QuestObject object, boolean focus) {
		if (object instanceof Chapter chapter) {
			selectChapter(chapter);
		} else if (object instanceof Quest quest) {
			selectChapter(quest.getChapter());
			viewQuest(quest);
			if (focus) {
				questPanel.scrollTo(quest.getX() + 0.5D, quest.getY() + 0.5D);
			}
		} else if (object instanceof QuestLink link) {
			link.getQuest().ifPresent(quest -> {
				selectChapter(link.getChapter());
				viewQuest(quest);
				if (focus) {
					questPanel.scrollTo(link.getX() + 0.5D, link.getY() + 0.5D);
				}
			});
		} else if (object instanceof Task task) {
			selectChapter(task.getQuest().getChapter());
			viewQuest(task.getQuest());
		}

		// in case we've just opened the gui; we don't want to switch away from the view object on the next tick
		pendingPersistedData = null;

		if (ClientUtils.getCurrentGuiAs(QuestScreen.class) != this) {
			openGui();
		}
	}

	@Override
	public boolean handleClick(String scheme, String path) {
		if (scheme.isEmpty() && path.startsWith("#")) {
			open(file.get(file.getID(path)), true);
			return true;
		}

		return super.handleClick(scheme, path);
	}

	public void addInfoTooltip(TooltipList list, QuestObjectBase object) {
		if (showExtendedInfo || isShiftKeyDown() && isCtrlKeyDown()) {
			list.add(Component.literal(object.getCodeString()).withStyle(ChatFormatting.DARK_GRAY));

			if (object instanceof QuestObject) {
				file.selfTeamData.getStartedTime(object.id)
						.ifPresent(date -> list.add(formatDate("Started", date)));
				file.selfTeamData.getCompletedTime(object.id)
						.ifPresent(date -> list.add(formatDate("Completed", date)));
			} else if (object instanceof Reward r) {
				file.selfTeamData.getRewardClaimTime(ClientUtils.getClientPlayer().getUUID(), r)
						.ifPresent(date -> list.add(formatDate("Claimed", date)));
			}
		}
	}

	private static Component formatDate(String prefix, Date date) {
		return Component.literal(prefix + ": ")
				.append(Component.literal(DateFormat.getDateTimeInstance().format(date))
						.withStyle(ChatFormatting.DARK_GRAY)
				);
	}

	public Collection<Quest> getSelectedQuests() {
		Map<Long,Quest> questMap = new HashMap<>();
		selectedObjects.forEach(movable -> {
			if (movable instanceof Quest q) {
				questMap.put(q.id, q);
			} else if (movable instanceof QuestLink ql) {
				ql.getQuest().ifPresent(q -> questMap.put(q.id, q));
			}
		});
		return List.copyOf(questMap.values());
	}

	public static void reloadTheme() {
		reloadTheme(true);
	}

	public static void reloadTheme(boolean announce) {
		ThemeLoader.loadTheme(Minecraft.getInstance().getResourceManager());
		ClientQuestFile.getInstance().refreshGui();
		if (announce) {
			FTBQuestsClient.showInfoToast(Component.translatable("ftbquests.gui.reload_theme"), Component.translatable("gui.done"));
		}
	}

	public PersistedData getPersistedScreenData() {
		return pendingPersistedData != null ? pendingPersistedData : new PersistedData(this);
	}

	private void restorePersistedScreenData(BaseQuestFile file, PersistedData persistedData) {
		zoom = persistedData.zoom;
		selectChapter(file.getChapter(persistedData.selectedChapter));

		selectedObjects.clear();
		for (long id : persistedData.selectedQuests) {
			if (file.getBase(id) instanceof Movable movable) {
				selectedObjects.add(movable);
			}
		}

		questPanel.scrollTo(persistedData.scrollX, persistedData.scrollY);
		questPanel.centerQuestX = persistedData.scrollX;
		questPanel.centerQuestY = persistedData.scrollY;
		chapterPanel.setExpanded(persistedData.chaptersExpanded);
		questViewHistory.clear();
		questViewHistory.addAll(persistedData.questViewHistory);
	}

	public void initiateMoving(Movable movable) {
		movingObjects = true;
		selectedObjects.clear();
		toggleSelected(movable);
	}

	public boolean isChapterSelected(Chapter chapter) {
		return selectedChapter != null && chapter.id == selectedChapter.id;
	}

	public Optional<Chapter> getSelectedChapter() {
		return Optional.ofNullable(selectedChapter);
	}

	/**
	 * Allows certain attributes of the GUI to be remembered between invocations
	 */
	public static class PersistedData {
		private final int zoom;
		private final double scrollX, scrollY;
		private final long selectedChapter;
		private final List<Long> selectedQuests;
		private final boolean chaptersExpanded;
		private final Deque<Long> questViewHistory;

		private PersistedData(QuestScreen questScreen) {
			zoom = questScreen.zoom;
			scrollX = questScreen.questPanel.centerQuestX;
			scrollY = questScreen.questPanel.centerQuestY;
			selectedChapter = questScreen.selectedChapter == null ? 0L : questScreen.selectedChapter.id;
			selectedQuests = questScreen.selectedObjects.stream().map(Movable::getMovableID).filter(id -> id != 0).toList();
			chaptersExpanded = questScreen.chapterPanel.isExpanded();
			questViewHistory = new ArrayDeque<>(questScreen.questViewHistory);
		}
	}
}
