package network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import model.MedicalInventory;
import model.Patient;

/**
 * נעילת "טיפול אחד בכל פעם" לכל פצוע. בלי רשת: ה-AI כבוי, והקריאה השנייה נשלחת
 * מתוך onDurationKnown של הראשונה - כלומר בזמן שהראשונה עוד פתוחה.
 */
class TreatmentLockTest {

	@BeforeEach
	void aiOff() {
		AiTreatmentService.setAiEnabled(false);
	}

	@AfterEach
	void aiOn() {
		AiTreatmentService.setAiEnabled(true);
	}

	private static Patient alpha() {
		return new Patient("Alpha", 100, "120/80", false, 1, "Shrapnel wound to the leg");
	}

	/** שולח טיפול ל-second בזמן שהטיפול של first פתוח, ומחזיר את התשובה ל-second. */
	private static AiError whileOpen(Patient first, Patient second) {
		MedicalInventory inv = new MedicalInventory();
		List<AiError> answer = new ArrayList<>();
		AiTreatmentService.processTreatment(first, "a", inv,
				d -> AiTreatmentService.processTreatment(second, "b", inv, x -> {
				}, o -> answer.add(o.error())), o -> {
				});
		assertEquals(1, answer.size());
		return answer.get(0);
	}

	@Test
	void sameCasualtyIsBusyUntilTheAnswerArrives() {
		Patient p = alpha();
		assertEquals(AiError.BUSY, whileOpen(p, p));
		// הנעילה השתחררה אחרי התשובה
		assertEquals(AiError.DISABLED, whileOpen(p, alpha()));
	}

	@Test
	void newExerciseCasualtyWithTheSameNameIsNotBlocked() {
		assertEquals(AiError.DISABLED, whileOpen(alpha(), alpha()));
	}
}
