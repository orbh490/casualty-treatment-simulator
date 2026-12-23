package network;

import java.util.function.DoubleConsumer;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.TreeSet;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import i18n.Lang;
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
			+ "message: a short description of the patient's new medical state, in the MESSAGE LANGUAGE "
			+ "given at the end.\n"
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

	/** B1: הוראת השפה של message, בסוף ההקשר (אחרי המודולים) כדי שתגבר. */
	private static String messageLanguageRule(Lang lang) {
		return lang == Lang.HE
				? "MESSAGE LANGUAGE: Hebrew only. Not a single English word, letter or abbreviation in message. "
						+ "Name equipment in plain Hebrew words, never the inventory key with underscores "
						+ "(write \"חוסם עורקים\", not \"חוסם_עורקים\"). The item field still uses the exact key."
				: "MESSAGE LANGUAGE: English only. Not a single Hebrew word in message. Name equipment by its "
						+ "plain English name (tourniquet, personal dressing, Asherman seal...), never the Hebrew "
						+ "inventory key. The item field still uses the exact Hebrew key.";
	}

	// איך להשתמש במודולים: הם הקובעים, לא הידע הכללי של המודל
	private static final String PROTOCOL_RULES = "PROTOCOL: judge the medic ONLY by the protocol modules below "
			+ "(military casualty-care scheme), not by general medical knowledge. A treatment that is not the "
			+ "module's correct ACTION for this injury, or that matches a CRITICAL_ERRORS line, does not work: "
			+ "bleeding_stopped=false and stabilized=false, and message says what went wrong. "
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

	/** B2: ארבע הכותרות הקבועות של התחקיר, לפי הסדר. ה-UI מפרק את הדוח לפיהן. */
	public static List<String> debriefHeadings(Lang lang) {
		return lang == Lang.HE
				? List.of("נקודות לשימור", "נקודות לשיפור", "טריאז' וסדר פינוי", "טעויות קריטיות מול הפרוטוקול")
				: List.of("What went well", "What to improve", "Triage and evacuation order",
						"Critical errors against the protocol");
	}

	/** מה כותבים מתחת לכותרת הטעויות הקריטיות כשאין כאלה. */
	public static String debriefNoneFound(Lang lang) {
		return lang == Lang.HE ? "לא נמצאו" : "None found";
	}

	private static String debriefSystem(Lang lang) {
		String headings = String.join("\n", debriefHeadings(lang));
		if (lang == Lang.HE) {
			return "אתה מדריך רפואה צבאית בכיר המעביר תחקיר לחובש בסיום תרגיל אר\"ן. "
					+ "תקבל יומן מקוצר: שורה לכל אירוע (t = שניות מתחילת התרגיל, tx = מה החובש דיווח, result = "
					+ "התוצאה), ובסוף שורת מצב סופי לכל פצוע. כתוב תחקיר מקצועי, קצר וקולע בעברית, כטקסט רגיל בלי "
					+ "סימוני Markdown (בלי ** ובלי #). מבנה קבוע, ארבע כותרות בדיוק ובסדר הזה, כל אחת בשורה משלה "
					+ "ומתחתיה 1-4 שורות שמתחילות ב-\"- \" (גם ברשימת סדר פינוי - בלי מספור):\n" + headings + "\n"
					+ "בטריאז' העריך האם סדר הטיפול והפינוי התאים לחומרת הפציעות (פינוי פצוע קל לפני פצוע קריטי "
					+ "שמדמם הוא טעות). אם אין טעויות קריטיות כתוב \"" + debriefNoneFound(lang) + "\".\n"
					+ "כללים מחייבים:\n"
					+ "- t הוא תמיד שניות מתחילת התרגיל. כתוב זמן רק בצורה \"t=45 שניות\", אף פעם לא \"דקה 45\" ולא \"0:45\".\n"
					+ "- הסתמך רק על מה שכתוב ביומן. אל תמציא פעולות, מחדלים או טעויות. מה שכתוב ב-tx (למשל "
					+ "\"רושם את השעה\") בוצע.\n"
					+ "- שורה עם NOT-EVALUATED היא תקלת תקשורת של המערכת: הפעולה בוצעה ולא נשפטה. אל תייחס "
					+ "אותה לחובש ואל תסיק ממנה שהפעולה לא נעשתה.\n"
					+ "- bleed_after הוא מצב הדימום אחרי הפעולה. אחרי שדימום נשלט הוא נשאר נשלט, אלא אם כתוב אחרת.\n"
					+ "- עברית בלבד: אל תעתיק מהיומן מילים באנגלית (bleed_after, EVACUATED, RED וכו') - תרגם אותן. "
					+ "שמות הפצועים בתעתיק עברי (Alpha = אלפא, Bravo = בראבו, Charlie = צ'רלי, Delta = דלתא). "
					+ "ציוד במילים רגילות, בלי קווים תחתונים. היוצא מן הכלל היחיד: \"t=\" בזמנים.\n"
					+ "- כתוב בעברית תקנית ובדוק כל מילה. מונחים: דימום, דימומים, חוסם עורקים, קריטי, טריאז', "
					+ "פינוי, נתיב אוויר, הלם, מדבקת אשרמן.";
		}
		return "You are a senior military medicine instructor giving a debrief to a combat medic after a "
				+ "mass-casualty exercise. You get a compact log: one line per event (t = seconds from the start, "
				+ "tx = what the medic reported, in Hebrew; result = the outcome), then one final-state line per "
				+ "casualty. Write a professional, short and to-the-point debrief in English, as plain text with "
				+ "no Markdown (no ** and no #). Fixed structure: exactly these four headings, in this order, each "
				+ "on its own line, with 1-4 lines under each starting with \"- \" (also for an evacuation order - "
				+ "never numbered lines):\n" + headings + "\n"
				+ "Under triage, judge whether the order of treatment and evacuation matched the severity "
				+ "(evacuating a minor casualty before a bleeding critical one is an error). If there are no "
				+ "critical errors write \"" + debriefNoneFound(lang) + "\".\n"
				+ "Mandatory rules:\n"
				+ "- t is always seconds from the start. Write times only as \"t=45 s\", never as minutes or 0:45.\n"
				+ "- Rely only on the log. Do not invent actions, omissions or errors. Whatever tx says was done.\n"
				+ "- A NOT-EVALUATED line is a system communication error: the action was done but not judged. "
				+ "Do not blame the medic and do not conclude the action was not done.\n"
				+ "- bleed_after is the bleeding state after the action. Once controlled it stays controlled "
				+ "unless the log says otherwise.\n"
				+ "- English only: translate every Hebrew word from the log (tx, equipment keys) into plain "
				+ "English; never copy Hebrew text or underscore keys. Casualties keep their names (Alpha, Bravo...).";
	}

	// בתחקיר המודולים המלאים (כולל DEBRIEF), גם אם בקריאות הטיפול הורדו שורות התחקיר
	private static final String DEBRIEF_PROTOCOL_RULES = "שפוט אך ורק לפי מודולי הפרוטוקול שלהלן (סכמת הטיפול "
			+ "הצבאית) ולא לפי ידע רפואי כללי: CRITICAL_ERRORS הן הטעויות הקריטיות, TIME הם יעדי הזמן "
			+ "בשניות, ו-DEBRIEF הן הנקודות לבדיקה. שמות הציוד הם שמות המלאי במשחק.";

	/** B1: שפת ה-message בתשובות הטיפול. EN עד שה-HUD יודע להציג עברית. */
	private static volatile Lang messageLanguage = Lang.EN;

	public static void setLanguage(Lang lang) {
		messageLanguage = lang == null ? Lang.EN : lang;
	}

	public static Lang language() {
		return messageLanguage;
	}

	private static volatile String debriefKnowledge = "";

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
	private static volatile String treatmentKnowledge = "";

	/**
	 * פצועים שיש להם קריאת טיפול פתוחה - לא שולחים עוד אחת עד שהיא חוזרת. לפי הפצוע
	 * עצמו ולא לפי שמו: ל-Alpha של תרגיל חדש אין קשר לקריאה שנשארה מהתרגיל הקודם.
	 */
	private static final Set<Patient> IN_FLIGHT = ConcurrentHashMap.newKeySet();

	/**
	 * treatmentText: מודולי התרחיש לקריאות הטיפול (אולי בלי שורות DEBRIEF);
	 * debriefText: אותם מודולים במלואם, לתחקיר.
	 */
	public static void setScenarioKnowledge(String treatmentText, String debriefText) {
		treatmentKnowledge = treatmentText == null || treatmentText.isBlank() ? ""
				: "\n\n" + PROTOCOL_RULES + "\n\n" + treatmentText;
		debriefKnowledge = debriefText == null || debriefText.isBlank() ? ""
				: "\n\n" + DEBRIEF_PROTOCOL_RULES + "\n\n" + debriefText;
	}

	static String treatmentSystem(Lang lang) {
		return TREATMENT_SYSTEM + treatmentKnowledge + "\n\n" + messageLanguageRule(lang);
	}

	static String debriefSystemWithKnowledge(Lang lang) {
		return debriefSystem(lang) + debriefKnowledge;
	}

	public static void processTreatment(Patient patient, String treatment, MedicalInventory inventory,
			DoubleConsumer onDurationKnown, AiCallback callback) {
		if (treatment == null || treatment.isBlank()) {
			return; // טיפול ריק לא נשלח
		}
		if (!IN_FLIGHT.add(patient)) {
			onDurationKnown.accept(2.0);
			// הודעה זו מוצגת בפאנל ה-AI ב-HUD (Lemur, פונט בלי גליפים בעברית) - חייבת אנגלית
			callback.onResult(AiTreatmentOutcome.notEvaluated(AiError.BUSY,
					"Still evaluating the previous treatment for this casualty."));
			return;
		}
		AiCallback done = outcome -> {
			patient.recordTreatment(treatment, outcome); // לפני השחרור, כדי שהקריאה הבאה תראה אותו
			IN_FLIGHT.remove(patient);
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
		Lang lang = messageLanguage;
		new Thread(() -> {
			try {
				String userText = "CASUALTY: " + patient.toAiLine() + "\nMEDIC REPORTED: " + treatment;
				// עברית צורכת יותר טוקנים לאותו משפט
				String json = new GeminiClient().generate(new GeminiClient.Request("treatment", treatmentSystem(lang),
						userText, TREATMENT_SCHEMA, lang == Lang.HE ? 400 : 256, 0.2));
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
					message = lang == Lang.HE ? "אין לך " + usedItem.replace('_', ' ') + " בתיק, ולכן הטיפול לא בוצע."
							: "You don't have that item in your kit, so the treatment was not given.";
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

	/** תחקיר בעברית (ההתנהגות הקיימת). */
	public static void generateDebrief(String eventLog, AiDebriefCallback callback) {
		generateDebrief(eventLog, Lang.HE, callback);
	}

	/** B2: תחקיר בשפה שנבחרה, עם הכותרות של debriefHeadings(lang). */
	public static void generateDebrief(String eventLog, Lang lang, AiDebriefCallback callback) {
		if (!aiEnabled) {
			callback.onReport((lang == Lang.HE ? "התרגיל רץ בלי AI, ולכן אין תחקיר אוטומטי. יומן האירועים:"
					: "The exercise ran without AI, so there is no automatic debrief. Event log:") + "\n\n" + eventLog);
			return;
		}
		new Thread(() -> {
			try {
				// תחקיר עם כמה פצועים בעברית יכול להגיע ל-1,000 טוקנים; קריאה אחת לתרגיל
				String report = new GeminiClient().generate(
						new GeminiClient.Request("debrief", debriefSystemWithKnowledge(lang), eventLog, null,
								lang == Lang.HE ? 1500 : 1000, 0.4));
				callback.onReport(report.strip());
			} catch (GeminiClient.RateLimitException e) {
				callback.onError(AiError.RATE_LIMIT, lang == Lang.HE ? "מכסת ה-AI נוצלה כרגע, נסה שוב בעוד דקה"
						: "AI quota reached, try again in a minute");
			} catch (Exception e) {
				System.out.println("שגיאה בתחקיר: " + e);
				callback.onError(AiError.from(e), lang == Lang.HE ? "לא התקבל תחקיר מה-AI" : "No debrief from the AI");
			}
		}, "debrief").start();
	}
}
