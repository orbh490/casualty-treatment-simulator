package i18n;

import java.util.HashMap;
import java.util.Map;

/** טבלאות הטקסט בשתי השפות. כל מפתח חייב להופיע בשתיהן (בדיקה ב-StringsTest). */
final class Strings {

	private Strings() {
	}

	static final Map<String, String> HE = new HashMap<>();
	static final Map<String, String> EN = new HashMap<>();

	private static void s(String key, String he, String en) {
		HE.put(key, he);
		EN.put(key, en);
	}

	static {
		// ---------------------------------------------------------------- כללי
		s("app.title", "סימולטור טיפול בפצועים", "Casualty Treatment Simulator");
		s("app.subtitle", "אימון חובשים בשטח", "Field training for combat medics");
		s("lang.he", "עברית", "עברית");
		s("lang.en", "English", "English");
		s("common.close", "סגירה", "Close");
		s("common.cancel", "ביטול", "Cancel");
		s("common.retry", "ניסיון חוזר", "Try again");
		s("count.one", "פצוע אחד", "1 casualty");
		s("count.many", "{0} פצועים", "{0} casualties");
		s("triage.1", "אדום", "Red");
		s("triage.2", "צהוב", "Yellow");
		s("triage.3", "ירוק", "Green");
		s("triage.4", "שחור", "Black");
		s("triage.none", "לא סווג", "Not triaged");
		s("avpu.alert", "בהכרה מלאה", "Alert");
		s("avpu.unconscious", "מחוסר הכרה", "Unconscious");
		s("avpu.dead", "אין סימני חיים", "No vital signs");
		s("vitals.hr", "דופק", "Heart rate");
		s("vitals.bp", "לחץ דם", "Blood pressure");
		s("vitals.avpu", "הכרה", "Consciousness");
		s("vitals.bleeding", "דימום", "Bleeding");
		s("vitals.bleeding.active", "פעיל", "Active");
		s("vitals.bleeding.none", "נשלט", "Controlled");

		// ---------------------------------------------------------------- מסך פתיחה
		s("startup.preparing", "מכינים את התרגיל", "Preparing the exercise");
		s("startup.step.load", "טוען חבילת ידע", "Loading the knowledge pack");
		s("startup.step.check", "בודק תקינות", "Checking it");
		s("startup.step.size", "מודד גודל", "Measuring its size");
		s("startup.step.ai", "בודק חיבור לבינה המלאכותית", "Checking the AI connection");
		s("startup.step.ready", "מוכן", "Ready");
		s("startup.modules", "{0} מודולים", "{0} modules");
		s("startup.noPack", "לא נמצאה חבילה, ממשיכים בלי", "No pack found, continuing without");
		s("startup.skip", "דילוג", "Skipped");
		s("startup.allMapped", "כל הפציעות ממופות", "All injuries mapped");
		s("startup.unmapped", "{0} פציעות בלי מיפוי", "{0} injuries not mapped");
		s("startup.packProblem", "נמצאה בעיה בחבילה", "The pack has a problem");
		s("startup.tokens", "עד כ-{0} טוקנים לתרחיש", "Up to about {0} tokens a scenario");
		s("startup.overBudget", "עד כ-{0} טוקנים, מעל התקציב", "Up to about {0} tokens, over budget");
		s("startup.connected", "מחובר", "Connected");
		s("startup.noAi", "בלי בינה מלאכותית", "Without AI");
		s("startup.continueNoAi", "ממשיכים בלי בינה מלאכותית", "Continuing without AI");
		s("startup.err.noKey", "מפתח ה-API לא מוגדר", "API key not set");
		s("startup.err.network", "אין חיבור", "No connection");
		s("startup.failText", "בלי חיבור, הטיפולים לא ייבדקו והתחקיר לא ייכתב. בדקו שמשתנה הסביבה GEMINI_API_KEY מוגדר ושיש חיבור לרשת.",
				"Without a connection, treatments are not checked and no debrief is written. Make sure GEMINI_API_KEY is set and the network is up.");
		s("startup.retry", "ניסיון חוזר", "Try again");
		s("startup.continue", "המשך בלי בינה מלאכותית", "Continue without AI");

		// ---------------------------------------------------------------- תפריט
		s("menu.scenario", "תרחיש", "Scenario");
		s("menu.mci", "אר״ן", "Mass casualty");
		s("menu.single", "פצוע בודד", "Single casualty");
		s("menu.custom", "מותאם אישית", "Custom");
		s("menu.arena", "זירה", "Arena");
		s("menu.choose", "בחרו תרחיש כדי להתחיל", "Choose a scenario to start");
		s("menu.start", "התחלה: {0}, {1}", "Start: {0}, {1}");
		s("menu.aiOn", "בינה מלאכותית מחוברת", "AI connected");
		s("menu.aiOff", "ללא בינה מלאכותית", "AI offline");
		s("menu.keys", "מקשים בזירה", "Controls in the arena");
		s("menu.key.move", "תנועה, והעכבר להסתכלות", "Move, mouse to look");
		s("menu.key.lmb", "שמאלי", "LMB");
		s("menu.key.rmb", "ימני", "RMB");
		s("menu.key.vitals", "בדיקת מדדים", "Check vitals");
		s("menu.key.treat", "טיפול וטריאז׳", "Treat and triage");
		s("menu.key.kit", "תיק החובש", "Medic kit");
		s("menu.key.end", "סיום ותחקיר", "End and debrief");
		s("arena.DAY", "יום", "Day");
		s("arena.DUSK", "דמדומים", "Dusk");
		s("arena.NIGHT", "לילה", "Night");
		s("arena.DAY.desc", "שמש צהריים מעל מדבר פתוח.", "Midday sun over open desert.");
		s("arena.DUSK.desc", "שמש נמוכה, צללים ארוכים ואובך חם.", "Low sun, long shadows, warm haze.");
		s("arena.NIGHT.desc", "חושך. פנס הראש האדום מאיר רק מקרוב.", "Dark. Your red headlamp lights only what is close.");

		// ---------------------------------------------------------------- לימוד
		s("menu.learn", "לימוד", "Learn");
		s("menu.learn.scheme", "סכמת הטיפול", "Treatment scheme");
		s("menu.learn.scheme.desc", "שלב אחר שלב, עד הפינוי", "Step by step, to evacuation");
		s("menu.learn.protocols", "פציעות נפוצות", "Common injuries");
		s("menu.learn.protocols.desc", "פרוטוקולי טראומה צה״ליים", "IDF trauma protocols");
		s("learn.back", "חזרה לתפריט", "Back to menu");
		s("learn.tab.SCHEME", "סכמת הטיפול", "Treatment scheme");
		s("learn.tab.PROTOCOLS", "פציעות נפוצות", "Common injuries");
		s("learn.prev", "הקודם: {0}", "Previous: {0}");
		s("learn.next", "הבא: {0}", "Next: {0}");
		s("learn.kind.KEY", "חשוב לזכור", "Remember");
		s("learn.kind.SIGNS", "סימנים", "Signs");
		s("learn.kind.STEPS", "מה עושים", "What to do");
		s("learn.kind.NEVER", "מה אסור", "Never");
		s("learn.kind.SENIOR", "מטפל בכיר בלבד", "Senior provider only");
		s("learn.kind.LIST", "פרטים", "Details");
		s("learn.source.idf", "מקור: צה״ל", "Source: IDF");
		s("learn.source.mda", "מקור: מד״א", "Source: MDA");
		s("learn.source.both", "מקור: צה״ל ומד״א", "Source: IDF and MDA");
		s("learn.empty", "חומר הלימוד לא נמצא", "Learning material not found");
		s("learn.empty.how", "העתיקו את קובצי הלימוד לתיקיית הפרוטוקולים, ופתחו את המסך שוב.",
				"Copy the learning files into the protocols folder, then open this screen again.");

		// ---------------------------------------------------------------- תפריט השהיה (Esc בזירה)
		s("pause.title", "התרגיל מושהה", "Exercise paused");
		s("pause.text", "השעון עומד, ומצב הפצועים לא משתנה.", "The clock is stopped and casualties do not change.");
		s("pause.resume", "המשך תרגיל", "Continue exercise");
		s("pause.end", "סיום ותחקיר", "End and debrief");
		s("pause.menu", "חזרה לתפריט הראשי", "Back to main menu");
		s("pause.quit", "יציאה מהמשחק", "Exit game");
		s("pause.menu.confirm", "לחזור לתפריט הראשי?", "Back to the main menu?");
		s("pause.quit.confirm", "לצאת מהמשחק?", "Exit the game?");
		s("pause.lost", "התרגיל יימחק, ולא יהיה עליו תחקיר.", "This exercise will be lost, with no debrief.");
		s("pause.cancel", "ביטול", "Cancel");
		s("menu.key.pause", "השהיה ותפריט", "Pause and menu");
		s("hud.pause", "תפריט", "Menu");

		// ---------------------------------------------------------------- טעינה לזירה
		s("deploy.arena", "זירת {0}", "{0} arena");
		s("deploy.title.mci", "אר״ן: {0}", "Mass casualty: {0}");
		s("deploy.title.single", "פצוע בודד", "Single casualty");
		s("deploy.title.custom", "תרחיש מותאם: {0}", "Custom scenario: {0}");
		s("deploy.brief", "דווח על {0} בזירה. {1} העריכו, סווגו, טפלו ופנו בסדר הנכון.",
				"{0} reported on scene. {1} Assess, triage, treat and evacuate in the right order.");
		s("deploy.next", "הטיפ הבא", "Next tip");
		s("deploy.more", "ועוד {0}", "{0} more");
		s("deploy.notAssessed", "טרם נבדק", "Not assessed");
		s("deploy.tip", "טיפ {0} מתוך {1}", "Tip {0} of {1}");
		s("deploy.tip.1", "פצוע מדמם מאבד 3 נקודות לחץ דם סיסטולי כל 5 שניות. מתחת ל-85 הוא מאבד הכרה.",
				"A bleeding casualty loses 3 points of systolic pressure every 5 seconds. Below 85 they lose consciousness.");
		s("deploy.tip.2", "הסתכלו על פצוע ולחצו לחיצה שמאלית כדי לראות מדדים לפני שמסווגים.",
				"Look at a casualty and left-click to read vital signs before you triage.");
		s("deploy.tip.3", "תארו את הטיפול במילים שלכם. הציוד נבדק מול התיק: פריט שאין בתיק לא יופעל.",
				"Describe the treatment in your own words. The kit is checked: an item you do not carry is not applied.");
		s("deploy.tip.4", "סדר הפינוי נבדק בתחקיר. לא מפנים פצוע קל לפני פצוע מדמם.",
				"Evacuation order counts in the debrief. Do not evacuate a light casualty before a bleeding one.");
		s("deploy.stage.ARENA", "בונה את השטח", "Building the terrain");
		s("deploy.stage.CASUALTIES", "ממקם את הפצועים", "Placing casualties");
		s("deploy.stage.KNOWLEDGE", "טוען את הפרוטוקולים", "Loading the protocols");
		s("deploy.stage.ATMOSPHERE", "מאיר את הזירה", "Lighting the scene");
		s("deploy.stage.HUD", "מכין את התצוגה", "Preparing the display");
		s("deploy.stage.CONTROLS", "מחבר את השליטה", "Connecting the controls");
		s("deploy.stage.READY", "מוכן", "Ready");

		// ---------------------------------------------------------------- HUD
		s("hud.onScene", "בזירה", "on scene");
		s("hud.evacuated", "פונו", "evacuated");
		s("hud.dead", "מתו", "dead");
		s("hud.trend.up", "עולה", "rising");
		s("hud.trend.down", "יורד", "falling");
		s("hud.trend.steady", "יציב", "steady");
		s("hud.bleeding", "דימום פעיל", "Active bleeding");
		s("hud.controlled", "הדימום נשלט, יציב", "Bleeding controlled, stable");
		s("hud.evacTxt", "פונה מהזירה. הסיווג היה {0}.", "Evacuated. Triage was {0}.");
		s("hud.deadTxt", "אין סימני חיים.", "No vital signs.");
		s("hud.lmb", "לחיצה שמאלית: מדדים", "Left click: vitals");
		s("hud.rmb", "לחיצה ימנית: טיפול", "Right click: treat");
		s("hud.treating", "מבצע טיפול", "Treating");
		s("hud.secondsLeft", "עוד כ-{0} שניות", "About {0} s left");
		s("hud.waitingAi", "ממתין לתשובה", "Waiting for a response");
		s("hud.resultOf", "תוצאת טיפול, {0}", "Treatment result, {0}");
		s("hud.itemUsed", "נוצל {0}, נשארו {1}", "{0} used, {1} left");
		s("hud.kit", "תיק", "Kit");
		s("hud.end", "סיום תרגיל", "End exercise");

		// ---------------------------------------------------------------- טיפול
		s("treat.head", "דיווח טיפול וטריאז׳", "Treatment and triage report");
		s("treat.injury", "פציעה: {0}", "Injury: {0}");
		s("treat.triage", "סיווג טריאז׳", "Triage");
		s("treat.optional", "לא חובה. בלי בחירה הסיווג לא משתנה", "Optional. Leave it to keep the current category");
		s("treat.desc.1", "דחוף לפינוי", "Urgent evacuation");
		s("treat.desc.2", "נושם בכוחות עצמו", "Breathing on their own");
		s("treat.desc.3", "פצוע קל, הולך ונושם", "Walking wounded");
		s("treat.ask", "מה אתם עושים עכשיו בשטח?", "What are you doing now?");
		s("treat.placeholder", "תארו את הטיפול במילים שלכם, כמו בדיווח בקשר", "Describe the treatment in your own words, as in a radio report");
		s("treat.note", "הציוד נבדק מול התיק. פריט שאין בתיק לא יופעל.", "Items are checked against your kit. An item you do not carry is not applied.");
		s("treat.lastAi", "תגובה אחרונה מהבינה המלאכותית", "Last AI response");
		s("treat.send", "שליחת טיפול", "Send treatment");
		s("treat.save", "שמירת סיווג", "Save triage");

		// ---------------------------------------------------------------- תיק
		s("kit.title", "תיק החובש", "Medic kit");
		s("kit.sub", "מתעדכן בזמן אמת אחרי כל טיפול", "Updates live after every treatment");
		s("kit.all", "הכול", "All");
		s("kit.out", "אזל", "Out");
		s("kit.justUsed", "נוצל עכשיו", "Just used");
		s("kit.of", "{0} מתוך {1}", "{0} of {1}");
		s("kit.lowCount", "עומדים להיגמר: {0}", "Running low: {0}");
		s("kit.outCount", "אזלו: {0}", "Out: {0}");
		s("kit.cat.0", "חבישה", "Dressings");
		s("kit.cat.1", "חיטוי וכוויות", "Antiseptic and burns");
		s("kit.cat.2", "טראומה והחייאה", "Trauma and airway");
		s("kit.cat.3", "עזר ומיגון", "Support and protection");
		s("kit.cat.4", "פתיחת ורידים", "IV access");
		s("kit.cat.5", "שיכוך כאבים", "Pain relief");

		// ---------------------------------------------------------------- תחקיר
		s("debrief.title", "תחקיר תרגיל", "Exercise debrief");
		s("debrief.time", "משך התרגיל", "Exercise time");
		s("debrief.step.log", "אוסף יומן אירועים", "Collecting the event log");
		s("debrief.step.protocol", "משווה לפרוטוקול", "Comparing with the protocol");
		s("debrief.step.write", "כותב תחקיר", "Writing the debrief");
		s("debrief.events", "{0} אירועים", "{0} events");
		s("debrief.modules", "{0} מודולים", "{0} modules");
		s("debrief.noPack", "בלי חבילת ידע", "No knowledge pack");
		s("debrief.wait", "התחקיר נכתב בדרך כלל תוך 10 עד 20 שניות", "The debrief usually takes 10 to 20 seconds");
		s("debrief.evacuated", "פונה", "Evacuated");
		s("debrief.died", "מת בזירה", "Died on scene");
		s("debrief.onScene", "נשאר בזירה", "Still on scene");
		s("debrief.again", "תרגיל חדש", "New exercise");
		s("debrief.copy", "העתקת התחקיר", "Copy debrief");
		s("debrief.copied", "הועתק", "Copied");
		s("debrief.logTitle", "יומן האירועים של התרגיל", "Exercise event log");
		s("debrief.err", "התחקיר לא נכתב: {0} יומן האירועים נשמר למטה.", "The debrief was not written: {0} The event log is kept below.");
		s("debrief.ev.triage", "סווג {0}", "Triaged {0}");
		s("debrief.ev.death", "אין סימני חיים", "No vital signs");
		s("debrief.ev.notJudged", "הטיפול לא נבדק", "Treatment not checked");
		s("debrief.casualties", "פצועים", "Casualties");
		s("debrief.report", "התחקיר", "Debrief");
		s("debrief.writing", "כותב תחקיר", "Writing the debrief");
		s("debrief.scenario", "{0}, זירת {1}", "{0}, {1} arena");
		s("debrief.noLog", "אין אירועים ביומן.", "No events in the log.");

		// ---------------------------------------------------------------- שגיאות AI (B6)
		s("aierr.NO_KEY", "מפתח ה-API לא מוגדר (GEMINI_API_KEY).", "The API key is not set (GEMINI_API_KEY).");
		s("aierr.NETWORK", "אין חיבור לרשת.", "There is no network connection.");
		s("aierr.RATE_LIMIT", "הגעתם למכסת הבקשות. נסו שוב בעוד דקה.", "The request quota is used up. Try again in a minute.");
		s("aierr.BUSY", "שירות הבינה המלאכותית עמוס כרגע. נסו שוב בעוד רגע.", "The AI service is busy right now. Try again in a moment.");
		s("aierr.DISABLED", "הבינה המלאכותית כבויה בתרגיל הזה.", "AI is turned off for this exercise.");
		s("aierr.OTHER", "שירות הבינה המלאכותית החזיר שגיאה.", "The AI service returned an error.");
	}

