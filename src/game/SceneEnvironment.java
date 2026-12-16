package game;

import com.jme3.anim.AnimComposer;
import com.jme3.asset.AssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.asset.plugins.FileLocator;
import com.jme3.input.FlyByCamera;
import com.jme3.input.InputManager;
import com.jme3.material.Material;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.texture.Texture;

/**
 * הקמת הזירה התלת-ממדית (קרקע, תאורה, מפת רחפן, ידי החובש) ועדכון המצלמה/הידיים
 * שעוקבות אחרי השחקן מדי frame.
 */
public class SceneEnvironment {

	private final AssetManager assetManager;
	private final Node rootNode;
	private final Camera cam;
	private final RenderManager renderManager;
	private final ViewPort viewPort;
	private final FlyByCamera flyCam;
	private final InputManager inputManager;

	private Spatial medicHands;
	private AnimComposer handsAnim;
	private Arena arena;
	private boolean handsTreating = false;
	private float reachAmount = 0f; // 0 = ידיים במנוחה, 1 = ידיים על הפצוע
	private static final float REACH_SECONDS = 0.45f;
	private static final float REACH_FORWARD = 0.2f; // קדימה (עמוק יותר בתמונה)
	private static final float REACH_DOWN = 0f;
	private static final float REACH_TILT = -0.6f; // הטיה (רדיאנים) שמביאה את הידיים מלמטה אל הפצוע

	public SceneEnvironment(AssetManager assetManager, Node rootNode, Camera cam, RenderManager renderManager,
			ViewPort viewPort, FlyByCamera flyCam, InputManager inputManager) {
		this.assetManager = assetManager;
		this.rootNode = rootNode;
		this.cam = cam;
		this.renderManager = renderManager;
		this.viewPort = viewPort;
		this.flyCam = flyCam;
		this.inputManager = inputManager;
	}

	public void init() {
		// יחסי לתיקיית העבודה הנוכחית (project root) - כך שגם ה-jar הריץ-הכל יעבוד
		// מכל מיקום, כל עוד תיקיית Models/ יושבת לצידו
		assetManager.registerLocator("Models/", FileLocator.class);

		// מיקום המצלמה (העיניים של החובש בשטח)
		cam.setLocation(new Vector3f(0, 2f, 0));
		cam.lookAt(new Vector3f(0, 0, 6f), Vector3f.UNIT_Y);
		// ברירת המחדל של jME היא מישור קרוב של מטר: כל מה שקרוב יותר מזה פשוט לא מצויר,
		// ולכן כשהתקרבו לפצוע הקסדה (ואחריה הראש) נעלמה. 5 ס"מ מספיק לכל מה שבשטח.
		cam.setFrustumPerspective(45f, (float) cam.getWidth() / cam.getHeight(), 0.05f, 1000f);
		flyCam.setMoveSpeed(10f);

		// --- ידיים לחובש עם תאורה ועומק מתקדמים (PBR) ---
		// גרסה מוקטנת (40 אלף פאות) של hands.obj עם שלד ב-Blender: זרוע, כף יד, אגודל,
		// אצבע מורה, ושלוש האצבעות האחרות כקבוצה. אנימציות: Idle (תנודה קלה) ו-Treat
		// (שתי הידיים לוחצות יחד על הפצע, אצבעות נסגרות ונפתחות). מקור: 3D/hands/rigged/medic_hands.blend
		medicHands = assetManager.loadModel("medic_hands.glb");
		Material handsMat = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
		// ב-glTF ציר ה-V של הטקסטורה הפוך מ-OBJ, ולכן טוענים בלי היפוך
		Texture handsTex = assetManager.loadTexture(new TextureKey("hands.png", false));
		handsMat.setTexture("BaseColorMap", handsTex);
		handsMat.setFloat("Roughness", 0.4f);
		handsMat.setFloat("Metallic", 0.0f);
		medicHands.setMaterial(handsMat);
		medicHands.setLocalScale(1.2f);
		medicHands.rotate(0, FastMath.PI, 0);
		medicHands.setShadowMode(ShadowMode.Off); // ידיים "על המסך" - לא מטילות צל על הזירה
		rootNode.attachChild(medicHands);
		medicHands.depthFirstTraversal(sp -> {
			if (handsAnim == null && sp.getControl(AnimComposer.class) != null) {
				handsAnim = sp.getControl(AnimComposer.class);
			}
		});
		if (handsAnim != null) {
			handsAnim.setCurrentAction("Idle");
		}

		flyCam.setDragToRotate(false);
		inputManager.setCursorVisible(false);
	}

	/**
	 * בונה את הזירה שנבחרה במסך הפתיחה: שמיים, קרקע, סלעים, גבעות, שמש, צללים
	 * וערפל (ר' Arena). נקרא פעם אחת, כשהסימולציה מתחילה.
	 */
	public void buildArena(Arena.Preset preset) {
		arena = new Arena(assetManager, rootNode, viewPort, renderManager, preset);
		arena.build();
	}

	/** מחיל ערפל על כל מה שבזירה (לקרוא אחרי שהפצועים נוצרו). */
	public void applyAtmosphere() {
		arena.applyAtmosphere(rootNode);
	}

	/** מחליף את אנימציית הידיים: Treat בזמן שטיפול מתבצע, Idle בשאר הזמן. */
	public void setHandsTreating(boolean treating) {
		if (handsAnim == null || treating == handsTreating)
			return;
		handsTreating = treating;
		handsAnim.setCurrentAction(treating ? "Treat" : "Idle");
	}

	/**
	 * נועל את גובה השחקן ומעדכן את מיקום הידיים והסמן במפת הרחפן לפי המצלמה.
	 * בזמן טיפול הידיים "יורדות" אל הפצוע: נעות קדימה ולמטה ונוטות קדימה, בתנועה רכה
	 * של כחצי שנייה, וחוזרות כשהטיפול נגמר. העבודה עצמה (לחיצה, אחיזה) היא אנימציית
	 * השלד Treat.
	 */
	public void updatePlayerRig(float tpf) {
		Vector3f currentPos = cam.getLocation();
		cam.setLocation(new Vector3f(currentPos.x, 2f, currentPos.z));

		if (arena != null)
			arena.update(cam);

		if (medicHands != null) {
			float target = handsTreating ? 1f : 0f;
			float step = tpf / REACH_SECONDS;
			reachAmount = reachAmount < target ? Math.min(target, reachAmount + step) : Math.max(target, reachAmount - step);
			float e = reachAmount * reachAmount * (3f - 2f * reachAmount); // smoothstep

			Vector3f handsPos = cam.getLocation().add(cam.getDirection().mult(2.0f + REACH_FORWARD * e))
					.add(cam.getUp().mult(-0.9f - REACH_DOWN * e)).add(cam.getLeft().mult(0.05f));
			medicHands.setLocalTranslation(handsPos);
			Quaternion lean = new Quaternion().fromAngleAxis(REACH_TILT * e, Vector3f.UNIT_X);
			medicHands.setLocalRotation(cam.getRotation().mult(lean)
					.multLocal(new Quaternion().fromAngleAxis(FastMath.PI, Vector3f.UNIT_Y)));
		}
	}
}
