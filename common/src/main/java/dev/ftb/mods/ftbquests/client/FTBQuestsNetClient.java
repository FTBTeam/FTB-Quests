package dev.ftb.mods.ftbquests.client;

import de.marhali.json5.Json5Object;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.util.ClientUtils;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.platform.event.NativeEventPosting;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.api.event.progress.*;
import dev.ftb.mods.ftbquests.client.gui.IRewardListenerScreen;
import dev.ftb.mods.ftbquests.client.gui.QuestObjectUpdateListener;
import dev.ftb.mods.ftbquests.client.gui.RewardKey;
import dev.ftb.mods.ftbquests.client.gui.RewardToast;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.net.TeamDataChangedMessage;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.history.CreateOrDeleteRecord;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.reward.ToastReward;
import dev.ftb.mods.ftbquests.quest.task.Task;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Date;
import java.util.List;
import java.util.UUID;

public class FTBQuestsNetClient {
	public static void syncTeamData(TeamData data) {
		ClientQuestFile.getInstance().addData(data, true);
		ClientQuestFile.getInstance().selfTeamData = data;
		PinnedQuestsTracker.INSTANCE.refresh();
	}

	public static void claimReward(UUID teamId, UUID player, long rewardId) {
		Reward reward = ClientQuestFile.getInstance().getReward(rewardId);

		if (reward == null) {
			return;
		}

		TeamData data = ClientQuestFile.getInstance().getOrCreateTeamData(teamId);
		data.markRewardAsClaimed(player, reward, System.currentTimeMillis());

		if (data == ClientQuestFile.getInstance().selfTeamData) {
			QuestScreen treeGui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			if (treeGui != null) {
				treeGui.refreshViewQuestPanel();
				treeGui.otherButtonsTopPanel.refreshWidgets();
			}
		}
	}

