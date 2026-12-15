package dev.ftb.mods.ftbquests.client.gui.quests;

import dev.ftb.mods.ftblibrary.client.gui.GuiHelper;
import dev.ftb.mods.ftblibrary.client.gui.WidgetType;
import dev.ftb.mods.ftblibrary.client.gui.input.Key;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.widget.Button;
import dev.ftb.mods.ftblibrary.client.gui.widget.ContextMenuItem;
import dev.ftb.mods.ftblibrary.client.gui.widget.Panel;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.client.util.ClientUtils;
import dev.ftb.mods.ftblibrary.client.util.PositionedIngredient;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.platform.network.Play2ServerNetworking;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.FTBQuests;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.ContextMenuBuilder;
import dev.ftb.mods.ftbquests.net.ReorderItemMessage;
import dev.ftb.mods.ftbquests.quest.QuestObjectType;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.theme.property.ThemeProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class RewardButton extends Button {
	private final QuestScreen questScreen;
	final Reward reward;

	public RewardButton(Panel panel, Reward reward, QuestScreen questScreen) {
		super(panel, reward.getTitle(), reward.getIcon());
		this.questScreen = questScreen;
		this.reward = reward;
		setSize(18, 18);
	}

	@Override
	public Component getTitle() {
		if (reward.isTeamReward()) {
			return super.getTitle().copy().withStyle(ChatFormatting.BLUE);
		}

		return super.getTitle();
	}

	@Override
	public void addMouseOverText(TooltipList list) {
		questScreen.addInfoTooltip(list, reward);

		if (reward.addTitleInMouseOverText()) {
			if (reward instanceof ItemReward itemReward && reward.getRawTitle().isEmpty()) {
				TooltipFlag.Default flag = Minecraft.getInstance().options.advancedItemTooltips ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL;
				List<Component> l = itemReward.getItem().getTooltipLines(Item.TooltipContext.of(ClientUtils.getClientLevel()), ClientUtils.getClientPlayer(), flag);
				if (itemReward.getCount() > 1 && !l.isEmpty()) {
					l.set(0, Component.literal(itemReward.getCount() + " x ").append(itemReward.getItem().copyWithCount(itemReward.getCount()).getHoverName()));
				}
				list.addAll(l);
			} else {
				list.add(getTitle());
			}
		}

		if (reward.isTeamReward() || questScreen.file.selfTeamData.isRewardBlocked(reward)) {
			getIngredientUnderMouse().ifPresent(ingredient -> {
				if (ingredient.tooltip() && ingredient.ingredient() instanceof ItemStack stack && !stack.isEmpty()) {
					List<Component> list1 = new ArrayList<>();
					GuiHelper.addStackTooltip(stack, list1);
					list1.forEach(list::add);
				}
			});

			list.blankLine();
			reward.addMouseOverText(list);
			if (reward.isTeamReward()) {
				list.add(Component.translatable("ftbquests.reward.team_reward").withStyle(ChatFormatting.BLUE, ChatFormatting.UNDERLINE));
			} else if (questScreen.file.selfTeamData.isRewardBlocked(reward)) {
				list.add(Component.translatable("ftbquests.reward.this_blocked", questScreen.file.selfTeamData).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
			}
		} else {
			reward.addMouseOverText(list);
		}
	}

	@Override
	public boolean keyPressed(Key key) {
		return FTBQuests.getRecipeModHelper().tryToggleBookmark(this, key, reward.getIcon().getIngredient())
				|| super.keyPressed(key);
	}

	@Override
	public boolean mousePressed(MouseButton button) {
		if (isMouseOver()) {
			if (button.isRight() || getWidgetType() != WidgetType.DISABLED) {
				onClicked(button);
			}

			return true;
		}

		return false;
	}

	@Override
	public void onClicked(MouseButton button) {
		if (button.isLeft()) {
			if (reward.getQuestFile().canEdit() && Minecraft.getInstance().hasAltDown()) {
				reward.onEditButtonClicked(this);
			} else if (ClientQuestFile.exists()) {
				boolean canClick = questScreen.file.selfTeamData.getClaimType(ClientUtils.getClientPlayer().getUUID(), reward).canClaim();
				reward.onButtonClicked(this, canClick);
			}
		} else if (button.isRight() && ClientQuestFile.exists() && ClientQuestFile.getInstance().canEdit()) {
			playClickSound();

			ContextMenuBuilder builder = ContextMenuBuilder.create(reward, questScreen, this);

			builder.insertAtTop(List.of(new ContextMenuItem(Component.translatable("ftbquests.gui.move_left"), Icons.LEFT,
					_ -> Play2ServerNetworking.send(new ReorderItemMessage(reward.getId(), QuestObjectType.REWARD, false))
			)));
			builder.insertAtTop(List.of(new ContextMenuItem(Component.translatable("ftbquests.gui.move_right"), Icons.RIGHT,
					_ -> Play2ServerNetworking.send(new ReorderItemMessage(reward.getId(), QuestObjectType.REWARD, true))
			)));

			builder.openContextMenu(getGui());
		}
	}

	@Override
	public Optional<PositionedIngredient> getIngredientUnderMouse() {
		return PositionedIngredient.of(reward.getIngredient(this), this);
	}

	@Override
	public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		if (isMouseOver()) {
			super.drawBackground(graphics, theme, x, y, w, h);
		}
	}

	@Override
	public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		int bs = h >= 32 ? 32 : 16;
		drawBackground(graphics, theme, x, y, w, h);
		drawIcon(graphics, theme, x + (w - bs) / 2, y + (h - bs) / 2, bs, bs);

		if (!questScreen.file.selfTeamData.isValid()) {
			return;
		}

		graphics.nextStratum();

		Matrix3x2fStack poseStack = graphics.pose();

		poseStack.pushMatrix();
		poseStack.translate(0, 0);
		boolean completed = false;

		if (questScreen.file.selfTeamData.getClaimType(Minecraft.getInstance().player.getUUID(), reward).isClaimed()) {
			IconHelper.renderIcon(ThemeProperties.CHECK_ICON.get().withColor(Color4I.WHITE.withAlpha(192)), graphics, x + w - 9, y + 1, 8, 8);
			completed = true;
		} else if (questScreen.file.selfTeamData.isCompleted(reward.getQuest())) {
			IconHelper.renderIcon(ThemeProperties.ALERT_ICON.get().withColor(Color4I.WHITE.withAlpha(192)), graphics, x + w - 9, y + 1, 8, 8);
		}

		poseStack.popMatrix();

		if (!completed) {
			String s = reward.getButtonText();
			if (!s.isEmpty()) {
				poseStack.pushMatrix();
				poseStack.translate((float) (x + 19 - theme.getStringWidth(s) / 2D), y + 15);
				poseStack.scale(0.5F, 0.5F);
				theme.drawString(graphics, s, 0, 0, Color4I.WHITE, Theme.SHADOW);
				poseStack.popMatrix();
			}
		}
	}
}
