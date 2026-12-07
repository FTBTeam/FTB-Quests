package dev.ftb.mods.ftbquests.client;

import dev.architectury.hooks.item.ItemStackHooks;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.util.client.ClientUtils;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.client.gui.IRewardListenerScreen;
import dev.ftb.mods.ftbquests.client.gui.QuestObjectUpdateListener;
import dev.ftb.mods.ftbquests.client.gui.RewardKey;
import dev.ftb.mods.ftbquests.client.gui.RewardToast;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.events.ObjectCompletedEvent;
import dev.ftb.mods.ftbquests.events.ObjectStartedEvent;
import dev.ftb.mods.ftbquests.events.QuestProgressEventData;
import dev.ftb.mods.ftbquests.net.TeamDataUpdate;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.history.CreateOrDeleteRecord;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.ToastReward;
import dev.ftb.mods.ftbquests.quest.task.Task;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Date;
import java.util.List;
import java.util.UUID;

public class FTBQuestsNetClient {
	public static void syncTeamData(TeamData data) {
		ClientQuestFile.INSTANCE.addData(data, true);
		ClientQuestFile.INSTANCE.selfTeamData = data;
		PinnedQuestsTracker.INSTANCE.refresh();
	}

	public static void claimReward(UUID teamId, UUID player, long rewardId) {
		Reward reward = ClientQuestFile.INSTANCE.getReward(rewardId);

		if (reward == null) {
			return;
		}

		TeamData data = ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId);
		data.markRewardAsClaimed(player, reward, System.currentTimeMillis());

