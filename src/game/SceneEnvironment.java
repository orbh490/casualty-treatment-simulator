package game;

import com.jme3.asset.AssetManager;
import com.jme3.asset.plugins.FileLocator;
import com.jme3.input.FlyByCamera;
import com.jme3.input.InputManager;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Sphere;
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
	private Geometry playerMarker;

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

		// --- תצוגת חוזי רחפן (מיני-מפה עילית) ---
		Camera droneCam = cam.clone();
		droneCam.setViewPort(0.7f, 0.95f, 0.65f, 0.95f);
		droneCam.setLocation(new Vector3f(0, 15f, 6f));
		droneCam.lookAt(new Vector3f(0, 0, 6f), Vector3f.UNIT_Z);

		Sphere markerShape = new Sphere(8, 8, 0.4f);
		playerMarker = new Geometry("PlayerMarker", markerShape);
		Material markerMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		markerMat.setColor("Color", ColorRGBA.Red);
		playerMarker.setMaterial(markerMat);
		rootNode.attachChild(playerMarker);

		ViewPort droneView = renderManager.createMainView("DroneView", droneCam);
		droneView.setClearFlags(true, true, true);
		droneView.attachScene(rootNode);

		DirectionalLight sun = new DirectionalLight();
		sun.setDirection(new Vector3f(-0.5f, -0.5f, -0.5f).normalizeLocal());
		sun.setColor(ColorRGBA.White);
		rootNode.addLight(sun);

		// מיקום המצלמה (העיניים של החובש בשטח)
		cam.setLocation(new Vector3f(0, 2f, 0));
		cam.lookAt(new Vector3f(0, 0, 6f), Vector3f.UNIT_Y);
		flyCam.setMoveSpeed(10f);

		// --- מרחב שטח פתוח ---
		Box groundBox = new Box(100f, 0.2f, 100f);
		Geometry ground = new Geometry("OpenField", groundBox);
		Material groundMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		groundMat.setColor("Color", new ColorRGBA(0.76f, 0.70f, 0.5f, 1.0f));
		ground.setMaterial(groundMat);
		ground.setLocalTranslation(0, -0.2f, 0);
		rootNode.attachChild(ground);

		viewPort.setBackgroundColor(new ColorRGBA(0.53f, 0.81f, 0.92f, 1.0f));

		DirectionalLight tacticalSun = new DirectionalLight();
		tacticalSun.setDirection(new Vector3f(-0.3f, -0.8f, -0.5f).normalizeLocal());
		tacticalSun.setColor(ColorRGBA.White.mult(1.2f));
		rootNode.addLight(tacticalSun);

		AmbientLight ambient = new AmbientLight();
		ambient.setColor(ColorRGBA.White.mult(0.4f));
		rootNode.addLight(ambient);

		// --- ידיים לחובש עם תאורה ועומק מתקדמים (PBR) ---
		medicHands = assetManager.loadModel("hands.obj");
		Material handsMat = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
		Texture handsTex = assetManager.loadTexture("hands.png");
		handsMat.setTexture("BaseColorMap", handsTex);
		handsMat.setFloat("Roughness", 0.4f);
		handsMat.setFloat("Metallic", 0.0f);
		medicHands.setMaterial(handsMat);
		medicHands.setLocalScale(1.2f);
		medicHands.rotate(0, FastMath.PI, 0);
		rootNode.attachChild(medicHands);

		DirectionalLight cameraLight = new DirectionalLight();
		cameraLight.setDirection(cam.getDirection());
		cameraLight.setColor(ColorRGBA.White.mult(1.5f));
		rootNode.addLight(cameraLight);

		flyCam.setDragToRotate(false);
		inputManager.setCursorVisible(false);
	}

	/** נועל את גובה השחקן ומעדכן את מיקום הידיים והסמן במפת הרחפן לפי המצלמה. */
	public void updatePlayerRig() {
		Vector3f currentPos = cam.getLocation();
		cam.setLocation(new Vector3f(currentPos.x, 2f, currentPos.z));

		playerMarker.setLocalTranslation(currentPos.x, 3.5f, currentPos.z);

		if (medicHands != null) {
			Vector3f handsPos = cam.getLocation().add(cam.getDirection().mult(2.0f)).add(cam.getUp().mult(-0.9f))
					.add(cam.getLeft().mult(0.05f));
			medicHands.setLocalTranslation(handsPos);
			medicHands.setLocalRotation(
					cam.getRotation().mult(new Quaternion().fromAngleAxis(FastMath.PI, Vector3f.UNIT_Y)));
		}
	}
}
