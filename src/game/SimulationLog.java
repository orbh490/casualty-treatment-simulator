package game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import model.AiTreatmentOutcome;
import model.Patient;

/**
 * יומן האירועים של הסימולציה, לקלט התחקיר בסיום. שורה מקוצרת לכל אירוע
 * (t=45 Alpha tx="..." bleed=stopped) במקום משפט מלא - חוסך טוקנים בתחקיר.
 * t הוא שניות מתחילת התרגיל (לא MM:SS), כדי שה-AI לא יפרש אותו כדקות.
 */
public class SimulationLog {

	private static final int MAX_MESSAGE = 140;

	private final List<String> entries = new ArrayList<>();

	public void record(int t, String text) {
		entries.add("t=" + t + " " + text);
	}

	public void treatment(int t, String patientId, String treatment, AiTreatmentOutcome o) {
		if (o.notEvaluated()) {
			// תקלת מערכת (רשת, מכסה, AI כבוי): הפעולה דווחה ובוצעה, רק לא נשפטה
			record(t, patientId + " tx=\"" + quote(treatment) + "\" NOT-EVALUATED (system error, not the medic's fault)");
			return;
		}
		String msg = o.message() == null ? "" : o.message();
		if (msg.length() > MAX_MESSAGE) {
			msg = msg.substring(0, MAX_MESSAGE) + "...";
		}
		record(t, patientId + " tx=\"" + quote(treatment) + "\" item=" + o.itemUsed() + " bleed_after="
				+ (o.bleedingStopped() ? "controlled" : "active") + " stab=" + (o.stabilized() ? "yes" : "no")
				+ (o.evacuated() ? " EVACUATED" : "") + " result=\"" + quote(msg) + "\"");
	}

	public void triage(int t, String patientId, int priority) {
		record(t, patientId + " triage=" + (priority == 1 ? "RED" : priority == 2 ? "YELLOW" : "GREEN"));
	}

	public void death(int t, String patientId) {
		record(t, patientId + " DIED");
	}

	public int size() {
		return entries.size();
	}

	public String buildDebriefInput(Collection<Patient> patients) {
		StringBuilder sb = new StringBuilder(
				"EVENTS (t = seconds from start; bleed_after = bleeding state after the action):\n");
		if (entries.isEmpty()) {
			sb.append("(no actions)\n");
		}
		entries.forEach(e -> sb.append(e).append('\n'));
		sb.append("\nFINAL STATE:\n");
		for (Patient p : patients) {
			sb.append(p.toAiLine(false)).append('\n');
		}
		return sb.toString();
	}

	private static String quote(String s) {
		return s.replace('"', '\'').replace('\n', ' ').strip();
	}
}
