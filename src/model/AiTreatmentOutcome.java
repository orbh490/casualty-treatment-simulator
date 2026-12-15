package model;

import network.AiError;

/**
 * תוצאה מובנית של טיפול שדווח ל-AI, במקום טקסט חופשי שנבדק ב-contains().
 * error שונה מ-null כשה-AI לא שפט את הטיפול בכלל (תקלת תקשורת, מכסה, AI כבוי,
 * או טיפול קודם שעוד בבדיקה): ה-UI מתרגם את הקוד, והתחקיר לא מייחס את זה לחובש.
 */
public record AiTreatmentOutcome(String message, String itemUsed, boolean bleedingStopped, boolean stabilized,
		boolean evacuated, AiError error) {

	public AiTreatmentOutcome(String message, String itemUsed, boolean bleedingStopped, boolean stabilized,
			boolean evacuated) {
		this(message, itemUsed, bleedingStopped, stabilized, evacuated, null);
	}

	/** טיפול שלא נשפט. message היא הודעת גיבוי באנגלית; ה-UI מציג תרגום לפי error. */
	public static AiTreatmentOutcome notEvaluated(AiError error, String message) {
		return new AiTreatmentOutcome(message, "none", false, false, false, error);
	}

	/** true אם ה-AI לא שפט את הטיפול (ואז error מציין למה). */
	public boolean notEvaluated() {
		return error != null;
	}
}
