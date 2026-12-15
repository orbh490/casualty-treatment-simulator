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

	/** תוצאת התחקיר: טקסט, או כשל עם הודעה קצרה (החלון מציג אז יומן גולמי ו"נסה שוב"). */
	public interface AiDebriefCallback {
		void onReport(String report);

		/** הודעת גיבוי בעברית; מימושים חדשים יכולים לדרוס את הגרסה עם הקוד במקום. */
		void onError(String message);

		/** הגרסה המועדפת: קוד יציב שה-UI מתרגם. ברירת המחדל מעבירה להודעה. */
		default void onError(AiError error, String message) {
			onError(message);
		}
	}

	/** שמות הציוד המדויקים מהמלאי, ממוינים כדי שההקשר יהיה זהה בכל קריאה. */
	private static final TreeSet<String> ITEM_NAMES = new TreeSet<>(new MedicalInventory().getAllItems().keySet());

	// ההקשר הקבוע של קריאת טיפול: נשלח כ-systemInstruction, זהה בכל קריאה (מטמון אוטומטי)
	private static final String TREATMENT_SYSTEM = "אתה מדמה מערכת רפואה דחופה בתרגיל לחובש קרבי. "
			+ "בכל בקשה תקבל את מצב הפצוע ואת מה שהחובש דיווח שעשה, ותחזיר את תוצאת הטיפול. שדות:\n"
			+ "message: in English only, never Hebrew (the game display cannot render Hebrew) - a short "
			+ "description of the patient's new medical state.\n"
			+ "item: שם הפריט מהציוד שבו השתמש החובש, בדיוק כפי שהוא ברשימה, או none אם לא השתמש בפריט.\n"
			+ "bleeding_stopped: האם אחרי הפעולה הזאת אין דימום חיצוני שלא נשלט. אם ב-HISTORY הדימום כבר "
			+ "נשלט (למשל חוסם שהונח) והפעולה הנוכחית לא מבטלת את זה, השאר true. דימום פנימי (bleed_type=internal) "
			+ "לא נעצר בשטח ולכן false.\n"
			+ "stabilized: האם מצב הפצוע התייצב ולא ימשיך להידרדר.\n"
			+ "evacuated: עובדה ולא שיפוט - true בכל פעם שהחובש דיווח שהוא מפנה, מוציא או מעביר את הפצוע "
			+ "מהזירה (גם בניסוח אחר), גם אם הטיפול עד עכשיו שגוי או שיש דימום פעיל. אם הפינוי מוקדם מדי, "
			+ "כתוב את זה ב-message; השיפוט עצמו שייך לתחקיר.\n"
			+ "CASUALTY כולל bleed_type: massive = דימום פורץ/עורקי, minor = דימום קל שנשלט בלחץ ישיר "
			+ "ותחבושת, internal = דימום פנימי, chest-wound = פצע חזה, none = בלי דימום חיצוני. HISTORY הוא מה "
			+ "שהחובש כבר עשה לפצוע הזה; מה שנקבע שם נשאר נכון אלא אם הפעולה החדשה משנה אותו. "
			+ "שורה שמסומנת not evaluated היא תקלת מערכת: הפעולה בוצעה, אבל לא נשפטה.\n"
			+ "duration_seconds: 2-15, not a real medical time - a relative pacing number for how long this "
			+ "action should feel compared to others (a tourniquet is quick, a longer procedure gets more).\n"
			+ "רשימת הציוד: " + String.join(", ", ITEM_NAMES);

	// איך להשתמש במודולים: הם הקובעים, לא הידע הכללי של המודל
	private static final String PROTOCOL_RULES = "PROTOCOL: judge the medic ONLY by the protocol modules below "
			+ "(military casualty-care scheme), not by general medical knowledge. A treatment that is not the "
			+ "module's correct ACTION for this injury, or that matches a CRITICAL_ERRORS line, does not work: "
			+ "bleeding_stopped=false and stabilized=false, and message says in English what went wrong. "
			+ "This rule never applies to evacuated, which only reflects whether the medic reported moving "
			+ "the casualty off the scene. Use bleed_type to pick the module's case: a minor bleed is "
			+ "controlled by direct pressure + personal dressing; a massive limb bleed needs a tourniquet. "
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
			+ "תקבל יומן מקוצר: שורה לכל אירוע (t = שניות מתחילת התרגיל, tx = מה החובש דיווח, result = "
			+ "התוצאה), ובסוף שורת מצב סופי לכל פצוע. כתוב תחקיר מקצועי, קצר וקולע בעברית, כטקסט רגיל בלי "
			+ "סימוני Markdown (בלי ** ובלי #). מבנה קבוע, ארבע כותרות בדיוק ובסדר הזה, כל אחת בשורה משלה "
			+ "ומתחתיה 1-4 שורות שמתחילות ב-\"- \":\n"
			+ "נקודות לשימור\nנקודות לשיפור\nטריאז' וסדר פינוי\nטעויות קריטיות מול הפרוטוקול\n"
			+ "בטריאז' העריך האם סדר הטיפול והפינוי התאים לחומרת הפציעות (פינוי פצוע קל לפני פצוע קריטי "
			+ "שמדמם הוא טעות). אם אין טעויות קריטיות כתוב \"לא נמצאו\".\n"
			+ "כללים מחייבים:\n"
			+ "- t הוא תמיד שניות מתחילת התרגיל. כתוב זמן רק בצורה \"t=45 שניות\", אף פעם לא \"דקה 45\" ולא \"0:45\".\n"
			+ "- הסתמך רק על מה שכתוב ביומן. אל תמציא פעולות, מחדלים או טעויות. מה שכתוב ב-tx (למשל "
			+ "\"רושם את השעה\") בוצע.\n"
			+ "- שורה עם NOT-EVALUATED היא תקלת תקשורת של המערכת: הפעולה בוצעה ולא נשפטה. אל תייחס "
			+ "אותה לחובש ואל תסיק ממנה שהפעולה לא נעשתה.\n"
			+ "- bleed_after הוא מצב הדימום אחרי הפעולה. אחרי שדימום נשלט הוא נשאר נשלט, אלא אם כתוב אחרת.\n"
			+ "- כתוב בעברית תקנית ובדוק כל מילה. מונחים: דימום, דימומים, חוסם עורקים, קריטי, טריאז', "
			+ "פינוי, נתיב אוויר, הלם.";

	// בתחקיר המודולים המלאים (כולל DEBRIEF), גם אם בקריאות הטיפול הורדו שורות התחקיר
	private static final String DEBRIEF_PROTOCOL_RULES = "שפוט אך ורק לפי מודולי הפרוטוקול שלהלן (סכמת הטיפול "
			+ "הצבאית) ולא לפי ידע רפואי כללי: CRITICAL_ERRORS הן הטעויות הקריטיות, TIME הם יעדי הזמן "
			+ "בשניות, ו-DEBRIEF הן הנקודות לבדיקה. שמות הציוד הם שמות המלאי במשחק.";

	private static volatile String debriefSystem = DEBRIEF_SYSTEM;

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

	/**
	 * treatmentText: מודולי התרחיש לקריאות הטיפול (אולי בלי שורות DEBRIEF);
	 * debriefText: אותם מודולים במלואם, לתחקיר.
	 */
	public static void setScenarioKnowledge(String treatmentText, String debriefText) {
		treatmentSystem = treatmentText == null || treatmentText.isBlank() ? TREATMENT_SYSTEM
				: TREATMENT_SYSTEM + "\n\n" + PROTOCOL_RULES + "\n\n" + treatmentText;
		debriefSystem = debriefText == null || debriefText.isBlank() ? DEBRIEF_SYSTEM
				: DEBRIEF_SYSTEM + "\n\n" + DEBRIEF_PROTOCOL_RULES + "\n\n" + debriefText;
	}

	public static void processTreatment(Patient patient, String treatment, MedicalInventory inventory,
			DoubleConsumer onDurationKnown, AiCallback callback) {
		if (treatment == null || treatment.isBlank()) {
			return; // טיפול ריק לא נשלח
		}
		if (!IN_FLIGHT.add(patient.getId())) {
			onDurationKnown.accept(2.0);
			// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
			callback.onResult(AiTreatmentOutcome.notEvaluated(AiError.BUSY,
					"Still evaluating the previous treatment for this casualty."));
			return;
		}
		AiCallback done = outcome -> {
			patient.recordTreatment(treatment, outcome); // לפני השחרור, כדי שהקריאה הבאה תראה אותו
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
			callback.onResult(AiTreatmentOutcome.notEvaluated(AiError.DISABLED,
					"AI is off - treatment logged but not evaluated."));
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
				callback.onResult(AiTreatmentOutcome
						.notEvaluated(AiError.RATE_LIMIT, "AI quota reached - wait a minute and report the treatment again."));
			} catch (Exception e) {
				System.out.println("שגיאה בתקשורת מול ה-API:");
				e.printStackTrace();
				// חייבים לקרוא ל-callback גם בכישלון - אחרת המשחק פשוט "בולע" את הטיפול
				// בשקט והשחקן לא מבין שהוא צריך לנסות שוב
				// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
				callback.onResult(
						AiTreatmentOutcome.notEvaluated(AiError.from(e), "AI communication error - please try again in a moment."));
			}
		}).start();
	}

	public static void generateDebrief(String eventLog, AiDebriefCallback callback) {
		if (!aiEnabled) {
			callback.onReport("התרגיל רץ בלי AI, ולכן אין תחקיר אוטומטי. יומן האירועים:\n\n" + eventLog);
			return;
		}
		new Thread(() -> {
			try {
				// תחקיר עם כמה פצועים בעברית יכול להגיע ל-1,000 טוקנים; קריאה אחת לתרגיל
				String report = new GeminiClient().generate(
						new GeminiClient.Request("debrief", debriefSystem, eventLog, null, 1500, 0.4));
				callback.onReport(report.strip());
			} catch (GeminiClient.RateLimitException e) {
				callback.onError(AiError.RATE_LIMIT, "מכסת ה-AI נוצלה כרגע, נסה שוב בעוד דקה");
			} catch (Exception e) {
				System.out.println("שגיאה בתחקיר: " + e);
				callback.onError(AiError.from(e), "לא התקבל תחקיר מה-AI");
			}
		}, "debrief").start();
	}
}
