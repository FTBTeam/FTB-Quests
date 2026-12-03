package dev.ftb.mods.ftbquests.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.ftb.mods.ftblibrary.client.util.ClientTextComponentUtils;
import dev.ftb.mods.ftblibrary.util.StringUtils;
import dev.ftb.mods.ftbquests.util.component.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.resources.Identifier;
import org.apache.commons.lang3.text.translate.UnicodeUnescaper;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public class TextUtils {
    // deprecated in Apache Commons, but we don't have Apache Commons text available here
    @SuppressWarnings("deprecation")
    private static final UnicodeUnescaper UNESCAPER = new UnicodeUnescaper();

    /**
     * Parse some rich text into a Component. Use vanilla-style raw JSON or custom FTB content objects if applicable,
     * fall back to old-style FTB Quests rich text otherwise. (FTB Quests rich text is more concise, raw JSON is much
     * more powerful)
     *
     * @param str the raw string to parse
     * @return a component, which could be the error message if parsing failed
     */
    public static QuestDescriptionLine parseRawText(String str, HolderLookup.Provider provider) {
        String str2 = str.trim();

        // some legacy handling
        if (str2.startsWith("{image:") && str2.endsWith("}")) {
            return ImageContentLine.fromLegacy(str2.substring(1, str.length() - 1));
        } else if (str2.startsWith("{open_url:") && str2.endsWith("}")) {
            return new TextContentLine(createOpenUrl(str2, provider));
        } else if (str2.equals("{@pagebreak}")) {
            return PageBreakContentLine.INSTANCE;
        }

        if (str2.startsWith("[") && str2.endsWith("]") || str2.startsWith("{") && str2.endsWith("}")) {
            // might be JSON?
            try {
                JsonElement json = JsonParser.parseString(UNESCAPER.translate(str2));

                // check for custom FTB contents
                if (json instanceof JsonObject o && o.has(ContentTypes.FTB_CUSTOM_TYPE_KEY)) {
                    return ContentTypes.CODEC.parse(provider.createSerializationContext(JsonOps.INSTANCE), json)
                            .getOrThrow(JsonParseException::new);
                }

                // should be minecraft raw json text, hopefully!
                return new TextContentLine(ComponentSerialization.CODEC.parse(provider.createSerializationContext(JsonOps.INSTANCE), json).getOrThrow().copy());
            } catch (JsonParseException | IllegalStateException ex) {
                return new TextContentLine(Component.literal("<Error> ").withStyle(ChatFormatting.RED)
                        .append(Component.literal(str2).withStyle(Style.EMPTY
                                .withItalic(true)
                                .withColor(ChatFormatting.GOLD)
                                .withHoverEvent(new HoverEvent.ShowText(Component.literal(String.valueOf(ex.getMessage()))))
                        )));
            }
        }

        // simple text line possibly using old-style FTB markup
        return new TextContentLine(ClientTextComponentUtils.parse(UNESCAPER.translate(str)));
    }

    public static Component parseRawTextAsComponent(String str, HolderLookup.Provider provider) {
        var content = parseRawText(str, provider);
        return content instanceof TextContentLine tc ?
                tc.getComponent() :
                Component.literal("Non text: ").append(str).withStyle(ChatFormatting.RED);
    }

    public static List<String> fromListTag(ListTag tag) {
        List<String> res = new ArrayList<>();
        tag.forEach(el -> {
            if (el.getId() == Tag.TAG_STRING) {
                res.add(el.asString().orElseThrow());
            }
        });
        return res;
    }

    public static boolean isComponentEmpty(Component c) {
        return c.getSiblings().isEmpty() && c.getContents() == PlainTextContents.EMPTY;
    }

    public static void processComponentWithPossibleNewlines(Component c, Consumer<Component> consumer) {
        String str = c.getString();
        if (str.contains("\n")) {
            // I'm not proud of this kludge but getting titles with embedded newlines and possible styling
            // to work well as tooltips is not fun
            c.visit((style, txt) -> {
                for (String s : txt.split("\n")) {
                    if (!s.isEmpty()) consumer.accept(Component.literal(s).withStyle(style));
                }
                return Optional.empty();
            }, c.getStyle());
        } else if (!str.isEmpty()) {
            consumer.accept(c);
        }
    }

    private static Component createOpenUrl(String str, HolderLookup.Provider ignored) {
        Map<String,String> map = StringUtils.splitProperties(str);
        return ClientTextComponentUtils.parse(map.get("text")).copy()
                .withStyle(Style.EMPTY.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(map.get("open_url")))));
    }

    @Nullable
    public static Identifier maybeIdentifier(@Nullable String string) {
        return string == null || string.isEmpty() ? null : Identifier.tryParse(string);
    }
}
