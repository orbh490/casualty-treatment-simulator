package game.ui.hud;

import java.awt.Font;
import java.awt.Graphics2D;

import com.jme3.asset.AssetManager;

import game.ui.CanvasSprite;
import i18n.I18n;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Text;

/** תזכורת המקשים בפינה התחתונה. */
public final class KeyHints extends CanvasSprite {

	public KeyHints(AssetManager assets) {
		super(assets, "HudHints", 360, 34);
	}

	@Override
	protected void paint(Graphics2D g) {
		String[][] keys = { { "I", I18n.t("hud.kit") }, { "F", I18n.t("hud.end") },
				{ "Esc", I18n.t("hud.pause") } };
		Font kf = Theme.font(Weight.MEDIUM, 11.5f), tf = Theme.font(12.5f);
		boolean rtl = I18n.rtl();
		// מוצמד לפינה: בעברית לשמאל (מתחילים משמאל), באנגלית לימין
		float total = 0;
		float[] ws = new float[keys.length], caps = new float[keys.length];
		for (int i = 0; i < keys.length; i++) {
			g.setFont(kf);
			caps[i] = Math.max(22, Text.width(g, keys[i][0]) + 12);
			g.setFont(tf);
			ws[i] = caps[i] + 8 + Text.width(g, keys[i][1]) + 14;
			total += ws[i];
		}
		total += 5; // רווח אחרי המילה האחרונה, כמו לפני המקש הראשון
		float x = rtl ? 0 : width() - total;
		Paint.panel(g, x, 0, total, 34, 17, Theme.HUD_PANEL);
		float cx = rtl ? x + total : x;
		for (int i = 0; i < keys.length; i++) {
			float bx = rtl ? cx - ws[i] : cx;
			float capX = rtl ? bx + ws[i] - 8 - caps[i] : bx + 8;
			Paint.round(g, capX, 6, caps[i], 22, 6, Theme.FILL_HOVER);
			Paint.text(g, keys[i][0], kf, Theme.TEXT, capX, capX + caps[i], 21, 0);
			float tl = rtl ? bx + 6 : capX + caps[i] + 8, tr = rtl ? capX - 8 : bx + ws[i] - 6;
			Paint.text(g, keys[i][1], tf, Theme.TEXT_2, tl, tr, 22, -1);
			cx += rtl ? -ws[i] : ws[i];
		}
	}
}
