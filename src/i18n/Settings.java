package i18n;

import java.util.prefs.Preferences;

/** הגדרות משתמש שנשמרות בין הפעלות (כרגע רק השפה). ברירת המחדל: עברית. */
public final class Settings {

	private static final Preferences PREFS = Preferences.userRoot().node("medsim");
	private static final String KEY_LANG = "lang";

	private Settings() {
	}

	public static Lang language() {
		try {
			return Lang.valueOf(PREFS.get(KEY_LANG, Lang.HE.name()));
		} catch (Exception e) {
			return Lang.HE;
		}
	}

	public static void setLanguage(Lang lang) {
		try {
			PREFS.put(KEY_LANG, lang.name());
			PREFS.flush();
		} catch (Exception e) {
			System.out.println("[UI] could not save the language setting: " + e.getMessage());
		}
	}
}
