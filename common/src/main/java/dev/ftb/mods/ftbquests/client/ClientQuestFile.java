package dev.ftb.mods.ftbquests.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.networking.NetworkManager;
import dev.architectury.utils.Env;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.util.Lazy;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftblibrary.util.client.ClientUtils;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.client.gui.CustomToast;
import dev.ftb.mods.ftbquests.client.gui.EmergencyItemsScreen;
import dev.ftb.mods.ftbquests.client.gui.QuestFileChangelog;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.net.DeleteObjectMessage;
import dev.ftb.mods.ftbquests.quest.*;
import dev.ftb.mods.ftbquests.quest.task.StructureTask;
import dev.ftb.mods.ftbquests.quest.theme.QuestTheme;
import dev.ftb.mods.ftbquests.quest.translation.TranslationKey;
import dev.ftb.mods.ftbquests.util.TextUtils;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.client.KnownClientPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public class ClientQuestFile extends BaseQuestFile {
	private static final List<String> MISSING_DATA_ERR = List.of(
			"Unable to open Quest GUI: no quest book data received from server!",
			"- Check that FTB Quests and FTB Teams are installed on the server",
			"  and that no server-side errors were logged when you connected."
	);

	public static ClientQuestFile INSTANCE;

	public TeamData selfTeamData;  // TeamData for the player on this client

	private QuestScreen questScreen;
	private QuestScreen.PersistedData persistedData;
	private boolean editorPermission;

	private final QuestFileChangelog changelog = new QuestFileChangelog();

	private final Lazy<Collection<String>> knownRecipeIds = Lazy.of(this::computeRecipeIds);

	public static boolean exists() {
		return INSTANCE != null && INSTANCE.isValid();
	}

	public static void syncFromServer(BaseQuestFile newInstance) {
		if (!(newInstance instanceof ClientQuestFile clientInstance)) {
			throw new IllegalArgumentException("need a client quest file instance!");
		}

		if (INSTANCE != null) {
			// clean up the previous instance
			INSTANCE.deleteSelf();
		}

		INSTANCE = clientInstance;
		INSTANCE.onReplaced();
	}

    public static ClientQuestFile getInstance() {
        return INSTANCE;
    }

	private void onReplaced() {
		selfTeamData = new TeamData(Util.NIL_UUID, INSTANCE, "Loading...");
		selfTeamData.setLocked(true);

		refreshGui();
		FTBQuests.getRecipeModHelper().refreshRecipes(INSTANCE);
		EmergencyItemsScreen.initCooldown();
	}

	public QuestFileChangelog getChangelog() {
		return changelog;
	}

	@Override
	public boolean canEdit() {
		return Minecraft.getInstance().player != null && hasEditorPermission() && selfTeamData.isPlayerInEditMode(Minecraft.getInstance().player);
	}

	@Override
	public void refreshGui() {
		clearCachedData();
		// quest objects were edited or deleted; make sure the pinned quests tracker doesn't show stale data
		PinnedQuestsTracker.INSTANCE.refreshImmediately();

		if (questScreen != null) {
			persistedData = questScreen.getPersistedScreenData();
			if (ClientUtils.getCurrentGuiAs(QuestScreen.class) != null) {
				double mx = Minecraft.getInstance().mouseHandler.xpos();
				double my = Minecraft.getInstance().mouseHandler.ypos();
				Minecraft.getInstance().setScreen(null);  // ensures prevScreen is null, so we can close correctly
				questScreen = new QuestScreen(this, persistedData);
				questScreen.openGui();
				InputConstants.grabOrReleaseMouse(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_CURSOR_NORMAL, mx, my);
			}
		}
	}

	public Optional<QuestScreen> getQuestScreen() {
		return Optional.ofNullable(questScreen);
	}

	public static QuestScreen openGui() {
		if (INSTANCE != null) {
			return INSTANCE.openQuestGui();
		} else {
			Player player = Minecraft.getInstance().player;
			if (player != null) {
				MISSING_DATA_ERR.forEach(s -> player.displayClientMessage(Component.literal(s).withStyle(ChatFormatting.RED), false));
			}
			return null;
		}
	}

	public static QuestScreen openGui(Quest quest, boolean focused) {
		QuestScreen screen = openGui();
		if (screen != null) screen.open(quest, focused);
		return screen;
	}

	private QuestScreen openQuestGui() {
		if (exists()) {
			if (isDisableGui() && !canEdit()) {
				Minecraft.getInstance().getToasts().addToast(new CustomToast(Component.translatable("item.ftbquests.book.disabled"), Icons.BARRIER, Component.empty()));
			} else if (selfTeamData.isLocked()) {
				Component msg = lockMessage.isEmpty() ?
						Component.literal("Quests locked!") :
						TextUtils.parseRawTextAsComponent(lockMessage, holderLookup());
				Minecraft.getInstance().getToasts().addToast(new CustomToast(msg, Icons.BARRIER, Component.empty()));
			} else {
				if (canEdit()) {
					StructureTask.maybeRequestStructureSync();
				}
				questScreen = new QuestScreen(this, persistedData);
				questScreen.openGui();
				questScreen.refreshWidgets();
				return questScreen;
			}
		}
		return null;
	}

	@Override
	public Env getSide() {
		return Env.CLIENT;
	}

	@Override
	public HolderLookup.Provider holderLookup() {
		return FTBQuestsClient.holderLookup();
	}

	@Override
	public boolean deleteObjects(List<Long> ids) {
		// Don't actually delete the object(s) yet, but just send a deletion request to the server
		// See FTBQuestNetClient#deleteObject for actual client-side deletion, done on receipt of
		//   the server deletion response
		if (!ids.isEmpty()) {
			NetworkManager.sendToServer(new DeleteObjectMessage(ids));
			return true;
		}

		return false;
	}

	@Override
	public void clearCachedData() {
		super.clearCachedData();

		QuestTheme.getInstance().clearCache();
		knownRecipeIds.invalidate();
	}

	@Override
	public TeamData getOrCreateTeamData(Entity player) {
		KnownClientPlayer kcp = FTBTeamsAPI.api().getClientManager().getKnownPlayer(player.getUUID())
				.orElseThrow(() -> new RuntimeException("Unknown client player " + player.getUUID()));
		return kcp.id().equals(Minecraft.getInstance().player.getUUID()) ? selfTeamData : getOrCreateTeamData(kcp.teamId());
	}

	public void setPersistedScreenInfo(QuestScreen.PersistedData persistedData) {
		this.persistedData = persistedData;
	}

	public static boolean canClientPlayerEdit() {
		return exists() && INSTANCE.selfTeamData.isPlayerInEditMode(FTBQuestsClient.getClientPlayer());
	}

	public static boolean isQuestPinned(long id) {
		return exists() && INSTANCE.selfTeamData.isQuestPinned(FTBQuestsClient.getClientPlayer(), id);
	}

	@Override
	public boolean isPlayerOnTeam(Player player, TeamData teamData) {
		return FTBTeamsAPI.api().getClientManager().getKnownPlayer(player.getUUID())
				.map(kcp -> kcp.teamId().equals(teamData.getTeamId()))
				.orElse(false);
	}

	@Override
	public boolean moveChapterGroup(long id, boolean movingUp) {
		if (super.moveChapterGroup(id, movingUp)) {
			QuestScreen gui = ClientUtils.getCurrentGuiAs(QuestScreen.class);
			if (gui != null) {
				gui.refreshChapterPanel();
			}
			return true;
		}
		return false;
	}

	@Override
	public String getLocale() {
		String locale = FTBQuestsClientConfig.EDITING_LOCALE.get();
		return locale.isEmpty() ? Minecraft.getInstance().options.languageCode : locale;
	}

	@Override
	public String getFallbackLocale() {
		String fallback = FTBQuestsClientConfig.FALLBACK_LOCALE.get();
		return fallback.isEmpty() ? super.getFallbackLocale() : fallback;
	}

	public void setEditorPermission(boolean hasPermission) {
		editorPermission = hasPermission;
	}

	public boolean hasEditorPermission() {
		return editorPermission;
	}

	public static void openBookToQuestObject(long id) {
		if (exists()) {
			ClientQuestFile file = ClientQuestFile.INSTANCE;
			if (file.questScreen == null) {
				ClientQuestFile.INSTANCE.openQuestGui();
			}
			if (file.questScreen != null) {
				if (id != 0L) {
					QuestObject qo = file.get(id);
					if (qo != null) {
						file.questScreen.open(qo, true);
					}
				} else {
					file.questScreen.openGui();
				}
			}
		}
	}

	public static void addTranslationWarning(TooltipList list, TranslationKey key) {
		list.add(Component.translatable("ftbquests.message.missing_xlate_1",
						Component.translatable(key.getTranslationKey()),
						ClientQuestFile.INSTANCE.getLocale())
				.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
		);
		list.add(Component.translatable("ftbquests.message.missing_xlate_2", INSTANCE.getFallbackLocale())
				.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	public boolean isChapterSelected(Chapter chapter) {
		return getQuestScreen().map(screen -> screen.isChapterSelected(chapter)).orElse(false);
	}

	public Collection<String> getKnownRecipeIds() {
		return knownRecipeIds.get();
	}

	public void clearRecipeIdCache() {
		knownRecipeIds.invalidate();
	}

	private Collection<String> computeRecipeIds() {
		return FTBQuestsClient.getClientLevel().getRecipeManager().getRecipeIds().map(ResourceLocation::toString).sorted().toList();
	}
}
