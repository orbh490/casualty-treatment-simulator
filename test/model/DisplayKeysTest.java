package model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import game.PatientRegistry;

/**
 * B5: המפתחות שה-UI ממפה לתרגום (שמות פציעות, שמות NATO, מפתחות ציוד) נעולים
 * כאן. שינוי באחד מהם חייב לעבור גם בקובצי התרגום של ה-UI וב-manifest של חבילת
 * הידע - והבדיקה הזאת נכשלת כדי שזה לא יקרה בשקט.
 */
class DisplayKeysTest {

	@Test
	void injuryTypesAreStable() {
		assertEquals(List.of("Gunshot wound to the abdomen", "Gunshot wound to the chest", "Shrapnel wound to the leg",
				"Second-degree burns to the limbs", "Open fracture of the femur", "Head injury with suspected concussion",
				"Traumatic amputation of an upper limb", "Blunt trauma to the abdomen", "Stab wound to the chest",
				"Blast injury from an explosion"), PatientRegistry.injuryTypes());
	}

	@Test
	void natoNamesAreStable() {
		assertEquals(List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel", "India",
				"Juliett", "Kilo", "Lima"), PatientRegistry.natoNames());
	}

	@Test
	void inventoryKeysAreStable() {
		assertEquals(new java.util.TreeSet<>(List.of("אקטיק", "אקמול", "גזה_אלסטית", "חוסם_ורידים", "חוסם_עורקים", "חומר_חיטוי", "כפפות",
				"ליקופלאסט", "מד_לחץ_דם_וסטטוסקופ", "מנתב_אוויר", "מסכת_הנשמה_אמבו", "מספרי_מלעכ", "משולשי_בד_וסיכות",
				"ונפלון", "סד_קיבוע_שברים", "סליין_אשרמן", "פד_גזה", "פד_כוויות", "פנס", "צווארון_רחם", "שמיכה_היפוטרמית",
				"תחבושת_אישית", "תחבושת_בינונית", "תחבושת_המוסטטית_פאקיניג")).stream().toList(),
				MedicalInventory.itemKeys());
	}

	@Test
	void initialCountsDoNotChangeWhenItemsAreUsed() {
		MedicalInventory inv = new MedicalInventory();
		inv.useItem("חוסם_עורקים");
		assertEquals(2, inv.getAllItems().get("חוסם_עורקים"));
		assertEquals(3, MedicalInventory.initialCounts().get("חוסם_עורקים"));
		assertEquals(MedicalInventory.itemKeys().size(), MedicalInventory.initialCounts().size());
	}

	@Test
	void consciousnessIsReadable() {
		Patient p = new Patient("Alpha", 80, "120/80", false, 3, "Fracture");
		assertEquals(Consciousness.ALERT, p.getConsciousness());
		assertEquals(false, p.isStabilized());
		p.applyAiOutcome(new AiTreatmentOutcome("ok", "none", false, true, false));
		assertEquals(true, p.isStabilized());
	}
}
