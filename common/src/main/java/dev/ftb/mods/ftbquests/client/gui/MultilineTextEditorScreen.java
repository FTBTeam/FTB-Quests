package dev.ftb.mods.ftbquests.client.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;
import dev.ftb.mods.ftblibrary.client.config.ConfigCallback;
import dev.ftb.mods.ftblibrary.client.config.EditableConfigGroup;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableColor;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableList;
import dev.ftb.mods.ftblibrary.client.config.editable.EditableString;
import dev.ftb.mods.ftblibrary.client.config.gui.EditConfigScreen;
import dev.ftb.mods.ftblibrary.client.config.gui.EditStringConfigOverlay;
import dev.ftb.mods.ftblibrary.client.gui.GuiHelper;
import dev.ftb.mods.ftblibrary.client.gui.input.Key;
import dev.ftb.mods.ftblibrary.client.gui.layout.WidgetLayout;
import dev.ftb.mods.ftblibrary.client.gui.input.MouseButton;
import dev.ftb.mods.ftblibrary.client.gui.theme.NordColors;
import dev.ftb.mods.ftblibrary.client.gui.theme.Theme;
import dev.ftb.mods.ftblibrary.client.gui.widget.*;
import dev.ftb.mods.ftblibrary.client.gui.widget.MultilineTextBox.StringExtents;
import dev.ftb.mods.ftblibrary.client.icon.IconHelper;
import dev.ftb.mods.ftblibrary.client.util.ClientUtils;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.Icons;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.icon.RainbowIcon;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import dev.ftb.mods.ftbquests.api.FTBQuestsAPI;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.FTBQuestsClient;
import dev.ftb.mods.ftbquests.client.config.EditableQuestObject;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import dev.ftb.mods.ftbquests.client.gui.quests.ViewQuestPanel;
import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.QuestObject;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import dev.ftb.mods.ftbquests.quest.QuestObjectType;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.BaseContentsWidget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.FluidContentsWidget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.ImageContentsWidget;
import dev.ftb.mods.ftbquests.client.gui.quests.embedded.ItemContentsWidget;
import dev.ftb.mods.ftbquests.util.component.PageBreakContentLine;
import dev.ftb.mods.ftbquests.util.TextUtils;
import dev.ftb.mods.ftbquests.util.component.PageBreakContentLine;
import dev.ftb.mods.ftbquests.util.component.QuestDescriptionLine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

public class MultilineTextEditorScreen extends BaseScreen {
	public static final Icon<?> LINK_ICON = Icon.getIcon(FTBQuestsAPI.id("textures/gui/chain_link.png")).withPadding(2);
	public static final Icon<?> CLEAR_FORMATTING_ICON = Icon.getIcon(FTBQuestsAPI.id("textures/gui/eraser.png")).withPadding(2);

	private static final Pattern STRIP_FORMATTING_PATTERN = Pattern.compile("(?i)([&\\u00A7])([0-9A-FK-ORZ]|#[0-9A-Fa-f]{6})");
	private static final int MAX_UNDO = 10;
	public static final Identifier QUEST_LINK_ACTION = FTBQuestsAPI.id("link");
	public static final Identifier OPEN_DOCS_ACTION = FTBQuestsAPI.id("docs");
	public static final Identifier SHOW_RECIPE_ACTION = FTBQuestsAPI.id("recipe");
	protected static final String LINK_TEXT_TEMPLATE = """
					{ "text": "%s", "underlined": true, "click_event": %s }""";
	protected static final String HOVER_TEXT_TEMPLATE = """
					{ "text": "%s", "hover_event": %s }""";

	private final Component title;
	private final EditableList<String, EditableString> config;
	private final ConfigCallback callback;
	private final int previewWidth;
	private final Panel outerPanel;
	private final Panel toolbarPanel;
	private final Panel textBoxPanel;
	private final PreviewPanel previewPanel;
	private final MultilineTextBox textBox;
	private final PanelScrollBar scrollBar;
	private final PanelScrollBar previewScrollBar;
	private long ticksOpen = 0;  // ticks since opening (not creation), reset when gui returned to from image selector
	private final String initialText;

	private long lastChange = 0L;
	private final Deque<HistoryElement> redoStack = new ArrayDeque<>();

