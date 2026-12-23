package game.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import com.jme3.asset.AssetManager;

import i18n.I18n;
import knowledge.LearnPack.Topic;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * הנושא הפתוח במסך הלמידה. TopicPainter מצייר אותו פעם אחת לתמונה גבוהה, והגלילה רק
 * מזיזה אותה.
 */
final class LearnPage extends CanvasSprite {

	private final float s;
	/** החלק הנראה, לפני שהוא מצויר על הלוח. */
	private final BufferedImage view;
	private BufferedImage content;
	private float offset, target, grab;
	private boolean dragging;

	/** s: קנה מידה ביחס לעיצוב. */
	LearnPage(AssetManager assets, int width, int height, float s) {
		super(assets, "LearnPage", width, height);
		this.s = s;
		view = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
	}

	/** מציג נושא מתחילתו. null: אין תוכן, ומוצגת הודעה. */
	void show(Topic topic) {
		offset = target = 0;
		dragging = false;
		content = topic == null ? null : new TopicPainter(s, width()).paint(topic);
		redraw();
	}

	boolean isDragging() {
		return dragging;
	}

	/** מסיים גרירה. מחזיר true אם הייתה כזאת. */
	boolean release() {
		boolean was = dragging;
		dragging = false;
		return was;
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
		Paint.panel(g, 0, 0, cw, ch + 60 * s, 20 * s, LearnScreen.CARD);
		if (content == null) {
			float cy = ch / 2f, pad = 34 * s;
			Paint.text(g, I18n.t("learn.empty"), Theme.font(Weight.SEMIBOLD, 20 * s), Theme.TEXT, pad, cw - pad, cy, 0);
			Paint.text(g, I18n.t("learn.empty.how"), Theme.font(15 * s), Theme.TEXT_2, pad, cw - pad, cy + 30 * s, 0);
			return;
		}
		Graphics2D v = view.createGraphics();
		v.setComposite(AlphaComposite.Clear);
		v.fillRect(0, 0, cw, ch);
		v.setComposite(AlphaComposite.SrcOver);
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
}
