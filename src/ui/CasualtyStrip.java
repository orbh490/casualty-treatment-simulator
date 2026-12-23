package ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;

import javax.swing.JComponent;

import i18n.I18n;
import ui.Theme.Weight;
import ui.kit.Paint;

/** שורת התוצאות של הפצועים, נשברת לשורות. */
final class CasualtyStrip extends JComponent {
	private static final int CW = 172, CH = 62, GAP = 10;

	private final List<DebriefInfo.CasualtyResult> list;
	private final int defaultWidth;

	CasualtyStrip(List<DebriefInfo.CasualtyResult> list, int defaultWidth) {
		this.list = list;
		this.defaultWidth = defaultWidth;
	}

	private int perRow(int width) {
		return Math.max(1, (width + GAP) / (CW + GAP));
	}

	@Override
	public Dimension getPreferredSize() {
		int w = getWidth() > 0 ? getWidth() : defaultWidth;
		int rows = (list.size() + perRow(w) - 1) / perRow(w);
		return new Dimension(w, rows * CH + (rows - 1) * GAP);
	}

	@Override
	public Dimension getMaximumSize() {
		return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
	}

	@Override
	protected void paintComponent(Graphics g0) {
		Graphics2D g = Paint.begin(g0);
		int w = getWidth(), per = perRow(w);
		float cw = Math.min((w - (per - 1) * GAP) / (float) per, 220);
		boolean rtl = I18n.rtl();
		for (int i = 0; i < list.size(); i++) {
			DebriefInfo.CasualtyResult c = list.get(i);
			int col = i % per, row = i / per;
			float x = rtl ? w - (col + 1) * cw - col * GAP : col * (cw + GAP);
			float y = row * (CH + GAP);
			Paint.panel(g, x, y, cw, CH, 14, Theme.FILL_SOFT);
			float l = x + 14, r = x + cw - 14;
			Paint.text(g, I18n.patient(c.id()), Theme.font(Weight.SEMIBOLD, 15f), Theme.TEXT, l, r, y + 25, -1);
			Paint.triageTag(g, c.dead() ? 4 : c.triage(), l, r, y + 10, 20, 8, Theme.font(Weight.MEDIUM, 11f), 14);
			String out = c.evacuated() ? I18n.t("debrief.evacuated")
					: c.dead() ? I18n.t("debrief.died") : I18n.t("debrief.onScene");
			Color oc = c.evacuated() ? Theme.MONITOR : c.dead() ? Theme.ERROR : Theme.WARN;
			Paint.text(g, out, Theme.font(12.5f), oc, l, r, y + 48, -1);
		}
		g.dispose();
	}
}