	private final Map<Integer, Consumer<MouseButton>> hotKeys = Util.make(new HashMap<>(), map -> {
		var provider = ClientQuestFile.getInstance().holderLookup();

		map.put(InputConstants.KEY_B, _ -> insertFormatting(ChatFormatting.BOLD));
		map.put(InputConstants.KEY_I, _ -> insertFormatting(ChatFormatting.ITALIC));
		map.put(InputConstants.KEY_U, _ -> insertFormatting(ChatFormatting.UNDERLINE));
		map.put(InputConstants.KEY_S, _ -> insertFormatting(ChatFormatting.STRIKETHROUGH));
		map.put(InputConstants.KEY_R, _ -> resetFormatting());
		map.put(InputConstants.KEY_P, _ -> insertAtEndOfLine("\n" + PageBreakContentLine.INSTANCE.asBlockComponentJson(provider)));
		map.put(InputConstants.KEY_M, _ -> openComponentInsertion(MouseButton.RIGHT, ImageContentsWidget::createForEditing));
		map.put(InputConstants.KEY_T, b -> openComponentInsertion(b, ItemContentsWidget::createForEditing));
		map.put(InputConstants.KEY_F, b -> openComponentInsertion(b, FluidContentsWidget::createForEditing));
		map.put(InputConstants.KEY_Z, _ -> undoLast());
		map.put(InputConstants.KEY_L, _ -> openTextLinkInsertScreen());
		map.put(InputConstants.KEY_H, _ -> openTextHoverInsertScreen());
		map.put(InputConstants.KEY_Q, _ -> openQuestLinkInsertScreen());
		map.put(InputConstants.KEY_J, _ -> convertToJson());
	});

	public MultilineTextEditorScreen(Component title, int previewWidth, EditableList<String, EditableString> config, ConfigCallback callback) {
		this.title = title;
		this.previewWidth = previewWidth;
		this.config = config;
		this.callback = callback;

		outerPanel = new OuterPanel(this);
		toolbarPanel = new ToolbarPanel(outerPanel);
		textBoxPanel = new TextBoxPanel(outerPanel);
		previewPanel = new PreviewPanel(outerPanel);

		textBox = new MultilineTextBox(textBoxPanel);
		textBox.setText(String.join("\n", Objects.requireNonNull(config.getValue())));
		textBox.setFocused(true);
		textBox.setValueListener(this::onValueChanged);
		textBox.seekCursor(Whence.ABSOLUTE, 0);

		redoStack.addLast(new HistoryElement(textBox.getText(), textBox.cursorPos()));

		scrollBar = new PanelScrollBar(outerPanel, ScrollBar.Plane.VERTICAL, textBoxPanel);
		scrollBar.setScrollStep(getTheme().getFontHeight());

		previewScrollBar = new PanelScrollBar(outerPanel, ScrollBar.Plane.VERTICAL, previewPanel);
		previewScrollBar.setScrollStep(getTheme().getFontHeight());

		initialText = textBox.getText();
	}

	private void refreshPreview() {
		previewPanel.clearPending();
		ClientQuestFile file = ClientQuestFile.getInstance();
		var fakeQuest = new Quest(-1L, new Chapter(-1L, file, file.getDefaultChapterGroup()));
		for (String line : textBox.getText().split("\n")) {
			var desc = TextUtils.parseRawText(line, file.holderLookup());
			var widget = desc.createWidget(previewPanel, fakeQuest, QuestDescriptionLine.EditCallback.NONE, true);
			if (widget != null) {
				if (widget instanceof BaseContentsWidget<?> e) {
					e.layout(previewPanel.width);
				}
				if (desc.getIndent() > 0) {
					widget.setX(desc.getIndent());
					widget.setWidth(previewPanel.getWidth() - desc.getIndent());
				}
				previewPanel.addPending(widget);
			}
		}
	}

	private void onValueChanged(String newValue) {
		// don't snapshot the text box state immediately, but note the change
		// when no changes have happened for a few ticks, then do a snapshot (see tick() below)
		lastChange = ClientUtils.getClientLevel().getGameTime();
	}

	@Override
	public void tick() {
		super.tick();

		ticksOpen++;

		if (lastChange > 0 && ClientUtils.getClientLevel().getGameTime() - lastChange > 5) {
			redoStack.addLast(new HistoryElement(textBox.getText(), textBox.cursorPos()));
			while (redoStack.size() > MAX_UNDO) {
				redoStack.removeFirst();
			}
			lastChange = 0L;
			refreshPreview();
		}

		previewPanel.refreshIfNeeded();
	}

	@Override
	public boolean onInit() {
		setWidth(getWindow().getGuiScaledWidth() / 10 * 9);
		setHeight(getWindow().getGuiScaledHeight() / 5 * 4);
		ticksOpen = 0L;
		return true;
	}

	@Override
	public void onPostInit() {
		refreshPreview();
	}

	@Override
	public void addWidgets() {
		add(outerPanel);
	}

