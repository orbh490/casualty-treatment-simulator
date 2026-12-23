package game.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

import com.jme3.asset.AssetManager;
import com.jme3.input.KeyInput;
import com.jme3.scene.Node;

import i18n.I18n;
import knowledge.LearnPack;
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

	static final Color CARD = new Color(20, 24, 18, 251);
	private static final Color SHADE = new Color(10, 13, 9, 236);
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
	private final LearnPage page;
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
		page = new LearnPage(assets, Math.round(w - (80 + 272 + 20) * s), Math.round(h - 124 * s) - px(66), s);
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
		header.clearHover();
		nav.clearHover();
		footer.clearHover();
		backdrop.redraw();
		refresh();
		guiNode.attachChild(root);
	}

	public void close() {
		if (!open) {
			return;
		}
		open = false;
		page.release();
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
		page.show(topics().isEmpty() ? null : topics().get(index()));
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
		if (page.isDragging()) {
			page.dragTo(page.localY(y));
			return;
		}
		header.moved(x, y);
		nav.moved(x, y);
		footer.moved(x, y);
	}

	@Override
	public void pressed(float x, float y) {
		if (page.contains(x, y)) {
			page.press(page.localX(x), page.localY(y));
		}
	}

	@Override
	public boolean clicked(float x, float y) {
		if (!page.release()) {
			header.clicked(x, y);
			nav.clicked(x, y);
			footer.clicked(x, y);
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

	/** Esc סוגר רק את מסך הלמידה. */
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
	private final class Header extends ClickSprite {
		Header(AssetManager a) {
			super(a, "LearnHeader", Math.round(LearnScreen.this.w - 80 * s), px(50));
		}

		@Override
		protected void draw(Graphics2D g) {
			boolean rtl = I18n.rtl();
			float r = width(), cy = height() / 2f;

			String back = I18n.t("learn.back");
			Font bf = f(14f);
			float bw = textW(g, back, bf) + 46 * s, bh = 38 * s, bx = rtl ? r - bw : 0;
			Paint.round(g, bx, cy - bh / 2, bw, bh, 12 * s, CARD);
			Paint.round(g, bx, cy - bh / 2, bw, bh, 12 * s, hot.isHover("back") ? Theme.FILL_HOVER : Theme.FILL_SOFT);
			Paint.chevron(g, rtl ? bx + bw - 18 * s : bx + 18 * s, cy, rtl ? 1 : -1, s, Theme.TEXT_2);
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
	private final class Nav extends ClickSprite {
		Nav(AssetManager a) {
			super(a, "LearnNav", px(272), Math.round(LearnScreen.this.h - 124 * s));
		}

		@Override
		protected void draw(Graphics2D g) {
			boolean rtl = I18n.rtl();
			int cw = width(), ch = height();
			Paint.panel(g, 0, 0, cw, ch, 20 * s, CARD);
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
				g.draw(new Line2D.Float(markX, pad + rowH / 2, markX,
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

	/** תחתית לוח הנושא: הקודם והבא, עם שם הנושא. */
	private final class Footer extends ClickSprite {
		Footer(AssetManager a) {
			super(a, "LearnFooter", page.width(), px(66));
		}

		@Override
		protected void draw(Graphics2D g) {
			int cw = width(), ch = height();
			g.setClip(0, 0, cw, ch);
			Paint.panel(g, 0, -60 * s, cw, ch + 60 * s, 20 * s, CARD);
			List<Topic> list = topics();
			if (list.isEmpty()) {
				return;
			}
			g.setColor(Theme.HAIRLINE);
			g.fill(new Rectangle2D.Float(1, 0, cw - 2, 1));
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
			Paint.chevron(g, right ? x + bw - 18 * s : x + 18 * s, y + bh / 2, dir, s, Theme.TEXT_2);
			float l = right ? x + 16 * s : x + 32 * s;
			Paint.text(g, label, font, Theme.TEXT, l, l + bw - 48 * s, y + bh / 2 + 5 * s, 0);
			hot.add(id, x, y, bw, bh, () -> select(to));
		}
	}
}
