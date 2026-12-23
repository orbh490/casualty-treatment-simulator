package knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import i18n.Lang;

/** מסכי הלמידה. קובצי בדיקה בלבד - התוכן הרפואי האמיתי לא נכנס לריפו הציבורי. */
class LearnPackTest {

	@TempDir
	Path dir;

	private void write(String name, String json) throws Exception {
		Files.writeString(dir.resolve(name), json, StandardCharsets.UTF_8);
	}

	@Test
	void loadsTopicsInOrderWithDefaults() throws Exception {
		write("he.json", """
				{ "version": 1,
				  "scheme": [
				    { "id": "s", "mark": "S", "title": "בטיחות", "summary": "סיכום", "source": "idf",
				      "sections": [ { "kind": "steps", "title": "", "items": ["א", "ב"] },
				                    { "kind": "NEVER", "items": ["ג"] } ] },
				    { "id": "a", "title": "נתיב אוויר", "sections": [ { "kind": "key", "items": ["ד"] } ] } ],
				  "protocols": [
				    { "id": "burns", "title": "כוויות", "source": "both", "sections": [ { "kind": "signs", "title": "t", "items": ["ה"] } ] } ] }
				""");
		LearnPack p = LearnPack.load(dir, Lang.HE);
		assertTrue(p.problems().isEmpty(), p.problems().toString());
		assertFalse(p.isEmpty());
		assertEquals(List.of("s", "a"), p.scheme().stream().map(LearnPack.Topic::id).toList());
		LearnPack.Topic s = p.scheme().get(0);
		assertEquals("S", s.mark());
		assertEquals("idf", s.source());
		assertEquals(LearnPack.Kind.STEPS, s.sections().get(0).kind());
		assertEquals(List.of("א", "ב"), s.sections().get(0).items());
		assertEquals(LearnPack.Kind.NEVER, s.sections().get(1).kind());
		assertEquals("", s.sections().get(1).title());
		LearnPack.Topic a = p.scheme().get(1);
		assertEquals("", a.mark());
		assertEquals("", a.summary());
		assertEquals("", a.source());
		assertEquals("burns", p.protocols().get(0).id());
	}

	@Test
	void readsTheFileOfTheChosenLanguage() throws Exception {
		write("he.json", "{\"scheme\":[{\"id\":\"x\",\"title\":\"עברית\",\"sections\":[{\"kind\":\"list\",\"items\":[\"1\"]}]}],\"protocols\":[]}");
		write("en.json", "{\"scheme\":[{\"id\":\"x\",\"title\":\"English\",\"sections\":[{\"kind\":\"list\",\"items\":[\"1\"]}]}],\"protocols\":[]}");
		assertEquals("עברית", LearnPack.load(dir, Lang.HE).scheme().get(0).title());
		assertEquals("English", LearnPack.load(dir, Lang.EN).scheme().get(0).title());
	}

	@Test
	void missingOrBrokenFileGivesAnEmptyPackWithAProblem() throws Exception {
		LearnPack missing = LearnPack.load(dir, Lang.EN);
		assertTrue(missing.isEmpty());
		assertEquals(1, missing.problems().size());

		write("en.json", "{ not json");
		LearnPack broken = LearnPack.load(dir, Lang.EN);
		assertTrue(broken.isEmpty());
		assertTrue(broken.problems().get(0).contains("not valid JSON"), broken.problems().toString());

		write("en.json", "[1, 2]");
		assertTrue(LearnPack.load(dir, Lang.EN).isEmpty());
	}

	@Test
	void badTopicsAreSkippedAndUnknownKindsBecomeLists() throws Exception {
		write("he.json", """
				{ "scheme": [
				    { "title": "no id", "sections": [ { "kind": "list", "items": ["x"] } ] },
				    { "id": "no-title", "sections": [ { "kind": "list", "items": ["x"] } ] },
				    { "id": "no-sections", "title": "t" },
				    { "id": "empty-sections", "title": "t", "sections": [ { "kind": "list", "items": [] } ] },
				    { "id": "ok", "title": "t", "source": "wiki", "sections": [ { "kind": "mystery", "items": ["x"] } ] },
				    { "id": "ok", "title": "dup", "sections": [ { "kind": "list", "items": ["x"] } ] },
				    5 ],
				  "protocols": "oops" }
				""");
		LearnPack p = LearnPack.load(dir, Lang.HE);
		assertEquals(List.of("ok"), p.scheme().stream().map(LearnPack.Topic::id).toList());
		assertEquals(LearnPack.Kind.LIST, p.scheme().get(0).sections().get(0).kind());
		assertTrue(p.protocols().isEmpty());
		String all = String.join("\n", p.problems());
		for (String expected : new String[] { "no id or title", "no sections", "empty section", "unknown section kind",
				"unknown source", "duplicate id", "not an object", "\"protocols\" is not a list" }) {
			assertTrue(all.contains(expected), expected + " missing in:\n" + all);
		}
	}

	@Test
	void returnedListsAreImmutable() throws Exception {
		write("he.json", "{\"scheme\":[{\"id\":\"x\",\"title\":\"t\",\"sections\":[{\"kind\":\"list\",\"items\":[\"1\"]}]}],\"protocols\":[]}");
		LearnPack p = LearnPack.load(dir, Lang.HE);
		assertThrows(UnsupportedOperationException.class, () -> p.scheme().clear());
		assertThrows(UnsupportedOperationException.class, () -> p.scheme().get(0).sections().clear());
		assertThrows(UnsupportedOperationException.class, () -> p.scheme().get(0).sections().get(0).items().clear());
		assertThrows(UnsupportedOperationException.class, () -> p.problems().add("x"));
	}

	/** על התוכן המקומי (אם קיים): עברית ואנגלית באותו מבנה - אותם נושאים, באותו סדר, אותם סוגי קטעים. */
	@Test
	void localHebrewAndEnglishHaveTheSameStructure() {
		Path real = LearnPack.DEFAULT_DIR;
		Assumptions.assumeTrue(Files.isRegularFile(real.resolve("he.json")) && Files.isRegularFile(real.resolve("en.json")),
				"Protocols/learn not present");
		LearnPack he = LearnPack.load(real, Lang.HE);
		LearnPack en = LearnPack.load(real, Lang.EN);
		assertTrue(he.problems().isEmpty(), "he.json: " + he.problems());
		assertTrue(en.problems().isEmpty(), "en.json: " + en.problems());
		assertEquals(shape(he.scheme()), shape(en.scheme()), "scheme differs between he and en");
		assertEquals(shape(he.protocols()), shape(en.protocols()), "protocols differ between he and en");
	}

	private static List<String> shape(List<LearnPack.Topic> topics) {
		return topics.stream()
				.map(t -> t.id() + t.sections().stream().map(s -> s.kind().name()).toList())
				.toList();
	}
}
