package game;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.simsilica.lemur.HAlignment;
import com.simsilica.lemur.Insets3f;
import com.simsilica.lemur.Label;
import com.simsilica.lemur.component.QuadBackgroundComponent;

/** חלונית מדדים (HUD): כוונת, מדדי פצוע קבועים, תגובת AI צפה, ושעון אירוע - בנוי עם Lemur. */
public class SimHud {

	private static final ColorRGBA PANEL_BACKGROUND = new ColorRGBA(0.05f, 0.06f, 0.05f, 0.6f);
	private static final ColorRGBA TEXT_COLOR = ColorRGBA.White;
	private static final float AI_MESSAGE_BOTTOM_MARGIN = 90f;
	private static final float PROGRESS_BAR_WIDTH = 340f;
	private static final float PROGRESS_BAR_HEIGHT = 4f;
	private static final float PROGRESS_BAR_TOP_Y_RATIO = 0.4f;
	private static final float PROGRESS_BAR_LABEL_GAP = 6f;

	private final AssetManager assetManager;
	private final Node guiNode;
	private final BitmapFont guiFont;
	private final int screenWidth;
	private final int screenHeight;

	private Label patientDataLabel;
	private Label aiMessageLabel;
	private Label timerLabel;
	private Label crosshair;
	private Label treatmentProgressLabel;
	private Geometry treatmentProgressFill;
	private boolean treatmentActive = false;
	// שניות מהרגע שה-AI קבע את המשך האמיתי (לא מרגע שליחת הטיפול) - כך יש קצב
	// אחד בלבד לאורך כל האנימציה, בלי לזוז/לקפוא כתוצאה מהחלפת קצב
	private float treatmentElapsedSinceKnown = 0f;
	private float treatmentTargetDuration = -1f; // -1 = עדיין לא ידוע (ה-AI טרם ענה)

	public SimHud(AssetManager assetManager, Node guiNode, BitmapFont guiFont, int screenWidth, int screenHeight) {
		this.assetManager = assetManager;
		this.guiNode = guiNode;
		this.guiFont = guiFont;
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
	}

	public void init() {
		guiNode.detachAllChildren();

		crosshair = new Label("+");
		crosshair.setFont(guiFont);
		crosshair.setFontSize(guiFont.getCharSet().getRenderedSize() * 2);
		crosshair.setColor(TEXT_COLOR);
		crosshair.setShadowColor(ColorRGBA.Black);
		crosshair.setShadowOffset(new Vector3f(1, -1, 0));
		Vector3f crosshairSize = crosshair.getPreferredSize();
		crosshair.setLocalTranslation(screenWidth / 2f - crosshairSize.x / 2f,
				screenHeight / 2f + crosshairSize.y / 2f, 0);
		guiNode.attachChild(crosshair);

		patientDataLabel = new Label("");
		patientDataLabel.setFont(guiFont);
		patientDataLabel.setFontSize(guiFont.getCharSet().getRenderedSize() * 1.5f);
		patientDataLabel.setColor(TEXT_COLOR);
		patientDataLabel.setBackground(new QuadBackgroundComponent(PANEL_BACKGROUND));
		patientDataLabel.setInsets(new Insets3f(10, 14, 10, 14));
		patientDataLabel.setLocalTranslation(15, screenHeight - 15, 0);
		guiNode.attachChild(patientDataLabel);

		timerLabel = new Label("Time: 00:00");
		timerLabel.setFont(guiFont);
		timerLabel.setFontSize(guiFont.getCharSet().getRenderedSize() * 1.5f);
		timerLabel.setColor(TEXT_COLOR);
		timerLabel.setBackground(new QuadBackgroundComponent(PANEL_BACKGROUND));
		timerLabel.setInsets(new Insets3f(6, 14, 6, 14));
		Vector3f timerSize = timerLabel.getPreferredSize();
		timerLabel.setLocalTranslation(screenWidth / 2f - timerSize.x / 2f, screenHeight - 10, 0);
		guiNode.attachChild(timerLabel);

		aiMessageLabel = new Label("");
		aiMessageLabel.setFont(guiFont);
		aiMessageLabel.setFontSize(guiFont.getCharSet().getRenderedSize() * 1.5f);
		aiMessageLabel.setColor(TEXT_COLOR);
		aiMessageLabel.setBackground(new QuadBackgroundComponent(PANEL_BACKGROUND));
		aiMessageLabel.setInsets(new Insets3f(10, 14, 10, 14));
		aiMessageLabel.setTextHAlignment(HAlignment.Center);
		aiMessageLabel.setMaxWidth(screenWidth * 0.55f);
		// לא מצורף ל-guiNode עדיין - מוצג רק כשיש תגובת AI בפועל (ר' showAiMessage)

		// כיתוב עם רקע שקוף-כהה קטן, בדיוק כמו שאר התוויות - אבל הפס עצמו מתחתיו
		// נשאר שקוף לגמרי ומתמלא בלבן, בלי מסגרת/רקע משלו
		treatmentProgressLabel = new Label("Administering treatment...");
		treatmentProgressLabel.setFont(guiFont);
		treatmentProgressLabel.setFontSize(guiFont.getCharSet().getRenderedSize() * 1.1f);
		treatmentProgressLabel.setColor(TEXT_COLOR);
		treatmentProgressLabel.setBackground(new QuadBackgroundComponent(PANEL_BACKGROUND));
		treatmentProgressLabel.setInsets(new Insets3f(6, 12, 6, 12));
		treatmentProgressLabel.setTextHAlignment(HAlignment.Center);

		// Geometry גולמי (לא ווידג'ט Lemur) - ל-Lemur יש GuiControl שמנהל מחדש
		// scale/size של הרכיבים שלו בכל frame (לצורך scale למסכי HiDPI וכו') ודורס
		// כל ניסיון שלנו לשלוט בגודל שלו ידנית, לכן האנימציה לא עבדה עם Panel/Label
		Material fillMaterial = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		fillMaterial.setColor("Color", ColorRGBA.White);
		treatmentProgressFill = new Geometry("TreatmentProgressFill", new Quad(PROGRESS_BAR_WIDTH, PROGRESS_BAR_HEIGHT));
		treatmentProgressFill.setMaterial(fillMaterial);
		treatmentProgressFill.setLocalScale(0f, 1f, 1f);
		// לא מצורפים ל-guiNode עדיין - מוצגים רק בזמן טיפול בפועל (ר' startTreatmentProgress)
	}

