package ui.kit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.RoundRectangle2D;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

import i18n.I18n;
import ui.Theme;

/** כלי ציור משותפים ל-Swing ולרכיבים שבתוך המשחק: צורות עגולות וטקסט עם גלישת שורות. */
public final class Paint {

	private Paint() {
	}

	public static void round(Graphics2D g, float x, float y, float w, float h, float r, Color fill) {
		if (fill == null) {
			return;
		}
		float rr = Math.min(r, Math.min(w, h) / 2f) * 2f;
		g.setColor(fill);
		g.fill(new RoundRectangle2D.Float(x, y, w, h, rr, rr));
		// בועה שקופה-בהירה (כרטיס, גלולה, כפתור משני) מקבלת קו מתאר דק, כדי שתיפרד מהרקע
		if (needsOutline(fill, h)) {
			roundStroke(g, x, y, w, h, r, Theme.OUTLINE, 1f);
		}
	}

	/** מילוי לבן-שקוף (כל וריאציות ה-FILL), לא פסים דקים כמו מסילת פס התקדמות. */
	public static boolean needsOutline(Color fill, float h) {
		return fill != null && h > 12 && fill.getAlpha() < 80 && fill.getRed() > 200 && fill.getGreen() > 200
				&& fill.getBlue() > 200;
	}

	public static void roundStroke(Graphics2D g, float x, float y, float w, float h, float r, Color c, float width) {
		float rr = Math.min(r, Math.min(w, h) / 2f) * 2f;
		g.setColor(c);
		g.setStroke(new BasicStroke(width));
		g.draw(new RoundRectangle2D.Float(x + width / 2f, y + width / 2f, w - width, h - width, rr, rr));
	}

	/** קו מקווקו עגול (למשל תג טריאז' שעוד לא נקבע). */
	public static void roundDashed(Graphics2D g, float x, float y, float w, float h, float r, Color c) {
		float rr = Math.min(r, Math.min(w, h) / 2f) * 2f;
		g.setColor(c);
		g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 3f, 3f },
				0f));
		g.draw(new RoundRectangle2D.Float(x + 0.75f, y + 0.75f, w - 1.5f, h - 1.5f, rr, rr));
	}

	public static void dot(Graphics2D g, float cx, float cy, float r, Color c) {
		g.setColor(c);
		g.fill(new java.awt.geom.Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
	}

	/** טקסט בשורה אחת. align: -1 תחילת שורה (לפי שפה), 0 מרכז, 1 סוף שורה. */
	public static void text(Graphics2D g, String s, Font f, Color c, float left, float right, float baseline,
			int align) {
		g.setFont(f);
		g.setColor(c);
		if (align == 0) {
			Text.drawCentered(g, s, (left + right) / 2f, baseline);
		} else if (align < 0) {
			Text.drawStart(g, s, left, right, baseline);
		} else {
			Text.drawEnd(g, s, left, right, baseline);
		}
	}

	/** טקסט מיושר לשמאל תמיד (מספרים, שעון). */
	public static void ltr(Graphics2D g, String s, Font f, Color c, float x, float baseline) {
		g.setFont(f);
		g.setColor(c);
		g.drawString(s, x, baseline);
	}

	public static float ltrWidth(Graphics2D g, String s, Font f) {
		return g.getFontMetrics(f).stringWidth(s);
	}

	/** מפרק טקסט לשורות ברוחב נתון, בכיוון של השפה הנוכחית. */
	public static List<TextLayout> wrap(String s, Font f, FontRenderContext frc, float width) {
		List<TextLayout> lines = new ArrayList<>();
		for (String para : s.split("\n", -1)) {
			if (para.isBlank()) {
				lines.add(Text.layout(" ", f, frc, I18n.rtl()));
				continue;
			}
			AttributedString as = new AttributedString(para);
			as.addAttribute(TextAttribute.FONT, f);
			as.addAttribute(TextAttribute.RUN_DIRECTION,
					I18n.rtl() ? TextAttribute.RUN_DIRECTION_RTL : TextAttribute.RUN_DIRECTION_LTR);
			LineBreakMeasurer m = new LineBreakMeasurer(as.getIterator(), frc);
			while (m.getPosition() < para.length()) {
				lines.add(m.nextLayout(width));
			}
		}
		return lines;
	}

	/** גובה פסקה עטופה. */
	public static float wrappedHeight(String s, Font f, FontRenderContext frc, float width, float lineHeight) {
		return wrap(s, f, frc, width).size() * lineHeight;
	}

	/** מצייר פסקה עטופה מיושרת לתחילת השורה, ומחזיר את ה-y שאחרי השורה האחרונה. */
	public static float paragraph(Graphics2D g, String s, Font f, Color c, float left, float right, float top,
			float lineHeight) {
		g.setColor(c);
		float y = top;
		for (TextLayout l : wrap(s, f, g.getFontRenderContext(), right - left)) {
			float base = y + (lineHeight - (l.getAscent() + l.getDescent())) / 2f + l.getAscent();
			float x = I18n.rtl() ? right - l.getAdvance() : left;
			l.draw(g, x, base);
			y += lineHeight;
		}
		return y;
	}

	/** קיצור טקסט עם "…" כדי שייכנס ברוחב. */
	public static String fit(Graphics2D g, String s, Font f, float width) {
		g.setFont(f);
		if (Text.width(g, s) <= width) {
			return s;
		}
		String t = s;
		while (t.length() > 1 && Text.width(g, t + "…") > width) {
			t = t.substring(0, t.length() - 1);
		}
		return t + "…";
	}

	public static Font font(Theme.Weight w, float size) {
		return Theme.font(w, size);
	}
}
