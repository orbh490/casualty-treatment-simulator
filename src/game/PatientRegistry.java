package game;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.BillboardControl;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Texture;

import model.Patient;

/**
 * אחראית על spawn של פצועים ועל הוויזואלים שלהם בזירה (מודל, תג טריאז', כתם
 * דם), ועל עדכונם - אנימציית נשימה כל frame, והידרדרות/ויזואל כל שנייה.
 */
public class PatientRegistry {

	private static final String[] INJURY_DESCRIPTIONS = { "Gunshot wound to the abdomen", "Gunshot wound to the chest",
			"Shrapnel wound to the leg", "Second-degree burns to the limbs", "Open fracture of the femur",
			"Head injury with suspected concussion", "Traumatic amputation of an upper limb",
			"Blunt trauma to the abdomen", "Stab wound to the chest", "Blast injury from an explosion" };

	private static final String[] NATO_NAMES = { "Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf",
			"Hotel", "India", "Juliett", "Kilo", "Lima" };

	private final AssetManager assetManager;
	private final Node rootNode;
	private final Random random = new Random();

	private final Map<String, Patient> patientsArea = new HashMap<>();
	private final Map<String, Geometry> bloodPools = new HashMap<>();
	private final Map<String, Geometry> triageTags = new HashMap<>();

	private float totalTime = 0;

	public PatientRegistry(AssetManager assetManager, Node rootNode) {
		this.assetManager = assetManager;
		this.rootNode = rootNode;
	}

	/** יוצר {@code count} פצועים עם מדדים, סיווג, ותיאור פציעה רנדומליים אך ריאליסטיים. */
	public void spawnRandomPatients(int count) {
		for (int i = 0; i < count; i++) {
			float x = ((i % 3) - 1) * 4f;
			float z = 5f + (i / 3) * 4f;

			int severityTier = random.nextInt(3); // 0=אדום, 1=צהוב, 2=ירוק
			int priority = severityTier + 1;
			int heartRate;
			int systolic;
			double bleedingChance;
			switch (severityTier) {
				case 0 -> {
					heartRate = 120 + random.nextInt(41);
					systolic = 70 + random.nextInt(31);
					bleedingChance = 0.85;
				}
				case 1 -> {
					heartRate = 90 + random.nextInt(31);
					systolic = 90 + random.nextInt(31);
					bleedingChance = 0.5;
				}
				default -> {
					heartRate = 60 + random.nextInt(41);
					systolic = 100 + random.nextInt(31);
					bleedingChance = 0.15;
				}
			}
			int diastolic = Math.max(systolic - 30 - random.nextInt(11), 40);
			boolean bleeding = random.nextDouble() < bleedingChance;
			String injury = INJURY_DESCRIPTIONS[random.nextInt(INJURY_DESCRIPTIONS.length)];

			spawnPatient(NATO_NAMES[i % NATO_NAMES.length], x, z, priority, heartRate, systolic + "/" + diastolic,
					bleeding, injury);
		}
	}

	public void spawnPatient(String id, float x, float z, int priority, int hr, String bp, boolean bleeding,
			String injuryDescription) {
		Spatial patientModel = assetManager.loadModel("base.obj");
		patientModel.setName(id);
		patientModel.setUserData("PatientID", id);

		Material modelMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		Texture tex = assetManager.loadTexture("base.png");
		modelMat.setTexture("ColorMap", tex);
		patientModel.setMaterial(modelMat);
		patientModel.setLocalTranslation(x, 0, z);
		rootNode.attachChild(patientModel);

		// --- סמן טריאז' טקטי (Billboard) ---
		Quad tagShape = new Quad(0.15f, 0.15f);
		Geometry triageTag = new Geometry(id + "_Tag", tagShape);
		Material mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		if (priority == 1)
			mat.setColor("Color", ColorRGBA.Red);
		else if (priority == 2)
			mat.setColor("Color", ColorRGBA.Yellow);
		else
			mat.setColor("Color", ColorRGBA.Green);
		triageTag.setMaterial(mat);
		triageTag.setLocalTranslation(x - 0.25f, 1.5f, z + 0.25f);

		BillboardControl billboard = new BillboardControl();
		triageTag.addControl(billboard);
		// לא מצרפים לזירה עדיין - התג מוצג רק אחרי שהחובש מסווג את הפצוע ידנית (ב-tick())
		triageTags.put(id, triageTag);

		patientsArea.put(id, new Patient(id, hr, bp, bleeding, priority, injuryDescription));

		// --- כתם דם ---
		Quad bloodShape = new Quad(1f, 1f);
		Geometry bloodPool = new Geometry(id + "_Blood", bloodShape);
		Material bloodMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		bloodMat.setColor("Color", new ColorRGBA(0.4f, 0.0f, 0.0f, 0.85f));
		bloodMat.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
		bloodPool.setMaterial(bloodMat);
		bloodPool.rotate(-FastMath.HALF_PI, 0, 0);
		bloodPool.setLocalTranslation(x - 0.5f, 0.01f, z + 0.5f);
		bloodPool.setLocalScale(0.1f);
		rootNode.attachChild(bloodPool);
		bloodPools.put(id, bloodPool);
	}

