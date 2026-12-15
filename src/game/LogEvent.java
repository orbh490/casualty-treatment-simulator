package game;

import model.AiTreatmentOutcome;

/**
 * אירוע אחד ביומן הסימולציה, במבנה שה-UI יכול להציג (ציר זמן בתחקיר וכו').
 * seconds - שניות מתחילת התרגיל. patientId - מפתח NATO (Alpha...).
 * treatment/outcome - רק ב-TREATMENT (outcome.error() != null אם לא נשפט).
 * triage - רק ב-TRIAGE (1 אדום, 2 צהוב, 3 ירוק). text - רק ב-NOTE.
 */
public record LogEvent(int seconds, String patientId, Type type, String treatment, AiTreatmentOutcome outcome,
		int triage, String text) {

	public enum Type {
		TREATMENT, TRIAGE, DEATH, NOTE
	}
}
