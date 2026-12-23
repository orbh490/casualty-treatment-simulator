package knowledge;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * חבילת הידע הטיפולית: manifest.json ועוד קובץ טקסט לכל מודול, בתיקייה
 * Protocols/knowledge/ (מקומית בלבד, מחוץ ל-git). נטענת פעם אחת בפתיחה,
 * ובתחילת כל סימולציה forInjuries() בונה ממנה את טקסט התרחיש שנשלח ל-Gemini
 * כחלק מההקשר הקבוע.
 */
public final class KnowledgePack {

	public static final Path DEFAULT_DIR = Path.of("Protocols", "knowledge");
	private static final int DEFAULT_BUDGET = 3000;
	/** שם מודול הוא שם קובץ פשוט. בלי זה "../x" ב-manifest היה שולח ל-AI קובץ מחוץ לתיקייה. */
	private static final Pattern MODULE_NAME = Pattern.compile("[\\w-]+");

	/** טקסט התרחיש שנשלח ל-Gemini, ומה שכדאי לדעת עליו. */
	public record Scenario(String text, int estimatedTokens, List<String> modules, List<String> unmappedInjuries,
			boolean debriefTrimmed, boolean overBudget) {
	}

	private final List<String> always;
	private final Map<String, List<String>> injuries;
	private final Map<String, String> modules; // שם מודול -> טקסט מוכן לשליחה
	private final List<String> problems;
	private final int maxScenarioTokens;

	private KnowledgePack(List<String> always, Map<String, List<String>> injuries, Map<String, String> modules,
			List<String> problems, int maxScenarioTokens) {
		this.always = always;
		this.injuries = injuries;
		this.modules = modules;
		this.problems = problems;
		this.maxScenarioTokens = maxScenarioTokens;
	}

	/** חבילה ריקה: המשחק ממשיך כמו קודם, בלי הקשר. */
	public static KnowledgePack empty(String reason) {
		return new KnowledgePack(List.of(), Map.of(), Map.of(), List.of(reason), DEFAULT_BUDGET);
	}

	public static KnowledgePack loadDefault() {
		return load(DEFAULT_DIR);
	}

	/** לא זורק: כל בעיה נרשמת ב-problems(), ומה שכן נטען זמין לשימוש. */
	public static KnowledgePack load(Path dir) {
		Path manifestFile = dir.resolve("manifest.json");
		if (!Files.isRegularFile(manifestFile)) {
			return empty("knowledge pack not found: " + manifestFile);
		}
		JsonObject manifest;
		try (Reader r = Files.newBufferedReader(manifestFile, StandardCharsets.UTF_8)) {
			manifest = JsonParser.parseReader(r).getAsJsonObject();
		} catch (Exception e) {
			return empty("manifest.json is not valid JSON: " + e.getMessage());
		}

		List<String> problems = new ArrayList<>();
		List<String> always = strings(manifest.get("always"));
		Map<String, List<String>> injuries = new LinkedHashMap<>();
		if (manifest.has("injuries") && manifest.get("injuries").isJsonObject()) {
			for (Map.Entry<String, JsonElement> e : manifest.getAsJsonObject("injuries").entrySet()) {
				injuries.put(e.getKey(), strings(e.getValue()));
			}
		} else {
			problems.add("manifest.json has no \"injuries\" map");
		}
		int budget = DEFAULT_BUDGET;
		if (manifest.has("budget") && manifest.getAsJsonObject("budget").has("maxScenarioTokens")) {
			budget = manifest.getAsJsonObject("budget").get("maxScenarioTokens").getAsInt();
		}

		Set<String> needed = new LinkedHashSet<>(always);
		injuries.values().forEach(needed::addAll);
		Map<String, String> modules = new LinkedHashMap<>();
		for (String name : needed) {
			if (!MODULE_NAME.matcher(name).matches()) {
				problems.add("invalid module name: " + name);
				continue;
			}
			Path file = dir.resolve(name + ".txt");
			if (!Files.isRegularFile(file)) {
				problems.add("missing module: " + name + ".txt");
				continue;
			}
			try {
				modules.put(name, clean(Files.readString(file, StandardCharsets.UTF_8)));
			} catch (IOException e) {
				problems.add("cannot read module " + name + ": " + e.getMessage());
			}
		}
		return new KnowledgePack(List.copyOf(always), Collections.unmodifiableMap(injuries),
				Collections.unmodifiableMap(modules), problems, budget);
	}