		if (data == ClientQuestFile.INSTANCE.selfTeamData) {
			QuestScreen treeGui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			if (treeGui != null) {
				treeGui.refreshViewQuestPanel();
				treeGui.otherButtonsTopPanel.refreshWidgets();
			}
		}
	}

	public static void createObjects(List<CreateOrDeleteRecord> creationRecords, UUID creator) {
		ClientQuestFile file = ClientQuestFile.INSTANCE;
		QuestObjectUpdateListener listener = ClientUtils.getCurrentGuiAs(QuestObjectUpdateListener.class);
		QuestObjectBase toOpen = null;

		for (CreateOrDeleteRecord c : creationRecords) {
			QuestObjectBase object = file.create(c.id(), c.questObjectType(), c.parent(), c.extra());
			object.readData(c.nbt(), FTBQuestsClient.holderLookup());
			file.getTranslationManager().processInitialTranslation(c.extra(), object);
			object.onCreated();
			object.editedFromGUI();
			FTBQuests.getRecipeModHelper().refreshRecipes(object);
			if (listener != null) {
				listener.onQuestObjectUpdate(object);
			}
			toOpen = object;
		}
		file.clearCachedData();
		PinnedQuestsTracker.INSTANCE.refreshImmediately();

		LocalPlayer player = Minecraft.getInstance().player;
		if (toOpen instanceof final QuestObject qo && player != null && creator.equals(player.getUUID())) {
			file.getQuestScreen().ifPresent(questScreen -> questScreen.open(qo, true));
		}
	}

	public static void createOtherTeamData(TeamDataUpdate dataUpdate) {
		if (ClientQuestFile.INSTANCE != null) {
			TeamData data = new TeamData(dataUpdate.uuid(), ClientQuestFile.INSTANCE, dataUpdate.name());
			ClientQuestFile.INSTANCE.addData(data, true);
		}
	}

	public static void teamDataChanged(TeamDataUpdate oldDataUpdate, TeamDataUpdate newDataUpdate) {
		if (ClientQuestFile.INSTANCE != null) {
			TeamData data = new TeamData(newDataUpdate.uuid(), ClientQuestFile.INSTANCE, newDataUpdate.name());
			ClientQuestFile.INSTANCE.addData(data, false);
		}
	}

	public static void deleteObject(List<Long> ids) {
		for (long id : ids) {
			QuestObjectBase object = ClientQuestFile.INSTANCE.getBase(id);
			if (object != null) {
				object.deleteSelf();
				object.editedFromGUI();
				FTBQuests.getRecipeModHelper().refreshRecipes(object);
				ClientQuestFile.INSTANCE.getTranslationManager().removeAllTranslations(object);
			}
		}
		ClientQuestFile.INSTANCE.clearCachedData();
		// note: Quest#editedFromGUI doesn't go via ClientQuestFile#refreshGui, so refresh explicitly
		PinnedQuestsTracker.INSTANCE.refreshImmediately();
	}

	public static void notifyPlayerOfCompletion(long id) {
		if (FTBQuestsClientConfig.COMPLETION_STYLE.get().notifyCompletion(id)) {
			QuestScreen questScreen = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			if (questScreen != null) {
				questScreen.refreshQuestPanel();
				questScreen.refreshChapterPanel();
				questScreen.refreshViewQuestPanel();
			}
		}
	}

	public static void displayItemRewardToast(ItemStack stack, int count, boolean disableBlur) {
		ItemStack stack1 = ItemStackHooks.copyWithCount(stack, 1);
		Icon icon = ItemIcon.getItemIcon(stack1);

		if (!IRewardListenerScreen.add(new RewardKey(stack.getHoverName().getString(), icon, stack1, disableBlur), count)) {
			MutableComponent comp = count > 1 ?
					Component.literal(count + "x ").append(stack.getHoverName()) :
					stack.getHoverName().copy();
			FTBQuestsClientConfig.REWARD_STYLE.get().notifyReward(comp.withStyle(stack.getRarity().color()), icon);
		}
	}

	public static void displayRewardToast(long id, Component text, Icon icon, boolean disableBlur) {
		Icon actualIcon = icon.isEmpty() ? ClientQuestFile.INSTANCE.getBase(id).getIcon() : icon;

		if (!IRewardListenerScreen.add(new RewardKey(text.getString(), actualIcon, disableBlur), 1)) {
			FTBQuestsClientConfig.REWARD_STYLE.get().notifyReward(text, actualIcon);
		}
	}

	public static void editObject(long id, CompoundTag nbt) {
		QuestObjectBase object = ClientQuestFile.INSTANCE.getBase(id);

		if (object != null) {
			object.readData(nbt, FTBQuestsClient.holderLookup());
			object.getQuestFile().clearCachedData();
			object.editedFromGUI();
			FTBQuests.getRecipeModHelper().refreshRecipes(object);
			PinnedQuestsTracker.INSTANCE.refreshImmediately();
		}
	}

	public static void moveChapter(long id, boolean movingUp) {
		Chapter chapter = ClientQuestFile.INSTANCE.getChapter(id);

		if (chapter != null && chapter.getGroup().moveChapterWithinGroup(chapter, movingUp)) {
			ClientQuestFile.INSTANCE.clearCachedData();
			QuestScreen gui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			if (gui != null) {
				gui.refreshChapterPanel();
			}
		}
	}

	public static void moveMovableObject(long id, long chapter, double x, double y) {
		ClientQuestFile cqf = ClientQuestFile.INSTANCE;
		if (cqf.getBase(id) instanceof Movable movable && cqf.get(chapter) instanceof Chapter newChapter) {
			movable.setPosition(x, y);
			movable.setChapter(newChapter);

			QuestScreen gui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			if (gui != null) {
				gui.questPanel.withPreservedPos(Panel::refreshWidgets);
			}
		}
	}

	public static void syncEditingMode(UUID teamId, boolean editingMode) {
		if (ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId).setPlayerEditMode(Minecraft.getInstance().player, editingMode)) {
			setEditorPermission(editingMode);
			ClientQuestFile.INSTANCE.clearCachedData();
			ClientQuestFile.INSTANCE.refreshGui();
		}
	}

	public static void togglePinned(long id, boolean pinned) {
		TeamData data = FTBQuestsClient.getClientPlayerData();
		data.setQuestPinned(Minecraft.getInstance().player, id, pinned);

		ClientQuestFile.INSTANCE.getQuestScreen().ifPresent(questScreen -> {
			questScreen.otherButtonsTopPanel.refreshWidgets();
			questScreen.refreshViewQuestPanel();
		});
	}

	public static void updateTeamData(UUID teamId, String name) {
		TeamData data = ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId);
		data.setName(name);
	}

	public static void updateTaskProgress(UUID teamId, long task, long progress) {
		Task t = ClientQuestFile.INSTANCE.getTask(task);

		if (t != null) {
			TeamData data = ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId);
			ClientQuestFile.INSTANCE.clearCachedProgress();
			data.setProgress(t, progress);
		}
	}

	public static void changeChapterGroup(long id, long newGroupId) {
		ClientQuestFile cqf = ClientQuestFile.INSTANCE;

		if (cqf.getChapter(id) instanceof Chapter chapter && cqf.getChapterGroup(newGroupId) instanceof ChapterGroup newGroup) {
			chapter.getGroup().removeChapter(chapter);
			newGroup.addChapter(chapter);
			QuestScreen gui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			chapter.clearCachedData();
			if (gui != null) {
				gui.refreshChapterPanel();
			}
		}
	}

	public static void moveChapterGroup(long id, boolean movingUp) {
		ClientQuestFile.INSTANCE.moveChapterGroup(id, movingUp);
	}

	public static void objectStarted(UUID teamId, long id, @Nullable Date time) {
		TeamData teamData = ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId);
		teamData.setStarted(id, time);

		refreshQuestScreenIfOpen();

		fireStartedEvent(teamData, id, time);
	}

	public static void objectCompleted(UUID teamId, long id, @Nullable Date time) {
		TeamData teamData = ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId);
		teamData.setCompleted(id, time);

		refreshQuestScreenIfOpen();

		FTBQuests.getRecipeModHelper().refreshRecipes(ClientQuestFile.INSTANCE.get(id));

		fireCompletedEvent(teamData, id, time);
	}

	private static void fireStartedEvent(TeamData teamData, long id, @Nullable Date time) {
		switch (ClientQuestFile.INSTANCE.get(id)) {
			case Quest q -> {
				QuestProgressEventData<Quest> eventData = QuestProgressEventData.forClient(time, teamData, q);
				ObjectStartedEvent.QUEST.invoker().act(new ObjectStartedEvent.QuestEvent(eventData));
			}
			case Chapter c -> {
				QuestProgressEventData<Chapter> eventData = QuestProgressEventData.forClient(time, teamData, c);
				ObjectStartedEvent.CHAPTER.invoker().act(new ObjectStartedEvent.ChapterEvent(eventData));
			}
			case Task t -> {
				QuestProgressEventData<Task> eventData = QuestProgressEventData.forClient(time, teamData, t);
				ObjectStartedEvent.TASK.invoker().act(new ObjectStartedEvent.TaskEvent(eventData));
			}
			case BaseQuestFile f -> {
				QuestProgressEventData<BaseQuestFile> eventData = QuestProgressEventData.forClient(time, teamData, f);
				ObjectStartedEvent.FILE.invoker().act(new ObjectStartedEvent.FileEvent(eventData));
			}
			case null, default -> {}
		}
	}

	private static void fireCompletedEvent(TeamData teamData, long id, @Nullable Date time) {
		switch (ClientQuestFile.INSTANCE.get(id)) {
			case Quest q -> {
				QuestProgressEventData<Quest> eventData = QuestProgressEventData.forClient(time, teamData, q);
				ObjectCompletedEvent.QUEST.invoker().act(new ObjectCompletedEvent.QuestEvent(eventData));
			}
			case Chapter c -> {
				QuestProgressEventData<Chapter> eventData = QuestProgressEventData.forClient(time, teamData, c);
				ObjectCompletedEvent.CHAPTER.invoker().act(new ObjectCompletedEvent.ChapterEvent(eventData));
			}
			case Task t -> {
				QuestProgressEventData<Task> eventData = QuestProgressEventData.forClient(time, teamData, t);
				ObjectCompletedEvent.TASK.invoker().act(new ObjectCompletedEvent.TaskEvent(eventData));
			}
			case BaseQuestFile f -> {
				QuestProgressEventData<BaseQuestFile> eventData = QuestProgressEventData.forClient(time, teamData, f);
				ObjectCompletedEvent.FILE.invoker().act(new ObjectCompletedEvent.FileEvent(eventData));
			}
			case null, default -> {}
		}
	}

	public static void syncLock(UUID id, boolean lock) {
		if (ClientQuestFile.INSTANCE.getOrCreateTeamData(id).setLocked(lock)) {
			ClientQuestFile.INSTANCE.refreshGui();
		}
	}

	public static void resetReward(UUID teamId, UUID player, long rewardId) {
		Reward reward = ClientQuestFile.INSTANCE.getReward(rewardId);
		if (reward != null) {
			TeamData teamData = ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId);

			if (teamData.resetReward(player, reward)) {
				refreshQuestScreenIfOpen();
			}
		}
	}

	private static void refreshQuestScreenIfOpen() {
		QuestScreen gui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
		if (gui != null) {
			gui.refreshChapterPanel();
			gui.refreshViewQuestPanel();
		}
	}

	public static void syncRewardBlocking(UUID teamId, boolean rewardsBlocked) {
		if (ClientQuestFile.INSTANCE.getOrCreateTeamData(teamId).setRewardsBlocked(rewardsBlocked)) {
			ClientQuestFile.INSTANCE.refreshGui();
		}
	}

	public static void setEditorPermission(boolean hasPermission) {
		if (ClientQuestFile.exists()) {
			ClientQuestFile.INSTANCE.setEditorPermission(hasPermission);
		}
	}

	public static void displayCustomToast(ToastReward t) {
		Minecraft.getInstance().getToasts().addToast(new RewardToast(t.getTitle(), Component.translatable(t.getDescription()), t.getIcon()));
	}
}
