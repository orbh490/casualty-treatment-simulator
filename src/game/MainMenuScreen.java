package game;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.Image;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.function.BiConsumer;

import javax.imageio.ImageIO;

import com.jme3.asset.AssetManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.math.FastMath;
import com.jme3.scene.Node;

import game.ui.CanvasSprite;
import game.ui.GuiPointer;
import game.ui.Hotspots;
import game.ui.LearnScreen;
import i18n.I18n;
import i18n.Lang;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * התפריט הראשי: לוח צף עם פינות עגולות - בחירת תרחיש (אר"ן, פצוע בודד, כמות
 * מותאמת), בחירת זירה, כפתור התחלה, מצב ה-AI ובורר שפה - וכרטיס מקשים בצד השני.
 * הכול מצויר ב-Java2D (CanvasSprite), כך שהוא בעברית או באנגלית, והפריסה מתהפכת
 * בעברית. הרקע הוא צילום של הזירה הנבחרת עם תנועת זום איטית ומעבר הדרגתי.
 */
public class MainMenuScreen implements GuiPointer.Target {

	private static final int MIN_CUSTOM_COUNT = 1;
	private static final int MAX_CUSTOM_COUNT = 12;
	private static final float FADE_SECONDS = 0.6f;

	private static final int MARGIN = 24;
	private static final int PANEL_W = 440;
	private static final int PAD = 30;
	private static final int KEYS_W = 300, KEYS_H = 224;
	private static final int LEARN_H = 190;

	private enum Scenario {
		NONE, MCI, SINGLE, CUSTOM
	}

	private final AssetManager assetManager;
	private final Node guiNode;
	private final GuiPointer pointer;
	private final int screenWidth, screenHeight;
	private final boolean aiEnabled;
	private final BiConsumer<Integer, Arena.Preset> onStart;

	private Scenario scenario = Scenario.NONE;
	private int customCount = 5;
	private Arena.Preset arena = Arena.Preset.DAY;

	private final Node root = new Node("MainMenu");
	private final Image[] thumbs = new Image[Arena.Preset.values().length];
	private Shade shade;
	private Panel panel;
	private Keys keys;
	private Learn learnCard;
	private final LearnScreen learn;
	private boolean shown;

	private BackgroundFlipbook background, fadingIn;
	private float fadeTime;

