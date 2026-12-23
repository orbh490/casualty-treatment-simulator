package knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import game.PatientRegistry;

/** בדיקות לטעינת חבילת הידע ולבניית טקסט התרחיש, על חבילות קטנות בתיקייה זמנית. */
class KnowledgePackTest {

	@TempDir
	Path dir;

	private void write(String name, String content) throws IOException {
		Files.writeString(dir.resolve(name), content, StandardCharsets.UTF_8);
	}

	private void manifest(String injuries, int budget) throws IOException {
		write("manifest.json", "{\"version\":1,\"always\":[\"core\"],\"injuries\":{" + injuries
				+ "},\"budget\":{\"maxScenarioTokens\":" + budget + "}}");
	}

	private void module(String name, String body) throws IOException {
		write(name + ".txt", "@module " + name + "\n@title Title " + name + "\n@source book p1\n" + body + "\n");
	}

	@Test
	void missingDirectoryGivesEmptyPackWithProblem() {
		KnowledgePack pack = KnowledgePack.load(dir.resolve("nope"));
		assertTrue(pack.isEmpty());
		assertEquals(1, pack.problems().size());
		assertTrue(pack.forInjuries(List.of("x")).text().isEmpty());
	}

	@Test
	void missingModuleIsReported() throws IOException {
		manifest("\"Burn\":[\"burns\"]", 3000);
		module("core", "ORDER: S A B C");
		KnowledgePack pack = KnowledgePack.load(dir);
		assertEquals(List.of("missing module: burns.txt"), pack.problems());
		assertEquals(List.of("core"), pack.forInjuries(List.of("Burn")).modules());
	}

	@Test
	void moduleNameCannotLeaveTheFolder() throws IOException {
		Files.createDirectory(dir.resolve("pack"));
		write("private.txt", "SECRET");
		write("pack/manifest.json", "{\"always\":[\"../private\"],\"injuries\":{}}");
		KnowledgePack pack = KnowledgePack.load(dir.resolve("pack"));
		assertTrue(pack.isEmpty());
		assertEquals(List.of("invalid module name: ../private"), pack.problems());
	}

	@Test
	void unmappedInjuryIsReported() throws IOException {
		manifest("\"Burn\":[\"burns\"]", 3000);
		module("core", "ORDER");
		module("burns", "ACTIONS: cool");
		KnowledgePack pack = KnowledgePack.load(dir);
		assertTrue(pack.problems().isEmpty());
		assertEquals(List.of("Frostbite"), pack.unmapped(List.of("Burn", "Frostbite")));
		assertEquals(List.of("Frostbite"), pack.forInjuries(List.of("Frostbite", "Burn")).unmappedInjuries());
	}

	@Test
	void scenarioKeepsCoreFirstWithoutDuplicatesAndDropsMetaLines() throws IOException {
		manifest("\"Leg bleed\":[\"limb\"],\"Blast\":[\"blast\",\"limb\"]", 3000);
		module("core", "ORDER: S A B C");
		module("limb", "ACTIONS: tourniquet");
		module("blast", "ACTIONS: check ears");
		KnowledgePack.Scenario s = KnowledgePack.load(dir).forInjuries(List.of("Blast", "Leg bleed", "Blast"));
		assertEquals(List.of("core", "blast", "limb"), s.modules());
		assertFalse(s.text().contains("@source"));
		assertTrue(s.text().startsWith("## Title core"));
		assertFalse(s.overBudget());
	}

	@Test
	void overBudgetDropsDebriefLinesThenFlags() throws IOException {
		String longDebrief = "DEBRIEF: " + "x".repeat(400);
		manifest("\"Leg bleed\":[\"limb\"]", 60);
		module("core", "ORDER: S A B C\n" + longDebrief);
		module("limb", "ACTIONS: tourniquet\n" + longDebrief);
		KnowledgePack pack = KnowledgePack.load(dir);

		KnowledgePack.Scenario s = pack.forInjuries(List.of("Leg bleed"));
		assertTrue(s.debriefTrimmed());
		assertFalse(s.text().contains("DEBRIEF"));
		assertFalse(s.overBudget());
		assertTrue(pack.fullText(s.modules()).contains("DEBRIEF"), "the debrief still gets the full modules");

		manifest("\"Leg bleed\":[\"limb\"]", 5);
		assertTrue(KnowledgePack.load(dir).forInjuries(List.of("Leg bleed")).overBudget());
	}

	@Test
	void hebrewCostsMoreTokensThanEnglish() {
		assertEquals(1, KnowledgePack.estimateTokens("abcd"));
		assertEquals(4, KnowledgePack.estimateTokens("חוסם_עורקים".substring(0, 6)));
	}

	/** על החבילה האמיתית, רק במחשב שיש בו Protocols/knowledge (היא לא ב-git). */
	@Test
	void realPackLoadsAndEveryGameInjuryFitsTheBudget() {
		assumeTrue(Files.isDirectory(KnowledgePack.DEFAULT_DIR), "no local knowledge pack");
		KnowledgePack pack = KnowledgePack.loadDefault();
		assertTrue(pack.problems().isEmpty(), pack.problems().toString());
		for (String injury : PatientRegistry.injuryTypes()) {
			assertFalse(pack.forInjuries(List.of(injury)).overBudget(), injury);
		}
		System.out.println("unmapped game injuries: " + pack.unmapped(PatientRegistry.injuryTypes()));
		System.out.println("all game injuries: "
				+ pack.forInjuries(PatientRegistry.injuryTypes()).estimatedTokens() + " tokens");
	}
}
