package model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import game.SimulationLog;

/** ההיסטוריה שנשלחת ל-AI, סוג הדימום, וסימון טיפולים שלא נשפטו ביומן התחקיר. */
class PatientHistoryTest {

	@Test
	void historyIsSentWithEveryCallButNotInTheDebriefState() {
		Patient p = new Patient("Alpha", 130, "95/60", true, 1, "Traumatic amputation of an upper limb");
		p.recordTreatment("חוסם עורקים מעל הגדם", new AiTreatmentOutcome("ok", "חוסם_עורקים", true, false, false));
		p.recordTreatment("מכסה בשמיכה", AiTreatmentOutcome.notEvaluated(network.AiError.NETWORK, "AI communication error"));

		String line = p.toAiLine();
		assertTrue(line.contains("#1 \"חוסם עורקים מעל הגדם\" -> item=חוסם_עורקים bleeding_controlled=yes"), line);
		assertTrue(line.contains("#2 \"מכסה בשמיכה\" -> not evaluated"), line);
		assertTrue(line.contains("bleed_type=massive"));
		assertFalse(p.toAiLine(false).contains("HISTORY"));
	}

	@Test
	void historySendsOnlyTheLastEightActions() {
		Patient p = new Patient("Alpha", 100, "120/80", true, 2, "Shrapnel wound to the leg");
		for (int i = 1; i <= 10; i++) {
			p.recordTreatment("action " + i, new AiTreatmentOutcome("m", "none", false, false, false));
		}
		String line = p.toAiLine();
		assertFalse(line.contains("\"action 2\""));
		assertTrue(line.contains("#3 \"action 3\""));
		assertTrue(line.contains("#10 \"action 10\""));
	}

	@Test
	void bleedTypeTellsMinorFromMassive() {
		assertEquals("minor", Patient.bleedType("Shrapnel wound to the leg"));
		assertEquals("massive", Patient.bleedType("Traumatic amputation of an upper limb"));
		assertEquals("massive", Patient.bleedType("Open fracture of the femur"));
		assertEquals("internal", Patient.bleedType("Blunt trauma to the abdomen"));
		assertEquals("chest-wound", Patient.bleedType("Stab wound to the chest"));
		assertEquals("none", Patient.bleedType("Head injury with suspected concussion"));
	}

	@Test
	void debriefLogMarksUnevaluatedTreatmentsAsSystemErrors() {
		SimulationLog log = new SimulationLog();
		log.treatment(30, "Alpha", "חוסם עורקים", AiTreatmentOutcome.notEvaluated(network.AiError.BUSY, "AI communication error"));
		log.treatment(45, "Alpha", "חוסם עורקים", new AiTreatmentOutcome("stopped", "חוסם_עורקים", true, false, false));
		String in = log.buildDebriefInput(List.of());
		assertTrue(in.contains("t=30 Alpha tx=\"חוסם עורקים\" NOT-EVALUATED (system error, not the medic's fault)"), in);
		assertTrue(in.contains("t=45 Alpha tx=\"חוסם עורקים\" item=חוסם_עורקים bleed_after=controlled"), in);
	}
}
