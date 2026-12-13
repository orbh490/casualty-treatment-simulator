package game;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.jme3.anim.AnimComposer;
import com.jme3.asset.AssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.BillboardControl;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Texture;
import com.jme3.util.mikktspace.MikktspaceTangentGenerator;

import model.Patient;

/**
 * אחראית על spawn של פצועים ועל הוויזואלים שלהם בזירה (מודל, תג טריאז', כתם
 * דם), ועל עדכונם - אנימציית נשימה כל frame, והידרדרות/ויזואל כל שנייה.
 */
public class PatientRegistry {
	/**
	 * כמה (מ') הפצוע שוקע בחול. נמדד: בכל האנימציות (נשימה, כאב, מוות) הנקודה הנמוכה
	 * בגוף נמצאת בטווח של 2 ס"מ מגובה 0, אז שקיעה קטנה קבועה מספיקה לכולן. (חישוב
	 * גובה לכל frame דרש עיבוד שלד במעבד, וזה האט את המשחק מאוד.)
	 */
	private static final float GROUND_SINK = -0.05f;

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
	private final Map<String, BloodPool> bloodPools = new HashMap<>();
	private final Map<String, Geometry> triageTags = new HashMap<>();

	private float totalTime = 0;
	private Spatial patientTemplate;
	private CasualtyAppearance appearance;
	private final Map<String, AnimComposer> composers = new HashMap<>();
	private final Map<String, String> currentAnim = new HashMap<>();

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
		Spatial patientModel = patientTemplate().deepClone(); // לכל פצוע שלד ואנימציה משלו
		patientModel.setName(id);
		patientModel.setUserData("PatientID", id);
		patientModel.setLocalTranslation(x, GROUND_SINK, z);
		// הפציעה נראית על הגוף, ולכל פצוע גוון עור, מבנה גוף ותנוחה משלו
		Vector3f wound = appearance.apply(patientModel, injuryDescription, bleeding, random);
		rootNode.attachChild(patientModel);
		AnimComposer composer = findComposer(patientModel);
		if (composer != null) {
			composers.put(id, composer);
			// מתחילים בנקודה אקראית במחזור כדי שהפצועים לא ינשמו בסנכרון
			composer.setCurrentAction("Breathe");
			composer.setTime(AnimComposer.DEFAULT_LAYER, random.nextDouble() * 2.0);
			currentAnim.put(id, "Breathe");
		}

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

		// --- שלולית דם: מתחת לפצע, מתפשטת כל עוד הפצוע מדמם (ר' BloodPool) ---
		bloodPools.put(id, new BloodPool(assetManager, rootNode, id, wound.x, wound.z, bleeding));
	}

	/**
	 * מודל הפצוע נטען פעם אחת ומשוכפל לכל פצוע. זו גרסה מוקטנת (40 אלף פאות) של
	 * המודל המקורי, עם שלד של 17 עצמות שנבנה ב-Blender ושלוש אנימציות: Breathe,
	 * Pain ו-Death. החומר הוא PBR מלא (צבע, מפת עומק, חספוס ומתכתיות), כך
	 * שהדמות מגיבה לתאורה במקום להיראות שטוחה.
	 * מקור: 3D/solider/rigged/soldier_rigged.blend (וגם הסקריפט build.py שבנה אותו).
	 */
	private Spatial patientTemplate() {
		if (patientTemplate == null) {
			Spatial model = assetManager.loadModel("soldier/soldier_rigged.glb");

			Material mat = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
			mat.setTexture("BaseColorMap", gltfTexture("soldier/texture_diffuse.png"));
			mat.setTexture("NormalMap", gltfTexture("soldier/texture_normal.png"));
			mat.setFloat("NormalType", 1.0f); // מפת normal בסגנון OpenGL (כמו ב-Meshy/glTF)
			mat.setTexture("RoughnessMap", gltfTexture("soldier/texture_roughness.png"));
			mat.setFloat("Roughness", 1.0f);
			mat.setTexture("MetallicMap", gltfTexture("soldier/texture_metallic.png"));
			mat.setFloat("Metallic", 1.0f);
			model.setMaterial(mat);

			MikktspaceTangentGenerator.generate(model); // נדרש למפת ה-normal (יוצר גם עותק למצב המנוחה של השלד)
			patientTemplate = model;
			appearance = new CasualtyAppearance(assetManager, model);
		}
		return patientTemplate;
	}

	/** ב-glTF ציר ה-V של הטקסטורה הפוך מ-OBJ, ולכן טוענים בלי היפוך. */
	private Texture gltfTexture(String path) {
		return assetManager.loadTexture(new TextureKey(path, false));
	}

	private static AnimComposer findComposer(Spatial model) {
		AnimComposer[] found = new AnimComposer[1];
		model.depthFirstTraversal(sp -> {
			if (found[0] == null && sp.getControl(AnimComposer.class) != null) {
				found[0] = sp.getControl(AnimComposer.class);
			}
		});
		return found[0];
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
		composers.remove(id);
		Geometry tag = triageTags.remove(id);
		if (tag != null) {
			rootNode.detachChild(tag);
		}
		BloodPool blood = bloodPools.remove(id);
		if (blood != null) {
			blood.remove();
		}
	}

	/** האם כל הפצועים "טופלו" - מפונים או מתים - כך שלא נשאר עוד מה לעשות בזירה. */
	public boolean allResolved() {
		return patientsArea.values().stream().allMatch(p -> p.isDead() || p.isEvacuated());
	}

	/**
	 * בוחר כל frame את האנימציה שמתאימה למצב הפצוע: מוות (פעם אחת, ונשאר בתנוחה
	 * האחרונה), כאב (מדמם או דופק מעל 120), או נשימה. מהירות הנשימה תלויה בדופק.
	 */
	public void updateBreathing(float tpf) {
		totalTime += tpf;
		for (Patient p : patientsArea.values()) {
			AnimComposer composer = composers.get(p.getId());
			if (composer == null)
				continue;

			String wanted;
			if (p.isDead())
				wanted = "Death";
			else if (p.getIsBleeding() || p.getHeartRate() >= 120)
				wanted = "Pain";
			else
				wanted = "Breathe";

			if (!wanted.equals(currentAnim.get(p.getId()))) {
				composer.setCurrentAction(wanted);
				composer.getLayer(AnimComposer.DEFAULT_LAYER).setLooping(!wanted.equals("Death"));
				currentAnim.put(p.getId(), wanted);
			}
			if (wanted.equals("Breathe")) {
				composer.setGlobalSpeed(FastMath.clamp(p.getHeartRate() / 75f, 0.6f, 2.0f));
			} else {
				composer.setGlobalSpeed(1f);
			}
		}
		for (BloodPool pool : bloodPools.values()) {
			pool.update(tpf);
		}
	}

	/** הידרדרות מדדים, גדילת כתם דם, וצביעת תג טריאז' - רצה פעם בשנייה */
	public void tick() {
		for (Patient p : patientsArea.values()) {
			p.updateCondition(1);

			BloodPool pool = bloodPools.get(p.getId());
			if (pool != null) {
				pool.tick(p.getIsBleeding() && !p.isDead());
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
