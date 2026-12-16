package game.ui;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Image;
import java.io.File;

import javax.imageio.ImageIO;

import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;

import game.Arena;
import game.DeployStage;
import game.MainMenuScreen;
import i18n.I18n;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * מסך הטעינה בין "התחלה" לבין הזירה: צילום הזירה ברקע, כותרת התרחיש ותדריך קצר,
 * רשימת שלבי הבנייה עם סימון של מה שהושלם, פס התקדמות וטיפ אחד. מתעדכן רק כש-
 * MedicalSim3D מודיע על שלב (B8) - אין צורך בעדכון בכל פריים.
 */
public class DeployScreen {

	private static final DeployStage[] STEPS = { DeployStage.ARENA, DeployStage.CASUALTIES, DeployStage.KNOWLEDGE,
			DeployStage.ATMOSPHERE, DeployStage.HUD, DeployStage.CONTROLS };
	private static final int TIPS = 4;

	private final AssetManager assetManager;
	private final Node guiNode;
	private final int w, h;
	private final Sprite sprite;
	private int patientCount = 3;
	private Arena.Preset arena = Arena.Preset.DAY;
	private Image photo;
	/** מסך הטעינה מוצג לפחות HOLD שניות (אם הבנייה מהירה יותר), ולא מוסיף זמן אם היא איטית יותר. */
	private static final float HOLD = 7f;
	/** כל שלב מוצג לפחות שנייה, כך ששישה שלבים ממלאים 6 שניות ו"מוכן" את האחרונה. */
	private static final float STEP = 1f;

	private DeployStage stage = DeployStage.ARENA;
	private boolean active;
	private float elapsed;
	private long startNanos;
	private int shown = -1;
	private float shownFrac = -1;
	private Runnable onFinished = () -> {
	};
	private int tip = 1;

