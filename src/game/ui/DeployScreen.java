package game.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.font.TextLayout;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;

import javax.imageio.ImageIO;

import com.jme3.asset.AssetManager;
import com.jme3.input.InputManager;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Node;
import com.jme3.scene.control.AbstractControl;
import com.jme3.texture.Texture2D;
import com.jme3.texture.plugins.AWTLoader;
import com.jme3.ui.Picture;

import game.Arena;
import game.DeployStage;
import game.PatientRegistry;
import i18n.I18n;
import ui.Theme;
import ui.Theme.Weight;
import ui.kit.Paint;

/**
 * מסך הטעינה בין "התחלה" לבין הזירה, כמו בעיצוב המאושר: צילום הזירה במסך מלא עם זום
 * איטי, הצללה מצד ההתחלה, תג הזירה, כותרת ותדריך, כרטיסי הפצועים, כרטיס טיפ עם "הטיפ
 * הבא", ושורת שלב עם אחוזים ופס דק בתחתית.
 *
 * תזמון: מוצג לפחות HOLD שניות (שעון אמיתי) ולא יותר מהבנייה עצמה אם היא איטית יותר.
 * onFinished נקרא ברגע שהמסך נעלם - שם התרגיל מתחיל.
 */
public class DeployScreen implements GuiPointer.Target {

	private static final DeployStage[] STEPS = { DeployStage.ARENA, DeployStage.CASUALTIES, DeployStage.KNOWLEDGE,
			DeployStage.ATMOSPHERE, DeployStage.HUD, DeployStage.CONTROLS };
	private static final int TIPS = 4;
	/** מסך הטעינה מוצג לפחות HOLD שניות (אם הבנייה מהירה יותר), ולא מוסיף זמן אם היא איטית יותר. */
	private static final float HOLD = 7f;
	/** כל שלב מוצג לפחות שנייה, כך ששישה שלבים ממלאים 6 שניות ו"מוכן" את האחרונה. */
	private static final float STEP = 1f;
	/** זום איטי על הצילום: 1.04 עד 1.14 לאורך 12 שניות. */
	private static final float KB_FROM = 1.04f, KB_TO = 1.14f, KB_TIME = 12f;

	private static final Color SHADE = new Color(10, 13, 9);
	private static final Color CARD = new Color(20, 24, 18, 199);
	private static final Color TIP_CARD = new Color(20, 24, 18, 184);
	private static final Color EDGE = new Color(255, 255, 255, 20);

	private final AssetManager assetManager;
	private final Node guiNode;
	private final GuiPointer pointer;
	private final int w, h;
	/** קנה מידה ביחס לעיצוב (1280x720). */
	private final float s;
	private final Node root = new Node("DeployScreen");
	private final Picture photoPic = new Picture("DeployPhoto");
	private final Main main;
	private final Bar bar;

	private int patientCount = 3;
	private Arena.Preset arena = Arena.Preset.DAY;
	private boolean hasPhoto;
	private float photoW, photoH;

	private DeployStage stage = DeployStage.ARENA;
	private boolean active;
	private float elapsed;
	private long startNanos;
	private int barKey = -1;
	private Runnable onFinished = () -> {
	};
	private int tip = 1;
	private boolean nextHover;
	/** מלבן "הטיפ הבא" בקואורדינטות התמונה (y כלפי מטה). */
	private final Rectangle2D.Float nextRect = new Rectangle2D.Float();

