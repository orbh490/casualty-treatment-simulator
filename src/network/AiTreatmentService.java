package network;

import java.util.function.DoubleConsumer;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.TreeSet;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import model.AiTreatmentOutcome;
import model.MedicalInventory;
import model.Patient;

/** מחלקה האחראית על תוכן הפרומפטים מול הבינה המלאכותית (טיפול ותחקיר) **/
public class AiTreatmentService {

	// ממשק שמאפשר למנוע המשחק "להקשיב" לתשובה שתחזור מהשרת
	public interface AiCallback {
		void onResult(AiTreatmentOutcome outcome);
	}

	public interface AiDebriefCallback {
		void onResult(String report);
	}

	/** שמות הציוד המדויקים מהמלאי, ממוינים כדי שההקשר יהיה זהה בכל קריאה. */
	private static final TreeSet<String> ITEM_NAMES = new TreeSet<>(new MedicalInventory().getAllItems().keySet());

	// ההקשר הקבוע של קריאת טיפול: נשלח כ-systemInstruction, זהה בכל קריאה (מטמון אוטומטי)
	private static final String TREATMENT_SYSTEM = "אתה מדמה מערכת רפואה דחופה בתרגיל לחובש קרבי. "
			+ "בכל בקשה תקבל את מצב הפצוע ואת מה שהחובש דיווח שעשה, ותחזיר את תוצאת הטיפול. שדות:\n"
			+ "message: in English only, never Hebrew (the game display cannot render Hebrew) - a short "
			+ "description of the patient's new medical state.\n"
			+ "item: שם הפריט מהציוד שבו השתמש החובש, בדיוק כפי שהוא ברשימה, או none אם לא השתמש בפריט.\n"
			+ "bleeding_stopped: האם הטיפול עצר דימום פעיל.\n"
			+ "stabilized: האם מצב הפצוע התייצב ולא ימשיך להידרדר.\n"
			+ "evacuated: true רק אם החובש דיווח במפורש שהוא מפנה, מוציא או מעביר את הפצוע מהזירה "
			+ "(גם בניסוח אחר שמעיד על כך).\n"
			+ "duration_seconds: 2-15, not a real medical time - a relative pacing number for how long this "
			+ "action should feel compared to others (a tourniquet is quick, a longer procedure gets more).\n"
			+ "רשימת הציוד: " + String.join(", ", ITEM_NAMES);

	// איך להשתמש במודולים: הם הקובעים, לא הידע הכללי של המודל
	private static final String PROTOCOL_RULES = "PROTOCOL: judge the medic ONLY by the protocol modules below "
			+ "(military casualty-care scheme), not by general medical knowledge. A treatment that is not the "
			+ "module's correct ACTION for this injury, or that matches a CRITICAL_ERRORS line, does not work: "
			+ "bleeding_stopped=false and stabilized=false, and message says in English what went wrong. "
			+ "bleeding_stopped=true only when the module says that action controls this bleed. "
			+ "Item names in the modules are the exact inventory names.";

	private static final JsonObject TREATMENT_SCHEMA = treatmentSchema();

	private static JsonObject treatmentSchema() {
		JsonObject props = new JsonObject();
		props.add("message", type("STRING"));
		JsonObject item = type("STRING");
		JsonArray names = new JsonArray();
		names.add("none");
		ITEM_NAMES.forEach(names::add);
		item.add("enum", names); // רק שמות קיימים, אז אין יותר "פריט שלא קיים בתיק" בגלל ניסוח
		props.add("item", item);
		props.add("bleeding_stopped", type("BOOLEAN"));
		props.add("stabilized", type("BOOLEAN"));
		props.add("evacuated", type("BOOLEAN"));
		props.add("duration_seconds", type("INTEGER"));
		JsonArray order = new JsonArray();
		for (Map.Entry<String, ?> e : props.entrySet()) {
			order.add(e.getKey());
		}
		JsonObject schema = type("OBJECT");
		schema.add("properties", props);
		schema.add("required", order.deepCopy());
		schema.add("propertyOrdering", order);
		return schema;
	}

	private static JsonObject type(String t) {
		JsonObject o = new JsonObject();
		o.addProperty("type", t);
		return o;
	}

	private static final String DEBRIEF_SYSTEM = "אתה מדריך רפואה צבאית בכיר המעביר תחקיר לחובש בסיום תרגיל אר\"ן. "
			+ "תקבל את יומן הפעולות שהחובש ביצע, כולל זמנים ומצבי הפצועים. "
			+ "כתוב תחקיר מקצועי, קצר וקולע בעברית. הצג נקודות לשימור, נקודות לשיפור, "
			+ "והערך האם סדר הקדימויות (טריאז') של החובש היה נכון - כולל האם סדר הפינוי של הפצועים "
			+ "מהזירה (מי פונה ומתי) התאים לחומרת הפציעה שלהם (למשל: פינוי פצוע קל לפני פצוע קריטי "
			+ "שדימם הוא טעות שיש לציין).";

	/** false כשהשחקן בחר במסך הפתיחה "המשך בלי AI": לא פונים לשרת בכלל. */
	private static volatile boolean aiEnabled = true;

	public static void setAiEnabled(boolean enabled) {
		aiEnabled = enabled;
	}

	/**
	 * ההקשר הקבוע של התרחיש הנוכחי: הוראות הטיפול ועוד מודולי חבילת הידע של
	 * הפצועים בזירה. נבנה פעם אחת ב-startSimulation ונשלח זהה בכל קריאת טיפול,
	 * כך שהמטמון האוטומטי של Gemini יכול לחסוך את רובו.
	 */
	private static volatile String treatmentSystem = TREATMENT_SYSTEM;

