package i18n;

import java.util.Map;

import model.Consciousness;
import network.AiError;

/**
 * כל הטקסט שמוצג למשתמש, בשפה שנבחרה. t("key") מחזיר את הטקסט; {0}, {1}... מוחלפים
 * בארגומנטים. מפתח חסר מוחזר כמו שהוא (ומודפס לקונסול), כדי שיהיה קל לזהות אותו.
 * המפתחות של הלוגיקה (שמות פציעות באנגלית, שמות NATO, מפתחות המלאי) לא משתנים -
 * רק ממופים לתצוגה כאן.
 */
public final class I18n {

	private static volatile Lang lang = Settings.language();

	private I18n() {
	}

	public static Lang lang() {
		return lang;
	}

	public static boolean rtl() {
		return lang.rtl();
	}

	/** מחליף שפה ושומר אותה להפעלה הבאה. */
	public static void setLang(Lang l) {
		lang = l;
		Settings.setLanguage(l);
	}

	public static String t(String key, Object... args) {
		Map<String, String> table = lang == Lang.HE ? Strings.HE : Strings.EN;
		String s = table.get(key);
		if (s == null) {
			System.out.println("[I18N] missing " + lang + " string: " + key);
			s = key;
		}
		for (int i = 0; i < args.length; i++) {
			s = s.replace("{" + i + "}", String.valueOf(args[i]));
		}
		return s;
	}

	/** "פצוע אחד" / "3 פצועים" לפי השפה. */
	public static String casualties(int n) {
		return n == 1 ? t("count.one") : t("count.many", n);
	}

	/** שם פציעה (המפתח הוא התיאור באנגלית מ-PatientRegistry). */
	public static String injury(String englishKey) {
		return mapped(Strings.INJURY_HE, englishKey);
	}

	/** שם פצוע (המפתח הוא שם ה-NATO באנגלית: Alpha, Bravo...). */
	public static String patient(String natoKey) {
		return mapped(Strings.NATO_HE, natoKey);
	}

	/** שם פריט ציוד (המפתח הוא מפתח המלאי, למשל חוסם_עורקים). */
	public static String item(String inventoryKey) {
		if (lang == Lang.EN) {
			String en = Strings.ITEM_EN.get(inventoryKey);
			return en != null ? en : inventoryKey.replace('_', ' ');
		}
		return Strings.ITEM_HE_DISPLAY.getOrDefault(inventoryKey, inventoryKey.replace('_', ' '));
	}

	/** מספר הקטגוריה (0-5) של פריט במלאי, או -1. */
	public static int itemCategory(String inventoryKey) {
		return Strings.ITEM_CATEGORY.getOrDefault(inventoryKey, -1);
	}

	public static String triage(int priority) {
		return t("triage." + Math.max(1, Math.min(4, priority)));
	}

	public static String consciousness(Consciousness c) {
		if (c == null) {
			return "";
		}
		return switch (c) {
		case ALERT -> t("avpu.alert");
		case UNCONSCIOUS -> t("avpu.unconscious");
		case DEAD -> t("avpu.dead");
		};
	}

	/** הודעת שגיאה של ה-AI בשפה הנוכחית. */
	public static String aiError(AiError e) {
		return t("aierr." + (e == null ? "OTHER" : e.name()));
	}

	private static String mapped(Map<String, String> he, String key) {
		if (key == null) {
			return "";
		}
		return lang == Lang.HE ? he.getOrDefault(key, key) : key;
	}
}
