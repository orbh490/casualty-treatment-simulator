package game.ui.menu;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;

import i18n.I18n;
import ui.Theme;
import ui.kit.Paint;

/** הסמלים הקטנים של התפריט הראשי, מצוירים סביב נקודת מרכז. */
final class MenuIcons {

	private MenuIcons() {
	}

	/** דמות אחת, או שלוש זו ליד זו. */
	static void people(Graphics2D g, float cx, float cy, int n) {
		g.setColor(Theme.TEXT_2);
		float[] xs = n == 3 ? new float[] { -6, 0, 6 } : new float[] { 0 };
		for (float dx : xs) {
			float s = n == 3 ? 0.8f : 1f;
			g.fill(new Ellipse2D.Float(cx + dx - 2.5f * s, cy - 8 * s, 5 * s, 5 * s));
			g.fill(new RoundRectangle2D.Float(cx + dx - 4 * s, cy - 1.5f * s, 8 * s, 8 * s, 6 * s, 6 * s));
		}
	}

	/** שלושה פסי כוונון. */
	static void sliders(Graphics2D g, float cx, float cy) {
		g.setColor(Theme.TEXT_2);
		g.setStroke(Paint.pen(1.6f));
		for (int i = -1; i <= 1; i++) {
			g.drawLine(Math.round(cx - 6), Math.round(cy + i * 4), Math.round(cx + 6), Math.round(cy + i * 4));
		}
		Paint.dot(g, cx + 3, cy - 4, 2.2f, Theme.TEXT_2);
		Paint.dot(g, cx - 3, cy + 4, 2.2f, Theme.TEXT_2);
	}
	/** שלבים על קו אחד. */
	static void steps(Graphics2D g, float cx, float cy) {
		float d = I18n.rtl() ? -1 : 1;
		g.setColor(Theme.TEXT_2);
		g.setStroke(Paint.pen(1.6f));
		g.draw(new Line2D.Float(cx - 6 * d, cy - 6, cx - 6 * d, cy + 6));
		for (int i = -1; i <= 1; i++) {
			Paint.dot(g, cx - 6 * d, cy + i * 6, 2.4f, Theme.TEXT_2);
			g.draw(new Line2D.Float(cx - d, cy + i * 6, cx + 7 * d, cy + i * 6));
		}
	}

	/** פלסטר באלכסון. */
	static void bandage(Graphics2D g, float cx, float cy) {
		AffineTransform old = g.getTransform();
		g.rotate(-Math.PI / 4, cx, cy);
		g.setColor(Theme.TEXT_2);
		g.setStroke(Paint.pen(1.6f));
		g.draw(new RoundRectangle2D.Float(cx - 10, cy - 4.5f, 20, 9, 9, 9));
		g.draw(new Line2D.Float(cx - 4, cy - 4.5f, cx - 4, cy + 4.5f));
		g.draw(new Line2D.Float(cx + 4, cy - 4.5f, cx + 4, cy + 4.5f));
		g.setTransform(old);
	}
}
