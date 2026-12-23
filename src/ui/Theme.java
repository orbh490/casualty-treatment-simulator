package ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * השפה העיצובית במקום אחד: צבעים, רדיוסים וגופן - לחלונות Swing וגם לטקסט שמצויר
 * לתוך המשחק (ר' docs/ui-redesign-plan.md). הגופן הוא IBM Plex Sans Hebrew מתיקיית
 * fonts/ (עברית ולטינית באותו גופן); אם הוא חסר עוברים ל-Segoe UI ואז ל-Dialog.
 */
public final class Theme {

	private Theme() {
	}

	// ---------------------------------------------------------------- צבעים
	public static final Color BG = rgb(0x12160F);
	public static final Color SURFACE = rgb(0x1E231B);
	/** משטח של חלון: כמעט אטום, כדי שהרקע ירגיש מאחור בלי לפגוע בקריאות. */
	public static final Color WINDOW = new Color(22, 27, 20, 247);
	public static final Color HUD_PANEL = new Color(18, 22, 16, 228);
	/**
	 * לוח של התפריט ומסכי הלימוד. המנוע מערבב שקיפות במרחב ליניארי, ולכן לוח כהה נראה
	 * במשחק שקוף הרבה יותר מאשר ב-Swing (אלפא 204 משאיר כמעט חצי מבהירות הרקע).
	 */
	public static final Color MENU_PANEL = new Color(20, 24, 18, 251);
	public static final Color FILL_SOFT = new Color(255, 255, 255, 10);
	public static final Color FILL = new Color(255, 255, 255, 15);
	public static final Color FILL_HOVER = new Color(255, 255, 255, 26);
	public static final Color FILL_SELECTED = new Color(255, 255, 255, 41);
	public static final Color HAIRLINE = new Color(255, 255, 255, 26);
	/** קו מתאר דק לבועות (כרטיסים, גלולות, כפתורים) - מפריד אותן מהרקע בלי לבלוט. */
	public static final Color OUTLINE = new Color(255, 255, 255, 34);
	public static final Color INSET = new Color(0, 0, 0, 64);

	public static final Color TEXT = rgb(0xECE8DE);
	public static final Color TEXT_SOFT = rgb(0xD6D1C4);
	public static final Color TEXT_2 = rgb(0xB4AE98);
	public static final Color TEXT_MUTED = rgb(0x858B78);

	public static final Color PRIMARY = rgb(0xC93A31);
	public static final Color PRIMARY_HOVER = rgb(0xD8463C);
	public static final Color MONITOR = rgb(0x5FC587);
	public static final Color WARN = rgb(0xD9A23A);
	public static final Color ERROR = rgb(0xE5675E);
	public static final Color ERROR_TEXT = rgb(0xF09A92);
	public static final Color BP = rgb(0xF0A39C);

	public static final Color TRIAGE_RED = rgb(0xC8372E);
	public static final Color TRIAGE_YELLOW = rgb(0xE3B23C);
	public static final Color TRIAGE_GREEN = rgb(0x3F9A57);
	public static final Color TRIAGE_BLACK = rgb(0x0B0B0B);

	// ---------------------------------------------------------------- רדיוסים
	public static final int RADIUS_WINDOW = 22;
	public static final int RADIUS_CARD = 14;
	public static final int RADIUS_BUTTON = 11;
	/** גלולה: רדיוס של חצי גובה הרכיב. */
	public static final int RADIUS_PILL = Integer.MAX_VALUE;

	// ---------------------------------------------------------------- גופן
	public static final String FONT_DIR = "fonts";
	private static final String[][] FONT_FILES = { { "IBMPlexSansHebrew-Regular.ttf", "400" },
			{ "IBMPlexSansHebrew-Medium.ttf", "500" }, { "IBMPlexSansHebrew-SemiBold.ttf", "600" } };

	public enum Weight {
		REGULAR, MEDIUM, SEMIBOLD
	}

	private static Map<Weight, Font> baseFonts;

	/** גופן בגודל ובמשקל המבוקשים. בטוח לקריאה מכל thread. */
	public static synchronized Font font(Weight weight, float size) {
		if (baseFonts == null) {
			baseFonts = loadFonts();
		}
		return baseFonts.get(weight).deriveFont(size);
	}

	public static Font font(float size) {
		return font(Weight.REGULAR, size);
	}

	/** האם הגופן של הפרויקט נטען (ולא גופן גיבוי). */
	public static synchronized boolean bundledFontLoaded() {
		if (baseFonts == null) {
			baseFonts = loadFonts();
		}
		return baseFonts.get(Weight.REGULAR).getFamily().startsWith("IBM Plex");
	}

	private static Map<Weight, Font> loadFonts() {
		Map<Weight, Font> fonts = new HashMap<>();
		Weight[] weights = Weight.values();
		for (int i = 0; i < FONT_FILES.length; i++) {
			File f = new File(FONT_DIR, FONT_FILES[i][0]);
			try {
				Font font = Font.createFont(Font.TRUETYPE_FONT, f);
				GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(font);
				fonts.put(weights[i], font);
			} catch (Exception e) {
				// הקובץ חסר או פגום - נמלא מגופן גיבוי למטה
			}
		}
		if (fonts.size() < weights.length) {
			if (!fonts.isEmpty()) {
				// יש לפחות משקל אחד מהגופן שלנו - משלימים ממנו, כדי לא לערבב משפחות
				Font any = fonts.values().iterator().next();
				for (Weight w : weights) {
					fonts.putIfAbsent(w, any);
				}
			} else {
				System.out.println("[UI] bundled font not found in " + FONT_DIR + "/, using a system font");
				String family = installed("Segoe UI") ? "Segoe UI" : Font.DIALOG;
				String semibold = installed("Segoe UI Semibold") ? "Segoe UI Semibold" : family;
				fonts.put(Weight.REGULAR, new Font(family, Font.PLAIN, 1));
				fonts.put(Weight.MEDIUM, new Font(semibold, Font.PLAIN, 1));
				fonts.put(Weight.SEMIBOLD, new Font(semibold, semibold.equals(family) ? Font.BOLD : Font.PLAIN, 1));
			}
		}
		return fonts;
	}

	private static boolean installed(String family) {
		return Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames())
				.contains(family);
	}

	// ---------------------------------------------------------------- עזר

	public static Color rgb(int hex) {
		return new Color((hex >> 16) & 255, (hex >> 8) & 255, hex & 255);
	}

	public static Color alpha(Color c, float a) {
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(a * 255));
	}

	public static Color triageColor(int priority) {
		return switch (priority) {
		case 1 -> TRIAGE_RED;
		case 2 -> TRIAGE_YELLOW;
		case 3 -> TRIAGE_GREEN;
		default -> TRIAGE_BLACK;
		};
	}
}
