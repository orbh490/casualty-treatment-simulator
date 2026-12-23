package ui.kit;

import java.awt.Color;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Rectangle;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.RootPaneContainer;
import javax.swing.plaf.basic.BasicScrollBarUI;

import i18n.I18n;

/** אבני הפריסה של חלונות ה-Swing: לוחות שקופים, רווחים, גלילה דקה וכיוון לפי השפה. */
public final class Panels {

	private Panels() {
	}

	/** לוח שקוף, מיושר לתחילת השורה. */
	public static JPanel clear(LayoutManager layout) {
		JPanel p = new JPanel(layout);
		p.setOpaque(false);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}

	/** טור שקוף: הרכיבים זה מתחת לזה. */
	public static JPanel column() {
		JPanel p = clear(null);
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		return p;
	}

	public static Component gap(int height) {
		return Box.createRigidArea(new Dimension(0, height));
	}

	/** הופך את כל החלון לימין-לשמאל בעברית. לקרוא אחרי שכל הרכיבים נוספו. */
	public static void orient(RootPaneContainer window) {
		window.getRootPane().applyComponentOrientation(
				I18n.rtl() ? ComponentOrientation.RIGHT_TO_LEFT : ComponentOrientation.LEFT_TO_RIGHT);
	}

	/** אזור גלילה שקוף עם פס דק, אנכי בלבד. */
	public static JScrollPane scroll(JComponent content, int unit) {
		JScrollPane s = new JScrollPane(content);
		s.setOpaque(false);
		s.getViewport().setOpaque(false);
		s.setBorder(null);
		s.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		JScrollBar bar = s.getVerticalScrollBar();
		bar.setUI(new ThinScroll());
		bar.setOpaque(false);
		bar.setPreferredSize(new Dimension(8, 0));
		bar.setUnitIncrement(unit);
		return s;
	}

	/** הלוגו כרכיב. y הוא הרווח מעליו. */
	public static JComponent logo(int width, int height, int y, int size) {
		JComponent c = new JComponent() {
			@Override
			protected void paintComponent(Graphics g0) {
				Graphics2D g = Paint.begin(g0);
				Paint.logo(g, 0, y, size);
				g.dispose();
			}
		};
		c.setPreferredSize(new Dimension(width, height));
		return c;
	}

	private static final class ThinScroll extends BasicScrollBarUI {
		@Override
		protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
		}

		@Override
		protected void paintThumb(Graphics g0, JComponent c, Rectangle r) {
			if (r.isEmpty()) {
				return;
			}
			Graphics2D g = Paint.begin(g0);
			Paint.round(g, r.x + 2, r.y + 2, r.width - 4, r.height - 4, 3, new Color(255, 255, 255, 40));
			g.dispose();
		}

		@Override
		protected JButton createDecreaseButton(int orientation) {
			return noButton();
		}

		@Override
		protected JButton createIncreaseButton(int orientation) {
			return noButton();
		}

		private static JButton noButton() {
			JButton b = new JButton();
			b.setPreferredSize(new Dimension(0, 0));
			return b;
		}
	}
}
