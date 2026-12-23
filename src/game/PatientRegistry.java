package game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.jme3.anim.AnimComposer;
import com.jme3.asset.AssetManager;
import com.jme3.bounding.BoundingBox;
import com.jme3.collision.CollisionResults;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.BillboardControl;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Quad;
import com.jme3.util.mikktspace.MikktspaceTangentGenerator;

import game.casualty.BloodPool;
import game.casualty.CasualtyAppearance;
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

	/** שמות האנימציות בקובץ המודל. */
	private static final String BREATHE = "Breathe", PAIN = "Pain", DEATH = "Death";

	private static final List<String> INJURY_DESCRIPTIONS = List.of("Gunshot wound to the abdomen", "Gunshot wound to the chest",
			"Shrapnel wound to the leg", "Second-degree burns to the limbs", "Open fracture of the femur",
			"Head injury with suspected concussion", "Traumatic amputation of an upper limb",
			"Blunt trauma to the abdomen", "Stab wound to the chest", "Blast injury from an explosion");

	private static final List<String> NATO_NAMES = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot",
			"Golf", "Hotel", "India", "Juliett", "Kilo", "Lima");

	/** פצוע אחד בזירה: המצב הרפואי וכל מה שמצויר בשבילו. */
	private static final class Casualty {
		final Patient patient;
		final Spatial model;
		final Geometry pickBox;
		/** מוצג רק אחרי שהחובש מסווג את הפצוע ידנית. */
		final Geometry triageTag;
		final BloodPool blood;
		final AnimComposer composer;
		String animation;

		Casualty(Patient patient, Spatial model, Geometry pickBox, Geometry triageTag, BloodPool blood,
				AnimComposer composer, String animation) {
			this.patient = patient;
			this.model = model;
			this.pickBox = pickBox;
			this.triageTag = triageTag;
			this.blood = blood;
			this.composer = composer;
			this.animation = animation;
		}
	}

	/** כל סוגי הפציעה שהמשחק מגריל; חבילת הידע ממפה כל אחד מהם למודולים. */
	public static List<String> injuryTypes() {
		return INJURY_DESCRIPTIONS;
	}

	/** שמות הפצועים (מפתחות קוד יציבים; ה-UI מציג אותם בתעתיק לפי השפה). */
	public static List<String> natoNames() {
		return NATO_NAMES;
	}

	private final AssetManager assetManager;
	private final Node rootNode;
	private final Random random = new Random();

	private final Map<String, Casualty> casualties = new HashMap<>();

	private Spatial patientTemplate;
	private CasualtyAppearance appearance;
	private Material pickMaterial;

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
			String injury = INJURY_DESCRIPTIONS.get(random.nextInt(INJURY_DESCRIPTIONS.size()));

			spawnPatient(NATO_NAMES.get(i % NATO_NAMES.size()), x, z, priority, heartRate, systolic + "/" + diastolic,
					bleeding, injury);
		}
	}

	public void spawnPatient(String id, float x, float z, int priority, int hr, String bp, boolean bleeding,
			String injuryDescription) {
		Spatial patientModel = patientTemplate().deepClone(); // לכל פצוע שלד ואנימציה משלו
		patientModel.setName(id);
		patientModel.setLocalTranslation(x, GROUND_SINK, z);
		// הפציעה נראית על הגוף, ולכל פצוע גוון עור, מבנה גוף ותנוחה משלו
		Vector3f woundOnBody = appearance.apply(patientModel, injuryDescription, bleeding, random);
		rootNode.attachChild(patientModel);
		Geometry pickBox = pickBox(id);
		((Node) patientModel).attachChild(pickBox);

		AnimComposer composer = findComposer(patientModel);
		if (composer != null) {
			composer.setCurrentAction(BREATHE);
			// מיקום הפצע בעולם לפי תנוחת השכיבה (בתנוחת המנוחה הדמות עומדת). מחילים את
			// האנימציה בנקודה שאחרי המעבר הרך מתנוחת המנוחה, ורק אז מחשבים.
			composer.setTime(AnimComposer.DEFAULT_LAYER, 1.0);
			composer.update(0);
		}
		Vector3f wound = appearance.worldOf(patientModel, woundOnBody);
		if (composer != null) {
			// מתחילים בנקודה אקראית במחזור (אחרי המעבר) כדי שהפצועים לא ינשמו בסנכרון
			composer.setTime(AnimComposer.DEFAULT_LAYER, 0.5 + random.nextDouble() * 2.0);
		}

		Patient patient = new Patient(id, hr, bp, bleeding, priority, injuryDescription);
		// שלולית דם מתחת לפצע, שמתפשטת כל עוד הפצוע מדמם
		BloodPool blood = new BloodPool(assetManager, rootNode, id, wound.x, wound.z, bleeding);
		casualties.put(id, new Casualty(patient, patientModel, pickBox, triageTag(patient, x, z), blood, composer,
				composer == null ? null : BREATHE));
	}

	/** תיבת בחירה בלתי נראית סביב הגוף השוכב (ר' pick). */
	private Geometry pickBox(String id) {
		if (pickMaterial == null) {
			pickMaterial = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		}
		Geometry box = new Geometry(id + "_Pick", new Box(0.55f, 0.25f, 1.0f));
		box.setMaterial(pickMaterial);
		box.setCullHint(Spatial.CullHint.Always);
		box.setLocalTranslation(0, 0.2f, -0.05f);
		return box;
	}

	/** ריבוע צבעוני מעל הפצוע, שתמיד פונה למצלמה. */
	private Geometry triageTag(Patient p, float x, float z) {
		Geometry tag = new Geometry(p.getId() + "_Tag", new Quad(0.15f, 0.15f));
		Material mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
		mat.setColor("Color", tagColor(p));
		tag.setMaterial(mat);
		tag.setLocalTranslation(x - 0.25f, 1.5f, z + 0.25f);
		tag.addControl(new BillboardControl());
		return tag;
	}

	private static ColorRGBA tagColor(Patient p) {
		if (p.isDead()) {
			return ColorRGBA.Black;
		}
		return switch (p.getTriagePriority()) {
			case 1 -> ColorRGBA.Red;
			case 2 -> ColorRGBA.Yellow;
			default -> ColorRGBA.Green;
		};
	}

	/**
	 * מודל הפצוע נטען פעם אחת ומשוכפל לכל פצוע. הדמות נבנתה ב-MPFB (גוף, עור, מדים,
	 * אפוד, קסדה ומגפיים) עם שלד Mixamo, והאנימציות הן הקלטות Mixamo שהועברו לשלד:
	 * Breathe (שכיבה ונשימה), Pain (התפתלות מכאבים), Death (מעבר משכיבה לתנוחת
	 * מוות), ועוד Moaning, Breathless, Gesture, Unconscious ו-DeathFall לשימוש עתידי.
	 * החומרים (PBR) מגיעים מהקובץ עצמו.
	 * מקור: Med-Project_Archive/tools/casualty_build (build_casualty.py, retarget.py).
	 */
	private Spatial patientTemplate() {
		if (patientTemplate == null) {
			Spatial model = assetManager.loadModel("casualties/casualty01.glb");
			MikktspaceTangentGenerator.generate(model); // נדרש למפות ה-normal (יוצר גם עותק למצב המנוחה של השלד)
			// גבולות קבועים שמכסים גם עמידה וגם שכיבה: הגבולות המחושבים הם של תנוחת המנוחה
			// (עמידה), ו-jME היה מסתיר חלקים (למשל את הקסדה) כשהם "מחוץ למסך" לפי הגבולות האלה
			model.depthFirstTraversal(sp -> {
				if (sp instanceof Geometry g)
					g.setModelBound(new BoundingBox(new Vector3f(0, 0.9f, 0), 1.4f, 1.1f, 1.4f));
			});
			patientTemplate = model;
			appearance = new CasualtyAppearance(assetManager, model);
		}
		return patientTemplate;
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

	/** הפצוע, או null אם אין כזה. */
	public Patient get(String id) {
		Casualty c = casualties.get(id);
		return c == null ? null : c.patient;
	}

	public Collection<Patient> all() {
		List<Patient> patients = new ArrayList<>(casualties.size());
		for (Casualty c : casualties.values()) {
			patients.add(c.patient);
		}
		return patients;
	}

	/** מסיר פצוע מפונה מהזירה. המצב הרפואי שלו נשאר, לצורך התחקיר. */
	public void evacuate(String id) {
		Casualty c = casualties.get(id);
		if (c != null) {
			c.model.removeFromParent();
			c.triageTag.removeFromParent();
			c.blood.remove();
		}
	}

	/** האם כל הפצועים מפונים או מתים, כך שלא נשאר מה לעשות בזירה. */
	public boolean allResolved() {
		return casualties.values().stream().allMatch(c -> c.patient.isDead() || c.patient.isEvacuated());
	}

	/** בכל פריים: אנימציה לפי מצב הפצוע, והתפשטות הדם. */
	public void updateBreathing(float tpf) {
		for (Casualty c : casualties.values()) {
			if (!inScene(c)) {
				continue;
			}
			if (c.composer != null) {
				animate(c);
			}
			c.blood.update(tpf);
		}
	}

	private static boolean inScene(Casualty c) {
		return c.model.getParent() != null;
	}

	/**
	 * מוות (פעם אחת, ונשאר בתנוחה האחרונה), כאב (מדמם או דופק מעל 120), או נשימה
	 * שהמהירות שלה תלויה בדופק.
	 */
	private static void animate(Casualty c) {
		Patient p = c.patient;
		String wanted = p.isDead() ? DEATH : p.getIsBleeding() || p.getHeartRate() >= 120 ? PAIN : BREATHE;
		if (!wanted.equals(c.animation)) {
			c.composer.setCurrentAction(wanted);
			c.composer.getLayer(AnimComposer.DEFAULT_LAYER).setLooping(!wanted.equals(DEATH));
			c.animation = wanted;
		}
		c.composer.setGlobalSpeed(
				wanted.equals(BREATHE) ? FastMath.clamp(p.getHeartRate() / 75f, 0.6f, 2.0f) : 1f);
	}

	/** פעם בשנייה: הידרדרות המדדים, גדילת כתם הדם וצבע תג הטריאז'. */
	public void tick() {
		for (Casualty c : casualties.values()) {
			Patient p = c.patient;
			p.updateCondition(1);
			if (!inScene(c)) {
				continue;
			}
			c.blood.tick(p.getIsBleeding() && !p.isDead());
			if (p.isTriageLocked()) {
				if (c.triageTag.getParent() == null) {
					rootNode.attachChild(c.triageTag);
				}
				c.triageTag.getMaterial().setColor("Color", tagColor(p));
			}
		}
	}

	/**
	 * הפצוע הקרוב ביותר שהקרן פוגעת בתיבת הבחירה שלו, או null. תיבה ולא הגוף עצמו:
	 * הרשת מונפשת בכרטיס הגרפי, ובשביל המעבד היא עדיין עומדת בתנוחת המנוחה.
	 */
	public String pick(Ray ray) {
		String best = null;
		float bestDistance = Float.MAX_VALUE;
		CollisionResults hits = new CollisionResults();
		for (Casualty c : casualties.values()) {
			if (!inScene(c)) {
				continue;
			}
			hits.clear();
			c.pickBox.collideWith(ray, hits);
			if (hits.size() > 0 && hits.getClosestCollision().getDistance() < bestDistance) {
				bestDistance = hits.getClosestCollision().getDistance();
				best = c.patient.getId();
			}
		}
		return best;
	}
}
