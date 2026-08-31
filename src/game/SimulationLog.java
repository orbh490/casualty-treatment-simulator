package game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import model.Patient;

/** יומן האירועים של הסימולציה, לשימוש בבניית קלט לתחקיר AI בסיום. */
public class SimulationLog {

	private final List<String> entries = new ArrayList<>();

	// פורמט "שניות מתחילת התרגיל" מפורש (לא MM:SS) - כדי שה-AI בתחקיר לא יפרש
	// בטעות את הזמן כדקות
	public void record(int totalSecondsElapsed, String text) {
		entries.add(String.format("[+%d שניות מתחילת התרגיל] %s", totalSecondsElapsed, text));
	}

	public String buildDebriefInput(Collection<Patient> patients) {
		StringBuilder simData = new StringBuilder("פעולות שבוצעו:\n");
		for (String log : entries) {
			simData.append(log).append("\n");
		}
		simData.append("\nמצב הפצועים בסיום התרגיל:\n");
		for (Patient p : patients) {
			simData.append(p.getStatusText()).append("\n");
		}
		return simData.toString();
	}
}
