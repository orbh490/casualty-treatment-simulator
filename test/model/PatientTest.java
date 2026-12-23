package model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** בדיקות ללוגיקת ההידרדרות/טריאז' של Patient. */
class PatientTest {

	private Patient bleedingPatient(int heartRate, String bp, int triagePriority) {
		return new Patient("Test", heartRate, bp, true, triagePriority, "test injury");
	}

	@Test
	void constructorParsesBloodPressure() {
		Patient p = bleedingPatient(80, "120/80", 2);
		assertEquals(120, p.getSystolicBP());
		assertEquals(80, p.getDiastolicBP());
	}

	@Test
	void nonBleedingPatientDoesNotDegrade() {
		Patient p = new Patient("Test", 80, "120/80", false, 2, "test injury");
		for (int i = 0; i < 10; i++) {
			p.updateCondition(5);
		}
		assertEquals(80, p.getHeartRate());
		assertEquals(120, p.getSystolicBP());
	}

	@Test
	void bleedingDegradesVitalsEveryFiveAccumulatedSeconds() {
		Patient p = bleedingPatient(80, "120/80", 2);
		p.updateCondition(5); // מגיע בדיוק לסף הצבירה (5 שניות) - טיק אחד של הידרדרות
		assertEquals(84, p.getHeartRate());
		assertEquals(117, p.getSystolicBP());
	}

	@Test
	void becomesUnconsciousWhenSystolicDropsBelow85() {
		Patient p = bleedingPatient(80, "120/80", 2);
		for (int i = 0; i < 12; i++) {
			p.updateCondition(5); // 120 - 3*12 = 84 < 85
		}
		assertEquals(Consciousness.UNCONSCIOUS, p.getConsciousness());
	}

	@Test
	void diesWhenHeartRateReachesCriticalThreshold() {
		Patient p = bleedingPatient(80, "120/80", 2);
		for (int i = 0; i < 20; i++) {
			p.updateCondition(5); // 80 + 4*20 = 160 - סף התמותה
		}
		assertTrue(p.isDead());
		assertEquals(0, p.getHeartRate());
		assertEquals(0, p.getSystolicBP());
		assertEquals(0, p.getDiastolicBP());
		assertEquals(4, p.getTriagePriority()); // תג שחור
	}

	@Test
	void deadPatientStopsDegradingFurther() {
		Patient p = bleedingPatient(80, "120/80", 2);
		for (int i = 0; i < 20; i++) {
			p.updateCondition(5);
		}
		assertTrue(p.isDead());
		p.updateCondition(5); // אמור להיות no-op בגלל ה-return המוקדם
		assertEquals(0, p.getHeartRate());
	}

	@Test
	void autoEscalatesToRedWhenHeartRateExceeds120AndNotManuallyLocked() {
		Patient p = bleedingPatient(80, "120/80", 2); // YELLOW
		for (int i = 0; i < 11; i++) {
			p.updateCondition(5); // 80 + 4*11 = 124 > 120
		}
		assertEquals(1, p.getTriagePriority()); // RED
	}

	@Test
	void manualTriageLockPreventsAutoEscalation() {
		Patient p = bleedingPatient(80, "120/80", 2);
		p.setManualTriage(3); // GREEN, ננעל ידנית
		for (int i = 0; i < 11; i++) {
			p.updateCondition(5); // אותו תרחיש שהיה מסלים ל-RED אוטומטית
		}
		assertEquals(3, p.getTriagePriority());
		assertTrue(p.isTriageLocked());
	}

	@Test
	void stabilizedOutcomeStopsAllDegradation() {
		Patient p = bleedingPatient(80, "120/80", 2);
		p.applyAiOutcome(new AiTreatmentOutcome("stabilized message", "none", false, true, false));
		for (int i = 0; i < 20; i++) {
			p.updateCondition(5);
		}
		assertEquals(80, p.getHeartRate());
		assertEquals(120, p.getSystolicBP());
	}

	@Test
	void applyAiOutcomeUpdatesBleedingAndMessage() {
		Patient p = bleedingPatient(80, "120/80", 2);
		assertNull(p.getAiMessage());
		p.applyAiOutcome(new AiTreatmentOutcome("bleed stopped", "tourniquet", true, false, false));
		assertEquals("bleed stopped", p.getAiMessage());
		assertFalse(p.getIsBleeding());
	}

	@Test
	void evacuatedPatientStopsDegradingAndReportsEvacuated() {
		Patient p = bleedingPatient(80, "120/80", 2);
		p.applyAiOutcome(new AiTreatmentOutcome("evacuated", "none", false, false, true));
		assertTrue(p.isEvacuated());
		p.updateCondition(5);
		assertEquals(80, p.getHeartRate()); // no-op בגלל ה-return המוקדם על evacuated
	}
}
