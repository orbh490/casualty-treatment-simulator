package game.ui.menu;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

import com.jme3.asset.AssetManager;

import game.Arena;
import game.ui.ClickSprite;
import i18n.I18n;
import i18n.Lang;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Text;

/**
 * הלוח הראשי: בחירת תרחיש (אר"ן, פצוע בודד או כמות מותאמת), בחירת זירה, כפתור
 * התחלה, מצב ה-AI ובורר שפה. מחזיק את הבחירה; מה שקורה בעקבותיה הוא של Actions.
 */
public final class MenuPanel extends ClickSprite {

	public interface Actions {
		void arenaChanged(Arena.Preset arena);

		void languageChanged(Lang lang);

		void start(int patientCount, Arena.Preset arena);
	}

	public static final int WIDTH = 440;
	private static final int MAX_HEIGHT = 700, PAD = 30;
	private static final int MIN_CUSTOM_COUNT = 1, MAX_CUSTOM_COUNT = 12;

	private enum Scenario {
		NONE, MCI, SINGLE, CUSTOM
	}

	private final boolean aiEnabled;
	private final Actions actions;
	private final Image[] thumbs = new Image[Arena.Preset.values().length];

	private Scenario scenario = Scenario.NONE;
	private int customCount = 5;
	private Arena.Preset arena = Arena.Preset.DAY;

	public MenuPanel(AssetManager assets, int maxHeight, boolean aiEnabled, Actions actions) {
		super(assets, "MenuPanel", WIDTH, Math.min(maxHeight, MAX_HEIGHT));
		this.aiEnabled = aiEnabled;
		this.actions = actions;
		for (Arena.Preset p : Arena.Preset.values()) {
			try {
				thumbs[p.ordinal()] = ImageIO.read(new File("Models", p.photo()));
			} catch (IOException e) {
				System.out.println("[UI] arena thumbnail missing: " + p.photo());
			}
		}
	}

	public Arena.Preset arena() {
		return arena;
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
		redraw();
	}

	private void adjustCustom(int delta) {
		customCount = Math.max(MIN_CUSTOM_COUNT, Math.min(MAX_CUSTOM_COUNT, customCount + delta));
		select(Scenario.CUSTOM);
	}

	private void selectArena(Arena.Preset preset) {
		if (preset != arena) {
			arena = preset;
			redraw();
			actions.arenaChanged(preset);
		}
	}

	private void setLang(Lang l) {
		if (l != I18n.lang()) {
			actions.languageChanged(l);
		}
	}

	/** מתחיל תרגיל, אם נבחר תרחיש. */
	public void start() {
		if (selectedCount() > 0) {
			actions.start(selectedCount(), arena);
		}
	}

	// ---------------------------------------------------------------- ציור

	@Override
	protected void draw(Graphics2D g) {
		int w = width(), h = height();
		Paint.panel(g, 0, 0, w, h, 20, Theme.MENU_PANEL);
		boolean rtl = I18n.rtl();
		float l = PAD, r = w - PAD;

		float y = head(g, l, r);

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

		float fy = h - 26 - 30;
		startButton(g, l, r, fy - 16 - 54);
		aiStatus(g, l, r, fy);
		languages(g, l, r, fy);
	}

	/** לוגו, כותרת וכותרת משנה. מחזיר איפה הן נגמרות. */
	private float head(Graphics2D g, float l, float r) {
		boolean rtl = I18n.rtl();
		float logoX = rtl ? r - 46 : l;
		Paint.round(g, logoX, PAD, 46, 46, 13, Theme.PRIMARY);
		Paint.cross(g, logoX + 23, PAD + 23, 20);
		float tl = rtl ? l : l + 60, tr = rtl ? r - 60 : r;
		Font title = Theme.font(Weight.SEMIBOLD, 22f);
		float ty = Paint.paragraph(g, I18n.t("app.title"), title, Theme.TEXT, tl, tr, PAD - 2, 27);
		float y = Math.max(PAD + 46, ty) + 10;
		Paint.text(g, I18n.t("app.subtitle"), Theme.font(14f), Theme.TEXT_2, l, r, y + 14, -1);
		return y;
	}

	private void startButton(Graphics2D g, float l, float r, float by) {
		boolean ready = selectedCount() > 0;
		boolean hov = hot.isHover("start") && ready;
		Paint.round(g, l, by, r - l, 54, 13, ready ? (hov ? Theme.PRIMARY_HOVER : Theme.PRIMARY) : Theme.FILL);
		String label = ready
				? I18n.t("menu.start", I18n.casualties(selectedCount()), I18n.t("arena." + arena.name()))
				: I18n.t("menu.choose");
		Paint.text(g, label, Theme.font(ready ? Weight.SEMIBOLD : Weight.REGULAR, 16f),
				ready ? Color.WHITE : Theme.TEXT_MUTED, l, r, by + 33, 0);
		hot.add("start", l, by, r - l, 54, this::start);
	}

	/** נקודה ירוקה כשה-AI מחובר, בצד ההתחלה. */
	private void aiStatus(Graphics2D g, float l, float r, float fy) {
		boolean rtl = I18n.rtl();
		Color dotC = aiEnabled ? Theme.MONITOR : Theme.TEXT_MUTED;
		String ai = I18n.t(aiEnabled ? "menu.aiOn" : "menu.aiOff");
		Font small = Theme.font(12f);
		g.setFont(small);
		float aiW = Text.width(g, ai);
		float dotX = rtl ? r - 4 : l + 4;
		if (aiEnabled) {
			Paint.dot(g, dotX, fy + 15, 6.5f, Theme.alpha(Theme.MONITOR, 0.18f));
		}
		Paint.dot(g, dotX, fy + 15, 3.5f, dotC);
		float ax = rtl ? r - 16 - aiW : l + 16;
		Paint.text(g, ai, small, Theme.TEXT_2, ax, ax + aiW, fy + 19, -1);
	}

	/** בורר השפה, בצד הסוף. */
	private void languages(Graphics2D g, float l, float r, float fy) {
		boolean rtl = I18n.rtl();
		Font small = Theme.font(12f);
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
		MenuIcons.people(g, iconX + 17, y + 29, s == Scenario.MCI ? 3 : 1);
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
		MenuIcons.sliders(g, iconX + 17, y + 29);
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
		g.setStroke(new BasicStroke(1.5f));
		g.setColor(on ? Theme.PRIMARY : new Color(255, 255, 255, 64));
		g.draw(new Ellipse2D.Float(cx - 9, cy - 9, 18, 18));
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
		Shape old = g.getClip();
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
}
