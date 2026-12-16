package network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import i18n.Lang;

/** B1/B2: שפת התשובות וכותרות התחקיר. */
class AiLanguageTest {

	@AfterEach
	void reset() {
		AiTreatmentService.setLanguage(Lang.EN);
		AiTreatmentService.setScenarioKnowledge("", "");
	}

	@Test
	void englishIsTheDefaultUntilTheHudRendersHebrew() {
		assertEquals(Lang.EN, AiTreatmentService.language());
		AiTreatmentService.setLanguage(null);
		assertEquals(Lang.EN, AiTreatmentService.language());
	}

	@Test
	void languageRuleComesLastAfterTheModules() {
		AiTreatmentService.setScenarioKnowledge("@module limb_bleed", "@module limb_bleed");
		String he = AiTreatmentService.treatmentSystem(Lang.HE);
		assertTrue(he.indexOf("@module limb_bleed") < he.indexOf("MESSAGE LANGUAGE: Hebrew only"), he);
		assertTrue(AiTreatmentService.treatmentSystem(Lang.EN).endsWith(
				"The item field still uses the exact Hebrew key."));
	}

	@Test
	void debriefHeadingsArePerLanguageAndInThePrompt() {
		assertEquals(4, AiTreatmentService.debriefHeadings(Lang.HE).size());
		assertEquals("What went well", AiTreatmentService.debriefHeadings(Lang.EN).get(0));
		for (Lang lang : Lang.values()) {
			String sys = AiTreatmentService.debriefSystemWithKnowledge(lang);
			AiTreatmentService.debriefHeadings(lang).forEach(h -> assertTrue(sys.contains(h + "\n"), h));
			assertTrue(sys.contains(AiTreatmentService.debriefNoneFound(lang)));
		}
	}
}
