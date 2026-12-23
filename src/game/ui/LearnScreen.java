package game.ui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

import com.jme3.asset.AssetManager;
import com.jme3.input.KeyInput;
import com.jme3.scene.Node;

import i18n.I18n;
import knowledge.LearnPack;
import knowledge.LearnPack.Kind;
import knowledge.LearnPack.Section;
import knowledge.LearnPack.Topic;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Text;

/**
 * מסך הלמידה שנפתח מהתפריט: סכמת הטיפול שלב אחר שלב, ופרוטוקולים לפציעות נפוצות.
 * רשימת הנושאים בצד ההתחלה, והנושא הפתוח לידה עם גלילה. התוכן נטען מקבצים מקומיים
 * (LearnPack) בכל פתיחה; כשהם חסרים מוצגת הודעה במקום.
 *
 * המסך לא נרשם לקלט בעצמו: התפריט מעביר אליו עכבר ומקשים כל עוד הוא פתוח.
 */
public final class LearnScreen implements GuiPointer.Target {

	public enum Tab {
		SCHEME, PROTOCOLS
	}

	private static final Color CARD = new Color(20, 24, 18, 234);
	private static final Color SHADE = new Color(10, 13, 9, 176);
	/** פיקסלים (בעיצוב) לכל צעד גלגלת. */
	private static final float WHEEL_STEP = 90f;

	private final Node guiNode;
	private final Runnable onClose;
	private final int w, h;
	/** קנה מידה ביחס לעיצוב (1280x720). */
	private final float s;
	private final Node root = new Node("LearnScreen");
	private final Backdrop backdrop;
	private final Header header;
	private final Nav nav;
	private final Page page;
	private final Footer footer;

	private LearnPack pack;
	private Tab tab = Tab.SCHEME;
	/** הנושא הפתוח בכל לשונית, כדי שמעבר בין הלשוניות לא יאבד את המקום. */
	private final int[] selected = new int[Tab.values().length];
	private boolean open;

	public LearnScreen(AssetManager assets, Node guiNode, int w, int h, Runnable onClose) {
		this.guiNode = guiNode;
		this.onClose = onClose;
		this.w = w;
		this.h = h;
		this.s = Math.min(w / 1280f, h / 720f);
		backdrop = new Backdrop(assets);
		header = new Header(assets);
		nav = new Nav(assets);
		page = new Page(assets);
		footer = new Footer(assets);
		for (CanvasSprite c : List.of(backdrop, header, nav, page, footer)) {
			c.attachTo(root);
		}
	}

	// ---------------------------------------------------------------- מצב

	public boolean isOpen() {
		return open;
	}

	public void open(Tab t) {
		pack = LearnPack.load(LearnPack.DEFAULT_DIR, I18n.lang());
		pack.problems().forEach(p -> System.out.println("[LEARN] " + p));
		tab = t;
		for (Tab x : Tab.values()) {
			selected[x.ordinal()] = Math.min(selected[x.ordinal()], Math.max(0, topics(x).size() - 1));
		}
		open = true;
		layout();
		header.hot.clearHover();
		nav.hot.clearHover();
		footer.hot.clearHover();
		backdrop.redraw();
		refresh();
		guiNode.attachChild(root);
	}

	public void close() {
		if (!open) {
			return;
		}
		open = false;
		page.dragging = false;
		root.removeFromParent();
		onClose.run();
	}

	private List<Topic> topics(Tab t) {
		return t == Tab.SCHEME ? pack.scheme() : pack.protocols();
	}

	private List<Topic> topics() {
		return topics(tab);
	}

	private int index() {
		return selected[tab.ordinal()];
	}

	private void setTab(Tab t) {
		if (t != tab) {
			tab = t;
			refresh();
		}
	}

	private void select(int i) {
		if (i >= 0 && i < topics().size() && i != index()) {
			selected[tab.ordinal()] = i;
			refresh();
		}
	}

	private void refresh() {
		header.redraw();
		nav.redraw();
		page.rebuild();
		footer.redraw();
	}

	/** הרשימה בצד ההתחלה (ימין בעברית), והנושא בצד השני. */
	private void layout() {
		boolean rtl = I18n.rtl();
		float m = 40 * s, top = h - 92 * s;
		backdrop.setPosition(0, 0, 2f);
		header.setTopLeft(m, h - 26 * s, 3f);
		nav.setTopLeft(rtl ? w - m - nav.width() : m, top, 3f);
		float px = rtl ? m : w - m - page.width();
		page.setTopLeft(px, top, 3f);
		footer.setTopLeft(px, top - page.height(), 3f);
	}