	/** מציג את מדדי הפצוע הגולמיים - הפאנל הקבוע, תמיד גלוי כל עוד יש פצוע נצפה. */
	public void showPatientText(String text) {
		patientDataLabel.setText(text);
	}

	/**
	 * מציג את תגובת ה-AI האחרונה בפאנל צף במרכז-תחתית המסך, עם גלישת שורות כדי
	 * שלא תצא מגבולות המסך. טקסט ריק/null מסתיר את הפאנל.
	 */
	public void showAiMessage(String text) {
		if (text == null || text.isBlank()) {
			if (aiMessageLabel.getParent() != null) {
				guiNode.detachChild(aiMessageLabel);
			}
			return;
		}
		aiMessageLabel.setText(text);
		Vector3f size = aiMessageLabel.getPreferredSize();
		aiMessageLabel.setLocalTranslation(screenWidth / 2f - size.x / 2f, AI_MESSAGE_BOTTOM_MARGIN + size.y, 0);
		if (aiMessageLabel.getParent() == null) {
			guiNode.attachChild(aiMessageLabel);
		}
	}

	public void updateTimer(int totalSecondsElapsed) {
		int minutes = totalSecondsElapsed / 60;
		int seconds = totalSecondsElapsed % 60;
		timerLabel.setText(String.format("Time: %02d:%02d", minutes, seconds));
	}

	/** מציג את פס הטעינה של הטיפול ומאפס אותו לתחילת הטעינה. */
	public boolean isTreatmentActive() {
		return treatmentActive;
	}

	public void startTreatmentProgress() {
		treatmentActive = true;
		treatmentElapsedSinceKnown = 0f;
		treatmentTargetDuration = -1f;
		treatmentProgressFill.setLocalScale(0f, 1f, 1f);

		float barTopY = screenHeight * PROGRESS_BAR_TOP_Y_RATIO;
		float barLeftX = screenWidth / 2f - PROGRESS_BAR_WIDTH / 2f;
		Vector3f labelSize = treatmentProgressLabel.getPreferredSize();
		treatmentProgressLabel.setLocalTranslation(screenWidth / 2f - labelSize.x / 2f,
				barTopY + PROGRESS_BAR_LABEL_GAP + labelSize.y, 0);
		treatmentProgressFill.setLocalTranslation(barLeftX, barTopY, 0);

		if (treatmentProgressLabel.getParent() == null) {
			guiNode.attachChild(treatmentProgressLabel);
			guiNode.attachChild(treatmentProgressFill);
		}
	}

	/** מסתיר את פס הטעינה - נקרא כשתגובת ה-AI בפועל מתקבלת. */
	public void hideTreatmentProgress() {
		treatmentActive = false;
		if (treatmentProgressLabel.getParent() != null) {
			guiNode.detachChild(treatmentProgressLabel);
			guiNode.detachChild(treatmentProgressFill);
		}
	}

	/**
	 * מתקדם את הטעינה כל frame. לפני שה-AI קבע משך אמיתי (ר' setTreatmentTargetDuration)
	 * הפס נשאר ריק - כדי שלא יהיה מצב של שני קצבים שונים שמתנגשים זה בזה.
	 */
	public void update(float tpf) {
		if (!treatmentActive || treatmentTargetDuration < 0) {
			return;
		}
		treatmentElapsedSinceKnown += tpf;
		double percent = Math.min(treatmentElapsedSinceKnown / treatmentTargetDuration, 1.0);
		treatmentProgressFill.setLocalScale((float) percent, 1f, 1f);
	}

	/** נקרא ברגע שה-AI קבע את משך הטיפול היחסי בפועל - מאותו רגע הפס מתחיל להתקדם. */
	public void setTreatmentTargetDuration(double seconds) {
		treatmentTargetDuration = (float) seconds;
		treatmentElapsedSinceKnown = 0f;
	}
}
