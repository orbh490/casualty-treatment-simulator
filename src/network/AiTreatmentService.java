package network;

import java.util.function.DoubleConsumer;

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

	public static void processTreatment(Patient patient, String treatment, MedicalInventory inventory,
			DoubleConsumer onDurationKnown, AiCallback callback) {
		long startMs = System.currentTimeMillis();
		new Thread(() -> {
			try {
				String prompt = "אתה מדמה מערכת רפואה דחופה. מצב הפצוע: " + patient.getStatusText() + ". החובש דיווח: "
						+ treatment + ". החזר אך ורק טקסט בפורמט JSON עם השדות: "
						+ "'message' (IMPORTANT: this field MUST be written entirely in English, never Hebrew - "
						+ "a short description of the patient's new medical state), "
						+ "'item' (שם הפריט בו השתמש החובש, או 'none' אם אין כזה), "
						+ "'bleeding_stopped' (true/false - האם הטיפול עצר דימום פעיל), "
						+ "'stabilized' (true/false - האם מצב הפצוע התייצב ולא ימשיך להידרדר), "
						+ "'evacuated' (true/false - true אך ורק אם החובש דיווח בפירוש שהוא מפנה/מוציא/מעביר את "
						+ "הפצוע מהזירה, גם אם לא מילה מדויקת אלא ניסוח שמעיד על כך), "
						+ "'duration_seconds' (integer 2-15 - NOT a real medical time estimate, just a relative "
						+ "pacing number for how long this specific reported action should feel like it takes "
						+ "compared to other treatments - e.g. applying a tourniquet is quick, a longer/more "
						+ "involved procedure should get a higher number). "
						+ "רשימת הציוד: [חוסם_עורקים, תחבושת_אישית, אקמול, פד_גזה, מספרי_מלעכ, חומר_חיטוי]. "
						+ "REMINDER: the 'message' field must be in English only - this is critical, the game's "
						+ "display cannot render Hebrew text there.";

				String rawResponse = new GeminiClient().sendPrompt("treatment", prompt);
				String cleanJson = rawResponse.replace("```json", "").replace("```", "").trim();
				JsonObject result = JsonParser.parseString(cleanJson).getAsJsonObject();

				String message = result.get("message").getAsString();
				String usedItem = result.get("item").getAsString();
				boolean bleedingStopped = result.has("bleeding_stopped") && result.get("bleeding_stopped").getAsBoolean();
				boolean stabilized = result.has("stabilized") && result.get("stabilized").getAsBoolean();
				boolean evacuated = result.has("evacuated") && result.get("evacuated").getAsBoolean();
				double durationSeconds = result.has("duration_seconds") ? result.get("duration_seconds").getAsDouble()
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
		new Thread(() -> {
			try {
				String prompt = "אתה מדריך רפואה צבאית בכיר המעביר תחקיר לחובש בסיום תרגיל אר\"ן. "
						+ "לפניך יומן הפעולות שהחובש ביצע, כולל זמנים ומצבי הפצועים. "
						+ "עליך לכתוב תחקיר מקצועי, קצר וקולע בעברית. הצג נקודות לשימור, נקודות לשיפור, "
						+ "והערך האם סדר הקדימויות (טריאז') של החובש היה נכון - כולל האם סדר הפינוי של הפצועים "
						+ "מהזירה (מי פונה ומתי) התאים לחומרת הפציעה שלהם (למשל: פינוי פצוע קל לפני פצוע קריטי "
						+ "שדימם הוא טעות שיש לציין)." + " הנה נתוני האירוע: " + eventLog;

				String report = new GeminiClient().sendPrompt("debrief", prompt);
				callback.onResult(report);
			} catch (Exception e) {
				callback.onResult("שגיאה בתקשורת מול השרת במהלך התחקיר.");
			}
		}).start();
	}
}