	// ---------------------------------------------------------------- מיפויי לוגיקה לתצוגה

	static final Map<String, String> INJURY_HE = Map.of("Gunshot wound to the abdomen", "פצע ירי בבטן",
			"Gunshot wound to the chest", "פצע ירי בחזה", "Shrapnel wound to the leg", "פצע רסיס ברגל",
			"Second-degree burns to the limbs", "כוויות מדרגה שנייה בגפיים", "Open fracture of the femur",
			"שבר פתוח בירך", "Head injury with suspected concussion", "פגיעת ראש עם חשד לזעזוע מוח",
			"Traumatic amputation of an upper limb", "קטיעה טראומטית של גפה עליונה", "Blunt trauma to the abdomen",
			"חבלה קהה בבטן", "Stab wound to the chest", "פצע דקירה בחזה", "Blast injury from an explosion",
			"פגיעת הדף מפיצוץ");

	static final Map<String, String> NATO_HE = Map.ofEntries(Map.entry("Alpha", "אלפא"), Map.entry("Bravo", "בראבו"),
			Map.entry("Charlie", "צ׳רלי"), Map.entry("Delta", "דלתא"), Map.entry("Echo", "אקו"),
			Map.entry("Foxtrot", "פוקסטרוט"), Map.entry("Golf", "גולף"), Map.entry("Hotel", "הוטל"),
			Map.entry("India", "אינדיה"), Map.entry("Juliett", "ג׳ולייט"), Map.entry("Kilo", "קילו"),
			Map.entry("Lima", "לימה"));

