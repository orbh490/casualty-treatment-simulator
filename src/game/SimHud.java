package game;

import java.util.Collection;

import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;

import game.ui.hud.Crosshair;
import game.ui.hud.HudBar;
import game.ui.hud.KeyHints;
import game.ui.hud.PatientCard;
import game.ui.hud.ResultToast;
import game.ui.hud.TreatmentProgress;
import i18n.I18n;
import model.AiTreatmentOutcome;
import model.Patient;

/**
 * התצוגה בזמן התרגיל: מניחה את הרכיבים (game.ui.hud) על המסך ומעבירה להם את מה
 * שהמנוע מעדכן. תצוגה בלבד: לא משנה שום מצב של הסימולציה.
 */
public class SimHud {

	private static final int MARGIN = 20;

	private final Node guiNode;
	private final int screenWidth, screenHeight;
	private final Node root = new Node("Hud");

	private final HudBar top;
	private final PatientCard card;
	private final Crosshair crosshair;
	private final TreatmentProgress progress;
	private final ResultToast result;
	private final KeyHints hints;
	private int seconds;

	public SimHud(AssetManager assetManager, Node guiNode, int screenWidth, int screenHeight) {
		this.guiNode = guiNode;
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
		top = new HudBar(assetManager);
		card = new PatientCard(assetManager);
		crosshair = new Crosshair(assetManager);
		progress = new TreatmentProgress(assetManager);
		result = new ResultToast(assetManager);
		hints = new KeyHints(assetManager);
	}

	public void init() {
		layout();
		top.attachTo(root);
		crosshair.attachTo(root);
		hints.attachTo(root);
		top.redraw();
		crosshair.redraw();
		hints.redraw();
		guiNode.attachChild(root);
	}

	private void layout() {
		boolean rtl = I18n.rtl();
		top.setTopLeft((screenWidth - top.width()) / 2f, screenHeight - 14, 5f);
		card.setTopLeft(rtl ? screenWidth - MARGIN - card.width() : MARGIN, screenHeight - MARGIN, 5f);
		crosshair.setPosition(Math.round((screenWidth - crosshair.width()) / 2f),
				Math.round(screenHeight / 2f - crosshair.height() + 20), 5f);
		progress.setPosition((screenWidth - progress.width()) / 2f, screenHeight / 2f + 70, 6f);
		result.setPosition((screenWidth - result.width()) / 2f, 70, 6f);
		hints.setPosition(rtl ? MARGIN : screenWidth - MARGIN - hints.width(), MARGIN, 5f);
	}

	/** הפצוע בכרטיס. null מסתיר אותו. */
	public void showPatient(Patient p) {
		card.show(p, seconds);
		card.refresh(root);
	}

	/** הפצוע שהכוונת עליו כרגע, או null. */
	public void setAim(Patient p) {
		crosshair.setAim(p);
	}

	public void updateTally(Collection<Patient> all) {
		top.setTally(all);
	}

	public void updateTimer(int totalSecondsElapsed) {
		seconds = totalSecondsElapsed;
		top.setSeconds(seconds);
	}

	/** הודעת תוצאה אחרי טיפול. itemLeft = כמה נשארו מהפריט שנוצל, או -1. */
	public void showTreatmentResult(Patient p, AiTreatmentOutcome o, int itemLeft) {
		result.show(p, o, itemLeft, root);
		card.setResultShown(p);
		card.refresh(root);
	}

	public boolean isTreatmentActive() {
		return progress.isActive();
	}

	public void startTreatmentProgress() {
		progress.start(card.patient() != null ? card.patient() : crosshair.aim(), root);
	}

	/** ה-AI קבע את משך הטיפול: מכאן הפס מתקדם. */
	public void setTreatmentTargetDuration(double seconds) {
		progress.setDuration(seconds);
	}

	/** תשובת ה-AI הגיעה. */
	public void hideTreatmentProgress() {
		progress.stop();
	}

	/** בכל פריים: אנימציות, פס הטיפול ודעיכת הודעת התוצאה. */
	public void update(float tpf) {
		card.animate(tpf);
		progress.update(tpf);
		if (result.update(tpf)) {
			card.setResultShown(null);
			card.refresh(root);
		}
	}
}
