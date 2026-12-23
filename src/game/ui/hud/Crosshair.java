package game.ui.hud;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;

import com.jme3.asset.AssetManager;

import game.ui.CanvasSprite;
import i18n.I18n;
import model.Patient;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;
import ui.kit.Text;

/** הכוונת, ומתחתיה תווית קטנה כשהיא על פצוע. */
public final class Crosshair extends CanvasSprite {

	private Patient aim;

	public Crosshair(AssetManager assets) {
		super(assets, "HudCrosshair", 320, 96);
	}

	/** הפצוע שמכוונים אליו, או null. */
	public void setAim(Patient p) {
		if (p != aim) {
			aim = p;
			redraw();
		}
	}

	public Patient aim() {
		return aim;
	}

	@Override
	protected void paint(Graphics2D g) {
		float cx = width() / 2f, cy = 20;
		boolean on = aim != null;
		g.setStroke(new BasicStroke(1.6f));
		g.setColor(new Color(0, 0, 0, 90));
		g.draw(new Ellipse2D.Float(cx - 10, cy - 9, 20, 20));
		g.setColor(on ? Theme.TEXT : new Color(236, 232, 222, 170));
		g.draw(new Ellipse2D.Float(cx - 10, cy - 10, 20, 20));
		Paint.dot(g, cx, cy, 2f, on ? Theme.PRIMARY : Theme.TEXT);
		if (!on) {
			return;
		}
		// תווית קטנה מתחת לכוונת: שם הפצוע ומה אפשר לעשות
		String name = I18n.patient(aim.getId());
		String hint = I18n.t("hud.lmb") + "   " + I18n.t("hud.rmb");
		Font nf = Theme.font(Weight.MEDIUM, 14f), hf = Theme.font(11.5f);
		g.setFont(nf);
		float w1 = Text.width(g, name);
		g.setFont(hf);
		float w2 = Text.width(g, hint);
		float bw = Math.max(w1, w2) + 28, bx = cx - bw / 2f;
		Paint.panel(g, bx, 40, bw, 50, 12, Theme.HUD_PANEL);
		Paint.text(g, name, nf, Theme.TEXT, bx, bx + bw, 60, 0);
		Paint.text(g, hint, hf, Theme.TEXT_2, bx, bx + bw, 79, 0);
	}
}