	/** פצועים שיש להם קריאת טיפול פתוחה - לא שולחים עוד אחת עד שהיא חוזרת. */
	private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();

	public static void setScenarioKnowledge(String knowledgeText) {
		treatmentSystem = knowledgeText == null || knowledgeText.isBlank() ? TREATMENT_SYSTEM
				: TREATMENT_SYSTEM + "\n\n" + PROTOCOL_RULES + "\n\n" + knowledgeText;
	}

	public static void processTreatment(Patient patient, String treatment, MedicalInventory inventory,
			DoubleConsumer onDurationKnown, AiCallback callback) {
		if (treatment == null || treatment.isBlank()) {
			return; // טיפול ריק לא נשלח
		}
		if (!IN_FLIGHT.add(patient.getId())) {
			onDurationKnown.accept(2.0);
			// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
			callback.onResult(new AiTreatmentOutcome("Still evaluating the previous treatment for this casualty.",
					"none", false, false, false));
			return;
		}
		AiCallback done = outcome -> {
			IN_FLIGHT.remove(patient.getId());
			callback.onResult(outcome);
		};
		runTreatment(patient, treatment, inventory, onDurationKnown, done);
	}

	private static void runTreatment(Patient patient, String treatment, MedicalInventory inventory,
			DoubleConsumer onDurationKnown, AiCallback callback) {
		if (!aiEnabled) {
			onDurationKnown.accept(2.0);
			// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
			callback.onResult(new AiTreatmentOutcome("AI is off - treatment logged but not evaluated.", "none",
					false, false, false));
			return;
		}
		long startMs = System.currentTimeMillis();
		new Thread(() -> {
			try {
				String userText = "CASUALTY: " + patient.toAiLine() + "\nMEDIC REPORTED: " + treatment;
				String json = new GeminiClient().generate(new GeminiClient.Request("treatment", treatmentSystem,
						userText, TREATMENT_SCHEMA, 256, 0.2));
				JsonObject result = JsonParser.parseString(json).getAsJsonObject();

				String message = result.get("message").getAsString();
				String usedItem = result.get("item").getAsString();
				boolean bleedingStopped = result.has("bleeding_stopped") && result.get("bleeding_stopped").getAsBoolean();
				boolean stabilized = result.has("stabilized") && result.get("stabilized").getAsBoolean();
				boolean evacuated = result.has("evacuated") && result.get("evacuated").getAsBoolean();
				double durationSeconds = result.has("duration_seconds")
						? Math.max(2, Math.min(15, result.get("duration_seconds").getAsDouble()))
						: 5.0;
				onDurationKnown.accept(durationSeconds);

				System.out.println("סטטוס: " + message);
				System.out.println("פריט שנעשה בו שימוש: " + usedItem);

				// בדיקת מלאי
				if (!usedItem.equals("none") && inventory.hasItem(usedItem)) {
					inventory.useItem(usedItem);
					System.out.println("הפריט " + usedItem + " הופחת מהמלאי.");
				} else if (!usedItem.equals("none")) {
					// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
					message = "Error: you don't have '" + usedItem + "' in your kit! Treatment was not administered.";
					bleedingStopped = false;
				}

				// ממתינים עד שחלף זמן הטיפול היחסי שה-AI קבע (מעבר לזמן התקשורת האמיתי עצמו)
				// כדי שפס הטעינה בזירה ירגיש כמו משך טיפול שונה לכל פעולה
				long remainingMs = (long) (durationSeconds * 1000) - (System.currentTimeMillis() - startMs);
				if (remainingMs > 0) {
					Thread.sleep(remainingMs);
				}

				callback.onResult(new AiTreatmentOutcome(message, usedItem, bleedingStopped, stabilized, evacuated));

			} catch (GeminiClient.RateLimitException e) {
				System.out.println("[GEMINI] " + e.getMessage());
				// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
				callback.onResult(new AiTreatmentOutcome(
						"AI quota reached - wait a minute and report the treatment again.", "none", false, false, false));
			} catch (Exception e) {
				System.out.println("שגיאה בתקשורת מול ה-API:");
				e.printStackTrace();
				// חייבים לקרוא ל-callback גם בכישלון - אחרת המשחק פשוט "בולע" את הטיפול
				// בשקט והשחקן לא מבין שהוא צריך לנסות שוב
				// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
				callback.onResult(
						new AiTreatmentOutcome("AI communication error - please try again in a moment.", "none",
								false, false, false));
			}
		}).start();
	}

	public static void generateDebrief(String eventLog, AiDebriefCallback callback) {
		if (!aiEnabled) {
			callback.onResult("התרגיל רץ בלי AI, ולכן אין תחקיר אוטומטי. יומן האירועים:\n\n" + eventLog);
			return;
		}
		new Thread(() -> {
			try {
				String report = new GeminiClient().generate(
						new GeminiClient.Request("debrief", DEBRIEF_SYSTEM, "נתוני האירוע:\n" + eventLog, null, 1024, 0.4));
				callback.onResult(report);
			} catch (GeminiClient.RateLimitException e) {
				callback.onResult("מכסת ה-AI נוצלה כרגע, ולכן לא ניתן לכתוב תחקיר. נסה שוב בעוד דקה.");
			} catch (Exception e) {
				System.out.println("שגיאה בתחקיר: " + e);
				callback.onResult("שגיאה בתקשורת מול השרת במהלך התחקיר.");
			}
		}).start();
	}
}