	/** מפתח מלאי -> שם תצוגה בעברית (בלי קווים תחתונים), אנגלית, וקטגוריה. */
	static final Map<String, String> ITEM_HE_DISPLAY = new HashMap<>();
	static final Map<String, String> ITEM_EN = new HashMap<>();
	static final Map<String, Integer> ITEM_CATEGORY = new HashMap<>();

	private static void item(String key, String he, String en, int cat) {
		ITEM_HE_DISPLAY.put(key, he);
		ITEM_EN.put(key, en);
		ITEM_CATEGORY.put(key, cat);
	}

	static {
		item("תחבושת_אישית", "תחבושת אישית", "Personal bandage", 0);
		item("תחבושת_בינונית", "תחבושת בינונית", "Medium bandage", 0);
		item("חוסם_עורקים", "חוסם עורקים", "Tourniquet", 0);
		item("גזה_אלסטית", "גזה אלסטית", "Elastic gauze", 0);
		item("פד_גזה", "פד גזה", "Gauze pad", 0);
		item("ליקופלאסט", "ליקופלאסט", "Medical tape", 0);
		item("משולשי_בד_וסיכות", "משולשי בד וסיכות", "Triangular bandages and pins", 0);
		item("תחבושת_המוסטטית_פאקיניג", "תחבושת המוסטטית (פאקינג)", "Hemostatic packing dressing", 0);
		item("פד_כוויות", "פד כוויות", "Burn dressing", 1);
		item("חומר_חיטוי", "חומר חיטוי", "Antiseptic", 1);
		item("מסכת_הנשמה_אמבו", "מסכת הנשמה (אמבו)", "Bag valve mask", 2);
		item("מנתב_אוויר", "מנתב אוויר", "Airway adjunct", 2);
		item("סד_קיבוע_שברים", "סד קיבוע שברים", "Fracture splint", 2);
		item("צווארון_רחם", "צווארון", "Cervical collar", 2);
		item("מד_לחץ_דם_וסטטוסקופ", "מד לחץ דם וסטטוסקופ", "BP cuff and stethoscope", 2);
		item("כפפות", "כפפות (זוגות)", "Gloves (pairs)", 3);
		item("מספרי_מלעכ", "מספריים", "Trauma shears", 3);
		item("פנס", "פנס", "Flashlight", 3);
		item("שמיכה_היפוטרמית", "שמיכה היפותרמית", "Hypothermia blanket", 3);
		item("ונפלון", "ונפלון", "IV cannula", 4);
		item("חוסם_ורידים", "חוסם ורידים", "Venous tourniquet", 4);
		item("סליין_אשרמן", "סליין", "Saline", 4);
		item("אקטיק", "אקטיק", "Actiq", 5);
		item("אקמול", "אקמול (טבליות)", "Paracetamol (tablets)", 5);
	}
}