	public MainMenuScreen(AssetManager assetManager, Node guiNode, InputManager input, int screenWidth,
			int screenHeight, boolean aiEnabled, BiConsumer<Integer, Arena.Preset> onStart) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.pointer = new GuiPointer(input);
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
		this.aiEnabled = aiEnabled;
		this.onStart = onStart;
		this.learn = new LearnScreen(assetManager, guiNode, screenWidth, screenHeight,
				() -> guiNode.attachChild(root));
		for (Arena.Preset p : Arena.Preset.values()) {
			try {
				thumbs[p.ordinal()] = ImageIO.read(new File("Models", backgroundFor(p)));
			} catch (Exception e) {
				System.out.println("[UI] arena thumbnail missing: " + backgroundFor(p));
			}
		}
	}

	public void show() {
		background = new BackgroundFlipbook(assetManager, backgroundFor(arena), screenWidth, screenHeight);
		background.setDepth(0f);
		background.attachTo(guiNode);

		shade = new Shade();
		panel = new Panel();
		keys = new Keys();
		learnCard = new Learn();
		shade.attachTo(root);
		panel.attachTo(root);
		keys.attachTo(root);
		learnCard.attachTo(root);
		layout();
		guiNode.attachChild(root);
		pointer.add(this);
		shown = true;
	}

	/** מיקום לפי השפה: הלוח בצד ההתחלה (ימין בעברית), המקשים בצד השני. */
	private void layout() {
		boolean rtl = I18n.rtl();
		float panelX = rtl ? screenWidth - MARGIN - PANEL_W : MARGIN;
		panel.setTopLeft(panelX, screenHeight - MARGIN, 3f);
		float keysX = rtl ? MARGIN + 4 : screenWidth - MARGIN - 4 - KEYS_W;
		keys.setPosition(keysX, MARGIN + 4, 3f);
		learnCard.setPosition(keysX, MARGIN + 4 + KEYS_H + 14, 3f);
		shade.setPosition(0, 0, 2f);
		shade.redraw();
		panel.redraw();
		keys.redraw();
		learnCard.redraw();
	}

	// ---------------------------------------------------------------- בחירה

	private int selectedCount() {
		return switch (scenario) {
		case MCI -> 3;
		case SINGLE -> 1;
		case CUSTOM -> customCount;
		case NONE -> 0;
		};
	}

	private void select(Scenario s) {
		scenario = s;
		panel.redraw();
	}

	private void adjustCustom(int delta) {
		customCount = Math.max(MIN_CUSTOM_COUNT, Math.min(MAX_CUSTOM_COUNT, customCount + delta));
		select(Scenario.CUSTOM);
	}

	private void selectArena(Arena.Preset preset) {
		if (preset == arena) {
			return;
		}
		arena = preset;
		panel.redraw();
		// הרקע החדש נכנס מעל הישן בהדרגה, וממשיך את אותה תנועת מצלמה
		if (fadingIn != null) {
			background.detachFrom(guiNode);
			background = fadingIn;
		}
		fadingIn = new BackgroundFlipbook(assetManager, backgroundFor(preset), screenWidth, screenHeight);
		fadingIn.setTime(background.getTime());
		fadingIn.setDepth(1f);
		fadingIn.setAlpha(0f);
		fadingIn.attachTo(guiNode);
		fadeTime = 0f;
	}

	private void setLang(Lang l) {
		if (l == I18n.lang()) {
			return;
		}
		I18n.setLang(l);
		network.AiTreatmentService.setLanguage(l);
		layout();
	}

	private void start() {
		if (selectedCount() > 0) {
			onStart.accept(selectedCount(), arena);
		}
	}

	/** מסך הלמידה מחליף את לוחות התפריט, על אותו רקע; סגירה מחזירה אותם. */
	private void openLearn(LearnScreen.Tab tab) {
		root.removeFromParent();
		if (learnCard.hot.clearHover()) {
			learnCard.redraw();
		}
		learn.open(tab);
	}

	// ---------------------------------------------------------------- קלט

	@Override
	public void moved(float x, float y) {
		if (!shown) {
			return;
		}
		if (learn.isOpen()) {
			learn.moved(x, y);
			return;
		}
		hover(panel, panel.hot, x, y);
		hover(learnCard, learnCard.hot, x, y);
	}

	private static void hover(CanvasSprite c, Hotspots hot, float x, float y) {
		if (c.contains(x, y) ? hot.hover(c.localX(x), c.localY(y)) : hot.clearHover()) {
			c.redraw();
		}
	}

	@Override
	public void pressed(float x, float y) {
		if (shown && learn.isOpen()) {
			learn.pressed(x, y);
		}
	}

	@Override
	public void scrolled(float x, float y, float notches) {
		if (shown && learn.isOpen()) {
			learn.scrolled(x, y, notches);
		}
	}

	@Override
	public boolean consumes(int keyCode) {
		return shown && learn.consumes(keyCode);
	}

	@Override
	public boolean clicked(float x, float y) {
		if (!shown) {
			return false;
		}
		if (learn.isOpen()) {
			return learn.clicked(x, y);
		}
		if (learnCard.contains(x, y)) {
			learnCard.hot.click(learnCard.localX(x), learnCard.localY(y));
			return true;
		}
		if (!panel.contains(x, y)) {
			return false;
		}
		panel.hot.click(panel.localX(x), panel.localY(y));
		return true;
	}

	@Override
	public void key(int keyCode) {
		if (!shown) {
			return;
		}
		if (learn.isOpen()) {
			learn.key(keyCode);
			return;
		}
		if (keyCode == KeyInput.KEY_RETURN || keyCode == KeyInput.KEY_NUMPADENTER) {
			start();
		}
	}

	// ---------------------------------------------------------------- ציור

	/** הצללה עדינה מאחורי הלוח, כדי שהטקסט ייקרא גם על רקע בהיר. */
	private final class Shade extends CanvasSprite {
		Shade() {
			super(assetManager, "MenuShade", screenWidth, screenHeight);
		}

		@Override
		protected void paint(Graphics2D g) {
			float w = screenWidth * 0.6f;
			boolean rtl = I18n.rtl();
			Color dark = new Color(12, 15, 10, 140), clear = new Color(12, 15, 10, 0);
			g.setPaint(rtl ? new GradientPaint(screenWidth, 0, dark, screenWidth - w, 0, clear)
					: new GradientPaint(0, 0, dark, w, 0, clear));
			g.fillRect(0, 0, screenWidth, screenHeight);
		}
	}

	private final class Panel extends CanvasSprite {
		final Hotspots hot = new Hotspots();

		Panel() {
			super(assetManager, "MenuPanel", PANEL_W, Math.min(screenHeight - MARGIN * 2, 700));
		}

		@Override
		protected void paint(Graphics2D g) {
			hot.clear();
			int w = width(), h = height();
			Paint.round(g, 0, 0, w, h, 20, Theme.MENU_PANEL);
			Paint.roundStroke(g, 0, 0, w, h, 20, Theme.HAIRLINE, 1f);
			boolean rtl = I18n.rtl();
			float l = PAD, r = w - PAD;

			// לוגו וכותרת
			float logoX = rtl ? r - 46 : l;
			Paint.round(g, logoX, PAD, 46, 46, 13, Theme.PRIMARY);
			cross(g, logoX + 23, PAD + 23, 20);
			float tl = rtl ? l : l + 60, tr = rtl ? r - 60 : r;
			Font title = Theme.font(Weight.SEMIBOLD, 22f);
			float ty = Paint.paragraph(g, I18n.t("app.title"), title, Theme.TEXT, tl, tr, PAD - 2, 27);
			float y = Math.max(PAD + 46, ty) + 10;
			Paint.text(g, I18n.t("app.subtitle"), Theme.font(14f), Theme.TEXT_2, l, r, y + 14, -1);

			// תרחיש
			y += 46;
			label(g, I18n.t("menu.scenario"), l, r, y);
			y += 12;
			option(g, Scenario.MCI, I18n.t("menu.mci"), I18n.casualties(3), l, r, y);
			y += 66;
			option(g, Scenario.SINGLE, I18n.t("menu.single"), I18n.casualties(1), l, r, y);
			y += 66;
			custom(g, l, r, y);
			y += 58 + 30;

			// זירה
			label(g, I18n.t("menu.arena"), l, r, y);
			y += 12;
			float tw = (r - l - 20) / 3f;
			Arena.Preset[] presets = Arena.Preset.values();
			for (int i = 0; i < presets.length; i++) {
				Arena.Preset p = presets[i];
				int slot = rtl ? presets.length - 1 - i : i;
				float x = l + slot * (tw + 10);
				thumb(g, p, x, y, tw, 66);
				Paint.text(g, I18n.t("arena." + p.name()), Theme.font(14f), p == arena ? Theme.TEXT : Theme.TEXT_2,
						x, x + tw, y + 66 + 22, 0);
				hot.add("arena" + i, x - 3, y - 3, tw + 6, 96, () -> selectArena(p));
			}
			y += 66 + 34;
			Paint.paragraph(g, I18n.t("arena." + arena.name() + ".desc"), Theme.font(13f), Theme.TEXT_2, l, r, y, 19);

			// כפתור התחלה, ומתחתיו מצב ה-AI ובורר השפה
			float fy = h - 26 - 30;
			float by = fy - 16 - 54;
			boolean ready = selectedCount() > 0;
			boolean hov = hot.isHover("start") && ready;
			Paint.round(g, l, by, r - l, 54, 13, ready ? (hov ? Theme.PRIMARY_HOVER : Theme.PRIMARY) : Theme.FILL);
			String label = ready
					? I18n.t("menu.start", I18n.casualties(selectedCount()), I18n.t("arena." + arena.name()))
					: I18n.t("menu.choose");
			Paint.text(g, label, Theme.font(ready ? Weight.SEMIBOLD : Weight.REGULAR, 16f),
					ready ? Color.WHITE : Theme.TEXT_MUTED, l, r, by + 33, 0);
			hot.add("start", l, by, r - l, 54, MainMenuScreen.this::start);

			// מצב AI
			Color dotC = aiEnabled ? Theme.MONITOR : Theme.TEXT_MUTED;
			String ai = I18n.t(aiEnabled ? "menu.aiOn" : "menu.aiOff");
			Font small = Theme.font(12f);
			g.setFont(small);
			float aiW = ui.kit.Text.width(g, ai);
			float dotX = rtl ? r - 4 : l + 4;
			if (aiEnabled) {
				Paint.dot(g, dotX, fy + 15, 6.5f, Theme.alpha(Theme.MONITOR, 0.18f));
			}
			Paint.dot(g, dotX, fy + 15, 3.5f, dotC);
			float ax = rtl ? r - 16 - aiW : l + 16;
			Paint.text(g, ai, small, Theme.TEXT_2, ax, ax + aiW, fy + 19, -1);

			// בורר שפה - בקצה השני
			String he = I18n.t("lang.he"), en = I18n.t("lang.en");
			g.setFont(small);
			float hw = g.getFontMetrics().stringWidth(he) + 24, ew = g.getFontMetrics().stringWidth(en) + 24;
			float tW = hw + ew + 6, tx = rtl ? l : r - tW;
			Paint.round(g, tx, fy, tW, 30, 15, Theme.FILL);
			boolean isHe = I18n.lang() == Lang.HE;
			Paint.round(g, isHe ? tx + 3 : tx + 3 + hw, fy + 3, isHe ? hw : ew, 24, 12, Theme.FILL_SELECTED);
			if (!isHe && hot.isHover("he")) {
				Paint.round(g, tx + 3, fy + 3, hw, 24, 12, Theme.FILL);
			}
			if (isHe && hot.isHover("en")) {
				Paint.round(g, tx + 3 + hw, fy + 3, ew, 24, 12, Theme.FILL);
			}
			Paint.ltr(g, he, small, isHe ? Theme.TEXT : Theme.TEXT_2, tx + 3 + 12, fy + 19);
			Paint.ltr(g, en, small, isHe ? Theme.TEXT_2 : Theme.TEXT, tx + 3 + hw + 12, fy + 19);
			hot.add("he", tx, fy, hw + 3, 30, () -> setLang(Lang.HE));
			hot.add("en", tx + 3 + hw, fy, ew + 3, 30, () -> setLang(Lang.EN));
		}

		private void label(Graphics2D g, String s, float l, float r, float y) {
			Paint.text(g, s, Theme.font(13f), Theme.TEXT_2, l, r, y, -1);
		}

		private void option(Graphics2D g, Scenario s, String name, String detail, float l, float r, float y) {
			boolean on = scenario == s, hov = hot.isHover(s.name());
			card(g, l, y, r - l, 58, on, hov);
			boolean rtl = I18n.rtl();
			float iconX = rtl ? r - 16 - 34 : l + 16;
			Paint.round(g, iconX, y + 12, 34, 34, 10, Theme.FILL);
			people(g, iconX + 17, y + 29, s == Scenario.MCI ? 3 : 1);
			float nameL = rtl ? l + 16 : iconX + 34 + 14, nameR = rtl ? iconX - 14 : r - 16;
			Paint.text(g, name, Theme.font(Weight.MEDIUM, 17f), Theme.TEXT, nameL, nameR, y + 35, -1);
			radio(g, rtl ? l + 16 + 9 : r - 16 - 9, y + 29, on);
			float dl = rtl ? l + 44 : l, dr = rtl ? r : r - 44;
			Paint.text(g, detail, Theme.font(13f), Theme.TEXT_2, dl, dr, y + 34, 1);
			hot.add(s.name(), l, y, r - l, 58, () -> select(s));
		}

		private void custom(Graphics2D g, float l, float r, float y) {
			boolean on = scenario == Scenario.CUSTOM, hov = hot.isHover("CUSTOM");
			card(g, l, y, r - l, 58, on, hov);
			hot.add("CUSTOM", l, y, r - l, 58, () -> select(Scenario.CUSTOM));
			boolean rtl = I18n.rtl();
			float iconX = rtl ? r - 16 - 34 : l + 16;
			Paint.round(g, iconX, y + 12, 34, 34, 10, Theme.FILL);
			sliders(g, iconX + 17, y + 29);
			float nameL = rtl ? l + 16 : iconX + 48, nameR = rtl ? iconX - 14 : r - 16;
			Paint.text(g, I18n.t("menu.custom"), Theme.font(Weight.MEDIUM, 17f), Theme.TEXT, nameL, nameR, y + 35,
					-1);
			// מונה בצורת גלולה: [-] 5 פצועים [+] בצד הסוף
			float sw = 34 + 82 + 34, sx = rtl ? l + 14 : r - 14 - sw, sy = y + 12;
			Paint.round(g, sx, sy, sw, 34, 17, Theme.FILL);
			String minusId = rtl ? "plus" : "minus", plusId = rtl ? "minus" : "plus";
			stepBtn(g, sx + 3, sy + 3, rtl ? "+" : "−", hot.isHover(minusId));
			stepBtn(g, sx + sw - 31, sy + 3, rtl ? "−" : "+", hot.isHover(plusId));
			Paint.text(g, I18n.casualties(customCount), Theme.font(13f), Theme.TEXT, sx + 34, sx + sw - 34, sy + 22,
					0);
			hot.add(minusId, sx, sy, 34, 34, () -> adjustCustom(rtl ? 1 : -1));
			hot.add(plusId, sx + sw - 34, sy, 34, 34, () -> adjustCustom(rtl ? -1 : 1));
		}

		private void stepBtn(Graphics2D g, float x, float y, String s, boolean hov) {
			Paint.dot(g, x + 14, y + 14, 14, hov ? Theme.FILL_SELECTED : Theme.FILL_HOVER);
			Paint.text(g, s, Theme.font(17f), Theme.TEXT, x, x + 28, y + 20, 0);
		}

		private void card(Graphics2D g, float x, float y, float w, float h, boolean on, boolean hov) {
			Paint.round(g, x, y, w, h, 12, on ? new Color(255, 255, 255, 18) : hov ? Theme.FILL : new Color(255, 255, 255, 6));
			Paint.roundStroke(g, x, y, w, h, 12, on ? new Color(236, 232, 222, 90) : Theme.OUTLINE, 1f);
		}

		private void radio(Graphics2D g, float cx, float cy, boolean on) {
			g.setStroke(new java.awt.BasicStroke(1.5f));
			g.setColor(on ? Theme.PRIMARY : new Color(255, 255, 255, 64));
			g.draw(new java.awt.geom.Ellipse2D.Float(cx - 9, cy - 9, 18, 18));
			if (on) {
				Paint.dot(g, cx, cy, 5, Theme.PRIMARY);
			}
		}

		private void thumb(Graphics2D g, Arena.Preset p, float x, float y, float w, float h) {
			boolean on = p == arena;
			if (on) {
				Paint.round(g, x - 4, y - 4, w + 8, h + 8, 14, Theme.TEXT);
				Paint.round(g, x - 2, y - 2, w + 4, h + 4, 12, new Color(20, 24, 18));
			}
			Image img = thumbs[p.ordinal()];
			java.awt.Shape old = g.getClip();
			g.clip(new RoundRectangle2D.Float(x, y, w, h, 22, 22));
			if (img != null) {
				int iw = img.getWidth(null), ih = img.getHeight(null);
				float scale = Math.max(w / iw, h / ih);
				float dw = iw * scale, dh = ih * scale;
				g.drawImage(img, Math.round(x + (w - dw) / 2), Math.round(y + (h - dh) / 2), Math.round(dw),
						Math.round(dh), null);
			} else {
				g.setColor(Theme.FILL);
				g.fill(new RoundRectangle2D.Float(x, y, w, h, 22, 22));
			}
			g.setClip(old);
			if (!on) {
				Paint.roundStroke(g, x, y, w, h, 11, Theme.HAIRLINE, 1f);
			}
		}

		private void people(Graphics2D g, float cx, float cy, int n) {
			g.setColor(Theme.TEXT_2);
			float[] xs = n == 3 ? new float[] { -6, 0, 6 } : new float[] { 0 };
			for (float dx : xs) {
				float s = n == 3 ? 0.8f : 1f;
				g.fill(new java.awt.geom.Ellipse2D.Float(cx + dx - 2.5f * s, cy - 8 * s, 5 * s, 5 * s));
				g.fill(new RoundRectangle2D.Float(cx + dx - 4 * s, cy - 1.5f * s, 8 * s, 8 * s, 6 * s, 6 * s));
			}
		}

		private void sliders(Graphics2D g, float cx, float cy) {
			g.setColor(Theme.TEXT_2);
			g.setStroke(new java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
			for (int i = -1; i <= 1; i++) {
				g.drawLine(Math.round(cx - 6), Math.round(cy + i * 4), Math.round(cx + 6), Math.round(cy + i * 4));
			}
			Paint.dot(g, cx + 3, cy - 4, 2.2f, Theme.TEXT_2);
			Paint.dot(g, cx - 3, cy + 4, 2.2f, Theme.TEXT_2);
		}
	}

	private final class Keys extends CanvasSprite {
		Keys() {
			super(assetManager, "MenuKeys", KEYS_W, KEYS_H);
		}

		@Override
		protected void paint(Graphics2D g) {
			int w = width(), h = height();
			Paint.round(g, 0, 0, w, h, 16, Theme.MENU_PANEL);
			Paint.roundStroke(g, 0, 0, w, h, 16, Theme.HAIRLINE, 1f);
			float l = 18, r = w - 18;
			Paint.text(g, I18n.t("menu.keys"), Theme.font(13f), Theme.TEXT_2, l, r, 30, -1);
			String[][] rows = { { "W", "A", "S", "D", I18n.t("menu.key.move") },
					{ I18n.t("menu.key.lmb"), I18n.t("menu.key.vitals") }, { I18n.t("menu.key.rmb"), I18n.t("menu.key.treat") },
					{ "I", I18n.t("menu.key.kit") }, { "F", I18n.t("menu.key.end") },
					{ "Esc", I18n.t("menu.key.pause") } };
			boolean rtl = I18n.rtl();
			float y = 50;
			Font capF = Theme.font(11f);
			g.setFont(capF);
			float col = 0;
			for (String[] row : rows) {
				float sum = 0;
				for (int i = 0; i < row.length - 1; i++) {
					sum += ui.kit.Text.width(g, row[i]) + 17;
				}
				col = Math.max(col, sum + 9);
			}
			for (String[] row : rows) {
				// המקשים בצד ההתחלה, והתיאורים מיושרים לעמודה אחת אחריהם
				float cx = rtl ? r : l;
				for (int i = 0; i < row.length - 1; i++) {
					g.setFont(capF);
					float cw = ui.kit.Text.width(g, row[i]) + 14;
					float x0 = rtl ? cx - cw : cx;
					Paint.round(g, x0, y, cw, 20, 6, Theme.FILL_HOVER);
					Paint.roundStroke(g, x0, y, cw, 20, 6, new Color(255, 255, 255, 30), 1f);
					Paint.text(g, row[i], capF, Theme.TEXT, x0, x0 + cw, y + 14, 0);
					cx += rtl ? -(cw + 3) : cw + 3;
				}
				float used = col;
				float tl = rtl ? l : l + used, tr = rtl ? r - used : r;
				Paint.text(g, row[row.length - 1], Theme.font(13f), Theme.TEXT_SOFT, tl, tr, y + 15, -1);
				y += 28;
			}
		}
	}

	/** כרטיס הלמידה, מעל כרטיס המקשים: הסכמה והפציעות הנפוצות. */
	private final class Learn extends CanvasSprite {
		final Hotspots hot = new Hotspots();

		Learn() {
			super(assetManager, "MenuLearn", KEYS_W, LEARN_H);
		}

		@Override
		protected void paint(Graphics2D g) {
			hot.clear();
			int w = width(), h = height();
			Paint.round(g, 0, 0, w, h, 16, Theme.MENU_PANEL);
			Paint.roundStroke(g, 0, 0, w, h, 16, Theme.HAIRLINE, 1f);
			Paint.text(g, I18n.t("menu.learn"), Theme.font(13f), Theme.TEXT_2, 18, w - 18, 30, -1);
			row(g, LearnScreen.Tab.SCHEME, "menu.learn.scheme", 44);
			row(g, LearnScreen.Tab.PROTOCOLS, "menu.learn.protocols", 44 + 62 + 8);
		}

		private void row(Graphics2D g, LearnScreen.Tab tab, String key, float y) {
			boolean rtl = I18n.rtl(), hov = hot.isHover(tab.name());
			float l = 12, r = width() - 12, rh = 62;
			Paint.round(g, l, y, r - l, rh, 12, hov ? Theme.FILL_HOVER : new Color(255, 255, 255, 6));
			Paint.roundStroke(g, l, y, r - l, rh, 12, Theme.OUTLINE, 1f);
			float ix = rtl ? r - 14 - 34 : l + 14;
			Paint.round(g, ix, y + 14, 34, 34, 10, Theme.FILL);
			if (tab == LearnScreen.Tab.SCHEME) {
				steps(g, ix + 17, y + 31);
			} else {
				bandage(g, ix + 17, y + 31);
			}
			float tl = rtl ? l + 30 : ix + 46, tr = rtl ? ix - 12 : r - 30;
			Paint.text(g, I18n.t(key), Theme.font(Weight.MEDIUM, 16f), Theme.TEXT, tl, tr, y + 28, -1);
			Paint.text(g, I18n.t(key + ".desc"), Theme.font(13f), Theme.TEXT_SOFT, tl, tr, y + 47, -1);
			// חץ בצד הסוף: הכפתור פותח מסך
			float cx = rtl ? l + 16 : r - 16, d = rtl ? -2.5f : 2.5f;
			Path2D p = new Path2D.Float();
			p.moveTo(cx - d, y + 26);
			p.lineTo(cx + d, y + 31);
			p.lineTo(cx - d, y + 36);
			g.setColor(hov ? Theme.TEXT : Theme.TEXT_MUTED);
			g.setStroke(round(1.8f));
			g.draw(p);
			hot.add(tab.name(), l, y, r - l, rh, () -> openLearn(tab));
		}

		private java.awt.BasicStroke round(float width) {
			return new java.awt.BasicStroke(width, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND);
		}

		/** שלבים על קו אחד. */
		private void steps(Graphics2D g, float cx, float cy) {
			float d = I18n.rtl() ? -1 : 1;
			g.setColor(Theme.TEXT_2);
			g.setStroke(round(1.6f));
			g.draw(new java.awt.geom.Line2D.Float(cx - 6 * d, cy - 6, cx - 6 * d, cy + 6));
			for (int i = -1; i <= 1; i++) {
				Paint.dot(g, cx - 6 * d, cy + i * 6, 2.4f, Theme.TEXT_2);
				g.draw(new java.awt.geom.Line2D.Float(cx - d, cy + i * 6, cx + 7 * d, cy + i * 6));
			}
		}

		/** פלסטר באלכסון. */
		private void bandage(Graphics2D g, float cx, float cy) {
			java.awt.geom.AffineTransform old = g.getTransform();
			g.rotate(-Math.PI / 4, cx, cy);
			g.setColor(Theme.TEXT_2);
			g.setStroke(round(1.6f));
			g.draw(new RoundRectangle2D.Float(cx - 10, cy - 4.5f, 20, 9, 9, 9));
			g.draw(new java.awt.geom.Line2D.Float(cx - 4, cy - 4.5f, cx - 4, cy + 4.5f));
			g.draw(new java.awt.geom.Line2D.Float(cx + 4, cy - 4.5f, cx + 4, cy + 4.5f));
			g.setTransform(old);
		}
	}

	private static void cross(Graphics2D g, float cx, float cy, float size) {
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

	/** לוגו המוצר (צלב בריבוע אדום עגול), גם למסכים אחרים. */
	public static void drawLogo(Graphics2D g, float x, float y, float size) {
		Paint.round(g, x, y, size, size, size * 0.28f, Theme.PRIMARY);
		cross(g, x + size / 2f, y + size / 2f, size * 0.44f);
	}

	static String backgroundFor(Arena.Preset p) {
		return "MenuBackground/arena_" + p.name().toLowerCase() + ".jpg";
	}

	// ---------------------------------------------------------------- מחזור חיים

	public void update(float tpf) {
		learn.update(tpf);
		background.update(tpf);
		if (fadingIn != null) {
			fadingIn.update(tpf);
			fadeTime += tpf;
			float a = FastMath.clamp(fadeTime / FADE_SECONDS, 0f, 1f);
			fadingIn.setAlpha(a * a * (3 - 2 * a));
			if (a >= 1f) {
				background.detachFrom(guiNode);
				background = fadingIn;
				background.setDepth(0f);
				fadingIn = null;
			}
		}
	}

	public void hide() {
		shown = false;
		learn.close();
		pointer.remove(this);
		guiNode.detachChild(root);
		background.detachFrom(guiNode);
		if (fadingIn != null) {
			fadingIn.detachFrom(guiNode);
			fadingIn = null;
		}
	}

	/** התמונה הממוזערת של זירה, לשימוש במסכים אחרים (מסך הטעינה). */
	public static String backgroundPath(Arena.Preset p) {
		return backgroundFor(p);
	}
}
