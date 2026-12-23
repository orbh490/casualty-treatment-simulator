package network;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleConsumer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import i18n.Lang;
import model.AiTreatmentOutcome;
import model.MedicalInventory;
import model.Patient;

/**
 * הקריאות לבינה המלאכותית: שיפוט טיפול ותחקיר. כל קריאה רצה ב-thread משלה, והתוצאה
 * (או הכשל) תמיד חוזרת ב-callback. תוכן הפרומפטים נמצא ב-Prompts.
 */
public class AiTreatmentService {

	// ממשק שמאפשר למנוע המשחק "להקשיב" לתשובה שתחזור מהשרת
	public interface AiCallback {
		void onResult(AiTreatmentOutcome outcome);
	}

	/** תוצאת התחקיר: טקסט, או קוד תקלה שהחלון מתרגם (ומציג יומן ו"נסה שוב"). */
	public interface AiDebriefCallback {
		void onReport(String report);

		void onError(AiError error);
	}

	/** משך הטיפול המוצג כשהטיפול לא נשפט בכלל, ומשך ברירת המחדל וגבולותיו כשנשפט. */
	private static final double UNJUDGED_SECONDS = 2.0, DEFAULT_SECONDS = 5.0, MIN_SECONDS = 2, MAX_SECONDS = 15;

	/** שפת ה-message בתשובות הטיפול (נקבעת בפתיחה ובכל החלפת שפה בתפריט). */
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
				: "\n\n" + Prompts.PROTOCOL_RULES + "\n\n" + treatmentText;
		debriefKnowledge = debriefText == null || debriefText.isBlank() ? ""
				: "\n\n" + Prompts.DEBRIEF_PROTOCOL_RULES + "\n\n" + debriefText;
	}

	static String treatmentSystem(Lang lang) {
		return Prompts.TREATMENT_SYSTEM + treatmentKnowledge + "\n\n" + Prompts.messageLanguageRule(lang);
	}

	static String debriefSystemWithKnowledge(Lang lang) {
		return Prompts.debriefSystem(lang) + debriefKnowledge;
	}

	/**
	 * שולח טיפול לשיפוט. נקרא מה-thread של המנוע; שני ה-callbacks נקראים מ-thread אחר
	 * (או מיד, כשלא פונים לשרת). onDurationKnown מקבל את משך הטיפול לתצוגה.
	 */
	public static void processTreatment(Patient patient, String treatment, MedicalInventory inventory,
			DoubleConsumer onDurationKnown, AiCallback callback) {
		if (treatment == null || treatment.isBlank()) {
			return; // טיפול ריק לא נשלח
		}
		if (!IN_FLIGHT.add(patient)) {
			onDurationKnown.accept(UNJUDGED_SECONDS);
			callback.onResult(AiTreatmentOutcome.notEvaluated(AiError.BUSY,
					"Still evaluating the previous treatment for this casualty."));
			return;
		}
		AiCallback done = outcome -> {
			patient.recordTreatment(treatment, outcome); // לפני השחרור, כדי שהקריאה הבאה תראה אותו
			IN_FLIGHT.remove(patient);
			callback.onResult(outcome);
		};
		if (!aiEnabled) {
			onDurationKnown.accept(UNJUDGED_SECONDS);
			done.onResult(AiTreatmentOutcome.notEvaluated(AiError.DISABLED,
					"AI is off - treatment logged but not evaluated."));
			return;
		}
		Lang lang = messageLanguage;
		// מצב הפצוע נקרא כאן, ב-thread שמשנה אותו, ולא באמצע עדכון מתוך ה-thread של הרשת
		String userText = "CASUALTY: " + patient.toAiLine() + "\nMEDIC REPORTED: " + treatment;
		new Thread(() -> done.onResult(judge(userText, inventory, lang, onDurationKnown)), "treatment").start();
	}

	/** קריאה אחת לשרת. לא זורק: כל כשל חוזר כתוצאה "לא נשפט", כדי שהטיפול לא ייבלע בשקט. */
	private static AiTreatmentOutcome judge(String userText, MedicalInventory inventory, Lang lang,
			DoubleConsumer onDurationKnown) {
		long startMs = System.currentTimeMillis();
		try {
			// עברית צורכת יותר טוקנים לאותו משפט
			String json = new GeminiClient().generate(new GeminiClient.Request("treatment", treatmentSystem(lang),
					userText, Prompts.TREATMENT_SCHEMA, lang == Lang.HE ? 400 : 256, 0.2));
			JsonObject result = JsonParser.parseString(json).getAsJsonObject();

			String message = result.get("message").getAsString();
			String usedItem = result.get("item").getAsString();
			boolean bleedingStopped = flag(result, "bleeding_stopped");
			boolean stabilized = flag(result, "stabilized");
			boolean evacuated = flag(result, "evacuated");
			double durationSeconds = result.has("duration_seconds")
					? Math.clamp(result.get("duration_seconds").getAsDouble(), MIN_SECONDS, MAX_SECONDS)
					: DEFAULT_SECONDS;
			onDurationKnown.accept(durationSeconds);

			System.out.println("סטטוס: " + message);
			System.out.println("פריט שנעשה בו שימוש: " + usedItem);

			// בדיקת מלאי
			if (!usedItem.equals("none")) {
				if (inventory.useItem(usedItem)) {
					System.out.println("הפריט " + usedItem + " הופחת מהמלאי.");
				} else {
					message = lang == Lang.HE ? "אין לך " + usedItem.replace('_', ' ') + " בתיק, ולכן הטיפול לא בוצע."
							: "You don't have that item in your kit, so the treatment was not given.";
					bleedingStopped = false;
				}
			}

			// ממתינים עד שחלף זמן הטיפול היחסי שה-AI קבע (מעבר לזמן התקשורת האמיתי עצמו)
			// כדי שפס הטעינה בזירה ירגיש כמו משך טיפול שונה לכל פעולה
			long remainingMs = (long) (durationSeconds * 1000) - (System.currentTimeMillis() - startMs);
			if (remainingMs > 0) {
				Thread.sleep(remainingMs);
			}
			return new AiTreatmentOutcome(message, usedItem, bleedingStopped, stabilized, evacuated);
		} catch (GeminiClient.RateLimitException e) {
			System.out.println("[GEMINI] " + e.getMessage());
			return AiTreatmentOutcome.notEvaluated(AiError.RATE_LIMIT,
					"AI quota reached - wait a minute and report the treatment again.");
		} catch (Exception e) {
			System.out.println("שגיאה בתקשורת מול ה-API: " + e);
			return AiTreatmentOutcome.notEvaluated(AiError.from(e),
					"AI communication error - please try again in a moment.");
		}
	}

	private static boolean flag(JsonObject o, String key) {
		return o.has(key) && o.get(key).getAsBoolean();
	}

	/** תחקיר בשפה שנבחרה, עם הכותרות של Prompts.debriefHeadings(lang). */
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
			} catch (Exception e) {
				System.out.println("שגיאה בתחקיר: " + e);
				callback.onError(AiError.from(e));
			}
		}, "debrief").start();
	}
}