	public Patient get(String id) {
		return patientsArea.get(id);
	}

	public boolean contains(String id) {
		return patientsArea.containsKey(id);
	}

	public Collection<Patient> all() {
		return patientsArea.values();
	}

	/** מסיר את הוויזואלים של פצוע מפונה מהזירה (המודל, התג, וכתם הדם) - הפצוע עצמו נשאר לצורך התחקיר. */
	public void evacuate(String id) {
		Spatial patientModel = rootNode.getChild(id);
		if (patientModel != null) {
			rootNode.detachChild(patientModel);
		}
		Geometry tag = triageTags.remove(id);
		if (tag != null) {
			rootNode.detachChild(tag);
		}
		Geometry blood = bloodPools.remove(id);
		if (blood != null) {
			rootNode.detachChild(blood);
		}
	}

	/** האם כל הפצועים "טופלו" - מפונים או מתים - כך שלא נשאר עוד מה לעשות בזירה. */
	public boolean allResolved() {
		return patientsArea.values().stream().allMatch(p -> p.isDead() || p.isEvacuated());
	}

	/** אנימציית נשימה - רצה כל frame */
	public void updateBreathing(float tpf) {
		totalTime += tpf;
		for (Patient p : patientsArea.values()) {
			Spatial patientModel = rootNode.getChild(p.getId());
			if (patientModel == null)
				continue;

			if (!p.isDead()) {
				float breathSpeed = p.getHeartRate() / 60f;
				float scaleY = 1.0f + (FastMath.sin(totalTime * FastMath.PI * breathSpeed) * 0.04f);
				float scaleZ = 1.0f + (FastMath.sin(totalTime * FastMath.PI * breathSpeed) * 0.02f);
				patientModel.setLocalScale(1.0f, scaleY, scaleZ);
			} else {
				patientModel.setLocalScale(1.0f, 1.0f, 1.0f);
			}
		}
	}

	/** הידרדרות מדדים, גדילת כתם דם, וצביעת תג טריאז' - רצה פעם בשנייה */
	public void tick() {
		for (Patient p : patientsArea.values()) {
			p.updateCondition(1);

			if (p.getIsBleeding()) {
				Geometry blood = bloodPools.get(p.getId());
				if (blood != null && blood.getLocalScale().x < 4.0f) {
					blood.scale(1.05f);
				}
			}

			Geometry tag = triageTags.get(p.getId());
			if (tag != null && p.isTriageLocked() && tag.getParent() == null) {
				// הופעה ראשונה - החובש עכשיו סיווג את הפצוע
				rootNode.attachChild(tag);
			}
			if (tag != null && tag.getParent() != null) {
				if (p.isDead()) {
					tag.getMaterial().setColor("Color", ColorRGBA.Black);
				} else if (p.getTriagePriority() == 1) {
					tag.getMaterial().setColor("Color", ColorRGBA.Red);
				} else if (p.getTriagePriority() == 2) {
					tag.getMaterial().setColor("Color", ColorRGBA.Yellow);
				} else {
					tag.getMaterial().setColor("Color", ColorRGBA.Green);
				}
			}
		}
	}

	/** מטפס במעלה עץ ה-Spatial שנפגע ע"י ray-cast עד ל-userdata PatientID */
	public String resolvePatientId(Spatial hitSpatial) {
		while (hitSpatial != null) {
			if (hitSpatial.getUserData("PatientID") != null) {
				return hitSpatial.getUserData("PatientID");
			}
			hitSpatial = hitSpatial.getParent();
		}
		return null;
	}
}