	public boolean isEmpty() {
		return modules.isEmpty();
	}

	public List<String> problems() {
		return Collections.unmodifiableList(problems);
	}

	public int maxScenarioTokens() {
		return maxScenarioTokens;
	}

	public Set<String> moduleNames() {
		return modules.keySet();
	}

	public int moduleTokens(String module) {
		String text = modules.get(module);
		return text == null ? 0 : estimateTokens(text);
	}

	/** סוגי הפציעה במשחק שאין להם מיפוי ב-manifest. */
	public List<String> unmapped(Collection<String> gameInjuries) {
		List<String> out = new ArrayList<>();
		for (String injury : gameInjuries) {
			if (!injuries.containsKey(injury)) {
				out.add(injury);
			}
		}
		return out;
	}

	/**
	 * טקסט התרחיש: המודולים הקבועים ואחריהם מודול אחד לכל נושא, בסדר קבוע ובלי
	 * כפילויות, כך שהטקסט זהה כל עוד אותם פצועים בזירה. אם עוברים את התקציב,
	 * שורות DEBRIEF יורדות (הן נחוצות רק לתחקיר).
	 */
	public Scenario forInjuries(Collection<String> scenarioInjuries) {
		Set<String> names = new LinkedHashSet<>(always);
		List<String> unmapped = new ArrayList<>();
		for (String injury : new LinkedHashSet<>(scenarioInjuries)) {
			List<String> mods = injuries.get(injury);
			if (mods == null) {
				unmapped.add(injury);
			} else {
				names.addAll(mods);
			}
		}
		names.retainAll(modules.keySet());

		String text = join(names, false);
		boolean trimmed = false;
		if (estimateTokens(text) > maxScenarioTokens) {
			text = join(names, true);
			trimmed = true;
		}
		int tokens = estimateTokens(text);
		return new Scenario(text, tokens, List.copyOf(names), unmapped, trimmed, tokens > maxScenarioTokens);
	}

	/** טקסט מלא, כולל DEBRIEF, לקריאת התחקיר. */
	public String fullText(Collection<String> moduleNames) {
		Set<String> names = new LinkedHashSet<>(moduleNames);
		names.retainAll(modules.keySet());
		return join(names, false);
	}

	private String join(Set<String> names, boolean dropDebrief) {
		StringBuilder sb = new StringBuilder();
		for (String name : names) {
			String text = modules.get(name);
			if (dropDebrief) {
				text = text.replaceAll("(?m)^DEBRIEF:.*(\\R|$)", "");
			}
			sb.append(text.strip()).append("\n\n");
		}
		return sb.toString().strip();
	}

	/**
	 * הערכה גסה בלי רשת: באנגלית בערך 4 תווים לטוקן, ובעברית (שמות הציוד) בערך
	 * טוקן לכל 1.5 תווים. מספיק כדי להזהיר מחריגה; המספר האמיתי מגיע מ-TokenMeter.
	 */
	public static int estimateTokens(String text) {
		int ascii = 0, other = 0;
		for (int i = 0; i < text.length(); i++) {
			if (text.charAt(i) < 128) {
				ascii++;
			} else {
				other++;
			}
		}
		return (int) Math.ceil(ascii / 4.0 + other / 1.5);
	}

	/** מסיר את שורות המטא (@module, @source) שלא עוזרות למודל; @title הופך לכותרת. */
	static String clean(String raw) {
		StringBuilder sb = new StringBuilder();
		for (String line : raw.replace("\r", "").split("\n")) {
			if (line.startsWith("@title ")) {
				sb.append("## ").append(line.substring(7).strip()).append('\n');
			} else if (!line.startsWith("@") && !line.isBlank()) {
				sb.append(line.stripTrailing()).append('\n');
			}
		}
		return sb.toString();
	}

	private static List<String> strings(JsonElement e) {
		List<String> out = new ArrayList<>();
		if (e != null && e.isJsonArray()) {
			e.getAsJsonArray().forEach(x -> out.add(x.getAsString()));
		}
		return out;
	}
}