	@Override
	public void alignWidgets() {
		outerPanel.setPosAndSize(0, 0, width, height);

		toolbarPanel.setPosAndSize( 2, 2, width - 4, 18);
		toolbarPanel.alignWidgets();

		int panelInset = PreviewPanel.PANEL_INSET;
		int scrollbarGutter = 16;
		int divider = width - (previewWidth + scrollbarGutter + panelInset);
		int yPos = toolbarPanel.height + 4;

		textBoxPanel.setPosAndSize(2, yPos, divider - scrollbarGutter, height - yPos - 2);
		textBoxPanel.alignWidgets();
		scrollBar.setPosAndSize(divider - 12, textBoxPanel.posY, 10, height - textBoxPanel.posY - 4);

		previewPanel.setPosAndSize(divider + 2 + panelInset, yPos + panelInset, width - divider - scrollbarGutter - panelInset * 2, height - yPos - 2 - panelInset * 2);
		previewPanel.alignWidgets();
		previewScrollBar.setPosAndSize(width - 12, previewPanel.posY, 10,  previewPanel.height);
	}

	@Override
	public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
		super.drawBackground(graphics, theme, x, y, w, h);

		theme.drawString(graphics, title, x + (width - theme.getStringWidth(title)) / 2, y - theme.getFontHeight() - 2, Theme.SHADOW);
	}

	@Override
	public boolean keyPressed(Key key) {
		if (key.enter() && key.event().hasShiftDown()) {
			saveAndExit();
			return true;
		} else if (super.keyPressed(key)) {
			return true;
		} else if (key.esc()) {
			cancel();
			return true;
		} else if (textBox.isFocused()) {
			textBox.keyPressed(key);
			return true;
		}

		return false;
	}

	@Override
	public boolean keyReleased(Key key) {
		// need to do this on keyReleased() so keypress doesn't pass through to any opened sub-screen
		return executeHotkey(MouseButton.LEFT, key.event().key(), true);
	}

	private boolean executeHotkey(MouseButton button, int keycode, boolean checkModifier) {
		if (hotKeys.containsKey(keycode) && (!checkModifier || isHotKeyModifierPressed(keycode))) {
			hotKeys.get(keycode).accept(button);
			textBox.setFocused(!anyModalPanelOpen());
			return true;
		}

		return false;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (ticksOpen < 2) {
			// small kludge to avoid 'e' being inserted if image select screen is exited by pressing E
			return true;
		}

		// need to intercept this, or the character is sent on to the text box
		int keyCode = Character.toUpperCase(event.codepoint());
		if (isHotKeyModifierPressed(keyCode) && hotKeys.containsKey(keyCode)) {
			return false;
		}
		return super.charTyped(event);
	}

	private static boolean isHotKeyModifierPressed(int keycode) {
		return keycode == InputConstants.KEY_Z || Util.getPlatform() == Util.OS.OSX ? Minecraft.getInstance().hasControlDown() : Minecraft.getInstance().hasAltDown();
	}

	@Override
	public Theme getTheme() {
		return FTBQuestsTheme.INSTANCE;
	}

	private void replaceText(StringExtents extents, String replacement) {
		textBox.setSelecting(false);
		textBox.seekCursor(Whence.ABSOLUTE, extents.start());
		textBox.setSelecting(true);
		textBox.seekCursor(Whence.ABSOLUTE, extents.end());
		textBox.insertText(replacement);
		textBox.setSelecting(false);
	}

	private void convertToJson() {
		if (Minecraft.getInstance().hasShiftDown()) {
			// convert all lines which are not already json
			List<String> newDoc = new ArrayList<>();
			for (String line : textBox.getText().split("\\n")) {
				if (line.startsWith("{")) {
					newDoc.add(line);
				} else {
					Component parsed = TextUtils.parseRawTextAsComponent(line, FTBQuestsClient.holderLookup());
					ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, parsed)
							.ifSuccess(json -> newDoc.add(canonicalizeJson(json).toString()));
				}
			}
			textBox.setText(String.join("\n", newDoc));
		} else {
			// just the current line (where the cursor is)
			StringExtents lineExtents = getPhysicalLineExtents();
			if (lineExtents.start() > textBox.getText().length() || lineExtents.start() >= lineExtents.end()) {
				return;
			}
			String thisLine = textBox.getText().substring(lineExtents.start(), lineExtents.end());
			if (!thisLine.startsWith("{")) {
				Component parsed = TextUtils.parseRawTextAsComponent(thisLine, FTBQuestsClient.holderLookup());
				ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, parsed)
						.ifSuccess(json -> replaceText(lineExtents, json.toString()));
			}
		}
	}

	private JsonElement canonicalizeJson(JsonElement json) {
		return json instanceof JsonPrimitive p ?
				Util.make(new JsonObject(), o -> {
					o.addProperty("text", "");
					o.add("extra", Util.make(new JsonArray(), a -> a.add(p.getAsString())));
				}) :
				json;
	}

	private boolean looksLikeJsonText(String line) {
		return (line.startsWith("{") || line.startsWith("["))
				&& (line.endsWith("}") || line.endsWith("]"))
				&& !line.startsWith("{image")
				&& !line.startsWith("{@");
	}

	private void openQuestLinkInsertScreen() {
		EditableQuestObject<QuestObject> config = new EditableQuestObject<>(QuestObjectType.QUEST.or(QuestObjectType.QUEST_LINK));
		new SelectQuestObjectScreen<>(config, accepted -> {
			int pos = textBox.cursorPos();
			if (accepted && config.getValue() != null) {
				CompoundTag payload = Util.make(new CompoundTag(), t -> {
					t.putString("quest_id", QuestObjectBase.getCodeString(config.getValue().getId()));
					t.putInt("page", 1);
				});
				doLinkInsertion(new ClickEvent.Custom(QUEST_LINK_ACTION, Optional.of(payload)));
			}
			run();
			textBox.seekCursor(Whence.ABSOLUTE, pos);
		}).openGui();
	}

	private void openTextLinkInsertScreen() {
		openTextInsertScreen(Component.translatable("ftbquests.gui.url_or_docs"), config -> {
			if (config.getValue().startsWith("docs:")) {
				CompoundTag payload = Util.make(new CompoundTag(), t -> t.putString("location", config.getValue().substring(5)));
				doLinkInsertion(new ClickEvent.Custom(OPEN_DOCS_ACTION, Optional.of(payload)));
			} else {
				doLinkInsertion(new ClickEvent.OpenUrl(URI.create(config.getValue())));
			}
		});
	}

	private void openTextHoverInsertScreen() {
		openTextInsertScreen(Component.translatable("ftbquests.gui.hover_text"), config -> {
			String text = textBox.getSelectedText();
			HoverEvent hoverEvent = new HoverEvent.ShowText(Component.translatable(config.getValue()));
			String eventText = HoverEvent.CODEC.encodeStart(ClientQuestFile.getInstance().holderLookup().createSerializationContext(JsonOps.INSTANCE), hoverEvent).getPartialOrThrow().toString();
			doTextInsertion(builder -> builder.append(String.format(HOVER_TEXT_TEMPLATE, text.isEmpty() ? "EDIT HERE" : text, eventText)));
		});
	}

	private void doLinkInsertion(ClickEvent clickEvent) {
		String text = textBox.getSelectedText();
		String eventText = ClickEvent.CODEC.encodeStart(ClientQuestFile.getInstance().holderLookup().createSerializationContext(JsonOps.INSTANCE), clickEvent).getPartialOrThrow().toString();
		doTextInsertion(builder -> builder.append(String.format(LINK_TEXT_TEMPLATE, text.isEmpty() ? "EDIT HERE" : text, eventText)));
	}

	private void openTextInsertScreen(Component title, Consumer<EditableString> consumer) {
		EditableString config = new EditableString();
		var overlay = new EditStringConfigOverlay<>(this, config, accepted -> {
			int pos = textBox.cursorPos();
			if (accepted) {
				consumer.accept(config);
			}
			run();
			textBox.seekCursor(Whence.ABSOLUTE, pos);
		}, title).atMousePosition();

		overlay.setWidth(150);
		overlay.setExtraZlevel(QuestScreen.Z_LEVEL);

		getGui().pushModalPanel(overlay);
	}

	private void doTextInsertion(Consumer<StringBuilder> consumer) {
		String text = textBox.getSelectedText();
		if (!text.contains("\n")) {
			// a selection which doesn't extend over multiple physical lines; replace the selection in a smart way
			StringExtents lineExtents = getPhysicalLineExtents();
			StringExtents selectionExtents = textBox.getSelected();

			String thisLine = textBox.getText().substring(lineExtents.start(), lineExtents.end());
			if (selectionExtents.start() == selectionExtents.end() || looksLikeJsonText(thisLine)) {
				// no selection, or the line is already a JSON component: add a new link element at the cursor
				StringBuilder element = new StringBuilder();
				consumer.accept(element);
				insertJsonElement(element.toString());
				return;
			}

			List<String> parts = List.of(
					textBox.getText().substring(lineExtents.start(), selectionExtents.start()),
					textBox.getText().substring(selectionExtents.start(), selectionExtents.end()),
					textBox.getText().substring(selectionExtents.end(), lineExtents.end())
			);

			StringBuilder builder = new StringBuilder("[ ");
			if (!parts.get(0).isEmpty()) builder.append("\"").append(parts.get(0)).append("\", ");
			consumer.accept(builder);
			if (!parts.get(2).isEmpty()) builder.append(", ").append("\"").append(parts.get(2)).append("\"");
			builder.append(" ]");

			replaceText(lineExtents, builder.toString());
		} else {
			errorToPlayer("ftbquests.gui.error.selection_multiple_lines");
		}
	}

	private void insertJsonElement(String element) {
		insertJsonElement(element, null);
	}

	/**
	 * Insert a JSON element into the current line at the cursor, or in place of the given selection
	 * (which must lie within a single physical line), converting the line to JSON if necessary.
	 */
	private void insertJsonElement(String element, @Nullable StringExtents selection) {
		if (selection != null) {
			// put the cursor inside the selected range so the right physical line is found
			textBox.setSelecting(false);
			textBox.seekCursor(Whence.ABSOLUTE, selection.start());
		}

		StringExtents lineExtents = getPhysicalLineExtents();
		String line = textBox.getText().substring(lineExtents.start(), lineExtents.end());

		if (line.startsWith("{image") || line.startsWith("{@")) {
			// old legacy crap, treat it as non-json
			insertAtEndOfLine("\n" + element);
			return;
		}

		boolean isJson = looksLikeJsonText(line);
		String newLine = selection == null ?
				JsonLineEditor.insertElement(line, textBox.cursorPos() - lineExtents.start(), element, isJson) :
				JsonLineEditor.replaceRange(line, selection.start() - lineExtents.start(), selection.end() - lineExtents.start(), element, isJson);
		replaceText(lineExtents, newLine);
	}

	private StringExtents getPhysicalLineExtents() {
		int pos = 0;
		String thisLine = "";
		for (String line : textBox.getText().split("\\n")) {
			if (textBox.cursorPos() >= pos && textBox.cursorPos() <= pos + line.length()) {
				thisLine = line;
				break;
			}
			pos += line.length() + 1;
		}

		return new StringExtents(pos, pos + thisLine.length());
	}

	private void errorToPlayer(String msg, Object... args) {
		QuestScreen.displayError(Component.translatable(String.format(msg, args)).withStyle(ChatFormatting.RED));
	}

	private void openComponentInsertion(MouseButton b, Function<Panel, BaseContentsWidget<?>> function) {
		int cursor = textBox.cursorPos();
		boolean inline = b.isLeft();  // left button to insert inline, right button to insert block

		// any selection (inline only) is replaced by the new component; remember it now, since it's lost while the edit screen is open
		StringExtents selection = null;
		if (inline && textBox.hasSelection()) {
			if (textBox.getSelectedText().contains("\n")) {
				errorToPlayer("ftbquests.gui.error.selection_multiple_lines");
				return;
			}
			selection = textBox.getSelected();
		}
		final StringExtents finalSelection = selection;

		var widget = function.apply(this);
		EditableConfigGroup group = widget.makeEditGroup(inline, accepted -> {
			openGui();
			var provider = ClientQuestFile.getInstance().holderLookup();
			if (accepted) {
				if (inline) {
					String replacing = finalSelection == null ? null : textBox.getText().substring(finalSelection.start(), finalSelection.end());
					JsonElement json = widget.getContent().asInlineComponentJson(provider, replacing);
					insertJsonElement(json.toString(), finalSelection);
				} else {
					textBox.seekCursor(Whence.ABSOLUTE, cursor);
					insertAtEndOfLine("\n" + widget.getContent().asBlockComponentJson(provider));
				}
			}
		});

		new EditConfigScreen(group).openGui();
	}

	private void cancel() {
		if (!textBox.getText().equals(initialText)) {
			getGui().openConfirmationModal(Component.translatable("ftbquests.gui.confirm_esc"), () -> callback.save(false)).withButtonIcons(Icons.BIN, Icons.UNDO);
		} else {
			callback.save(false);
		}
	}

	private void saveAndExit() {
		config.getValue().clear();

		Collections.addAll(config.getValue(), textBox.getText().split("\n"));

		closeGui();
		callback.save(true);
	}

	private void insertFormatting(ChatFormatting c) {
		insertFormatting(String.valueOf(c.getChar()));
	}

	private void insertFormatting(EditableColor color) {
		insertFormatting(color.getValue().toString());
	}

	private void insertFormatting(String formatting) {
		if (textBox.hasSelection()) {
			textBox.insertText("&" + formatting + textBox.getSelectedText() + "&r");
		} else {
			textBox.insertText("&" + formatting);
		}
		textBox.setFocused(true);
	}

	private void resetFormatting() {
		if (textBox.hasSelection()) {
			textBox.insertText(stripFormatting(textBox.getSelectedText()));
		} else {
			textBox.insertText("&r");
		}
	}

	private static String stripFormatting(String selectedText) {
		return STRIP_FORMATTING_PATTERN.matcher(selectedText).replaceAll("");
	}

	private void insertAtEndOfLine(String toInsert) {
		textBox.keyPressed(new Key(new KeyEvent(InputConstants.KEY_END, -1, 0)));
		textBox.insertText(toInsert);
	}

	private void undoLast() {
		if (redoStack.size() > 1) {
			redoStack.removeLast();
			HistoryElement h = redoStack.peekLast();
			textBox.setValueListener(_ -> {});
			textBox.setText(Objects.requireNonNull(h).text());
			textBox.setValueListener(this::onValueChanged);
			textBox.setSelecting(false);
			textBox.seekCursor(Whence.ABSOLUTE, h.cursorPos());
			refreshPreview();
		}
	}

	private class OuterPanel extends Panel {
		public OuterPanel(MultilineTextEditorScreen screen) {
			super(screen);
		}

		@Override
		public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
			theme.drawPanelBackground(graphics, x, y, w, h);
		}

		@Override
		public void addWidgets() {
			addAll(List.of(toolbarPanel, textBoxPanel, scrollBar, previewPanel, previewScrollBar));
		}

		@Override
		public void alignWidgets() {
		}
	}

	private class TextBoxPanel extends Panel {
		public TextBoxPanel(Panel outerPanel) {
			super(outerPanel);
		}
		private int cursorPos;
		private int lastWidth = -1;

		@Override
		public void addWidgets() {
			add(textBox);
		}

		@Override
		public void refreshWidgets() {
			cursorPos = textBox.cursorPos();

			super.refreshWidgets();
		}

		@Override
		public void alignWidgets() {
			int newWidth = width - 3;
			// Only update width if it actually changed - calling setWidth() recreates the internal
			// MultilineTextField which can cause text to disappear when word wrapping occurs
			if (newWidth != lastWidth) {
				lastWidth = newWidth;
				textBox.setWidth(newWidth);
				setScrollY(0);
			}
			textBox.seekCursor(Whence.ABSOLUTE, cursorPos);
		}

		@Override
		public boolean mousePressed(MouseButton button) {
			boolean res = super.mousePressed(button);

			textBox.setFocused(isMouseOver());

			return res;
		}
	}

	private static class PreviewPanel extends Panel {
		private static final int PANEL_INSET = 4;

		private final List<Widget> pending = new ArrayList<>();

		public PreviewPanel(Panel parent) {
			super(parent);
		}

		@Override
		public void addWidgets() {
			addAll(pending);
			clearPending();
		}

		@Override
		public void alignWidgets() {
			for (Widget w : getWidgets()) {
				if (w instanceof TextField tf) {
					tf.setMaxWidth(width);
					tf.reflow();
				}
			}
			align(new WidgetLayout.Vertical(0, 1, 0));
		}

		@Override
		public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
			IconHelper.renderIcon(Color4I.BLACK.withAlpha(40), graphics, x - PANEL_INSET, y - PANEL_INSET, w + PANEL_INSET * 2, h + PANEL_INSET * 2);
			GuiHelper.drawHollowRect(graphics, x - PANEL_INSET, y - PANEL_INSET, w + PANEL_INSET * 2, h + PANEL_INSET * 2, Color4I.rgb(0x800080), false);
		}

		public void clearPending() {
			pending.clear();
		}

		public void addPending(Widget widget) {
			pending.add(widget);
		}

		public void refreshIfNeeded() {
			if (!pending.isEmpty()) {
				refreshWidgets();
			}
		}
	}

	private class ToolbarPanel extends Panel {
		private final ToolbarButton acceptButton, cancelButton;
		private final ToolbarButton boldButton, italicButton, underlineButton, strikethroughButton;
		private final ToolbarButton colorButton;
		private final ToolbarButton resetButton;
		private final ToolbarButton pageBreakButton;
		private final ToolbarButton imageButton;
		private final ToolbarButton itemButton;
		private final ToolbarButton fluidButton;
		private final ToolbarButton undoButton;
		private final ToolbarButton questLinkButton;
		private final ToolbarButton urlLinkButton;
		private final ToolbarButton hoverTextButton;
		private final ToolbarButton convertButton;

		public ToolbarPanel(Panel outerPanel) {
			super(outerPanel);

			acceptButton = new ToolbarButton(this, Component.translatable("gui.accept"), Icons.ACCEPT,
					mb -> MultilineTextEditorScreen.this.saveAndExit())
					.withTooltip(hotkey("Enter", "Shift"));
			cancelButton = new ToolbarButton(this, Component.translatable("gui.cancel"), Icons.CANCEL,
					mb -> MultilineTextEditorScreen.this.cancel())
					.withTooltip(hotkey("Escape", null));

			boldButton = new ToolbarButton(this, Component.literal("B").withStyle(ChatFormatting.BOLD),
					mb -> executeHotkey(mb, InputConstants.KEY_B, false))
					.withTooltip(hotkey("B", "Alt"));
			italicButton = new ToolbarButton(this, Component.literal("I").withStyle(ChatFormatting.ITALIC),
					mb -> executeHotkey(mb, InputConstants.KEY_I, false))
					.withTooltip(hotkey("I", "Alt"));
			underlineButton = new ToolbarButton(this, Component.literal("U").withStyle(ChatFormatting.UNDERLINE),
					mb -> executeHotkey(mb, InputConstants.KEY_U, false))
					.withTooltip(hotkey("U", "Alt"));
			strikethroughButton = new ToolbarButton(this, Component.literal("S").withStyle(ChatFormatting.STRIKETHROUGH),
					mb -> executeHotkey(mb, InputConstants.KEY_S, false))
					.withTooltip(hotkey("S", "Alt"));
			colorButton = new ToolbarButton(this, Component.empty(), Icons.COLOR_RGB.withPadding(2),
					mb -> openColorContextMenu());
			urlLinkButton = new ToolbarButton(this, Component.empty(), LINK_ICON,
					mb -> executeHotkey(mb, InputConstants.KEY_L, false))
					.withTooltip(Component.translatable("ftbquests.gui.insert_url_link"), hotkey("L", "Alt"));
			questLinkButton = new ToolbarButton(this, Component.literal("Q").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
					mb -> executeHotkey(mb, InputConstants.KEY_Q, false))
					.withTooltip(Component.translatable("ftbquests.gui.insert_quest_link"), hotkey("Q", "Alt"));
			hoverTextButton = new ToolbarButton(this, Component.literal("H").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
					mb -> executeHotkey(mb, InputConstants.KEY_H, false))
					.withTooltip(Component.translatable("ftbquests.gui.insert_hover_tooltip"), hotkey("H", "Alt"));
			resetButton = new ToolbarButton(this, Component.empty(), CLEAR_FORMATTING_ICON,
					mb -> executeHotkey(mb, InputConstants.KEY_R, false))
					.withTooltip(Component.translatable("ftbquests.gui.clear_formatting"), hotkey("R", "Alt"));
			pageBreakButton = new ToolbarButton(this, Component.empty(), ViewQuestPanel.PAGEBREAK_ICON.withPadding(2),
					mb -> executeHotkey(mb, InputConstants.KEY_P, false))
					.withTooltip(Component.translatable("ftbquests.gui.page_break"), hotkey("P", "Alt"));
			imageButton = new ToolbarButton(this, Component.empty(), Icons.ART.withPadding(2),
					mb -> executeHotkey(mb, InputConstants.KEY_M, false))
					.withTooltip(Component.translatable("ftbquests.image"), hotkey("M", "Alt"));
			itemButton = new ToolbarButton(this, Component.empty(), ItemIcon.ofItem(Items.BOOK),
					mb -> executeHotkey(mb, InputConstants.KEY_T, false))
					.withTooltip(Component.translatable("ftbquests.task.ftbquests.item"),
							Component.translatable("ftbquests.gui.resource_insertion_hint").withStyle(ChatFormatting.GRAY),
							hotkey("T", "Alt")
					);
			fluidButton = new ToolbarButton(this, Component.empty(), ItemIcon.ofItem(Items.WATER_BUCKET),
					mb -> executeHotkey(mb, InputConstants.KEY_F, false))
					.withTooltip(Component.translatable("ftbquests.task.ftbquests.fluid"),
							Component.translatable("ftbquests.gui.resource_insertion_hint").withStyle(ChatFormatting.GRAY),
							hotkey("F", "Alt")
					);
			undoButton = new ToolbarButton(this, Component.empty(), Icons.REFRESH,
					mb -> executeHotkey(mb, InputConstants.KEY_Z, false))
					.withTooltip(Component.translatable("ftbquests.gui.undo"), hotkey("Z", "Ctrl"))
					.withActivePredicate(() -> redoStack.size() > 1);
			convertButton = new ToolbarButton(this, Component.literal("{}"), Icon.empty(),
					mb -> executeHotkey(mb, InputConstants.KEY_J, false))
					.withTooltip(
							Component.translatable("ftbquests.gui.convert_json"),
							Component.translatable("ftbquests.gui.convert_json.2"),
							hotkey("J", "Alt")
					);
		}

		private static Component hotkey(String key, @Nullable String modifier) {
			boolean isMac = Util.getPlatform() == Util.OS.OSX;

			String adaptedModifier = modifier != null && modifier.equalsIgnoreCase("alt") ? (isMac ? "Ctrl" : "Alt") : modifier;
			String modifierDisplay = modifier == null ? "" : (adaptedModifier + " + ");

			return Component.literal("[" + modifierDisplay + key + "]").withStyle(ChatFormatting.DARK_GRAY);
		}

		private void openColorContextMenu() {
			List<ContextMenuItem> items = new ArrayList<>();

			for (ChatFormatting cf : ChatFormatting.values()) {
				if (cf.getColor() != null) {
					items.add(new ContextMenuItem(Component.empty(), Color4I.rgb(cf.getColor()), _ -> insertFormatting(cf)));
				}
			}

			var colorConfig = new EditableColor();
			items.add(new ContextMenuItem(Component.empty(), Icons.COLOR_HSB, _ -> ColorSelectorPanel.popupAtMouse(this.parent.getGui(), colorConfig, (b) -> {
				if (b) {
					insertFormatting(colorConfig);
				}
			})));

			items.add(new ContextMenuItem(Component.empty(), new RainbowIcon(), _ -> insertFormatting("z")));

			ContextMenu cMenu = new ContextMenu(MultilineTextEditorScreen.this, items);
			cMenu.setMaxRows(4);
			cMenu.setDrawVerticalSeparators(false);
			MultilineTextEditorScreen.this.openContextMenu(cMenu);
		}

		@Override
		public void addWidgets() {
			addAll(List.of(
					acceptButton,
					spacer(),
					boldButton, italicButton, underlineButton, strikethroughButton,
					colorButton, urlLinkButton, questLinkButton, hoverTextButton, resetButton,
					spacer(),
					pageBreakButton, imageButton, itemButton, fluidButton,
					spacer(),
					undoButton, convertButton,
					spacer(),
					cancelButton
			));
		}

		@Override
		public void alignWidgets() {
			align(new WidgetLayout.Horizontal(1, 0, 1));

			// TODO remove this once we have better layout system in place
			cancelButton.setX(width - 18);
		}

		private Widget spacer() {
			return Util.make(new Widget(this), w -> w.setSize(5, 5));
		}

		@Override
		public void drawBackground(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
			IconHelper.renderIcon(NordColors.POLAR_NIGHT_0, graphics, x, y, w, h);
			theme.drawPanelBackground(graphics, x, y, w, h);
		}
	}

	private static class ToolbarButton extends SimpleTextButton {
		private final Consumer<MouseButton> onClick;
		private final List<Component> tooltip = new ArrayList<>();
		private BooleanSupplier activePredicate = () -> true;

		public ToolbarButton(Panel panel, Component txt, Icon icon, Consumer<MouseButton> onClick) {
			super(panel, txt, icon);
			this.onClick = onClick;
			setSize(16, 16);
		}

		public ToolbarButton(Panel panel, Component txt, Consumer<MouseButton> onClick) {
			this(panel, txt, Color4I.empty(), onClick);
		}

		@Override
		public Component getTitle() {
			return activePredicate.getAsBoolean() ? super.getTitle() : super.getTitle().copy().withStyle(ChatFormatting.DARK_GRAY);
		}

		@Override
		public void onClicked(MouseButton button) {
			if (activePredicate.getAsBoolean()) {
				onClick.accept(button);
			}
		}

		@Override
		public void addMouseOverText(TooltipList list) {
			if (getGui().getTheme().getStringWidth(title) > 0) {
				super.addMouseOverText(list);
			}
			tooltip.forEach(list::add);
		}

		@Override
		public void draw(GuiGraphicsExtractor graphics, Theme theme, int x, int y, int w, int h) {
			super.draw(graphics, theme, x, y, w, h);

			if (!activePredicate.getAsBoolean()) {
				IconHelper.renderIcon(Color4I.BLACK.withAlpha(128), graphics, x, y, w, h);
			}
		}

		public ToolbarButton withTooltip(Component... lines) {
			tooltip.addAll(Arrays.asList(lines));
			return this;
		}

		public ToolbarButton withActivePredicate(BooleanSupplier predicate) {
			this.activePredicate = predicate;
			return this;
		}
	}

	private record HistoryElement(String text, int cursorPos) {
	}

}
