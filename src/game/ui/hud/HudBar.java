package game.ui.hud;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.Collection;

import com.jme3.asset.AssetManager;

import game.ui.CanvasSprite;
import i18n.I18n;
import model.Patient;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Text;

/** השורה העליונה: שעון התרגיל, וכמה פצועים בזירה, פונו ומתו. */
public final class HudBar extends CanvasSprite {

	private int seconds;
	/** -1 עד העדכון הראשון; עד אז מוצג רק השעון. */
	private int onScene = -1;
	private int evacuated, dead;

	public HudBar(AssetManager assets) {
		super(assets, "HudTop", 520, 44);
	}

	public void setSeconds(int s) {
		if (s != seconds) {
			seconds = s;
			redraw();
		}
	}

	public void setTally(Collection<Patient> all) {
		int s = 0, e = 0, d = 0;
		for (Patient p : all) {
			if (p.isEvacuated()) {
				e++;
			} else if (p.isDead()) {
				d++;
			} else {
				s++;
			}
		}
		if (s != onScene || e != evacuated || d != dead) {
			onScene = s;
			evacuated = e;
			dead = d;
			redraw();
		}
	}

	@Override
	protected void paint(Graphics2D g) {
		Font num = Theme.font(Weight.SEMIBOLD, 18f);
		Font small = Theme.font(13f);
		String t = Text.clock(seconds);
		float tw = Paint.ltrWidth(g, t, num) + 40;
		String[] parts = onScene < 0 ? new String[0]
				: new String[] { onScene + " " + I18n.t("hud.onScene"), evacuated + " " + I18n.t("hud.evacuated"),
						dead + " " + I18n.t("hud.dead") };
		Color[] dots = { Theme.TEXT_2, Theme.MONITOR, Theme.ERROR };
		g.setFont(small);
		float[] pw = new float[parts.length];
		float total = tw;
		for (int i = 0; i < parts.length; i++) {
			pw[i] = Text.width(g, parts[i]) + 30;
			total += pw[i];
		}
		float x = (width() - total) / 2f;
		Paint.panel(g, x, 2, total, 40, 20, Theme.HUD_PANEL);
		// השעון תמיד במרכז-ההתחלה, ואחריו המונים, לפי כיוון השפה
		boolean rtl = I18n.rtl();
		float cx = rtl ? x + total : x;
		float clockX = rtl ? cx - tw : cx;
		Paint.dot(g, clockX + 18, 22, 3.5f, Theme.PRIMARY);
		Paint.ltr(g, t, num, Theme.TEXT, clockX + 28, 29);
		cx += rtl ? -tw : tw;
		for (int i = 0; i < parts.length; i++) {
			float px = rtl ? cx - pw[i] : cx;
			g.setColor(Theme.HAIRLINE);
			g.fillRect(Math.round(rtl ? px + pw[i] - 1 : px), 12, 1, 20);
			float dotX = rtl ? px + pw[i] - 14 : px + 14;
			Paint.dot(g, dotX, 22, 3f, dots[i]);
			float tl = rtl ? px : px + 22, tr = rtl ? px + pw[i] - 22 : px + pw[i];
			Paint.text(g, parts[i], small, Theme.TEXT_SOFT, tl, tr, 27, -1);
			cx += rtl ? -pw[i] : pw[i];
		}
	}
}
