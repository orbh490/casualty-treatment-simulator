package ui;

import java.util.List;

import game.Arena;
import game.LogEvent;

/**
 * מה שחלון התחקיר מציג מלבד הטקסט של ה-AI: פרטי התרחיש, זמן, תוצאה לכל פצוע
 * ויומן האירועים (לציר הזמן במקרה של כשל). מתמלא ב-MedicalSim3D.endSimulation.
 */
public record DebriefInfo(int patientCount, Arena.Preset arena, int seconds, List<CasualtyResult> casualties,
		List<LogEvent> events) {

	/** triage: 0 = לא סווג, 1 אדום, 2 צהוב, 3 ירוק. */
	public record CasualtyResult(String id, int triage, boolean evacuated, boolean dead) {
	}
}
