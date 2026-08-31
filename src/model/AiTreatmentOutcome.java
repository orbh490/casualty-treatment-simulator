package model;

/**
 * תוצאה מובנית של טיפול שדווח ל-AI, במקום טקסט חופשי שנבדק ב-contains().
 */
public record AiTreatmentOutcome(String message, String itemUsed, boolean bleedingStopped, boolean stabilized,
		boolean evacuated) {
}
