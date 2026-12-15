package i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import game.PatientRegistry;
import model.MedicalInventory;

/** שתי השפות מכסות את אותם מפתחות, וכל מפתח של הלוגיקה ממופה לתצוגה. */
class StringsTest {

	@Test
	void bothLanguagesHaveTheSameKeys() {
		assertEquals(Strings.HE.keySet(), Strings.EN.keySet());
	}

	@Test
	void everyInjuryHasAHebrewName() {
		PatientRegistry.injuryTypes().forEach(k -> assertTrue(Strings.INJURY_HE.containsKey(k), k));
	}

	@Test
	void everyCasualtyNameHasAHebrewName() {
		PatientRegistry.natoNames().forEach(k -> assertTrue(Strings.NATO_HE.containsKey(k), k));
	}

	@Test
	void everyKitItemHasNamesAndACategory() {
		for (String k : MedicalInventory.itemKeys()) {
			assertTrue(Strings.ITEM_HE_DISPLAY.containsKey(k), k);
			assertTrue(Strings.ITEM_EN.containsKey(k), k);
			assertTrue(Strings.ITEM_CATEGORY.containsKey(k), k);
		}
	}

	@Test
	void hebrewHasNoLatinLettersExceptKnownTerms() {
		// בלי ערבוב שפות: טקסט עברי לא מכיל מילים באנגלית, מלבד שמות טכניים מוכרים
		for (var e : Strings.HE.entrySet()) {
			String v = e.getValue().replaceAll("GEMINI_API_KEY|API|English", "");
			assertTrue(!v.matches(".*[A-Za-z].*"), e.getKey() + " = " + e.getValue());
		}
	}
}
