package game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import model.AiTreatmentOutcome;
import model.Patient;
import network.AiError;

/** היומן המובנה, בלי שינוי בקלט שנשלח ל-AI. */
class SimulationLogEventsTest {

	@Test
	void structuredEventsMirrorTheTextLog() {
		SimulationLog log = new SimulationLog();
		log.triage(5, "Alpha", 1);
		log.treatment(20, "Alpha", "חוסם עורקים", new AiTreatmentOutcome("ok", "חוסם_עורקים", true, false, false));
		log.treatment(30, "Bravo", "תחבושת", AiTreatmentOutcome.notEvaluated(AiError.NETWORK, "x"));
		log.death(90, "Bravo");
		log.record(100, "scenario ended");

		List<LogEvent> ev = log.events();
		assertEquals(5, ev.size());
		assertEquals(LogEvent.Type.TRIAGE, ev.get(0).type());
		assertEquals(1, ev.get(0).triage());
		assertEquals("חוסם עורקים", ev.get(1).treatment());
		assertNull(ev.get(1).outcome().error());
		assertEquals(AiError.NETWORK, ev.get(2).outcome().error());
		assertEquals(LogEvent.Type.DEATH, ev.get(3).type());
		assertEquals(90, ev.get(3).seconds());
		assertEquals("scenario ended", ev.get(4).text());
		assertThrows(UnsupportedOperationException.class, () -> ev.add(null));
	}

	@Test
	void debriefInputIsUnchanged() {
		SimulationLog log = new SimulationLog();
		log.triage(5, "Alpha", 1);
		log.treatment(20, "Alpha", "חוסם \"עורקים\"", new AiTreatmentOutcome("ok", "חוסם_עורקים", true, false, true));
		log.death(90, "Bravo");
		assertEquals("EVENTS (t = seconds from start; bleed_after = bleeding state after the action):\n"
				+ "t=5 Alpha triage=RED\n"
				+ "t=20 Alpha tx=\"חוסם 'עורקים'\" item=חוסם_עורקים bleed_after=controlled stab=no EVACUATED result=\"ok\"\n"
				+ "t=90 Bravo DIED\n\nFINAL STATE:\n", log.buildDebriefInput(List.of()));
	}

	@Test
	void debriefShowsOnlyTriageTheMedicAssigned() {
		Patient assigned = new Patient("Alpha", 90, "110/70", true, 2, "x");
		assigned.setManualTriage(1);
		Patient untouched = new Patient("Bravo", 90, "110/70", true, 2, "x");
		String[] lines = new SimulationLog().buildDebriefInput(List.of(assigned, untouched)).split("\n");
		assertTrue(lines[lines.length - 2].contains(" triage=RED "));
		assertTrue(lines[lines.length - 1].contains(" triage=NOT-ASSIGNED "));
	}
}