	public static void createObjects(List<CreateOrDeleteRecord> creationRecords, UUID creator) {
		ClientQuestFile file = ClientQuestFile.getInstance();
		QuestObjectUpdateListener listener = ClientUtils.getCurrentGuiAs(QuestObjectUpdateListener.class);
		QuestObjectBase toOpen = null;

		for (CreateOrDeleteRecord c : creationRecords) {
			QuestObjectBase object = file.create(c.id(), c.questObjectType(), c.parent(), c.metadata());
			object.readData(c.data(), FTBQuestsClient.holderLookup());
			file.getTranslationManager().processInitialTranslation(c.metadata(), object);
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

	public static void createOtherTeamData(TeamDataChangedMessage.TeamDataUpdate dataUpdate) {
		if (ClientQuestFile.exists()) {
			TeamData data = new TeamData(dataUpdate.uuid(), false, dataUpdate.name());
			ClientQuestFile.getInstance().addData(data, true);
		}
	}

	public static void teamDataChanged(TeamDataChangedMessage.TeamDataUpdate dataUpdate) {
		if (ClientQuestFile.exists()) {
			TeamData data = new TeamData(dataUpdate.uuid(), false, dataUpdate.name());
			ClientQuestFile.getInstance().addData(data, false);
		}
	}

	public static void deleteObjects(List<Long> ids) {
		for (long id : ids) {
			QuestObjectBase object = ClientQuestFile.getInstance().getBase(id);
			if (object != null) {
				object.deleteSelf();
				object.editedFromGUI();
				FTBQuests.getRecipeModHelper().refreshRecipes(object);
				ClientQuestFile.getInstance().getTranslationManager().removeAllTranslations(object);
			}
		}
		// cached quest/task lists must not retain deleted objects
		ClientQuestFile.getInstance().clearCachedData();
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
		ItemStack stack1 = stack.copyWithCount(1);
		Icon<?> icon = ItemIcon.ofItemStack(stack1);

		if (!IRewardListenerScreen.add(new RewardKey(stack.getHoverName().getString(), icon, stack1, disableBlur), count)) {
			MutableComponent comp = count > 1 ?
					Component.literal(count + "x ").append(stack.getHoverName()) :
					stack.getHoverName().copy();
			FTBQuestsClientConfig.REWARD_STYLE.get().notifyReward(comp.withStyle(stack.getRarity().color()), icon);
		}
	}

	public static void displayRewardToast(long id, Component text, Icon<?> icon, boolean disableBlur) {
		Icon<?> actualIcon = icon.isEmpty() ? getFallbackIcon(id) : icon;

		if (!IRewardListenerScreen.add(new RewardKey(text.getString(), actualIcon, disableBlur), 1)) {
			FTBQuestsClientConfig.REWARD_STYLE.get().notifyReward(text, actualIcon);
		}
	}

	private static Icon<?> getFallbackIcon(long id) {
		return ClientQuestFile.getInstance().getBase(id) instanceof QuestObjectBase qo ? qo.getIcon() : Icon.empty();
	}

	public static void editObject(long id, Json5Object data) {
		QuestObjectBase object = ClientQuestFile.getInstance().getBase(id);

		if (object != null) {
			object.readData(data, FTBQuestsClient.holderLookup());
			object.editedFromGUI();
			object.clearCachedData();
			FTBQuests.getRecipeModHelper().refreshRecipes(object);
			PinnedQuestsTracker.INSTANCE.refreshImmediately();
		}
	}

	public static void moveChapter(long id, boolean movingUp) {
		Chapter chapter = ClientQuestFile.getInstance().getChapter(id);

		if (chapter != null && chapter.getGroup().moveChapterWithinGroup(chapter, movingUp)) {
			ClientQuestFile.getInstance().clearCachedData();
			QuestScreen gui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			if (gui != null) {
				gui.refreshChapterPanel();
			}
		}
	}

	public static void moveMovableObject(long id, long chapter, double x, double y) {
		ClientQuestFile cqf = ClientQuestFile.getInstance();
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
		if (ClientQuestFile.getInstance().getOrCreateTeamData(teamId).setPlayerEditMode(ClientUtils.getClientPlayer(), editingMode)) {
			setEditorPermission(editingMode);
			ClientQuestFile.getInstance().clearCachedData();
			ClientQuestFile.getInstance().refreshGui();
		}
	}

	public static void togglePinned(long id, boolean pinned) {
		TeamData data = FTBQuestsClient.getClientPlayerData();
		data.setQuestPinned(ClientUtils.getClientPlayer(), id, pinned);

		ClientQuestFile.getInstance().getQuestScreen().ifPresent(questScreen -> {
			questScreen.otherButtonsTopPanel.refreshWidgets();
			questScreen.refreshViewQuestPanel();
		});
	}

	public static void updateTeamData(UUID teamId, String name) {
		TeamData data = ClientQuestFile.getInstance().getOrCreateTeamData(teamId);
		data.setName(name);
	}

	public static void updateTaskProgress(UUID teamId, long task, long progress) {
		Task t = ClientQuestFile.getInstance().getTask(task);

		if (t != null) {
			TeamData data = ClientQuestFile.getInstance().getOrCreateTeamData(teamId);
			ClientQuestFile.getInstance().clearCachedProgress();
			data.setProgress(t, progress);
		}
	}

	public static void changeChapterGroup(long id, long newGroupId) {
		ClientQuestFile cqf = ClientQuestFile.getInstance();

		if (cqf.getChapter(id) instanceof Chapter chapter && cqf.getChapterGroup(newGroupId) instanceof ChapterGroup newGroup) {
			chapter.getGroup().removeChapter(chapter);
			newGroup.addChapter(chapter);
			chapter.clearCachedData();
			if (ClientUtils.getCurrentGuiAs(QuestScreen.class) instanceof QuestScreen gui) {
				gui.refreshChapterPanel();
			}
		}


		Chapter chapter = ClientQuestFile.getInstance().getChapter(id);

		if (chapter != null) {
			ChapterGroup newGroup = ClientQuestFile.getInstance().getChapterGroup(newGroupId);

			if (chapter.getGroup() != newGroup) {
				chapter.getGroup().removeChapter(chapter);
				newGroup.addChapter(chapter);
				chapter.file.clearCachedData();
				chapter.editedFromGUI();
			}
		}
	}

	public static void moveChapterGroup(long id, boolean movingUp) {
		ClientQuestFile.getInstance().moveChapterGroup(id, movingUp);
	}

	public static void objectStarted(UUID teamId, long id, @Nullable Date time) {
		TeamData teamData = ClientQuestFile.getInstance().getOrCreateTeamData(teamId);
		teamData.setStarted(id, time);

		refreshQuestScreenIfOpen();

		fireProgressEvent(teamData, id, time, ProgressType.STARTED);
	}

	public static void objectCompleted(UUID teamId, long id, @Nullable Date time) {
		TeamData teamData = ClientQuestFile.getInstance().getOrCreateTeamData(teamId);
		teamData.setCompleted(id, time);

		refreshQuestScreenIfOpen();

		QuestObject qo = ClientQuestFile.getInstance().get(id);
		if (qo != null) {
			FTBQuests.getRecipeModHelper().refreshRecipes(qo);
		}

		fireProgressEvent(teamData, id, time, ProgressType.COMPLETED);
	}

	private static void fireProgressEvent(TeamData teamData, long id, @Nullable Date time, ProgressType progressType) {
		switch (ClientQuestFile.getInstance().get(id)) {
			case Quest q -> {
				ProgressEventData<Quest> eventData = ProgressEventData.forClient(time, teamData, q);
				NativeEventPosting.get().postEvent(new QuestProgressEvent.Data(progressType, eventData));
			}
			case Chapter c -> {
				ProgressEventData<Chapter> eventData = ProgressEventData.forClient(time, teamData, c);
				NativeEventPosting.get().postEvent(new ChapterProgressEvent.Data(progressType, eventData));
			}
			case Task t -> {
				ProgressEventData<Task> eventData = ProgressEventData.forClient(time, teamData, t);
				NativeEventPosting.get().postEvent(new TaskProgressEvent.Data(progressType, eventData));
			}
			case BaseQuestFile f -> {
				ProgressEventData<BaseQuestFile> eventData = ProgressEventData.forClient(time, teamData, f);
				NativeEventPosting.get().postEvent(new FileProgressEvent.Data(progressType, eventData));
			}
			case null, default -> {}
		}
	}

	public static void syncLock(UUID id, boolean lock) {
		if (ClientQuestFile.getInstance().getOrCreateTeamData(id).setLocked(lock)) {
			ClientQuestFile.getInstance().refreshGui();
		}
	}

	public static void resetReward(UUID teamId, UUID player, long rewardId) {
		Reward reward = ClientQuestFile.getInstance().getReward(rewardId);
        if (reward != null) {
            TeamData teamData = ClientQuestFile.getInstance().getOrCreateTeamData(teamId);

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
		if (ClientQuestFile.getInstance().getOrCreateTeamData(teamId).setRewardsBlocked(rewardsBlocked)) {
			ClientQuestFile.getInstance().refreshGui();
		}
	}

	public static void setEditorPermission(boolean hasPermission) {
		if (ClientQuestFile.exists()) {
			ClientQuestFile.getInstance().setEditorPermission(hasPermission);
		}
	}

	public static void displayCustomToast(ToastReward t) {
		Minecraft.getInstance().getToastManager().addToast(new RewardToast(t.getTitle(), Component.translatable(t.getDescription()), t.getIcon()));
	}
}
