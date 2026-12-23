package game.ui.menu;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;

import com.jme3.asset.AssetManager;

import game.ui.CanvasSprite;
import i18n.I18n;

/** הצללה עדינה מאחורי הלוח, כדי שהטקסט ייקרא גם על רקע בהיר. */
public final class MenuShade extends CanvasSprite {

	public MenuShade(AssetManager assets, int screenWidth, int screenHeight) {
		super(assets, "MenuShade", screenWidth, screenHeight);
	}

	@Override
	protected void paint(Graphics2D g) {
		float w = width() * 0.6f;
		boolean rtl = I18n.rtl();
		Color dark = new Color(12, 15, 10, 140), clear = new Color(12, 15, 10, 0);
		g.setPaint(rtl ? new GradientPaint(width(), 0, dark, width() - w, 0, clear)
				: new GradientPaint(0, 0, dark, w, 0, clear));
		g.fillRect(0, 0, width(), height());
	}
}
