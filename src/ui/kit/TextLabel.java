package ui.kit;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;

import javax.swing.JComponent;

import i18n.I18n;
import ui.Theme;

/**
 * תווית טקסט שמכבדת את כיוון השפה ועוטפת שורות לרוחב שקיבלה. מחליפה JLabel,
 * שלא מחשב נכון כיוון ופריסה של עברית מעורבת במספרים. align: -1 התחלה, 0 מרכז, 1 סוף.
 */
public class TextLabel extends JComponent {

	private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

	private String text;
	private float lineHeight;
	private int align = -1;
	private int prefWidth = 400;

	public TextLabel(String text, Font font, Color color) {
		this.text = text == null ? "" : text;
		setFont(font);
		setForeground(color);
		lineHeight = font.getSize2D() * 1.45f;
		setAlignmentX(LEFT_ALIGNMENT);
	}

	public TextLabel(String text, float size, Color color) {
		this(text, Theme.font(size), color);
	}

	public TextLabel align(int a) {
		align = a;
		return this;
	}

	public TextLabel lineHeight(float h) {
		lineHeight = h;
		return this;
	}

	/** רוחב מועדף לחישוב גובה לפני שהרכיב נפרס. */
	public TextLabel width(int w) {
		prefWidth = w;
		return this;
	}

	public void setText(String t) {
		text = t == null ? "" : t;
		revalidate();
		repaint();
	}

	public String getText() {
		return text;
	}

	private int lines(float width) {
		return text.isEmpty() ? 1 : Paint.wrap(text, getFont(), FRC, Math.max(40, width)).size();
	}

	@Override
	public Dimension getPreferredSize() {
		float w = getWidth() > 0 ? getWidth() : prefWidth;
		return new Dimension(prefWidth, Math.round(lines(w) * lineHeight));
	}

	@Override
	public Dimension getMaximumSize() {
		return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
	}

	@Override
	public void setBounds(int x, int y, int w, int h) {
		boolean changed = w != getWidth();
		super.setBounds(x, y, w, h);
		if (changed && lines(w) * lineHeight != h) {
			revalidate();
		}
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
		g.setColor(getForeground());
		float y = 0;
		for (var l : Paint.wrap(text, getFont(), g.getFontRenderContext(), getWidth())) {
			float base = y + (lineHeight - (l.getAscent() + l.getDescent())) / 2f + l.getAscent();
			float adv = l.getVisibleAdvance();
			boolean startLeft = !I18n.rtl();
			float x = align == 0 ? (getWidth() - adv) / 2f
					: (align < 0) == startLeft ? 0 : getWidth() - adv;
			if (I18n.rtl() && align != 0) {
				// ב-RTL TextLayout מצייר מהקצה השמאלי של ה-advance המלא
				x = (align < 0) ? getWidth() - l.getAdvance() : 0;
			}
			l.draw(g, x, base);
			y += lineHeight;
		}
		g.dispose();
	}
}
