package dev.ftb.mods.ftbquests.client.gui;

import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper for inserting a serialized JSON component into a single line of quest text at a cursor offset.
 * A line may be plain text, a JSON object, or a JSON array of components (strings and/or objects).
 */
public final class JsonLineEditor {
	private JsonLineEditor() {}

	/**
	 * @param line the physical line of text
	 * @param offset cursor position within the line
	 * @param element the stringified JSON element to insert
	 * @param isJson true if the line is a JSON object or array, false if it's plain text
	 * @return the replacement text for the whole line
	 */
	public static String insertElement(String line, int offset, String element, boolean isJson) {
		offset = Math.clamp(offset, 0, line.length());

		if (line.isBlank()) {
			return element;
		} else if (!isJson) {
			// plain text: split at the cursor, making the pieces JSON strings
			String before = line.substring(0, offset);
			String after = line.substring(offset);
			List<String> parts = new ArrayList<>();
			if (!before.isEmpty()) parts.add(new JsonPrimitive(before).toString());
			parts.add(element);
			if (!after.isEmpty()) parts.add(new JsonPrimitive(after).toString());
			return "[ " + String.join(", ", parts) + " ]";
		} else if (line.startsWith("{")) {
			// a lone component object: wrap it in an array, new element before or after depending on cursor
			return offset <= 0 ? "[ " + element + ", " + line + " ]" : "[ " + line + ", " + element + " ]";
		}

		// must be a JSON array - find the top-level element nearest the cursor
		List<int[]> spans = topLevelElements(line);
		if (spans.isEmpty()) {
			return line.substring(0, line.indexOf('[') + 1) + " " + element + " " + line.substring(line.lastIndexOf(']'));
		}
        for (int[] span : spans) {
            if (offset < span[1]) {
                if (offset <= span[0]) {
                    // cursor before this element (in whitespace/comma): insert before it
                    return line.substring(0, span[0]) + element + ", " + line.substring(span[0]);
                }
                // cursor inside this element: insert after it
                return line.substring(0, span[1]) + ", " + element + line.substring(span[1]);
            }
        }
        int lastEnd = spans.getLast()[1];
        return line.substring(0, lastEnd) + ", " + element + line.substring(lastEnd);
    }

	// Returns [start, end) spans of each direct child of the top-level array in the line
	static List<int[]> topLevelElements(String line) {
		List<int[]> spans = new ArrayList<>();
		int close = line.lastIndexOf(']');
		int depth = 0;
        int start = -1;
        int end = -1;

        for (int i = line.indexOf('[') + 1; i < close; i++) {
			char c = line.charAt(i);
			if (c == ',' && depth == 0) {
				if (start >= 0) spans.add(new int[]{start, end});
				start = -1;
				continue;
			}
			if (Character.isWhitespace(c)) continue;

			if (start < 0) start = i;
			if (c == '"') {
				i++;
				while (i < close && line.charAt(i) != '"') {
					if (line.charAt(i) == '\\') i++;
					i++;
				}
			} else if (c == '{' || c == '[') {
				depth++;
			} else if (c == '}' || c == ']') {
				depth--;
			}
			end = i + 1;
		}
		if (start >= 0) spans.add(new int[]{start, end});
		return spans;
	}
}