	/** גלילה חלקה; לקרוא בכל פריים. */
	public void update(float tpf) {
		if (open) {
			page.animate(tpf);
		}
	}

	// ---------------------------------------------------------------- קלט

	@Override
	public void moved(float x, float y) {
		if (page.dragging) {
			page.dragTo(page.localY(y));
			return;
		}
		hover(header, header.hot, x, y);
		hover(nav, nav.hot, x, y);
		hover(footer, footer.hot, x, y);
	}

	private static void hover(CanvasSprite c, Hotspots hot, float x, float y) {
		if (c.contains(x, y) ? hot.hover(c.localX(x), c.localY(y)) : hot.clearHover()) {
			c.redraw();
		}
	}

	@Override
	public void pressed(float x, float y) {
		if (page.contains(x, y)) {
			page.press(page.localX(x), page.localY(y));
		}
	}

	@Override
	public boolean clicked(float x, float y) {
		if (page.dragging) {
			page.dragging = false;
			return true;
		}
		if (header.contains(x, y)) {
			header.hot.click(header.localX(x), header.localY(y));
		} else if (nav.contains(x, y)) {
			nav.hot.click(nav.localX(x), nav.localY(y));
		} else if (footer.contains(x, y)) {
			footer.hot.click(footer.localX(x), footer.localY(y));
		}
		return true;
	}

	@Override
	public void scrolled(float x, float y, float notches) {
		page.scrollBy(-notches * WHEEL_STEP * s);
	}

	@Override
	public void key(int keyCode) {
		boolean rtl = I18n.rtl();
		switch (keyCode) {
		case KeyInput.KEY_ESCAPE -> close();
		case KeyInput.KEY_LEFT -> select(index() + (rtl ? 1 : -1));
		case KeyInput.KEY_RIGHT -> select(index() + (rtl ? -1 : 1));
		case KeyInput.KEY_DOWN -> page.scrollBy(WHEEL_STEP * s);
		case KeyInput.KEY_UP -> page.scrollBy(-WHEEL_STEP * s);
		case KeyInput.KEY_PGDN -> page.scrollBy(page.height() * 0.8f);
		case KeyInput.KEY_PGUP -> page.scrollBy(-page.height() * 0.8f);
		default -> {
		}
		}
	}

	/** Esc סוגר רק את מסך הלמידה, ולא מגיע למיפוי היציאה של המנוע. */
	@Override
	public boolean consumes(int keyCode) {
		return open && keyCode == KeyInput.KEY_ESCAPE;
	}

	// ---------------------------------------------------------------- עזר לציור

	private int px(float v) {
		return Math.max(1, Math.round(v * s));
	}

	private Font f(float size) {
		return Theme.font(size * s);
	}

	private Font f(Weight wt, float size) {
		return Theme.font(wt, size * s);
	}

	private static float textW(Graphics2D g, String t, Font font) {
		g.setFont(font);
		return Text.width(g, t);
	}

