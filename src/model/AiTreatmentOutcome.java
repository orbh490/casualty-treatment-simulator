package model;

/**
 * תוצאה מובנית של טיפול שדווח ל-AI, במקום טקסט חופשי שנבדק ב-contains().
 * notEvaluated מסמן שה-AI לא שפט את הטיפול בכלל (תקלת תקשורת, מכסה, AI כבוי,
 * או טיפול קודם שעוד בבדיקה) - כדי שהתחקיר לא ייחס את זה לחובש.
 */
public record AiTreatmentOutcome(String message, String itemUsed, boolean bleedingStopped, boolean stabilized,
		boolean evacuated, boolean notEvaluated) {

	public AiTreatmentOutcome(String message, String itemUsed, boolean bleedingStopped, boolean stabilized,
			boolean evacuated) {
		this(message, itemUsed, bleedingStopped, stabilized, evacuated, false);
	}

	/** טיפול שלא נשפט; ההודעה מוצגת ב-HUD ולכן חייבת להיות באנגלית. */
	public static AiTreatmentOutcome notEvaluated(String message) {
		return new AiTreatmentOutcome(message, "none", false, false, false, true);
	}
}
