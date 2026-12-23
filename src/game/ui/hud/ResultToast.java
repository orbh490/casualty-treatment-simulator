package game.ui.hud;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;

import game.ui.CanvasSprite;
import i18n.I18n;
import model.AiTreatmentOutcome;
import model.Patient;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/** הודעת התוצאה אחרי טיפול. נשארת כמה שניות ונעלמת בהדרגה. */
public final class ResultToast extends CanvasSprite {

	private static final float SHOW_SECONDS = 9f, FADE_SECONDS = 0.8f;

	private Patient patient;
	private AiTreatmentOutcome outcome;
	private int left;
	/** שניות מאז שההודעה עלתה, או -1 כשאין הודעה. */
	private float age = -1f;

	public ResultToast(AssetManager assets) {
		super(assets, "HudResult", 600, 170);
	}

	/** itemLeft: כמה נשארו מהפריט שנוצל, או -1. */
	public void show(Patient p, AiTreatmentOutcome o, int itemLeft, Node layer) {
		patient = p;
		outcome = o;
		left = itemLeft;
		redraw();
		setAlpha(1f);
		attachTo(layer);
		age = 0f;
	}

	/** בכל פריים. true בפריים שבו ההודעה נעלמה. */
	public boolean update(float tpf) {
		if (age < 0) {
			return false;
		}
		age += tpf;
		if (age <= SHOW_SECONDS) {
			return false;
		}
		float alpha = 1f - (age - SHOW_SECONDS) / FADE_SECONDS;
		if (alpha > 0) {
			setAlpha(alpha);
			return false;
		}
		detach();
		age = -1f;
		return true;
	}

	@Override
	protected void paint(Graphics2D g) {
		int w = width();
		float l = 22, r = w - 22;
		boolean failed = outcome.notEvaluated();
		String msg = failed ? I18n.aiError(outcome.error()) : outcome.message();
		if (msg == null) {
			msg = "";
		}
		Font mf = Theme.font(14.5f);
		String item = outcome.itemUsed();
		boolean hasItem = !failed && item != null && !item.isBlank() && !item.equalsIgnoreCase("none");
		float mh = Paint.wrappedHeight(msg, mf, g.getFontRenderContext(), r - l, 21);
		float h = Math.min(height(), 44 + mh + (hasItem ? 30 : 0) + 14);
		float y0 = height() - h; // מוצמד לתחתית הקנבס
		Paint.panel(g, 0, y0, w, h, 16, Theme.HUD_PANEL);
		Color accent = failed ? Theme.WARN : Theme.MONITOR;
		float dotX = I18n.rtl() ? r - 4 : l + 4;
		Paint.dot(g, dotX, y0 + 24, 4f, accent);
		String head = I18n.t("hud.resultOf", patient != null ? I18n.patient(patient.getId()) : "");
		float hl = I18n.rtl() ? l : l + 16, hr = I18n.rtl() ? r - 16 : r;
		Paint.text(g, head, Theme.font(Weight.MEDIUM, 13f), Theme.TEXT_2, hl, hr, y0 + 29, -1);
		float y = Paint.paragraph(g, msg, mf, Theme.TEXT, l, r, y0 + 40, 21);
		if (hasItem) {
			String line = left >= 0 ? I18n.t("hud.itemUsed", I18n.item(item), left) : I18n.item(item);
			Paint.text(g, line, Theme.font(12.5f), Theme.TEXT_MUTED, l, r, y + 18, -1);
		}
	}
}
