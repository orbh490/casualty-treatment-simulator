package ui.kit;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.text.AttributedString;

import i18n.I18n;

/**
 * ציור טקסט בכיוון של השפה הנוכחית. drawString רגיל מניח כיוון שמאל-לימין, ובעברית
 * שורה עם מספרים או סימני פיסוק יוצאת מבולגנת. כאן הכיוון נקבע במפורש.
 */
public final class Text {

	private Text() {
	}

	public static TextLayout layout(String text, Font font, FontRenderContext frc, boolean rtl) {
		AttributedString as = new AttributedString(text.isEmpty() ? " " : text);
		as.addAttribute(TextAttribute.FONT, font);
		as.addAttribute(TextAttribute.RUN_DIRECTION, rtl ? TextAttribute.RUN_DIRECTION_RTL : TextAttribute.RUN_DIRECTION_LTR);
		return new TextLayout(as.getIterator(), frc);
	}

	public static float width(Graphics2D g, String text) {
		return text.isEmpty() ? 0 : layout(text, g.getFont(), g.getFontRenderContext(), I18n.rtl()).getAdvance();
	}

	/** מצייר כשהצד השמאלי של הטקסט ב-x. */
	public static void draw(Graphics2D g, String text, float x, float baseline) {
		if (!text.isEmpty()) {
			layout(text, g.getFont(), g.getFontRenderContext(), I18n.rtl()).draw(g, x, baseline);
		}
	}

	/** מצייר כשמרכז הטקסט ב-cx. */
	public static void drawCentered(Graphics2D g, String text, float cx, float baseline) {
		draw(g, text, cx - width(g, text) / 2f, baseline);
	}

	/** מצייר מיושר לתחילת השורה לפי השפה: מימין בעברית, משמאל באנגלית, בתוך [left, right]. */
	public static void drawStart(Graphics2D g, String text, float left, float right, float baseline) {
		draw(g, text, I18n.rtl() ? right - width(g, text) : left, baseline);
	}

	/** מיושר לסוף השורה לפי השפה. */
	public static void drawEnd(Graphics2D g, String text, float left, float right, float baseline) {
		draw(g, text, I18n.rtl() ? left : right - width(g, text), baseline);
	}

	/** זמן תרגיל: 75 שניות הן 01:15. */
	public static String clock(int seconds) {
		return String.format("%02d:%02d", seconds / 60, seconds % 60);
	}
}
