package model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/** בדיקות ללוגיקת ההידרדרות/טריאז' של Patient - ללא רשת ביטחון אוטומטית עד כה. */
class PatientTest {

	private static final Pattern HEBREW_CHARS = Pattern.compile("[\\u0590-\\u05FF]");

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
		assertTrue(p.getVitalsText().contains("Consciousness: Unconscious"));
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

	@Test
	void vitalsTextAlwaysAvailableRegardlessOfAiMessage() {
		Patient p = bleedingPatient(80, "120/80", 2);
		String beforeAi = p.getVitalsText();
		p.applyAiOutcome(new AiTreatmentOutcome("some AI narrative", "none", false, false, false));
		String afterAi = p.getVitalsText();
		// זו בדיוק ההתנהגות שהייתה שבורה בעבר - getVitalsText לא אמור להיעלם אחרי תגובת AI
		assertEquals(beforeAi, afterAi);
		assertTrue(afterAi.contains("HR: 80 bpm"));
	}

	@Test
	void statusTextUsesAiMessageOnlyWhenAliveAndNotEvacuated() {
		Patient p = bleedingPatient(80, "120/80", 2);
		assertEquals(p.getVitalsText(), p.getStatusText());
		p.applyAiOutcome(new AiTreatmentOutcome("AI narrative", "none", false, false, false));
		assertTrue(p.getStatusText().contains("AI narrative"));
	}

	@Test
	void vitalsTextNeverContainsHebrew() {
		// רגרסיה: זה בדיוק הבאג שגרם לטקסט לא להיות מוצג ב-HUD של Lemur/jME (אין
		// גליפים בעברית בפונט) - הטקסט חייב להיות אנגלית בלבד, בכל מצב (חי/מת/מפונה)
		Patient alive = bleedingPatient(80, "120/80", 2);
		assertFalse(HEBREW_CHARS.matcher(alive.getVitalsText()).find());

		Patient dead = bleedingPatient(80, "120/80", 2);
		for (int i = 0; i < 20; i++) {
			dead.updateCondition(5);
		}
		assertFalse(HEBREW_CHARS.matcher(dead.getVitalsText()).find());

		Patient evacuated = bleedingPatient(80, "120/80", 2);
		evacuated.applyAiOutcome(new AiTreatmentOutcome("done", "none", false, false, true));
		assertFalse(HEBREW_CHARS.matcher(evacuated.getVitalsText()).find());
	}
}
