package ui.kit;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.JComponent;

import ui.Theme;

/**
 * בורר בצורת גלולה (למשל עברית / English). האפשרויות מוצגות תמיד בסדר שניתן,
 * משמאל לימין, כי שמות השפות כתובים כל אחד בשפתו.
 */
public class SegmentedToggle extends JComponent {

	private final List<String> options;
	private final IntConsumer onChange;
	private int selected;
	private int hover = -1;

	public SegmentedToggle(List<String> options, int selected, IntConsumer onChange) {
		this.options = options;
		this.selected = selected;
		this.onChange = onChange;
		setFont(Theme.font(12.5f));
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		MouseAdapter m = new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				int i = indexAt(e.getX());
				if (i >= 0 && i != SegmentedToggle.this.selected) {
					SegmentedToggle.this.selected = i;
					repaint();
					onChange.accept(i);
				}
			}

			@Override
			public void mouseMoved(MouseEvent e) {
				hover = indexAt(e.getX());
				repaint();
			}

			@Override
			public void mouseExited(MouseEvent e) {
				hover = -1;
				repaint();
			}
		};
		addMouseListener(m);
		addMouseMotionListener(m);
	}

	private int segW(FontMetrics fm, int i) {
		return fm.stringWidth(options.get(i)) + 26;
	}

	private int indexAt(int x) {
		FontMetrics fm = getFontMetrics(getFont());
		int cx = 3;
		for (int i = 0; i < options.size(); i++) {
			int w = segW(fm, i);
			if (x >= cx && x < cx + w) {
				return i;
			}
			cx += w;
		}
		return -1;
	}

	@Override
	public Dimension getPreferredSize() {
		FontMetrics fm = getFontMetrics(getFont());
		int w = 6;
		for (int i = 0; i < options.size(); i++) {
			w += segW(fm, i);
		}
		return new Dimension(w, 30);
	}

	@Override
	public Dimension getMaximumSize() {
		return getPreferredSize();
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		int h = getHeight();
		g.setColor(Theme.FILL);
		g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), h, h, h));
		g.setColor(Theme.OUTLINE);
		g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, h - 1, h, h));
		g.setFont(getFont());
		FontMetrics fm = g.getFontMetrics();
		int x = 3;
		for (int i = 0; i < options.size(); i++) {
			int w = segW(fm, i);
			if (i == selected || i == hover) {
				g.setColor(i == selected ? Theme.FILL_SELECTED : Theme.FILL);
				g.fill(new RoundRectangle2D.Float(x, 3, w, h - 6, h - 6, h - 6));
			}
			g.setColor(i == selected ? Theme.TEXT : Theme.TEXT_2);
			// כל אפשרות היא מילה אחת בשפה שלה - drawString רגיל מספיק כאן
			g.drawString(options.get(i), x + (w - fm.stringWidth(options.get(i))) / 2f,
					(h - fm.getHeight()) / 2f + fm.getAscent());
			x += w;
		}
		g.dispose();
	}
}
