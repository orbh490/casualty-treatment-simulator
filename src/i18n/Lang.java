package i18n;

/** שפת הממשק. המשתמש בוחר אחת, וכל מה שמוצג על המסך מופיע רק בה - בלי ערבוב. */
public enum Lang {
	HE, EN;

	public boolean rtl() {
		return this == HE;
	}
}
