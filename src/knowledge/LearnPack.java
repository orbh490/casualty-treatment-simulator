package knowledge;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import i18n.Lang;

/**
 * תוכן מסכי הלמידה בתפריט: סכמת הטיפול בפצוע, ופרוטוקולים לפציעות טראומה
 * נפוצות. קובץ JSON לכל שפה ב-Protocols/learn/ (he.json / en.json), מקומי בלבד
 * ומחוץ ל-git. כמו KnowledgePack: לא זורק - כל בעיה נרשמת ב-problems(), ומה
 * שתקין נטען. הרשימות שמוחזרות לא ניתנות לשינוי.
 */
public final class LearnPack {

	public static final Path DEFAULT_DIR = Path.of("Protocols", "learn");

	/** סוג קטע בנושא: מה לזכור, סימנים, שלבים, מה אסור, מתי לקרוא לבכיר, רשימה כללית. */
	public enum Kind {
		KEY, SIGNS, STEPS, NEVER, SENIOR, LIST
	}

	/** קטע בנושא. title יכול להיות "" (ואז ה-UI משתמש בכותרת לפי kind). */
	public record Section(Kind kind, String title, List<String> items) {
	}

	/** נושא אחד. mark (למשל "S"), summary ו-source (idf / mda / both) יכולים להיות "". */
	public record Topic(String id, String mark, String title, String summary, String source, List<Section> sections) {
	}

	private static final Set<String> SOURCES = Set.of("idf", "mda", "both");

	private final List<Topic> scheme;
	private final List<Topic> protocols;
	private final List<String> problems;

	private LearnPack(List<Topic> scheme, List<Topic> protocols, List<String> problems) {
		this.scheme = List.copyOf(scheme);
		this.protocols = List.copyOf(protocols);
		this.problems = List.copyOf(problems);
	}

	private static LearnPack empty(String reason) {
		return new LearnPack(List.of(), List.of(), List.of(reason));
	}

	/** קורא את <dir>/he.json או en.json (UTF-8). לא זורק. */
	public static LearnPack load(Path dir, Lang lang) {
		String name = (lang == Lang.EN ? "en" : "he") + ".json";
		Path file = dir.resolve(name);
		if (!Files.isRegularFile(file)) {
			return empty("learning content not found: " + file);
		}
		JsonObject root;
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonElement el = JsonParser.parseReader(r);
			if (!el.isJsonObject()) {
				return empty(name + ": top level is not a JSON object");
			}
			root = el.getAsJsonObject();
		} catch (Exception e) {
			return empty(name + " is not valid JSON: " + e.getMessage());
		}
		List<String> problems = new ArrayList<>();
		List<Topic> scheme = topics(root, "scheme", name, problems);
		List<Topic> protocols = topics(root, "protocols", name, problems);
		return new LearnPack(scheme, protocols, problems);
	}

	public List<Topic> scheme() {
		return scheme;
	}

	public List<Topic> protocols() {
		return protocols;
	}

	/** true כשאין שום נושא (קובץ חסר/שבור, או שכל הנושאים נפסלו). */
	public boolean isEmpty() {
		return scheme.isEmpty() && protocols.isEmpty();
	}

	public List<String> problems() {
		return problems;
	}

	private static List<Topic> topics(JsonObject root, String key, String file, List<String> problems) {
		List<Topic> out = new ArrayList<>();
		JsonElement el = root.get(key);
		if (el == null || el.isJsonNull()) {
			problems.add(file + ": missing \"" + key + "\"");
			return out;
		}
		if (!el.isJsonArray()) {
			problems.add(file + ": \"" + key + "\" is not a list");
			return out;
		}
		Set<String> ids = new HashSet<>();
		JsonArray arr = el.getAsJsonArray();
		for (int i = 0; i < arr.size(); i++) {
			String where = file + " " + key + "[" + i + "]";
			if (!arr.get(i).isJsonObject()) {
				problems.add(where + ": not an object, skipped");
				continue;
			}
			JsonObject t = arr.get(i).getAsJsonObject();
			String id = text(t, "id");
			String title = text(t, "title");
			if (id.isEmpty() || title.isEmpty()) {
				problems.add(where + ": no id or title, skipped");
				continue;
			}
			where = file + " " + key + " \"" + id + "\"";
			if (!ids.add(id)) {
				problems.add(where + ": duplicate id, skipped");
				continue;
			}
			List<Section> sections = sections(t.get("sections"), where, problems);
			if (sections.isEmpty()) {
				problems.add(where + ": no sections, skipped");
				continue;
			}
			String source = text(t, "source").toLowerCase(Locale.ROOT);
			if (!source.isEmpty() && !SOURCES.contains(source)) {
				problems.add(where + ": unknown source \"" + source + "\"");
			}
			out.add(new Topic(id, text(t, "mark"), title, text(t, "summary"), source, List.copyOf(sections)));
		}
		return out;
	}

	private static List<Section> sections(JsonElement el, String where, List<String> problems) {
		List<Section> out = new ArrayList<>();
		if (el == null || !el.isJsonArray()) {
			return out;
		}
		for (JsonElement s : el.getAsJsonArray()) {
			if (!s.isJsonObject()) {
				problems.add(where + ": a section is not an object, skipped");
				continue;
			}
			JsonObject o = s.getAsJsonObject();
			String k = text(o, "kind");
			Kind kind;
			try {
				kind = Kind.valueOf(k.toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				problems.add(where + ": unknown section kind \"" + k + "\", shown as list");
				kind = Kind.LIST;
			}
			List<String> items = new ArrayList<>();
			JsonElement it = o.get("items");
			if (it != null && it.isJsonArray()) {
				for (JsonElement x : it.getAsJsonArray()) {
					if (x.isJsonPrimitive() && !x.getAsString().isBlank()) {
						items.add(x.getAsString().strip());
					}
				}
			}
			if (items.isEmpty()) {
				problems.add(where + ": empty section, skipped");
				continue;
			}
			out.add(new Section(kind, text(o, "title"), List.copyOf(items)));
		}
		return out;
	}

	private static String text(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString().strip() : "";
	}
}
