package ui.kit;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JPanel;

import ui.Theme;

/** פאנל עם פינות עגולות, מילוי וקו מתאר עדין. שקוף מחוץ לצורה. */
public class RoundedPanel extends JPanel {

	private Color fill;
	private Color border;
	private int radius;

	public RoundedPanel(LayoutManager layout, Color fill, int radius) {
		super(layout);
		this.fill = fill;
		this.radius = radius;
		setOpaque(false);
	}

	public RoundedPanel(LayoutManager layout) {
		this(layout, Theme.FILL_SOFT, Theme.RADIUS_CARD);
	}

	public RoundedPanel withBorder(Color c) {
		this.border = c;
		repaint();
		return this;
	}

	public void setFill(Color c) {
		this.fill = c;
		repaint();
	}

	public void setBorderColor(Color c) {
		this.border = c;
		repaint();
	}

	public void setRadius(int r) {
		this.radius = r;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = (Graphics2D) g0.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		int r = Math.min(radius, Math.min(getWidth(), getHeight()));
		RoundRectangle2D shape = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, r * 2f,
				r * 2f);
		if (fill != null) {
			g.setColor(fill);
			g.fill(shape);
		}
		Color edge = border != null ? border : Paint.needsOutline(fill, getHeight()) ? Theme.OUTLINE : null;
		if (edge != null) {
			g.setColor(edge);
			g.setStroke(new BasicStroke(1f));
			g.draw(shape);
		}
		g.dispose();
		super.paintComponent(g0);
	}
}
