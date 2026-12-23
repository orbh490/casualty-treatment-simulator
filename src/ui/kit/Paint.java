package ui.kit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

import i18n.I18n;
import ui.Theme;

/** כלי ציור משותפים ל-Swing ולרכיבים שבתוך המשחק: צורות עגולות וטקסט עם גלישת שורות. */
public final class Paint {

	private Paint() {
	}

	/** החלקת קצוות וטקסט, ומידות טקסט מדויקות. כל ציור בפרויקט עובר דרך כאן. */
	public static Graphics2D smooth(Graphics2D g) {
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		return g;
	}

	/** עותק מוחלק לציור ב-paintComponent. צריך dispose בסוף. */
	public static Graphics2D begin(Graphics g) {
		return smooth((Graphics2D) g.create());
	}

	/** Graphics בלי תמונה אמיתית, למדידת טקסט לפני שיש על מה לצייר. צריך dispose בסוף. */
	public static Graphics2D scratch() {
		return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
	}

	/** קו עם קצוות ופינות עגולים. */
	public static BasicStroke pen(float width) {
		return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
	}

	/** לוח: מילוי מעוגל עם קו מתאר עדין. */
	public static void panel(Graphics2D g, float x, float y, float w, float h, float r, Color fill) {
		round(g, x, y, w, h, r, fill);
		roundStroke(g, x, y, w, h, r, Theme.HAIRLINE, 1f);
	}

	/** חץ קטן. dir: 1 ימינה, -1 שמאלה. scale 1 הוא חץ של 5 על 10 פיקסלים. */
	public static void chevron(Graphics2D g, float cx, float cy, int dir, float scale, Color c) {
		g.setColor(c);
		g.setStroke(pen(1.8f * scale));
		Path2D p = new Path2D.Float();
		p.moveTo(cx - 2.5f * scale * dir, cy - 5 * scale);
		p.lineTo(cx + 2.5f * scale * dir, cy);
		p.lineTo(cx - 2.5f * scale * dir, cy + 5 * scale);
		g.draw(p);
	}

	/** לוגו המוצר: צלב לבן בריבוע אדום עגול. */
	public static void logo(Graphics2D g, float x, float y, float size) {
		round(g, x, y, size, size, size * 0.28f, Theme.PRIMARY);
		cross(g, x + size / 2f, y + size / 2f, size * 0.44f);
	}

	/** צלב רפואי לבן. */
	public static void cross(Graphics2D g, float cx, float cy, float size) {
		float a = size / 2f, b = size * 0.15f;
		Path2D p = new Path2D.Float();
		p.moveTo(cx - b, cy - a);
		p.lineTo(cx + b, cy - a);
		p.lineTo(cx + b, cy - b);
		p.lineTo(cx + a, cy - b);
		p.lineTo(cx + a, cy + b);
		p.lineTo(cx + b, cy + b);
		p.lineTo(cx + b, cy + a);
		p.lineTo(cx - b, cy + a);
		p.lineTo(cx - b, cy + b);
		p.lineTo(cx - a, cy + b);
		p.lineTo(cx - a, cy - b);
		p.lineTo(cx - b, cy - b);
		p.closePath();
		g.setColor(Color.WHITE);
		g.fill(p);
	}

	/**
	 * תג טריאז' בצד הסוף של [left, right], ברוחב הטקסט. priority: 1-3 צבע, 4 מת, 0 עוד
	 * לא סווג (קו מקווקו). baseline נמדד מראש התג.
	 */
	public static void triageTag(Graphics2D g, int priority, float left, float right, float y, float h, float padX,
			Font f, float baseline) {
		String label = priority == 0 ? I18n.t("triage.none") : I18n.triage(priority);
		g.setFont(f);
		float w = Text.width(g, label) + padX * 2, x = I18n.rtl() ? left : right - w;
		if (priority == 0) {
			roundDashed(g, x, y, w, h, h / 2, new Color(255, 255, 255, 90));
		} else {
			round(g, x, y, w, h, h / 2, Theme.triageColor(priority));
		}
		if (priority == 4) {
			roundStroke(g, x, y, w, h, h / 2, new Color(255, 255, 255, 60), 1f);
		}
		Color text = priority == 0 ? Theme.TEXT_2 : priority == 2 ? new Color(30, 26, 12) : Color.WHITE;
		text(g, label, f, text, x, x + w, y + baseline, 0);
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
		g.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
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
}
