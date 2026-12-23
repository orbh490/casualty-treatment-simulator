package game.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.List;

import i18n.I18n;
import knowledge.LearnPack.Kind;
import knowledge.LearnPack.Section;
import knowledge.LearnPack.Topic;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Text;

/**
 * מצייר נושא אחד ממסך הלמידה. שלבים, סימנים ורשימות בטור הראשי; מה לזכור, מה אסור
 * ומה שייך למטפל בכיר בטור הצדדי.
 */
final class TopicPainter {

	/** קנה מידה ביחס לעיצוב. */
	private final float s;
	private final int width;

	TopicPainter(float s, int width) {
		this.s = s;
		this.width = width;
	}

	private Font f(float size) {
		return Theme.font(size * s);
	}

	private Font f(Weight wt, float size) {
		return Theme.font(wt, size * s);
	}

	/** פעם אחת למדידה, ופעם אחת לתמונה בגובה המדויק. */
	BufferedImage paint(Topic t) {
		int height = (int) Math.ceil(draw(t, new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)));
		BufferedImage img = new BufferedImage(width, Math.max(1, height), BufferedImage.TYPE_INT_ARGB);
		draw(t, img);
		return img;
	}

	/** מצייר מלמעלה ומחזיר את הגובה הכולל. */
	private float draw(Topic t, BufferedImage img) {
		Graphics2D g = Paint.smooth(img.createGraphics());
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		boolean rtl = I18n.rtl();
		float l = 34 * s, r = width - l, y = 30 * s;

		y = head(g, t, l, r, y);
		List<Section> main = t.sections().stream().filter(x -> !aside(x.kind())).toList();
		List<Section> side = t.sections().stream().filter(x -> aside(x.kind())).toList();
		boolean two = !main.isEmpty() && !side.isEmpty();
		float sideW = 286 * s, gap = 34 * s;
		float ml = two && rtl ? l + sideW + gap : l, mr = two && !rtl ? r - sideW - gap : r;
		float my = y;
		for (Section x : main) {
			my = plain(g, x, ml, mr, my) + 24 * s;
		}
		float sl = !two ? l : rtl ? l : r - sideW, sr = !two ? r : rtl ? l + sideW : r, sy = y;
		for (Section x : side) {
			sy = card(g, x, sl, sr, sy) + 12 * s;
		}
		g.dispose();
		return Math.max(my - 24 * s, sy - 12 * s) + 20 * s;
	}

	/** כותרת, תקציר ומקור, ולידם אות השלב. מחזיר איפה הקטעים מתחילים. */
	private float head(Graphics2D g, Topic t, float l, float r, float y) {
		boolean rtl = I18n.rtl();
		float tl = l, tr = r;
		if (!t.mark().isEmpty()) {
			float box = 54 * s, bx = rtl ? r - box : l;
			Paint.round(g, bx, y, box, box, 15 * s, Theme.TEXT);
			Paint.text(g, t.mark(), f(Weight.SEMIBOLD, 30f), Theme.BG, bx, bx + box, y + 38 * s, 0);
			tl = rtl ? l : l + box + 18 * s;
			tr = rtl ? r - box - 18 * s : r;
		}
		String src = t.source().isEmpty() ? "" : I18n.t("learn.source." + t.source());
		Font sf = f(12.5f);
		g.setFont(sf);
		float sw = src.isEmpty() ? 0 : Text.width(g, src) + 24 * s;
		if (sw > 0) {
			float sx = rtl ? tl : tr - sw;
			Paint.round(g, sx, y + 3 * s, sw, 26 * s, 13 * s, Theme.FILL);
			Paint.text(g, src, sf, Theme.TEXT_2, sx, sx + sw, y + 20.5f * s, 0);
		}
		float hl = rtl ? tl + sw + 16 * s : tl, hr = rtl ? tr : tr - sw - 16 * s;
		float ty = Paint.paragraph(g, t.title(), f(Weight.SEMIBOLD, 28f), Theme.TEXT, hl, hr, y - 3 * s, 36 * s);
		if (!t.summary().isEmpty()) {
			ty = Paint.paragraph(g, t.summary(), f(16f), Theme.TEXT_2, tl, tr, ty, 24 * s);
		}
		return Math.max(ty, y + (t.mark().isEmpty() ? 0 : 54 * s)) + 24 * s;
	}

	private static boolean aside(Kind k) {
		return k == Kind.KEY || k == Kind.NEVER || k == Kind.SENIOR;
	}

	private static String heading(Section x) {
		return x.title().isEmpty() ? I18n.t("learn.kind." + x.kind().name()) : x.title();
	}

	/** קטע בטור הראשי: שלבים ממוספרים, או נקודות. */
	private float plain(Graphics2D g, Section x, float l, float r, float y) {
		boolean rtl = I18n.rtl();
		Paint.text(g, heading(x), f(Weight.SEMIBOLD, 17f), Theme.TEXT, l, r, y + 16 * s, -1);
		y += 32 * s;
		boolean steps = x.kind() == Kind.STEPS;
		Font font = f(16f);
		float lh = 24 * s, in = (steps ? 40 : 22) * s;
		for (int i = 0; i < x.items().size(); i++) {
			float cy = y + lh / 2;
			if (steps) {
				float cx = rtl ? r - 13 * s : l + 13 * s;
				Paint.dot(g, cx, cy, 13 * s, new Color(255, 255, 255, 26));
				Paint.text(g, String.valueOf(i + 1), f(Weight.MEDIUM, 13f), Theme.TEXT, cx - 13 * s, cx + 13 * s,
						cy + 4.5f * s, 0);
			} else {
				Paint.dot(g, rtl ? r - 6 * s : l + 6 * s, cy, 3 * s,
						x.kind() == Kind.SIGNS ? Theme.WARN : Theme.TEXT_MUTED);
			}
			y = Paint.paragraph(g, x.items().get(i), font, Theme.TEXT_SOFT, rtl ? l : l + in, rtl ? r - in : r, y, lh)
					+ (steps ? 9 : 5) * s;
		}
		return y;
	}

	/** קטע בטור הצדדי: כרטיס בצבע לפי הסוג. */
	private float card(Graphics2D g, Section x, float l, float r, float y) {
		boolean rtl = I18n.rtl();
		Color accent = switch (x.kind()) {
		case NEVER -> Theme.ERROR;
		case KEY -> Theme.WARN;
		default -> Theme.TEXT_2;
		};
		Font font = f(15f);
		float in = 16 * s, lh = 22 * s, bullet = 18 * s, gap = 7 * s;
		float tl = rtl ? l + in : l + in + bullet, tr = rtl ? r - in - bullet : r - in;
		float ch = 46 * s;
		for (String it : x.items()) {
			ch += Paint.wrappedHeight(it, font, g.getFontRenderContext(), tr - tl, lh) + gap;
		}
		ch += 8 * s;
		Paint.round(g, l, y, r - l, ch, 14 * s, Theme.alpha(accent, 0.09f));
		Paint.roundStroke(g, l, y, r - l, ch, 14 * s, Theme.alpha(accent, 0.32f), 1f);
		Paint.text(g, heading(x), f(Weight.SEMIBOLD, 15f), x.kind() == Kind.NEVER ? Theme.ERROR_TEXT : accent, l + in,
				r - in, y + 28 * s, -1);
		float iy = y + 42 * s;
		for (String it : x.items()) {
			float cx = rtl ? r - in - 5 * s : l + in + 5 * s, cy = iy + lh / 2;
			if (x.kind() == Kind.NEVER) {
				cross(g, cx, cy, accent);
			} else {
				Paint.dot(g, cx, cy, 2.8f * s, accent);
			}
			iy = Paint.paragraph(g, it, font, Theme.TEXT_SOFT, tl, tr, iy, lh) + gap;
		}
		return y + ch;
	}

	private void cross(Graphics2D g, float cx, float cy, Color c) {
		float d = 3.6f * s;
		g.setColor(c);
		g.setStroke(Paint.pen(1.8f * s));
		g.draw(new Line2D.Float(cx - d, cy - d, cx + d, cy + d));
		g.draw(new Line2D.Float(cx - d, cy + d, cx + d, cy - d));
	}
}
