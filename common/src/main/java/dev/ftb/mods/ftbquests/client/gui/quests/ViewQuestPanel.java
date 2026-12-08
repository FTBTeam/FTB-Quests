package dev.ftb.mods.ftbquests.client.gui.quests;

import com.mojang.datafixers.util.Pair;
import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableList;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableString;
import dev.ftb.mods.ftblibrary.client.config.gui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.client.config.gui.EditStringConfigOverlay;
import dev.ftb.mods.ftblibrary.client.gui.input.Key;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.client.gui.layout.CompactGridLayout;
import dev.ftb.mods.ftblibrary.client.gui.layout.WidgetLayout;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.widget.*;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.platform.network.Play2ServerNetworking;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.api.FTBQuestsAPI;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.client.FTBQuestsKeyMappings;
import dev.ftb.mods.ftbquests.client.gui.MultilineTextEditorScreen;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.BaseContentsWidget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.ImageContentsWidget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.ItemContentsWidget;
import dev.ftb.mods.ftbquests.net.EditObjectMessage;
import dev.ftb.mods.ftbquests.net.ReorderItemMessage;
import dev.ftb.mods.ftbquests.net.TogglePinnedMessage;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.RewardAutoClaim;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.Task;
import dev.ftb.mods.ftbquests.quest.theme.QuestTheme;
import dev.ftb.mods.ftbquests.quest.theme.property.ThemeProperties;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import dev.ftb.mods.ftbquests.util.TextUtils;
import dev.ftb.mods.ftbquests.util.component.PageBreakContentLine;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.*;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public class ViewQuestPanel extends ModalPanel {
	public static final Icon<?> PAGEBREAK_ICON = Icon.getIcon(FTBQuestsAPI.id("textures/gui/pagebreak.png"));

	private final QuestScreen questScreen;
	@Nullable
	private Quest quest = null;
	private Icon<?> icon = Color4I.empty();
	private BlankPanel panelContent;
	private BlankPanel panelTasks;
	private BlankPanel panelRewards;
	private BlankPanel panelText;
	private TextField titleField;
	private final DepSidePanel dependencySidePanel;
	private final DepSidePanel dependentSidePanel;
	private final List<Pair<Integer,Integer>> pageIndices = new ArrayList<>();
	private final Long2IntMap currentPages = new Long2IntOpenHashMap();
	private long lastScrollTime = 0L;

	public ViewQuestPanel(QuestScreen questScreen) {
		super(questScreen);
		this.questScreen = questScreen;
		setPosAndSize(-1, -1, 0, 0);
		setOnlyRenderWidgetsInside(false);
		setOnlyInteractWithWidgetsInside(true);

		dependencySidePanel = new DepSidePanel(this, true);
		dependentSidePanel = new DepSidePanel(this, false);
	}

	@Override
	public void onClosed() {
		quest = null;
		updateMouseOver(getMouseX(), getMouseY());
	}

	@Override
	public boolean checkMouseOver(int mouseX, int mouseY) {
		if (quest == null) return false;

		return dependencySidePanel.checkMouseOver(mouseX, mouseY)
				|| dependentSidePanel.checkMouseOver(mouseX, mouseY)
				|| super.checkMouseOver(mouseX, mouseY);
	}

	@Nullable
	public Quest getViewedQuest() {
		return quest;
	}

	private Quest requireQuest() {
		return Objects.requireNonNull(quest);
	}

	public void setViewedQuest(@Nullable Quest newQuest) {
		if (quest != newQuest) {
			quest = newQuest;
			refreshWidgets();
		}
	}

	public boolean canEdit() {
		return quest != null && quest.getQuestFile().canEdit();
	}

	private void buildPageIndices() {
		pageIndices.clear();
		if (quest != null) {
			pageIndices.addAll(quest.buildDescriptionIndex());
		}
	}

	private int getCurrentPage() {
		if (quest == null) {
			return 0;
		}
		int page = currentPages.getOrDefault(quest.id, 0);
		if (page < 0 || page >= pageIndices.size()) {
			page = 0;
			currentPages.put(quest.id, 0);
		}
		return page;
	}

	private void setCurrentPage(int page) {
		if (quest != null) {
			currentPages.put(quest.id, page);
		}
	}

	public void setCurrentPage(long questId, int page) {
		currentPages.put(questId, page);
	}

	// used by FTB Filter System
	@SuppressWarnings("unused")
	public List<ItemStack> getItemTaskItems() {
		if (panelTasks == null) {
			return List.of();
		}
		List<ItemStack> res = new ArrayList<>();
		for (var w : panelTasks.getWidgets()) {
			if (w instanceof TaskButton tb && tb.task instanceof ItemTask itemTask) {
				res.add(itemTask.getItemStack());
			}
		}
		return res;
	}

	@Override
	public void addWidgets() {
		setPosAndSize(-1, -1, 1, 1);

		if (quest == null) {
			return;
		}

		QuestObjectBase prev = QuestTheme.setFallbackQuestObject(quest);

		setScrollX(0);
		setScrollY(0);

		icon = quest.getIcon();

		boolean canEdit = questScreen.file.canEdit();

		titleField = new QuestDescriptionTextField(this, quest, TranslationKey.TITLE, (_, _) -> editTitle())
				.addFlags(Theme.CENTERED)
				.setMinWidth(150).setMaxWidth(500).setSpacing(9)
				.setText(Component.empty().withColor(ThemeProperties.QUEST_VIEW_TITLE.get().rgb()).append(quest.getTitle()));
		int w = Math.max(200, titleField.width + 54);

		if (quest.getMinWidth() > 0) {
			w = Math.max(quest.getMinWidth(), w);
		} else if (questScreen.selectedChapter != null && questScreen.selectedChapter.getDefaultMinWidth() > 0) {
			w = Math.max(questScreen.selectedChapter.getDefaultMinWidth(), w);
		}

		titleField.setPosAndSize(27, 4, w - 54, titleField.height);
		add(titleField);

		add(panelContent = new BlankPanel(this, "ContentPanel"));
		panelContent.add(panelTasks = new BlankPanel(panelContent, "TasksPanel"));
		panelContent.add(panelRewards = new BlankPanel(panelContent, "RewardsPanel"));
		panelContent.add(panelText = new BlankPanel(panelContent, "TextPanel"));

		int bsize = 18;

		boolean seq = quest.getRequireSequentialTasks();
		for (Task task : quest.getTasks()) {
			TaskButton taskButton = new TaskButton(panelTasks, task);
			panelTasks.add(taskButton);
			taskButton.setSize(bsize, bsize);
			if (!canEdit && seq && !FTBQuestsClient.getClientPlayerData().isCompleted(task)) {
				break;
			}
		}

		if (!canEdit && panelTasks.getWidgets().isEmpty()) {
			DisabledButtonTextField noTasks = new DisabledButtonTextField(panelTasks, Component.translatable("ftbquests.gui.no_tasks"));
			noTasks.setSize(noTasks.width + 8, bsize);
			noTasks.setColor(ThemeProperties.DISABLED_TEXT_COLOR.get(quest));
			panelTasks.add(noTasks);
		}

		for (Reward reward : quest.getRewards()) {
			if (canEdit || !FTBQuestsClient.getClientPlayerData().isRewardBlocked(reward) && reward.getAutoClaimType() != RewardAutoClaim.INVISIBLE) {
				RewardButton b = new RewardButton(panelRewards, reward, questScreen);
				panelRewards.add(b);
				b.setSize(bsize, bsize);
			}
		}

		if (!canEdit && panelRewards.getWidgets().isEmpty()) {
			DisabledButtonTextField noRewards = new DisabledButtonTextField(panelRewards, Component.translatable("ftbquests.gui.no_rewards"));
			noRewards.setSize(noRewards.width + 8, bsize);
			noRewards.setColor(ThemeProperties.DISABLED_TEXT_COLOR.get(quest));
			panelRewards.add(noRewards);
		}

		if (questScreen.file.canEdit()) {
			panelTasks.add(new AddTaskButton(panelTasks, quest));
			panelRewards.add(new AddRewardButton(panelRewards, quest));
		}

		int ww = 0;

		for (Widget widget : panelTasks.getWidgets()) {
			ww = Math.max(ww, widget.width);
		}

		for (Widget widget : panelRewards.getWidgets()) {
			ww = Math.max(ww, widget.width);
		}

		Color4I borderColor = ThemeProperties.QUEST_VIEW_BORDER.get(questScreen.selectedChapter);

		ww = Mth.clamp(ww, 70, 140);
		w = Math.max(w, ww * 2 + 10);

		if (ThemeProperties.FULL_SCREEN_QUEST.get(quest) == 1) {
			w = questScreen.width - 1;
		}

		if (w % 2 == 0) {
			w++;
		}

		setWidth(w);
		panelContent.setPosAndSize(0, Math.max(16, titleField.height + 8), w, 0);

		int iconSize = Math.min(16, titleField.height + 2);

		Button buttonClose;
		add(buttonClose = new CloseViewQuestButton());
		buttonClose.setPosAndSize(w - iconSize - 2, 4, iconSize, iconSize);

		Button buttonPin;
		add(buttonPin = new PinViewQuestButton());
		buttonPin.setPosAndSize(w - iconSize * 2 - 4, 4, iconSize, iconSize);

		if (questScreen.selectedChapter != null && questScreen.selectedChapter.id != quest.getChapter().id && (canEdit || quest.getChapter().isVisible(questScreen.file.selfTeamData))) {
			GotoLinkedQuestButton b = new GotoLinkedQuestButton();
			add(b);
			b.setPosAndSize(iconSize + 4, 4, iconSize, iconSize);
		}

		if (quest.getQuestChapter() == questScreen.selectedChapter) {
			List<QuestLink> links = quest.getQuestLinks().stream()
					.filter(link -> link.getQuest().map(q -> q.getChapter().isVisible(questScreen.file.selfTeamData)).orElse(false))
					.toList();
			var linksButton = new ViewQuestLinksButton(links);
			add(linksButton);
			linksButton.setPosAndSize(w - iconSize * 3 - 4, 4, iconSize, iconSize);
		}

		Button buttonOpenDependencies = new DepSidePanelToggleButton(true);
		buttonOpenDependencies.setPos(0, panelContent.posY + 2);
		add(buttonOpenDependencies);

		Button buttonOpenDependants = new DepSidePanelToggleButton(false);
		buttonOpenDependants.setPos(w - buttonOpenDependants.getWidth(), buttonOpenDependencies.getPosY());
		add(buttonOpenDependants);

		TextField textFieldTasks = new TextField(panelContent) {
			@Override
			public TextField resize(Theme theme) {
				return this;
			}
		};

		int w2 = w / 2;

		textFieldTasks.setPosAndSize(2, 2, w2 - 3, 13);
		textFieldTasks.setMaxWidth(w);
		textFieldTasks.addFlags(Theme.CENTERED | Theme.CENTERED_V);
		textFieldTasks.setText(Component.translatable("ftbquests.tasks"));
		textFieldTasks.setColor(ThemeProperties.TASKS_TEXT_COLOR.get(quest));
		panelContent.add(textFieldTasks);

		TextField textFieldRewards = new TextField(panelContent) {
			@Override
			public TextField resize(Theme theme) {
				return this;
			}
		};

		textFieldRewards.setPosAndSize(w2 + 2, 2, w2 - 3, 13);
		textFieldRewards.setMaxWidth(w);
		textFieldRewards.addFlags(Theme.CENTERED | Theme.CENTERED_V);
		textFieldRewards.setText(Component.translatable("ftbquests.rewards"));
		textFieldRewards.setColor(ThemeProperties.REWARDS_TEXT_COLOR.get(quest));
		panelContent.add(textFieldRewards);

		panelTasks.setPosAndSize(2, 16, w2 - 3, 0);
		panelRewards.setPosAndSize(w2 + 2, 16, w2 - 3, 0);

		int at = panelTasks.align(new CompactGridLayout(bsize + 2));
		int ar = panelRewards.align(new CompactGridLayout(bsize + 2));

		int h = Math.max(at, ar);
		panelTasks.setHeight(h);
		panelRewards.setHeight(h);

		int tox = (panelTasks.width - panelTasks.getContentWidth()) / 2;
		int rox = (panelRewards.width - panelRewards.getContentWidth()) / 2;
		int toy = (panelTasks.height - panelTasks.getContentHeight()) / 2;
		int roy = (panelRewards.height - panelRewards.getContentHeight()) / 2;

		for (Widget widget : panelTasks.getWidgets()) {
			widget.setX(widget.posX + tox);
			widget.setY(widget.posY + toy);
		}

		for (Widget widget : panelRewards.getWidgets()) {
			widget.setX(widget.posX + rox);
			widget.setY(widget.posY + roy);
		}

		panelText.setPosAndSize(3, 16 + h + 12, w - 6, 0);

		Component subtitle = quest.getSubtitle();

		if (TextUtils.isComponentEmpty(subtitle) && canEdit) {
			subtitle = Component.literal("[No Subtitle]");
		}

		if (!TextUtils.isComponentEmpty(subtitle)) {
			panelText.add(new QuestDescriptionTextField(panelText, quest, TranslationKey.QUEST_SUBTITLE, (_, _) -> editSubtitle())
					.addFlags(Theme.CENTERED)
					.setMinWidth(panelText.width).setMaxWidth(panelText.width)
					.setSpacing(9)
					.setText(Component.empty().withStyle(ChatFormatting.ITALIC,ChatFormatting.GRAY).append(subtitle)));
		}

		boolean showText = !quest.getHideTextUntilComplete().get(quest.getChapter().isHideTextUntilComplete())
				|| questScreen.file.selfTeamData.isValid() && questScreen.file.selfTeamData.isCompleted(quest);

		buildPageIndices();

		if (showText || canEdit) {
			if (!showText) {
				SimpleButton btn = new SimpleButton(panelText, List.of(Component.translatable("ftbquests.quest.text_hidden_outside_edit_mode")), ThemeProperties.HIDDEN_ICON.get().withTint(Color4I.rgb(0xA0A0A0)), (_, _) -> {});
				btn.setSize(12, 12);
				panelText.add(btn);
			}
			if (!pageIndices.isEmpty()) {
				addDescriptionText(subtitle);
			}
			if (!quest.getGuidePage().isEmpty()) {
				if (!TextUtils.isComponentEmpty(subtitle)) {
					panelText.add(new VerticalSpaceWidget(panelText, 7));
				}
				panelText.add(new OpenInGuideButton(panelText, quest));
			}
		}

		if (pageIndices.size() > 1 || canEdit) {
			addButtonBar(canEdit);
		}

		if (panelText.getWidgets().isEmpty()) {
			panelText.setHeight(0);
			setHeight(Math.min(Math.max(panelContent.getContentHeight(), h + 40), parent.height - 10));
		} else {
			panelContent.add(new ColorWidget(panelContent, borderColor, null).setPosAndSize(w2, 0, 1, 16 + h + 6));
			panelContent.add(new ColorWidget(panelContent, borderColor, null).setPosAndSize(1, 16 + h + 6, w - 2, 1));
			panelText.setHeight(panelText.align(new WidgetLayout.Vertical(0, 1, 2)));
			setHeight(Math.min(panelContent.getContentHeight() + titleField.height + 12, parent.height - 10));
		}

		if (ThemeProperties.FULL_SCREEN_QUEST.get(quest) == 1) {
			height = questScreen.height;
		}

		setPos((parent.width - width) / 2, (parent.height - height) / 2);
		panelContent.setHeight(height - 17);

		if (panelText.getWidgets().isEmpty()) {
			// vertical divider must fit within panelContent, or the panel becomes (slightly) scrollable
			panelContent.add(new ColorWidget(panelContent, borderColor, null).setPosAndSize(w2, 0, 1, panelContent.height));
		}

		add(dependencySidePanel);
		add(dependentSidePanel);

		QuestTheme.setFallbackQuestObject(prev);
	}

	private void addDescriptionText(Component subtitle) {
		if (quest == null) {
			return;
		}
		Pair<Integer,Integer> pageSpan = pageIndices.get(getCurrentPage());
		if (!TextUtils.isComponentEmpty(subtitle)) {
			panelText.add(new VerticalSpaceWidget(panelText, 7));
		}

		for (int i = pageSpan.getFirst(); i <= pageSpan.getSecond() && i < quest.getDescription().size(); i++) {
			final int line = i;
			var descLine = quest.getDescription().get(line);
			Widget widget = descLine.createWidget(panelText, quest, (context, clickedW) -> editDescLine(clickedW, line, context), false);
			if (widget != null) {
				if (widget instanceof BaseContentsWidget<?> e) {
					e.layout(panelText.width);
				}
				if (descLine.getIndent() > 0) {
					widget.setX(descLine.getIndent());
					widget.setWidth(panelText.getWidth() - descLine.getIndent());
				}
				panelText.add(widget);
			}
		}
	}

	private void addButtonBar(boolean canEdit) {
		// button bar has page navigation buttons for multi-page text, and the Add button in edit mode

		panelText.add(new VerticalSpaceWidget(panelText, 3));

		Panel buttonPanel = new BlankPanel(panelText);
		buttonPanel.setSize(panelText.width, 15);
		panelText.add(buttonPanel);

		int currentPage = getCurrentPage();

		Component page = Component.literal((currentPage + 1) + "/" + pageIndices.size()).withStyle(ChatFormatting.GRAY);
		int labelWidth = questScreen.getTheme().getStringWidth(page);

		if (currentPage > 0) {
			buttonPanel.add(makePrevPageButton(buttonPanel, currentPage, labelWidth));
		}
		if (pageIndices.size() > 1) {
			TextField pageLabel = new TextField(buttonPanel);
			pageLabel.setText(page);
			pageLabel.setPosAndSize(panelText.width - 24 - labelWidth, 3, 20, 14);
			buttonPanel.add(pageLabel);
		}
		if (currentPage < pageIndices.size() - 1) {
			buttonPanel.add(makeNextPageButton(buttonPanel, currentPage));
		}

		if (canEdit) {
			SimpleTextButton edit = new SimpleTextButton(buttonPanel, Component.translatable("ftbquests.gui.edit").append(" ▼"), ThemeProperties.EDIT_ICON.get()) {
				@Override
				public void onClicked(MouseButton mouseButton) {
					openEditButtonContextMenu();
				}
			};

			edit.setX((panelText.width - edit.width) / 2);
			edit.setHeight(14);
			buttonPanel.add(edit);
		}
	}

	private SimpleTextButton makeNextPageButton(Panel buttonPanel, int currentPage) {
		SimpleTextButton nextPage = new SimpleTextButton(buttonPanel, Component.empty(), ThemeProperties.RIGHT_ARROW.get()) {
			@Override
			public void onClicked(MouseButton mouseButton) {
				setCurrentPage(Math.min(pageIndices.size() + 1, currentPage + 1));
				refreshWidgets();
			}

			@Override
			public void addMouseOverText(TooltipList list) {
				list.add(Component.literal("[Page Down]").withStyle(ChatFormatting.DARK_GRAY));
				list.add(Component.literal("[Mousewheel Down]").withStyle(ChatFormatting.DARK_GRAY));
			}
		};
		nextPage.setPosAndSize(panelText.width - 21, nextPage.getPosY(), 16, 14);
		return nextPage;
	}

	private SimpleTextButton makePrevPageButton(Panel buttonPanel, int currentPage, int labelWidth) {
		SimpleTextButton prevPage = new SimpleTextButton(buttonPanel, Component.empty(), ThemeProperties.LEFT_ARROW.get()) {
			@Override
			public void onClicked(MouseButton mouseButton) {
				setCurrentPage(Math.max(0, currentPage - 1));
				refreshWidgets();
			}

			@Override
			public void addMouseOverText(TooltipList list) {
				list.add(Component.literal("[Page Up]").withStyle(ChatFormatting.DARK_GRAY));
				list.add(Component.literal("[Mousewheel Up]").withStyle(ChatFormatting.DARK_GRAY));
			}
		};
		prevPage.setPosAndSize(panelText.width - 43 - labelWidth, prevPage.getPosY(), 16, 14);
		return prevPage;
	}

	@Override
	public void alignWidgets() {
		if (dependencySidePanel != null) dependencySidePanel.alignWidgets();
		if (dependentSidePanel != null) dependentSidePanel.alignWidgets();
	}

	private void syncQuestToServer() {
		assert quest != null;
		Play2ServerNetworking.send(EditObjectMessage.forQuestObject(quest));
	}

	@Override
	public boolean keyReleased(Key key) {
		// released rather than pressed; if we used pressed, keypress would be picked up by the next screen

		if (quest == null) return false;

		if (questScreen.file.canEdit()) {
			if (key.matches(FTBQuestsKeyMappings.KEY_GUI_EDIT_TITLE)) {
				editTitle();
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_EDIT_SUBTITLE)) {
				editSubtitle();
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_EDIT_DESC)) {
				editDescription();
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_ADD_PAGE_BREAK)) {
				addPageBreak();
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_ADD_IMAGE)) {
				editDescLineInternal(ImageContentsWidget.createForEditing(panelText), -1);
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_ADD_ITEM)) {
				editDescLineInternal(ItemContentsWidget.createForEditing(panelText), -1);
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_EDIT_QUEST_PROPS)) {
				quest.onEditButtonClicked(questScreen);
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_LEFT)) {
				moveTasksAndRewards(false);
			} else if (key.matches(FTBQuestsKeyMappings.KEY_GUI_RIGHT)) {
				moveTasksAndRewards(true);
			}
		} else {
			switch (key.event().key()) {
				case GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_LEFT -> {
					setCurrentPage(Math.max(0, getCurrentPage() - 1));
					refreshWidgets();
				}
				case GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_RIGHT -> {
					setCurrentPage(Math.min(pageIndices.size() - 1, getCurrentPage() + 1));
					refreshWidgets();
				}
			}
		}

		// TODO: @since 21.11: We should handle correctly if the key release was handled by one of the above actions
		return false;
	}

	private void moveTasksAndRewards(boolean moveRight) {
		for (Panel panel : List.of(panelTasks, panelRewards)) {
			for (Widget w : panel.getWidgets()) {
				if (w instanceof TaskButton b && b.isMouseOver()) {
					Play2ServerNetworking.send(new ReorderItemMessage(b.task.getId(), QuestObjectType.TASK, moveRight));
					return;
				} else if (w instanceof RewardButton b && b.isMouseOver()) {
					Play2ServerNetworking.send(new ReorderItemMessage(b.reward.getId(), QuestObjectType.REWARD, moveRight));
					return;
				}
			}
		}
		// mouse not over a task or reward? just do a page forward/backward as normal
		int newPage = Mth.clamp(getCurrentPage() + (moveRight ? 1 : -1), 0, pageIndices.size() - 1);
		setCurrentPage(newPage);
		refreshWidgets();
	}

	private void editTitle() {
		assert quest != null;

		EditableString c = new EditableString();

		// pressing T while mousing over a task button allows editing the task title
		QuestObject qo = panelTasks.getWidgets().stream()
				.filter(w -> w instanceof TaskButton b && b.isMouseOver())
				.map(w -> (TaskButton) w)
				.findFirst()
				.<QuestObject>map(b -> b.task).orElse(quest);

		c.setValue(qo.getRawTitle());
		EditStringConfigOverlay<String> overlay = new EditStringConfigOverlay<>(getGui(), c, accepted -> {
			if (accepted) {
				qo.setRawTitle(c.getValue());
				Play2ServerNetworking.send(EditObjectMessage.forQuestObject(qo));
			}
		}, Component.translatable("ftbquests.title.tooltip")).atPosition(titleField.getX(), titleField.getY() - 14);
		overlay.setWidth(Math.max(150, overlay.getWidth()));
		getGui().pushModalPanel(overlay);
	}

	private void editSubtitle() {
		assert quest != null;

		EditableString c = new EditableString();
		c.setValue(quest.getRawSubtitle());
		EditStringConfigOverlay<String> overlay = new EditStringConfigOverlay<>(getGui(), c, accepted -> {
			if (accepted) {
				quest.setRawSubtitle(c.getValue());
				syncQuestToServer();
			}
		}, Component.translatable("ftbquests.chapter.subtitle"));
		overlay.setWidth(Mth.clamp(overlay.getWidth(), 150, getWindow().getGuiScaledWidth() - 20));
		overlay.setPos(panelText.getX() + (panelText.width - overlay.width) / 2, panelText.getY() - 14);
		getGui().pushModalPanel(overlay);
	}

	private void editDescription() {
		assert quest != null;

		EditableList<String, EditableString> lc = new EditableList<>(new EditableString());

		lc.setValue(new ArrayList<>(quest.getRawDescription()));
		new MultilineTextEditorScreen(Component.translatable("ftbquests.gui.edit_description"), panelText.getWidth(), lc, accepted -> {
			if (accepted) {
				quest.setRawDescription(lc.getValue());
				refreshWidgets();
			}
			openGui();
		}).openGui();
	}

	private void openEditButtonContextMenu() {
		assert quest != null;

		List<ContextMenuItem> contextMenu = new ArrayList<>();

		contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.title").append(hotkey("T")),
				Icons.NOTES,
				_ -> editTitle()));
		contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.quest.subtitle").append(hotkey("S")),
				Icons.NOTES,
				_ -> editSubtitle()));
		contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.quest.description").append(hotkey("D")),
				Icons.NOTES,
				_ -> editDescription()));

		contextMenu.add(ContextMenuItem.SEPARATOR);

		contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.page_break").append(hotkey("P")),
				PAGEBREAK_ICON,
				_ -> addPageBreak()));
		contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.image").append(hotkey("I")),
				Icons.ART,
				_ -> editDescLineInternal(ImageContentsWidget.createForEditing(panelText), -1)));
		contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.task.ftbquests.item").append(hotkey("Alt + I")),
				Icons.ART,
				_ -> editDescLineInternal(ItemContentsWidget.createForEditing(panelText), -1)));

		contextMenu.add(ContextMenuItem.SEPARATOR);

		contextMenu.add(new ContextMenuItem(Component.translatable("ftbquests.gui.edit_quest_props").append(hotkey("Q")),
				Icons.SETTINGS,
				_ -> quest.onEditButtonClicked(questScreen)));

		getGui().openContextMenu(contextMenu);
	}

	private static Component hotkey(String key) {
		return Component.literal(" [" + key + "]").withStyle(ChatFormatting.DARK_GRAY);
	}

	private void addPageBreak() {
		assert quest != null;

		quest.modifyTranslatableListValue(TranslationKey.QUEST_DESC, desc -> {
					String pb = PageBreakContentLine.INSTANCE.asBlockComponentJson(questScreen.file.holderLookup());
					appendToPage(desc, List.of(pb, "(new page placeholder text)"), getCurrentPage());
				}
		);

		setCurrentPage(Math.min(pageIndices.size() - 1, getCurrentPage() + 1));
		refreshWidgets();
	}

	private void editDescLineInternal(Widget clickedWidget, int line) {
		if (clickedWidget instanceof BaseContentsWidget<?> embedded) {
			EditableConfigGroup group = embedded.makeEditGroup(false, accepted -> {
				openGui();
				if (accepted && quest != null) {
					quest.modifyTranslatableListValue(TranslationKey.QUEST_DESC, mutableRawDesc -> {
						var provider = questScreen.file.holderLookup();
						String str = embedded.getContent().asBlockComponentJson(provider);
						if (line == -1) {
							appendToPage(mutableRawDesc, List.of(str), getCurrentPage());
						} else {
							mutableRawDesc.set(line, str);
						}
					});

					refreshWidgets();
				}
			});

			new EditConfigScreen(group).openGui();
		}
	}

	private void appendToPage(List<String> list, List<String> toAdd, int pageNumber) {
		if (pageIndices.isEmpty()) {
			list.addAll(toAdd);
			buildPageIndices();
		} else {
			int idx = pageIndices.get(pageNumber).getSecond() + 1;

			for (String line : toAdd) {
				list.add(idx, line);
				idx++;
			}
		}
	}

	public void editDescLine(Widget clickedWidget, int line, boolean context) {
		if (context) {
			List<ContextMenuItem> contextMenu = new ArrayList<>();
			contextMenu.add(new ContextMenuItem(Component.translatable("selectServer.edit"), ThemeProperties.EDIT_ICON.get(), _ -> editDescLineInternal(clickedWidget, line)));
			contextMenu.add(new ContextMenuItem(Component.translatable("selectServer.delete"), ThemeProperties.DELETE_ICON.get(), _ -> {
				quest.modifyTranslatableListValue(TranslationKey.QUEST_DESC, mutableDesc -> mutableDesc.remove(line));
//				syncQuestToServer();
				refreshWidgets();
			}));

			getGui().openContextMenu(contextMenu);
		} else {
			editDescLineInternal(clickedWidget, line);
		}
	}

	@Override
	public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		if (quest != null) {
			QuestObjectBase prev = QuestTheme.setFallbackQuestObject(quest);
			super.draw(graphics, theme, x, y, w, h);
			QuestTheme.setFallbackQuestObject(prev);
		}
	}

	@Override
	public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		IconHelper.renderIcon(ThemeProperties.QUEST_VIEW_BACKGROUND.get(), graphics, x, y, w, h);

		int iconSize = Math.min(16, titleField.height + 2);
		IconHelper.renderIcon(icon, graphics, x + 4, y + 4, iconSize, iconSize);
		IconHelper.renderIcon(ThemeProperties.QUEST_VIEW_BORDER.get(), graphics, x + 1, panelContent.getY(), w - 2, 1);
		if (FTBQuestsClient.getClientPlayerData().getMilliSecondsUntilRepeatable(quest) > 0L) {
			IconHelper.renderIcon(Icons.TIME, graphics,x + 6 + iconSize, y + 4, iconSize, iconSize);
		}
	}

	@Override
	public boolean mousePressed(MouseButton button) {
		return super.mousePressed(button) || isMouseOver();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double xDelta, double yDelta) {
		long now = System.currentTimeMillis();

		if (panelContent.mouseScrolled(mouseX, mouseY, xDelta, yDelta)) {
			lastScrollTime = now;
			return true;
		}

		if (now - lastScrollTime > 500L) {
			if (yDelta < 0 && getCurrentPage() < pageIndices.size() - 1) {
				setCurrentPage(getCurrentPage() + 1);
				refreshWidgets();
				lastScrollTime = now;
				return true;
			} else if (yDelta > 0 && getCurrentPage() > 0) {
				setCurrentPage(getCurrentPage() - 1);
				refreshWidgets();
				lastScrollTime = now;
				return true;
			}
		}

		return false;
	}

	private abstract class AbstractPanelButton extends SimpleTextButton {
		public AbstractPanelButton(Component txt, Icon icon) {
			super(ViewQuestPanel.this, txt, icon);
		}

		@Override
		public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
			drawIcon(graphics, theme, x + 1, y + 1, w - 2, h - 2);
		}
	}

	private class GotoLinkedQuestButton extends AbstractPanelButton {
		public GotoLinkedQuestButton() {
			super(Component.translatable("ftbquests.gui.goto_linked_quest", quest.getChapter().getMutableTitle().withStyle(ChatFormatting.YELLOW)), ThemeProperties.LINK_ICON.get());
		}

		@Override
		public void onClicked(MouseButton button) {
			double qx = quest.getX() + 0.5D;
			double qy = quest.getY() + 0.5D;
			questScreen.selectChapter(quest.getChapter());
			questScreen.questPanel.scrollTo(qx, qy);
		}
	}

	private class ViewQuestLinksButton extends AbstractPanelButton {
		private final List<QuestLink> links;

		public ViewQuestLinksButton(Collection<QuestLink> links) {
			super(Component.translatable("ftbquests.gui.view_quest_links"), ThemeProperties.LINK_ICON.get());
			this.links = List.copyOf(links);
		}

		@Override
		public void onClicked(MouseButton button) {
			List<ContextMenuItem> items = new ArrayList<>();
			for (QuestLink link : links) {
				link.getQuest().ifPresent(quest -> {
					Component title = quest.getTitle().copy().append(": ").append(link.getChapter().getTitle().copy().withStyle(ChatFormatting.YELLOW));
					items.add(new ContextMenuItem(title, quest.getIcon(), _ -> gotoLink(link)));
				});
			}
			if (!items.isEmpty()) {
				ViewQuestPanel.this.questScreen.openContextMenu(items);
			}
		}

		private void gotoLink(QuestLink link) {
			questScreen.closeQuest();
			questScreen.selectChapter(link.getChapter());
			questScreen.questPanel.scrollTo(link.getX() + 0.5D, link.getY() + 0.5D);
		}

		@Override
		public boolean isEnabled() {
			return !links.isEmpty();
		}

		@Override
		public boolean shouldDraw() {
			return !links.isEmpty();
		}
	}

	private class PinViewQuestButton extends AbstractPanelButton {
		private PinViewQuestButton() {
			super(Component.translatable(ClientQuestFile.isQuestPinned(quest.id) ? "ftbquests.gui.unpin" : "ftbquests.gui.pin"),
					ClientQuestFile.isQuestPinned(quest.id) ? ThemeProperties.PIN_ICON_ON.get() : ThemeProperties.PIN_ICON_OFF.get());
		}

		@Override
		public void onClicked(MouseButton button) {
			playClickSound();
			Play2ServerNetworking.send(new TogglePinnedMessage(quest.id));
		}
	}

	private class CloseViewQuestButton extends AbstractPanelButton {
		private CloseViewQuestButton() {
			super(Component.translatable("gui.close"), ThemeProperties.CLOSE_ICON.get(quest));
		}

		@Override
		public void onClicked(MouseButton button) {
			playClickSound();
			questScreen.closeQuest();
		}
	}

	public static class OpenInGuideButton extends SimpleTextButton {
		private final Quest quest;

		public OpenInGuideButton(Panel panel, Quest q) {
			super(panel, Component.translatable("ftbquests.gui.open_in_guide"), ItemIcon.ofItem(Items.BOOK));
			setHeight(13);
			setX((panel.width - width) / 2);
			quest = q;
		}

		@Override
		public void onClicked(MouseButton button) {
			handleClick("guide", quest.getGuidePage());
		}

		@Override
		public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		}
	}

	public static class DisabledButtonTextField extends TextField {
		public DisabledButtonTextField(Panel panel, Component text) {
			super(panel);
			addFlags(Theme.CENTERED | Theme.CENTERED_V);
			setText(text);
		}
	}

	private class DepSidePanelToggleButton extends SimpleButton {
		private static final Icon<?> LEFT = Icon.getIcon(FTBQuestsAPI.id("textures/gui/arrow_left.png"));
		private static final Icon<?> RIGHT = Icon.getIcon(FTBQuestsAPI.id("textures/gui/arrow_right.png"));
		private static final Icon<?> ALERT = Icon.getIcon(FTBQuestsAPI.id("textures/gui/alert.png"));

		private final boolean leftSide;
		private final int uncompletedDeps;

		public DepSidePanelToggleButton(boolean leftSide) {
			super(ViewQuestPanel.this, Component.empty(), Color4I.empty(), (_, _) -> {});

			this.leftSide = leftSide;

			setSize(13, 13);
			updateIcon();

			uncompletedDeps = getDepPanel().uncompletedQuestCount();
		}

		@Override
		public Component getTitle() {
			var d = getDepPanel();
			if (leftSide) {
				return Component.translatable(d.isEmpty() ? "ftbquests.gui.no_dependencies" : "ftbquests.gui.view_dependencies");
			} else {
				return Component.translatable(d.isEmpty() ? "ftbquests.gui.no_dependants" : "ftbquests.gui.view_dependants");
			}
		}

		private DepSidePanel getDepPanel() {
			return leftSide ? dependencySidePanel : dependentSidePanel;
		}

		@Override
		public void onClicked(MouseButton button) {
			DepSidePanel depPanel = getDepPanel();
			if (!depPanel.isEmpty()) {
				depPanel.toggle();
				updateIcon();
			}
		}

		private void updateIcon() {
			DepSidePanel depSidePanel = getDepPanel();
			Icon<?> icon = leftSide == depSidePanel.isOpen() ? RIGHT : LEFT;
			if (depSidePanel.isEmpty()) {
				icon = icon.withTint(Color4I.GRAY);
			}
			setIcon(icon);
		}

		@Override
		public void drawIcon(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
			super.drawIcon(graphics, theme, x, y, w, h);
			boolean requiresVisualShift = getDepPanel().isOpen();

			// Hacks to make the icon draw in the same place on the left and right. Ideally this should be fixed by
			// drawing the icon slightly shifted
			super.drawIcon(graphics, theme, x + (requiresVisualShift ? 4 * (!leftSide ? -1 : 1) : 0), y, w, h);

			if (leftSide && uncompletedDeps > 0) {
				IconHelper.renderIcon(ALERT, graphics, x + w - 6, y, 6, 6);
			}
		}

		@Override
		public void addMouseOverText(TooltipList list) {
			super.addMouseOverText(list);
			if (leftSide && uncompletedDeps > 0) {
				list.add(Component.translatable("ftbquests.dependencies.show.uncompleted", uncompletedDeps).withStyle(ChatFormatting.GOLD));
			}
		}
	}
}