	public DeployScreen(AssetManager assetManager, Node guiNode, int w, int h) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.w = w;
		this.h = h;
		sprite = new Sprite();
		sprite.setPosition(0, 0, 50f);
		// השעון של המסך רץ דרך Control על התמונה עצמה, כי בזמן הבנייה simpleUpdate לא מעדכן כלום
		sprite.spatial().addControl(new com.jme3.scene.control.AbstractControl() {
			@Override
			protected void controlUpdate(float tpf) {
				tick(tpf);
			}

			@Override
			protected void controlRender(com.jme3.renderer.RenderManager rm, com.jme3.renderer.ViewPort vp) {
			}
		});
	}

	/** נקרא כשהמסך נעלם בסוף הטעינה (לא ב-hide). כאן התרגיל מתחיל בפועל. */
	public void setOnFinished(Runnable r) {
		onFinished = r == null ? () -> {
		} : r;
	}

	/** true מרגע "התחלה" ועד שהמסך נעלם. */
	public boolean isShowing() {
		return active;
	}

	/** נקרא לפני startSimulation, עם הבחירה מהתפריט. */
	public void prepare(int patientCount, Arena.Preset arena) {
		this.patientCount = patientCount;
		this.arena = arena;
		tip = 1 + (int) (Math.random() * TIPS);
		try {
			photo = ImageIO.read(new File("Models", MainMenuScreen.backgroundPath(arena)));
		} catch (Exception e) {
			photo = null;
		}
	}

	/** מאזין לשלבי הבנייה (MedicalSim3D.setDeployProgress). רץ על תהליך המנוע. */
	public void onStage(DeployStage s) {
		if (s == DeployStage.ARENA) {
			active = true;
			elapsed = 0f;
			startNanos = System.nanoTime();
			shown = -1;
			shownFrac = -1;
		}
		stage = s;
		if (!active) {
			return;
		}
		// מחברים מחדש בכל שלב: ייתכן שמשהו ניקה את שכבת ה-GUI באמצע הבנייה
		sprite.attachTo(guiNode);
		sprite.redraw();
	}

	public void hide() {
		active = false;
		sprite.detach();
	}

	/** השלב שמוצג: לא מקדים את הבנייה בפועל, ולא רץ מהר משנייה לשלב. */
	private int shownIndex() {
		return Math.min(stage.ordinal(), (int) (elapsed / STEP));
	}

	private float shownFraction() {
		return Math.min(stage.ordinal() / (float) STEPS.length, elapsed / (STEP * STEPS.length));
	}

	private void tick(float tpf) {
		if (!active) {
			return;
		}
		// שעון אמיתי: בזמן הבנייה כל שלב כבד הוא פריים ארוך אחד, ו-tpf לא משקף את הזמן שעבר
		elapsed = (System.nanoTime() - startNanos) / 1e9f;
		if (stage == DeployStage.READY && elapsed >= HOLD) {
			active = false;
			sprite.detach();
			onFinished.run();
			return;
		}
		int i = shownIndex();
		float f = shownFraction();
		if (i != shown || Math.abs(f - shownFrac) > 0.004f) {
			shown = i;
			shownFrac = f;
			sprite.redraw();
		}
	}

	private String title() {
		String a = I18n.t("arena." + arena.name());
		return switch (patientCount) {
		case 1 -> I18n.t("deploy.title.single");
		case 3 -> I18n.t("deploy.title.mci", a);
		default -> I18n.t("deploy.title.custom", a);
		};
	}

	private final class Sprite extends CanvasSprite {
		Sprite() {
			super(assetManager, "DeployScreen", w, h);
		}

		@Override
		protected void paint(Graphics2D g) {
			// רקע: צילום הזירה, מוחשך ונוטה לצבע הבסיס
			g.setColor(Theme.BG);
			g.fillRect(0, 0, w, h);
			if (photo != null) {
				int iw = photo.getWidth(null), ih = photo.getHeight(null);
				float sc = Math.max(w / (float) iw, h / (float) ih) * 1.06f;
				int dw = Math.round(iw * sc), dh = Math.round(ih * sc);
				g.drawImage(photo, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
			}
			g.setColor(new Color(12, 15, 10, 150));
			g.fillRect(0, 0, w, h);
			g.setPaint(new GradientPaint(0, h * 0.35f, new Color(12, 15, 10, 0), 0, h, new Color(12, 15, 10, 235)));
			g.fillRect(0, 0, w, h);

			boolean rtl = I18n.rtl();
			float cardW = Math.min(620, w - 80f), l = (w - cardW) / 2f, r = l + cardW;
			float top = h * 0.5f - 210;

			// לוגו וזירה
			float logoX = rtl ? r - 40 : l;
			MainMenuScreen.drawLogo(g, logoX, top, 40);
			float tl = rtl ? l : l + 54, tr = rtl ? r - 54 : r;
			Paint.text(g, I18n.t("deploy.arena", I18n.t("arena." + arena.name())), Theme.font(14f), Theme.TEXT_2, tl,
					tr, top + 26, -1);

			// כותרת ותדריך
			float y = top + 92;
			Paint.text(g, title(), Theme.font(Weight.SEMIBOLD, 32f), Theme.TEXT, l, r, y, -1);
			y = Paint.paragraph(g, I18n.t("deploy.brief", I18n.casualties(patientCount)), Theme.font(16f),
					Theme.TEXT_2, l, r, y + 16, 24);

			// לוח השלבים
			y += 22;
			float boxH = 36 + STEPS.length * 32 + 52;
			Paint.round(g, l, y, cardW, boxH, 18, new Color(20, 24, 18, 215));
			Paint.roundStroke(g, l, y, cardW, boxH, 18, Theme.HAIRLINE, 1f);
			float il = l + 24, ir = r - 24, sy = y + 30;
			int cur = Math.max(0, shownIndex());
			for (DeployStage s : STEPS) {
				int i = s.ordinal();
				float cx = rtl ? ir - 8 : il + 8;
				if (i < cur) {
					Paint.dot(g, cx, sy, 8, Theme.alpha(Theme.MONITOR, 0.2f));
					check(g, cx, sy);
				} else if (i == cur) {
					Paint.dot(g, cx, sy, 8, Theme.alpha(Theme.TEXT, 0.12f));
					Paint.dot(g, cx, sy, 3.5f, Theme.TEXT);
				} else {
					g.setColor(new Color(255, 255, 255, 50));
					g.setStroke(new java.awt.BasicStroke(1.3f));
					g.draw(new java.awt.geom.Ellipse2D.Float(cx - 7, sy - 7, 14, 14));
				}
				Color c = i < cur ? Theme.TEXT_2 : i == cur ? Theme.TEXT : Theme.TEXT_MUTED;
				float xl = rtl ? il : il + 28, xr = rtl ? ir - 28 : ir;
				Paint.text(g, I18n.t("deploy.stage." + s.name()), Theme.font(i == cur ? Weight.MEDIUM : Weight.REGULAR,
						15f), c, xl, xr, sy + 5, -1);
				sy += 32;
			}
			// פס התקדמות
			float py = y + boxH - 30, pw = ir - il;
			float frac = Math.max(0f, shownFraction());
			Paint.round(g, il, py, pw, 6, 3, new Color(255, 255, 255, 22));
			float fw = Math.max(6, pw * frac);
			Paint.round(g, rtl ? ir - fw : il, py, fw, 6, 3, Theme.PRIMARY);

			// טיפ
			float ty = y + boxH + 30;
			Paint.text(g, I18n.t("deploy.tip", tip, TIPS), Theme.font(12.5f), Theme.TEXT_MUTED, l, r, ty, -1);
			Paint.paragraph(g, I18n.t("deploy.tip." + tip), Theme.font(14.5f), Theme.TEXT_SOFT, l, r, ty + 10, 22);
		}

		private void check(Graphics2D g, float cx, float cy) {
			g.setColor(Theme.MONITOR);
			g.setStroke(new java.awt.BasicStroke(1.8f, java.awt.BasicStroke.CAP_ROUND,
					java.awt.BasicStroke.JOIN_ROUND));
			java.awt.geom.Path2D p = new java.awt.geom.Path2D.Float();
			p.moveTo(cx - 3.5f, cy);
			p.lineTo(cx - 1, cy + 2.5f);
			p.lineTo(cx + 3.5f, cy - 2.5f);
			g.draw(p);
		}
	}
}
