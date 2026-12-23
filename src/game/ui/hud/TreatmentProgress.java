package game.ui.hud;

import java.awt.Color;
import java.awt.Graphics2D;

import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;

import game.ui.CanvasSprite;
import i18n.I18n;
import model.Patient;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * פס הטיפול: ממתין לתשובת ה-AI, ומרגע שמשך הטיפול ידוע מתקדם עד הסוף. הזמן נמדד מאז
 * שהמשך ידוע ולא מאז השליחה, כדי שהקצב יהיה אחיד לאורך כל הפס.
 */
public final class TreatmentProgress extends CanvasSprite {

	private static final int STEPS = 240;

	private Patient target;
	private boolean active;
	/** משך הטיפול בשניות, או -1 כל עוד ה-AI לא ענה. */
	private float duration = -1f;
	private float elapsed;
	private int drawnKey;

	public TreatmentProgress(AssetManager assets) {
		super(assets, "HudProgress", 400, 84);
	}

	public boolean isActive() {
		return active;
	}

	public void start(Patient p, Node layer) {
		target = p;
		active = true;
		setDuration(-1);
		drawnKey = -1;
		redraw();
		attachTo(layer);
	}

	public void stop() {
		active = false;
		detach();
	}

	/** ה-AI קבע את משך הטיפול: מכאן הפס מתקדם. */
	public void setDuration(double seconds) {
		duration = (float) seconds;
		elapsed = 0f;
	}

	/** בכל פריים; מצייר רק כשהפס או השניות זזו. */
	public void update(float tpf) {
		if (!active) {
			return;
		}
		if (known()) {
			elapsed += tpf;
		}
		int key = (known() ? Math.round(fraction() * STEPS) : -1) * 1000 + secondsLeft();
		if (key != drawnKey) {
			drawnKey = key;
			redraw();
		}
	}

	private boolean known() {
		return duration >= 0;
	}

	private float fraction() {
		return duration <= 0 ? 1f : Math.min(1f, elapsed / duration);
	}

	private int secondsLeft() {
		return (int) Math.ceil(Math.max(0, duration - elapsed));
	}

	@Override
	protected void paint(Graphics2D g) {
		int w = width(), h = height();
		Paint.panel(g, 0, 0, w, h, 16, Theme.HUD_PANEL);
		float l = 20, r = w - 20;
		String title = I18n.t("hud.treating") + (target != null ? ": " + I18n.patient(target.getId()) : "");
		Paint.text(g, title, Theme.font(Weight.MEDIUM, 15f), Theme.TEXT, l, r, 32, -1);
		String sub = known() ? I18n.t("hud.secondsLeft", secondsLeft()) : I18n.t("hud.waitingAi");
		Paint.text(g, sub, Theme.font(12.5f), Theme.TEXT_2, l, r, 32, 1);
		float by = 52, bw = r - l;
		Paint.round(g, l, by, bw, 8, 4, new Color(255, 255, 255, 22));
		if (known()) {
			float fw = Math.max(8, bw * fraction());
			Paint.round(g, I18n.rtl() ? r - fw : l, by, fw, 8, 4, Theme.MONITOR);
		} else {
			// ממתינים לתשובה: מקטע קצר באמצע, בלי להעמיד פנים שיש התקדמות
			Paint.round(g, l + bw * 0.42f, by, bw * 0.16f, 8, 4, Theme.alpha(Theme.TEXT, 0.35f));
		}
	}
}