	/** חץ קטן. dir: 1 ימינה, -1 שמאלה. */
	private void chevron(Graphics2D g, float cx, float cy, int dir, Color c) {
		g.setColor(c);
		g.setStroke(new BasicStroke(1.8f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		java.awt.geom.Path2D p = new java.awt.geom.Path2D.Float();
		p.moveTo(cx - 2.5f * s * dir, cy - 5 * s);
		p.lineTo(cx + 2.5f * s * dir, cy);
		p.lineTo(cx - 2.5f * s * dir, cy + 5 * s);
		g.draw(p);
	}

	// ---------------------------------------------------------------- רכיבים

	private final class Backdrop extends CanvasSprite {
		Backdrop(AssetManager a) {
			super(a, "LearnBackdrop", w, h);
		}

		@Override
		protected void paint(Graphics2D g) {
			g.setColor(SHADE);
			g.fillRect(0, 0, w, h);
		}
	}

	/** חזרה לתפריט, כותרת המסך ובורר הלשוניות. */
	private final class Header extends CanvasSprite {
		final Hotspots hot = new Hotspots();

		Header(AssetManager a) {
			super(a, "LearnHeader", Math.round(LearnScreen.this.w - 80 * s), px(50));
		}

		@Override
		protected void paint(Graphics2D g) {
			hot.clear();
			boolean rtl = I18n.rtl();
			float r = width(), cy = height() / 2f;

			String back = I18n.t("learn.back");
			Font bf = f(14f);
			float bw = textW(g, back, bf) + 46 * s, bh = 38 * s, bx = rtl ? r - bw : 0;
			Paint.round(g, bx, cy - bh / 2, bw, bh, 12 * s, CARD);
			Paint.round(g, bx, cy - bh / 2, bw, bh, 12 * s, hot.isHover("back") ? Theme.FILL_HOVER : Theme.FILL_SOFT);
			chevron(g, rtl ? bx + bw - 18 * s : bx + 18 * s, cy, rtl ? 1 : -1, Theme.TEXT_2);
			Paint.text(g, back, bf, Theme.TEXT, rtl ? bx + 14 * s : bx + 30 * s, rtl ? bx + bw - 30 * s : bx + bw - 14 * s,
					cy + 5 * s, -1);
			hot.add("back", bx, cy - bh / 2, bw, bh, LearnScreen.this::close);

			float tl = rtl ? 0 : bw + 20 * s, tr = rtl ? r - bw - 20 * s : r;
			Paint.text(g, I18n.t(tab == Tab.SCHEME ? "menu.learn.scheme" : "menu.learn.protocols"),
					f(Weight.SEMIBOLD, 24f), Theme.TEXT, tl, tr, cy + 9 * s, -1);

			// בורר: שתי הלשוניות בצד הסוף, הראשונה קרובה לתחילת השורה
			Font tf = f(14f);
			Tab[] tabs = Tab.values();
			float[] ws = new float[tabs.length];
			float total = 8 * s;
			for (Tab t : tabs) {
				ws[t.ordinal()] = textW(g, I18n.t("learn.tab." + t.name()), tf) + 32 * s;
				total += ws[t.ordinal()];
			}
			float x = rtl ? 0 : r - total, th = 40 * s;
			Paint.round(g, x, cy - th / 2, total, th, 13 * s, CARD);
			Paint.roundStroke(g, x, cy - th / 2, total, th, 13 * s, Theme.OUTLINE, 1f);
			x += 4 * s;
			for (int i = 0; i < tabs.length; i++) {
				Tab t = tabs[rtl ? tabs.length - 1 - i : i];
				float tw = ws[t.ordinal()];
				if (t == tab || hot.isHover(t.name())) {
					Paint.round(g, x, cy - 16 * s, tw, 32 * s, 10 * s, t == tab ? Theme.FILL_SELECTED : Theme.FILL);
				}
				Paint.text(g, I18n.t("learn.tab." + t.name()), tf, t == tab ? Theme.TEXT : Theme.TEXT_2, x, x + tw,
						cy + 5 * s, 0);
				hot.add(t.name(), x, cy - th / 2, tw, th, () -> setTab(t));
				x += tw;
			}
		}
	}

	/** רשימת הנושאים. בסכמה הסימנים מחוברים בקו, כי זה רצף אחד. */
	private final class Nav extends CanvasSprite {
		final Hotspots hot = new Hotspots();

		Nav(AssetManager a) {
			super(a, "LearnNav", px(272), Math.round(LearnScreen.this.h - 124 * s));
		}

		@Override
		protected void paint(Graphics2D g) {
			hot.clear();
			boolean rtl = I18n.rtl();
			int cw = width(), ch = height();
			Paint.round(g, 0, 0, cw, ch, 20 * s, CARD);
			Paint.roundStroke(g, 0, 0, cw, ch, 20 * s, Theme.HAIRLINE, 1f);
			List<Topic> list = topics();
			if (list.isEmpty()) {
				return;
			}
			boolean marks = tab == Tab.SCHEME;
			float pad = 10 * s;
			float rowH = Math.min((marks ? 62 : 44) * s, (ch - pad * 2) / list.size());
			float markX = rtl ? cw - pad - 28 * s : pad + 28 * s;
			if (marks) {
				g.setColor(Theme.FILL_SELECTED);
				g.setStroke(new BasicStroke(1.5f * s));
				g.draw(new java.awt.geom.Line2D.Float(markX, pad + rowH / 2, markX,
						pad + rowH * (list.size() - 0.5f)));
			}
			for (int i = 0; i < list.size(); i++) {
				Topic t = list.get(i);
				float y = pad + i * rowH, cy = y + rowH / 2;
				boolean on = i == index(), hov = hot.isHover("t" + i);
				if (on || hov) {
					Paint.round(g, pad, y + 1, cw - pad * 2, rowH - 2, 11 * s, on ? Theme.FILL_HOVER : Theme.FILL_SOFT);
				}
				Color c = on ? Theme.TEXT : Theme.TEXT_SOFT;
				Font font = f(on ? Weight.MEDIUM : Weight.REGULAR, 15f);
				if (marks) {
					mark(g, markX, cy, t.mark(), on);
					float l = rtl ? pad + 10 * s : markX + 28 * s, r = rtl ? markX - 28 * s : cw - pad - 10 * s;
					float lh = 20 * s;
					float th = Paint.wrappedHeight(t.title(), font, g.getFontRenderContext(), r - l, lh);
					Paint.paragraph(g, t.title(), font, c, l, r, cy - th / 2, lh);
				} else {
					float l = pad + 14 * s, r = cw - pad - 14 * s;
					Paint.text(g, Paint.fit(g, t.title(), font, r - l), font, c, l, r, cy + 5 * s, -1);
				}
				int idx = i;
				hot.add("t" + i, pad, y, cw - pad * 2, rowH, () -> select(idx));
			}
		}

		private void mark(Graphics2D g, float cx, float cy, String m, boolean on) {
			if (m.isEmpty()) {
				Paint.dot(g, cx, cy, 6 * s, on ? Theme.TEXT : Theme.TEXT_MUTED);
				return;
			}
			float r = 16 * s;
			Paint.dot(g, cx, cy, r, on ? Theme.TEXT : new Color(44, 50, 40));
			Paint.text(g, m, f(Weight.SEMIBOLD, 15f), on ? Theme.BG : Theme.TEXT, cx - r, cx + r, cy + 5.5f * s, 0);
		}
	}

	/**
	 * הנושא הפתוח. מצויר פעם אחת לתמונה גבוהה, והגלילה רק מזיזה אותה. שלבים, סימנים
	 * ורשימות בטור הראשי; מה לזכור, מה אסור ומה שייך למטפל בכיר בטור הצדדי.
	 */
	private final class Page extends CanvasSprite {
		private final float pad = 34 * s;
		private BufferedImage content;
		private float offset, target, grab;
		boolean dragging;

		Page(AssetManager a) {
			super(a, "LearnPage", Math.round(LearnScreen.this.w - (80 + 272 + 20) * s),
					Math.round(LearnScreen.this.h - 124 * s) - px(66));
		}

		void rebuild() {
			offset = target = 0;
			dragging = false;
			content = null;
			if (!topics().isEmpty()) {
				// פעם אחת למדידה ופעם אחת לתמונה בגובה המדויק
				int ch = (int) Math.ceil(draw(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)));
				content = new BufferedImage(width(), Math.max(1, ch), BufferedImage.TYPE_INT_ARGB);
				draw(content);
			}
			redraw();
		}

		private float max() {
			return content == null ? 0 : Math.max(0, content.getHeight() - height());
		}

		void scrollBy(float d) {
			target = Math.max(0, Math.min(max(), target + d));
		}

		void animate(float tpf) {
			if (offset == target) {
				return;
			}
			offset += (target - offset) * Math.min(1f, tpf * 16f);
			if (Math.abs(target - offset) < 0.5f) {
				offset = target;
			}
			redraw();
		}

		private float thumbH() {
			return Math.max(40 * s, trackH() * height() / content.getHeight());
		}

		private float trackH() {
			return height() - 32 * s;
		}

		private float thumbY() {
			return 16 * s + (trackH() - thumbH()) * offset / max();
		}

		/** לחיצה על פס הגלילה: תופסת את הידית, או מקפיצה אותה אל העכבר. */
		void press(float x, float y) {
			boolean onBar = I18n.rtl() ? x < 22 * s : x > width() - 22 * s;
			if (max() <= 0 || !onBar) {
				return;
			}
			dragging = true;
			boolean onThumb = y >= thumbY() && y <= thumbY() + thumbH();
			grab = onThumb ? y - thumbY() : thumbH() / 2;
			dragTo(y);
		}

		void dragTo(float y) {
			float k = (y - grab - 16 * s) / Math.max(1f, trackH() - thumbH());
			offset = target = Math.max(0, Math.min(1, k)) * max();
			redraw();
		}

		@Override
		protected void paint(Graphics2D g) {
			int cw = width(), ch = height();
			// הלוח ממשיך לתוך השורה התחתונה, ולכן מעוגל רק למעלה
			g.setClip(0, 0, cw, ch);
			Paint.round(g, 0, 0, cw, ch + 60 * s, 20 * s, CARD);
			Paint.roundStroke(g, 0, 0, cw, ch + 60 * s, 20 * s, Theme.HAIRLINE, 1f);
			if (content == null) {
				float cy = ch / 2f;
				Paint.text(g, I18n.t("learn.empty"), f(Weight.SEMIBOLD, 20f), Theme.TEXT, pad, cw - pad, cy, 0);
				Paint.text(g, I18n.t("learn.empty.how"), f(15f), Theme.TEXT_2, pad, cw - pad, cy + 30 * s, 0);
				return;
			}
			BufferedImage view = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
			Graphics2D v = view.createGraphics();
			v.drawImage(content, 0, -Math.round(offset), null);
			// דהייה בקצה שיש מעבר לו עוד תוכן
			v.setComposite(AlphaComposite.DstOut);
			float fade = 34 * s;
			if (offset > 1) {
				v.setPaint(new GradientPaint(0, 0, Color.BLACK, 0, fade, new Color(0, 0, 0, 0)));
				v.fillRect(0, 0, cw, Math.round(fade));
			}
			if (offset < max() - 1) {
				v.setPaint(new GradientPaint(0, ch - fade, new Color(0, 0, 0, 0), 0, ch, Color.BLACK));
				v.fillRect(0, Math.round(ch - fade), cw, Math.round(fade) + 1);
			}
			v.dispose();
			g.drawImage(view, 0, 0, null);
			if (max() > 0) {
				float x = I18n.rtl() ? 9 * s : cw - 14 * s;
				Paint.round(g, x, thumbY(), 5 * s, thumbH(), 3 * s, new Color(255, 255, 255, dragging ? 120 : 64));
			}
		}

		/** מצייר את הנושא מלמעלה ומחזיר את הגובה הכולל. */
		private float draw(BufferedImage img) {
			Graphics2D g = img.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			boolean rtl = I18n.rtl();
			Topic t = topics().get(index());
			float l = pad, r = width() - pad, y = 30 * s;

			// כותרת, ולידה אות השלב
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
			float sw = src.isEmpty() ? 0 : textW(g, src, sf) + 24 * s;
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
			y = Math.max(ty, y + (t.mark().isEmpty() ? 0 : 54 * s)) + 24 * s;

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

		private boolean aside(Kind k) {
			return k == Kind.KEY || k == Kind.NEVER || k == Kind.SENIOR;
		}

		private String heading(Section x) {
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
			g.setStroke(new BasicStroke(1.8f * s, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(new java.awt.geom.Line2D.Float(cx - d, cy - d, cx + d, cy + d));
			g.draw(new java.awt.geom.Line2D.Float(cx - d, cy + d, cx + d, cy - d));
		}
	}

	/** תחתית לוח הנושא: הקודם והבא, עם שם הנושא. */
	private final class Footer extends CanvasSprite {
		final Hotspots hot = new Hotspots();

		Footer(AssetManager a) {
			super(a, "LearnFooter", page.width(), px(66));
		}

		@Override
		protected void paint(Graphics2D g) {
			hot.clear();
			int cw = width(), ch = height();
			g.setClip(0, 0, cw, ch);
			Paint.round(g, 0, -60 * s, cw, ch + 60 * s, 20 * s, CARD);
			Paint.roundStroke(g, 0, -60 * s, cw, ch + 60 * s, 20 * s, Theme.HAIRLINE, 1f);
			List<Topic> list = topics();
			if (list.isEmpty()) {
				return;
			}
			g.setColor(Theme.HAIRLINE);
			g.fill(new java.awt.geom.Rectangle2D.Float(1, 0, cw - 2, 1));
			boolean rtl = I18n.rtl();
			if (index() > 0) {
				button(g, "prev", I18n.t("learn.prev", list.get(index() - 1).title()), rtl, rtl ? 1 : -1, index() - 1);
			}
			if (index() < list.size() - 1) {
				button(g, "next", I18n.t("learn.next", list.get(index() + 1).title()), !rtl, rtl ? -1 : 1, index() + 1);
			}
		}

		/** right: מוצמד לימין הלוח. החץ תמיד בצד החיצוני, לכיוון dir. */
		private void button(Graphics2D g, String id, String label, boolean right, int dir, int to) {
			Font font = f(14f);
			float bw = textW(g, label, font) + 48 * s, bh = 38 * s, y = (height() - bh) / 2f;
			float x = right ? width() - 20 * s - bw : 20 * s;
			Paint.round(g, x, y, bw, bh, 12 * s, hot.isHover(id) ? Theme.FILL_HOVER : Theme.FILL);
			chevron(g, right ? x + bw - 18 * s : x + 18 * s, y + bh / 2, dir, Theme.TEXT_2);
			float l = right ? x + 16 * s : x + 32 * s;
			Paint.text(g, label, font, Theme.TEXT, l, l + bw - 48 * s, y + bh / 2 + 5 * s, 0);
			hot.add(id, x, y, bw, bh, () -> select(to));
		}
	}
}