	public DeployScreen(AssetManager assetManager, Node guiNode, InputManager input, int w, int h) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.pointer = new GuiPointer(input);
		this.w = w;
		this.h = h;
		this.s = Math.min(w / 1280f, h / 720f);
		main = new Main();
		bar = new Bar();
		root.setLocalTranslation(0, 0, 50f);
		photoPic.setLocalTranslation(0, 0, 0f);
		main.setPosition(0, 0, 0.5f);
		bar.setTopLeft(72 * s, 56 * s + bar.height(), 1f);
		main.attachTo(root);
		bar.attachTo(root);
		// השעון של המסך רץ דרך Control, כי בזמן הבנייה simpleUpdate לא מעדכן כלום
		root.addControl(new AbstractControl() {
			@Override
			protected void controlUpdate(float tpf) {
				tick();
			}

			@Override
			protected void controlRender(RenderManager rm, ViewPort vp) {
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
		hasPhoto = false;
		photoPic.removeFromParent();
		try {
			BufferedImage img = ImageIO.read(new File("Models", arena.photo()));
			if (img != null) {
				photoPic.setTexture(assetManager, new Texture2D(new AWTLoader().load(img, true)), false);
				float cover = Math.max(w / (float) img.getWidth(), h / (float) img.getHeight());
				photoW = img.getWidth() * cover;
				photoH = img.getHeight() * cover;
				hasPhoto = true;
				root.attachChild(photoPic);
				zoom(0f);
			}
		} catch (Exception e) {
			hasPhoto = false;
		}
	}

	/** מאזין לשלבי הבנייה (MedicalSim3D.setDeployProgress). רץ על תהליך המנוע. */
	public void onStage(DeployStage st) {
		if (st == DeployStage.ARENA) {
			active = true;
			elapsed = 0f;
			startNanos = System.nanoTime();
			barKey = -1;
			nextHover = false;
			zoom(0f);
			main.redraw();
			pointer.add(this);
		}
		stage = st;
		if (!active) {
			return;
		}
		// מחברים מחדש בכל שלב: ייתכן שמשהו ניקה את שכבת ה-GUI באמצע הבנייה
		if (root.getParent() != guiNode) {
			guiNode.attachChild(root);
		}
		redrawBarIfNeeded(true);
	}

	public void hide() {
		active = false;
		root.removeFromParent();
		pointer.remove(this);
	}

	// ---------------------------------------------------------------- זמן

	/** השלב שמוצג: לא מקדים את הבנייה בפועל, ולא רץ מהר משנייה לשלב. */
	private int shownIndex() {
		return Math.min(stage.ordinal(), (int) (elapsed / STEP));
	}

	private float shownFraction() {
		return Math.max(0f, Math.min(stage.ordinal() / (float) STEPS.length, elapsed / (STEP * STEPS.length)));
	}

	private void tick() {
		if (!active) {
			return;
		}
		// שעון אמיתי: בזמן הבנייה כל שלב כבד הוא פריים ארוך אחד, ו-tpf לא משקף את הזמן שעבר
		elapsed = (System.nanoTime() - startNanos) / 1e9f;
		if (stage == DeployStage.READY && elapsed >= HOLD) {
			hide();
			onFinished.run();
			return;
		}
		zoom(elapsed);
		redrawBarIfNeeded(false);
	}

	private void zoom(float t) {
		if (!hasPhoto) {
			return;
		}
		float k = Math.min(1f, t / KB_TIME);
		float ease = 1f - (1f - k) * (1f - k);
		float z = KB_FROM + (KB_TO - KB_FROM) * ease;
		float pw = photoW * z, ph = photoH * z;
		photoPic.setWidth(pw);
		photoPic.setHeight(ph);
		photoPic.setLocalTranslation((w - pw) / 2f, (h - ph) / 2f, 0f);
	}

	private void redrawBarIfNeeded(boolean force) {
		int key = Math.round(shownFraction() * 400) * 10 + shownIndex();
		if (force || key != barKey) {
			barKey = key;
			bar.redraw();
		}
	}

	// ---------------------------------------------------------------- קלט

	@Override
	public void moved(float x, float y) {
		if (!active) {
			return;
		}
		boolean over = overNext(x, y);
		if (over != nextHover) {
			nextHover = over;
			main.redraw();
		}
	}

	@Override
	public boolean clicked(float x, float y) {
		if (!active || !overNext(x, y)) {
			return false;
		}
		tip = tip % TIPS + 1;
		main.redraw();
		return true;
	}

	private boolean overNext(float gx, float gy) {
		return nextRect.contains(main.localX(gx), main.localY(gy));
	}

	// ---------------------------------------------------------------- טקסט

	private String title() {
		String a = I18n.t("arena." + arena.name());
		return switch (patientCount) {
		case 1 -> I18n.t("deploy.title.single");
		case 3 -> I18n.t("deploy.title.mci", a);
		default -> I18n.t("deploy.title.custom", a);
		};
	}

	private static float advance(Graphics2D g, String str, Font f) {
		return str.isEmpty() ? 0 : new TextLayout(str, f, g.getFontRenderContext()).getAdvance();
	}

	private Font f(float size) {
		return Theme.font(size * s);
	}

	private Font f(Weight wt, float size) {
		return Theme.font(wt, size * s);
	}

	// ---------------------------------------------------------------- ציור

	/** כל המסך מלבד שורת השלב: הצללה, כותרת, פצועים וטיפ. */
	private final class Main extends CanvasSprite {
		Main() {
			super(assetManager, "DeployMain", w, h);
		}

		@Override
		protected void paint(Graphics2D g) {
			boolean rtl = I18n.rtl();
			if (!hasPhoto) {
				g.setColor(Theme.BG);
				g.fillRect(0, 0, w, h);
			}
			// הצללה אופקית מצד ההתחלה
			float x0 = rtl ? w : 0, x1 = rtl ? 0 : w;
			g.setPaint(new LinearGradientPaint(x0, 0, x1, 0, new float[] { 0f, 0.45f, 1f },
					new Color[] { Theme.alpha(SHADE, 0.9f), Theme.alpha(SHADE, 0.62f), Theme.alpha(SHADE, 0.12f) }));
			g.fillRect(0, 0, w, h);

			float l = rtl ? w - 72 * s - 580 * s : 72 * s, r = l + 580 * s;
			float y = arenaTag(g, l, r, 76 * s);
			y = heading(g, l, r, y);
			casualties(g, l, r, y + 32 * s);
			float bottom = h - 56 * s - bar.height() - 26 * s; // מעל שורת השלב
			tipCard(g, bottom);
			nextButton(g, bottom);
		}

		/** תג עם שם הזירה. מחזיר איפה הוא נגמר. */
		private float arenaTag(Graphics2D g, float l, float r, float y) {
			boolean rtl = I18n.rtl();
			String arenaTxt = I18n.t("deploy.arena", I18n.t("arena." + arena.name()));
			Font pf = f(13f);
			float pillW = 12 * s + 7 * s + 8 * s + advance(g, arenaTxt, pf) + 12 * s, pillH = 28 * s;
			float px = rtl ? r - pillW : l;
			Paint.round(g, px, y, pillW, pillH, pillH / 2, new Color(255, 255, 255, 26));
			float dotX = rtl ? px + pillW - 12 * s - 3.5f * s : px + 12 * s + 3.5f * s;
			Paint.dot(g, dotX, y + pillH / 2, 3.5f * s, Theme.WARN);
			float tl = rtl ? px + 12 * s : dotX + 3.5f * s + 8 * s, tr = rtl ? dotX - 3.5f * s - 8 * s : px + pillW - 12 * s;
			Paint.text(g, arenaTxt, pf, Theme.TEXT, tl, tr, y + pillH / 2 + 4.5f * s, -1);
			return y + pillH;
		}

		/** כותרת ותדריך. */
		private float heading(Graphics2D g, float l, float r, float y) {
			boolean rtl = I18n.rtl();
			Font tf = f(Weight.SEMIBOLD, 52f);
			Paint.text(g, title(), tf, Theme.TEXT, l, r, y + 16 * s + 46 * s, -1);
			y += 16 * s + 55 * s;
			String brief = I18n.t("deploy.brief", I18n.casualties(patientCount),
					I18n.t("arena." + arena.name() + ".desc"));
			float bl = rtl ? r - 520 * s : l, br = rtl ? r : l + 520 * s;
			return Paint.paragraph(g, brief, f(18f), Theme.TEXT_SOFT, bl, br, y + 14 * s, 28 * s);
		}

		/** כרטיסי הפצועים: עד שלושה בשורה, עד שתי שורות. */
		private void casualties(Graphics2D g, float l, float r, float y) {
			boolean rtl = I18n.rtl();
			List<String> names = PatientRegistry.natoNames();
			int n = Math.max(1, patientCount);
			int slots = Math.min(n, 6);
			float cw = 156 * s, ch = 74 * s, gap = 10 * s;
			for (int i = 0; i < slots; i++) {
				int col = i % 3, row = i / 3;
				float cx = rtl ? r - (col + 1) * cw - col * gap : l + col * (cw + gap);
				float cy = y + row * (ch + gap);
				Paint.round(g, cx, cy, cw, ch, 14 * s, CARD);
				Paint.roundStroke(g, cx, cy, cw, ch, 14 * s, EDGE, 1f);
				boolean more = n > 6 && i == 5;
				String name = more ? I18n.t("deploy.more", n - 5) : I18n.patient(names.get(i % names.size()));
				float il = cx + 14 * s, ir = cx + cw - 14 * s;
				float nl = !more && rtl ? il + 20 * s : il, nr = !more && !rtl ? ir - 20 * s : ir;
				Paint.text(g, name, f(Weight.MEDIUM, 18f), Theme.TEXT, nl, nr, cy + 32 * s, -1);
				if (!more) {
					float tx = rtl ? il : ir - 12 * s;
					dashedTag(g, tx, cy + 14 * s);
					Paint.text(g, I18n.t("deploy.notAssessed"), f(13f), Theme.TEXT_2, il, ir, cy + 56 * s, -1);
				}
			}
		}

		private void tipCard(Graphics2D g, float bottom) {
			boolean rtl = I18n.rtl();
			float iconW = 32 * s;
			float cardW = Math.min(640 * s, w - 144 * s - 160 * s);
			float textL = 18 * s + iconW + 14 * s;
			Font tipF = f(16f);
			List<?> lines = Paint.wrap(I18n.t("deploy.tip." + tip), tipF, g.getFontRenderContext(),
					cardW - textL - 18 * s);
			float cardH = 14 * s + 18 * s + 3 * s + lines.size() * 24 * s + 14 * s;
			float cardX = rtl ? w - 72 * s - cardW : 72 * s, cardY = bottom - cardH;
			Paint.round(g, cardX, cardY, cardW, cardH, 16 * s, TIP_CARD);
			Paint.roundStroke(g, cardX, cardY, cardW, cardH, 16 * s, EDGE, 1f);
			float ix = rtl ? cardX + cardW - 18 * s - iconW : cardX + 18 * s, iy = cardY + 14 * s;
			Paint.round(g, ix, iy, iconW, iconW, 10 * s, Theme.alpha(Theme.WARN, 0.16f));
			bang(g, ix + iconW / 2, iy + iconW / 2);
			float cl = rtl ? cardX + 18 * s : cardX + textL, cr = rtl ? cardX + cardW - textL : cardX + cardW - 18 * s;
			Paint.text(g, I18n.t("deploy.tip", tip, TIPS), f(12f), Theme.WARN, cl, cr, cardY + 14 * s + 13 * s, -1);
			Paint.paragraph(g, I18n.t("deploy.tip." + tip), tipF, Theme.TEXT, cl, cr, cardY + 14 * s + 21 * s,
					24 * s);
		}

		/** "הטיפ הבא" בצד הסוף, מיושר לתחתית הכרטיס. */
		private void nextButton(Graphics2D g, float bottom) {
			boolean rtl = I18n.rtl();
			String next = I18n.t("deploy.next");
			Font nf = f(13f);
			float bw = advance(g, next, nf) + 32 * s, bh = 36 * s;
			float bx = rtl ? 72 * s : w - 72 * s - bw, by = bottom - bh;
			Paint.round(g, bx, by, bw, bh, bh / 2, new Color(255, 255, 255, nextHover ? 31 : 20));
			Paint.text(g, next, nf, Theme.TEXT, bx, bx + bw, by + bh / 2 + 4.5f * s, 0);
			nextRect.setRect(bx, by, bw, bh);
		}

		/** תג טריאז' ריק: מלבן מקווקו קטן. */
		private void dashedTag(Graphics2D g, float x, float y) {
			g.setColor(Theme.alpha(Theme.TEXT, 0.4f));
			g.setStroke(new BasicStroke(1.5f * s, BasicStroke.CAP_BUTT,
					BasicStroke.JOIN_ROUND, 10f, new float[] { 3 * s, 2.5f * s }, 0f));
			g.draw(new RoundRectangle2D.Float(x, y, 12 * s, 18 * s, 6 * s, 6 * s));
		}

		/** סימן קריאה בכתום: קו ונקודה. */
		private void bang(Graphics2D g, float cx, float cy) {
			g.setColor(Theme.WARN);
			g.setStroke(Paint.pen(2f * s));
			Path2D p = new Path2D.Float();
			p.moveTo(cx, cy - 5 * s);
			p.lineTo(cx, cy + 1 * s);
			g.draw(p);
			Paint.dot(g, cx, cy + 4.5f * s, 1.2f * s, Theme.WARN);
		}
	}

	/** שורת השלב: שם השלב, אחוזים ופס דק שמתמלא מצד ההתחלה. */
	private final class Bar extends CanvasSprite {
		Bar() {
			super(assetManager, "DeployBar", Math.max(1, Math.round(w - 144 * s)), Math.max(1, Math.round(30 * s)));
		}

		@Override
		protected void paint(Graphics2D g) {
			boolean rtl = I18n.rtl();
			int bw = width();
			float frac = shownFraction();
			DeployStage st = frac >= 1f ? DeployStage.READY : STEPS[Math.max(0, shownIndex())];
			Font lf = f(13f);
			String pct = Math.round(frac * 100) + "%";
			float pw = Paint.ltrWidth(g, pct, lf);
			float base = 14 * s;
			Paint.text(g, I18n.t("deploy.stage." + st.name()), lf, Theme.TEXT_2, rtl ? pw + 16 * s : 0,
					rtl ? bw : bw - pw - 16 * s, base, -1);
			Paint.ltr(g, pct, lf, Theme.TEXT_2, rtl ? 0 : bw - pw, base);
			float by = 22 * s, bh = Math.max(3f, 4 * s);
			Paint.round(g, 0, by, bw, bh, bh / 2, Theme.alpha(Theme.TEXT, 0.14f));
			float fw = bw * frac;
			if (fw > 0.5f) {
				Paint.round(g, rtl ? bw - fw : 0, by, fw, bh, bh / 2, Theme.TEXT);
			}
		}
	}
}
