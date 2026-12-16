package game;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.jme3.anim.Armature;
import com.jme3.anim.Joint;
import com.jme3.anim.SkinningControl;
import com.jme3.asset.AssetManager;
import com.jme3.material.MatParamTexture;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Matrix4f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.scene.mesh.IndexBuffer;
import com.jme3.scene.shape.Cylinder;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;

/**
 * המראה של כל פצוע: הפציעה נראית על הגוף לפי סוג הפציעה, ויש גיוון בין הפצועים
 * (גוון עור, מבנה גוף, גוון מדים וכיוון שכיבה) כדי שלא ייראו כמו אותה דמות משוכפלת.
 *
 * הדמות (MPFB, ר' Med-Project_Archive/tools/casualty_build) בנויה משכבות: גוף,
 * מדים, אפוד, קסדה ומגפיים, ולכל אחת טקסטורה משלה. הפציעות "נצבעות" לתוך עותק
 * של הטקסטורה לפי מיקום תלת-ממדי על הגוף ולא לפי מיקום בתמונה, כך שהדם ממשיך
 * ברצף גם מעבר לתפרים ומשכבה לשכבה. צובעים רק שכבה שהפצע מגיע אליה, וכל שילוב
 * של פציעה, צד ודימום נצבע פעם אחת ונשמר במטמון.
 *
 * מערכת הצירים של הדמות (תנוחת המנוחה, עומדת): Y למעלה, החזית לכיוון Z חיובי,
 * וצד שמאל של החייל ב-X חיובי. הפצוע שוכב על הגב (האנימציות מניחות אותו), ולכן
 * "למטה" מבחינת זליגת הדם הוא Z שלילי - לכיוון הגב.
 */
public class CasualtyAppearance {

	/** מה רואים על הגוף, לכל אחד מתיאורי הפציעה של PatientRegistry. */
	enum Wound {
		GSW_ABDOMEN, GSW_CHEST, SHRAPNEL_LEG, BURNS, OPEN_FEMUR, HEAD, AMPUTATION, BLUNT_ABDOMEN, STAB_CHEST, BLAST, NONE
	}

	static Wound woundFor(String description) {
		String d = description == null ? "" : description.toLowerCase();
		if (d.contains("amputation"))
			return Wound.AMPUTATION;
		if (d.contains("burn"))
			return Wound.BURNS;
		if (d.contains("blast") || d.contains("explosion"))
			return Wound.BLAST;
		if (d.contains("femur") || d.contains("fracture"))
			return Wound.OPEN_FEMUR;
		if (d.contains("head"))
			return Wound.HEAD;
		if (d.contains("shrapnel"))
			return Wound.SHRAPNEL_LEG;
		if (d.contains("stab"))
			return Wound.STAB_CHEST;
		if (d.contains("blunt"))
			return Wound.BLUNT_ABDOMEN;
		if (d.contains("chest"))
			return Wound.GSW_CHEST;
		if (d.contains("abdomen"))
			return Wound.GSW_ABDOMEN;
		return Wound.NONE;
	}

	/** מכפילי צבע לגוון העור (מבהיר לכהה), על טקסטורת העור של הדמות. */
	private static final float[][] SKIN_TONES = { { 1f, 1f, 1f }, { 0.93f, 0.84f, 0.76f }, { 0.78f, 0.63f, 0.52f },
			{ 0.58f, 0.44f, 0.36f } };

	private static final String J = "mixamorig:";

	private enum Kind {
		BLOOD, SHRAPNEL, STUMP, BURN, SOOT, DIRT
	}

	/** כתם אחד על הגוף: מרכז במרחב המודל, רדיוס (מ') ועוצמה. */
	private record Spot(Kind kind, Vector3f c, float r, float strength) {
	}

	private final AssetManager assetManager;
	private final Map<String, Layer> layers = new LinkedHashMap<>(); // לפי שם הגאומטריה
	private final String[] jointNames;
	private final Map<String, Vector3f> jointPos = new HashMap<>(); // מיקום כל מפרק בתנוחת המנוחה
	private final Map<String, Texture2D> textures = new HashMap<>();
	private final Map<Integer, Map<String, AmputationCut>> cuts = new HashMap<>();

	CasualtyAppearance(AssetManager assetManager, Spatial template) {
		this.assetManager = assetManager;
		Armature arm = skinning(template).getArmature();
		jointNames = new String[arm.getJointCount()];
		for (int i = 0; i < jointNames.length; i++) {
			Joint j = arm.getJoint(i);
			jointNames[i] = j.getName();
			jointPos.put(j.getName(), j.getInverseModelBindMatrix().invert().toTranslationVector());
		}
		template.depthFirstTraversal(s -> {
			if (s instanceof Geometry g) {
				Layer l = Layer.of(g);
				if (l != null)
					layers.put(g.getName(), l);
			}
		});
	}

	/**
	 * מלביש על פצוע (עותק של התבנית) את הפציעה ואת המראה האישי שלו. מחזיר את מרכז
	 * הפצע במרחב המודל (תנוחת המנוחה) - {@link #worldOf} ממיר אותו למיקום בעולם.
	 */
	Vector3f apply(Spatial model, String injuryDescription, boolean bleeding, Random rnd) {
		Wound wound = woundFor(injuryDescription);
		int side = rnd.nextBoolean() ? 1 : -1; // באיזה צד של הגוף הפציעה
		float[] tone = SKIN_TONES[rnd.nextInt(SKIN_TONES.length)];

		// --- מבנה גוף וכיוון שכיבה ---
		float s = 0.95f + rnd.nextFloat() * 0.1f;
		model.setLocalScale(s * (0.96f + rnd.nextFloat() * 0.08f), s, s);
		model.rotate(0, (rnd.nextFloat() - 0.5f) * 1.1f, 0);

		List<Spot> spots = spotsFor(wound, side, bleeding, rnd);
		float uniform = 0.86f + rnd.nextFloat() * 0.2f; // בלאי ואבק על המדים

		model.depthFirstTraversal(sp -> {
			if (!(sp instanceof Geometry g))
				return;
			Layer l = layers.get(g.getName());
			if (l == null)
				return;
			Texture2D tex = paintedTexture(l, wound, side, bleeding, spots);
			ColorRGBA tint = l.skin ? new ColorRGBA(tone[0], tone[1], tone[2], 1f)
					: l.uniform ? new ColorRGBA(uniform, uniform * (0.98f + rnd.nextFloat() * 0.04f), uniform * 0.96f, 1f)
					: null;
			if (tex == null && tint == null)
				return;
			Material mat = g.getMaterial().clone();
			if (tex != null)
				mat.setTexture("BaseColorMap", tex);
			if (tint != null)
				mat.setColor("BaseColor", tint);
			g.setMaterial(mat);
		});

		SkinningControl sc = skinning(model);
		if (wound == Wound.AMPUTATION && sc != null)
			amputate(model, sc, side);
		if (wound == Wound.OPEN_FEMUR && sc != null)
			attachBoneFragment(sc, spots.get(0).c(), side);

		return spots.isEmpty() ? front(along("Hips", "Spine", 0.6f), 0) : spots.get(0).c().clone();
	}

	/**
	 * מיקום בעולם של נקודה על הגוף (במרחב המנוחה), לפי התנוחה הנוכחית של השלד:
	 * הנקודה נצמדת למפרק השולט בקודקוד הקרוב אליה.
	 */
	Vector3f worldOf(Spatial model, Vector3f bindPoint) {
		SkinningControl sc = skinning(model);
		if (sc == null)
			return model.localToWorld(bindPoint, null);
		Layer best = null;
		int bestV = -1;
		float bestD = Float.MAX_VALUE;
		for (Layer l : layers.values()) {
			for (int v = 0; v < l.bone.length; v++) {
				float dx = l.pos[v * 3] - bindPoint.x, dy = l.pos[v * 3 + 1] - bindPoint.y,
						dz = l.pos[v * 3 + 2] - bindPoint.z;
				float d = dx * dx + dy * dy + dz * dz;
				if (d < bestD) {
					bestD = d;
					best = l;
					bestV = v;
				}
			}
		}
		Armature arm = sc.getArmature();
		arm.update();
		Joint joint = best == null ? arm.getJoint(J + "Hips") : arm.getJoint(best.bone[bestV]);
		Vector3f local = joint.getInverseModelBindMatrix().mult(bindPoint);
		Vector3f posed = joint.getModelTransform().toTransformMatrix().mult(local);
		model.updateGeometricState();
		return model.localToWorld(posed, null);
	}

	// ---------------------------------------------------------------- כתמים

	private List<Spot> spotsFor(Wound wound, int side, boolean bleeding, Random rnd) {
		List<Spot> list = new ArrayList<>();
		float soak = bleeding ? 1f : 0.6f; // פצע שמדמם עכשיו - הדם ספג יותר
		float sx = side;
		String me = side > 0 ? "Left" : "Right", other = side > 0 ? "Right" : "Left";
		switch (wound) {
			case GSW_ABDOMEN -> list.add(blood(front(along("Hips", "Spine", 0.75f), 0.06f * sx), 0.1f * soak));
			case GSW_CHEST -> list.add(blood(front(along("Spine1", "Spine2", 0.8f), 0.08f * sx), 0.1f * soak));
			case STAB_CHEST -> list.add(new Spot(Kind.BLOOD, front(along("Spine1", "Spine2", 0.4f), 0.05f * sx),
					0.075f * soak, 0.85f));
			case HEAD -> {
				Vector3f head = jointPos(J + "Head");
				list.add(blood(face(head.add(0.045f * sx, 0.09f, 0)), 0.075f * soak));
				list.add(blood(face(head.add(0.07f * sx, 0.12f, 0)), 0.055f));
			}
			case OPEN_FEMUR -> list.add(blood(front(along(me + "UpLeg", me + "Leg", 0.45f), 0), 0.12f * soak));
			case SHRAPNEL_LEG -> {
				list.add(new Spot(Kind.SHRAPNEL, front(along(me + "Leg", me + "Foot", 0.25f), 0), 0.055f * soak, 1f));
				for (int i = 0; i < 4; i++)
					list.add(new Spot(Kind.SHRAPNEL, front(legPoint(me, rnd), (rnd.nextFloat() - 0.5f) * 0.05f),
							0.025f + rnd.nextFloat() * 0.025f, 1f));
			}
			case BURNS -> {
				list.add(new Spot(Kind.BURN, front(along(me + "ForeArm", me + "Hand", 0.4f), 0), 0.13f, 1f));
				list.add(new Spot(Kind.BURN, front(along(other + "Arm", other + "ForeArm", 0.7f), 0), 0.08f, 0.8f));
				list.add(new Spot(Kind.BURN, front(along(me + "Leg", me + "Foot", 0.35f), 0), 0.12f, 1f));
				list.add(new Spot(Kind.BURN, front(along(me + "UpLeg", me + "Leg", 0.6f), 0), 0.08f, 0.7f));
			}
			case BLAST -> {
				list.add(new Spot(Kind.SHRAPNEL, front(along(me + "UpLeg", me + "Leg", 0.5f), 0), 0.065f * soak, 1f));
				list.add(new Spot(Kind.SOOT, front(along("Spine", "Spine1", 0.5f), 0.12f * sx), 0.72f, 1f));
				String[][] segs = { { me + "UpLeg", me + "Leg" }, { me + "Leg", me + "Foot" }, { "Hips", "Spine1" },
						{ "Spine1", "Neck" }, { me + "Arm", me + "ForeArm" }, { me + "ForeArm", me + "Hand" },
						{ other + "UpLeg", other + "Leg" } };
				for (int i = 0; i < 9; i++) {
					String[] seg = segs[rnd.nextInt(segs.length)];
					float off = seg[0].startsWith("Hips") || seg[0].startsWith("Spine") ? (rnd.nextFloat() * 0.3f - 0.05f) * sx : 0;
					list.add(new Spot(Kind.SHRAPNEL, front(along(seg[0], seg[1], rnd.nextFloat()), off),
							0.016f + rnd.nextFloat() * 0.028f, 1f));
				}
			}
			case AMPUTATION -> list.add(new Spot(Kind.STUMP, mainCut(side).center, 0.13f * soak, 1f));
			case BLUNT_ABDOMEN -> list.add(new Spot(Kind.DIRT, front(along("Hips", "Spine", 0.6f), 0.03f * sx), 0.13f, 0.8f));
			case NONE -> {
			}
		}
		return list;
	}

	private Spot blood(Vector3f c, float r) {
		return new Spot(Kind.BLOOD, c, r, 1f);
	}

	private Vector3f jointPos(String name) {
		Vector3f p = jointPos.get(name);
		return p == null ? new Vector3f(0, 1f, 0) : p;
	}

	/** נקודה על הקו בין שני מפרקים (t=0 הראשון, t=1 השני). */
	private Vector3f along(String a, String b, float t) {
		return jointPos(J + a).clone().interpolateLocal(jointPos(J + b), t);
	}

	private Vector3f legPoint(String me, Random rnd) {
		return rnd.nextBoolean() ? along(me + "UpLeg", me + "Leg", 0.3f + rnd.nextFloat() * 0.7f)
				: along(me + "Leg", me + "Foot", rnd.nextFloat() * 0.6f);
	}

	/** הנקודה הקדמית ביותר על פני הלבוש (בלי הקסדה) מול (x, y) - הצד שפונה למעלה אצל פצוע ששוכב על הגב. */
	private Vector3f front(Vector3f p, float dx) {
		return surface(p.x + dx, p.y, false);
	}

	/** כמו front, אבל על העור בלבד (פנים) - כדי שפצע ראש לא ינחת על שוליים של הקסדה. */
	private Vector3f face(Vector3f p) {
		return surface(p.x, p.y, true);
	}

	private Vector3f surface(float x, float y, boolean skinOnly) {
		for (float reach = 0.02f; reach < 0.3f; reach *= 1.6f) {
			Layer bl = null;
			int best = -1;
			for (Layer l : layers.values()) {
				if (skinOnly ? !l.skin : l.helmet)
					continue;
				for (int v = 0; v < l.pos.length / 3; v++) {
					if (Math.abs(l.pos[v * 3] - x) < reach && Math.abs(l.pos[v * 3 + 1] - y) < reach
							&& (best < 0 || l.pos[v * 3 + 2] > bl.pos[best * 3 + 2])) {
						best = v;
						bl = l;
					}
				}
			}
			if (best >= 0)
				return new Vector3f(bl.pos[best * 3], bl.pos[best * 3 + 1], bl.pos[best * 3 + 2]);
		}
		return new Vector3f(x, y, 0.12f);
	}

	// ---------------------------------------------------------------- צביעת הטקסטורה

	/** טקסטורה צבועה לשכבה, או null אם אף כתם לא מגיע אליה (אז נשארת הטקסטורה המקורית). */
	private Texture2D paintedTexture(Layer l, Wound wound, int side, boolean bleeding, List<Spot> spots) {
		if (l.bpp == 0 || spots.isEmpty() || !l.touchedBy(spots))
			return null;
		// כתמי הרסיסים בפיצוץ/ברגל אקראיים - לכן הם לא נכנסים למטמון לפי סוג בלבד
		boolean random = wound == Wound.SHRAPNEL_LEG || wound == Wound.BLAST;
		String key = l.name + "/" + wound + "/" + side + "/" + bleeding;
		if (!random && textures.containsKey(key))
			return textures.get(key);

		ByteBuffer src = l.image.getData(0);
		ByteBuffer dst = BufferUtils.createByteBuffer(src.capacity());
		src.rewind();
		dst.put(src).rewind();
		src.rewind();
		l.paintSpots(dst, spots);

		Image img = new Image(l.image.getFormat(), l.texW, l.texH, dst, ColorSpace.sRGB);
		Texture2D tex = new Texture2D(img);
		tex.setWrap(l.texture.getWrap(Texture.WrapAxis.S));
		tex.setMinFilter(l.texture.getMinFilter());
		tex.setMagFilter(l.texture.getMagFilter());
		tex.setAnisotropicFilter(l.texture.getAnisotropicFilter());
		if (!random)
			textures.put(key, tex);
		return tex;
	}

	/** הצבע של נקודה אחת על הגוף ליד כתם. c נכנס עם צבע הבסיס ויוצא צבוע. */
	private static void shade(Spot s, float x, float y, float z, float[] c) {
		float dx = x - s.c().x, dy = y - s.c().y, dz = z - s.c().z;
		float plain = FastMath.sqrt(dx * dx + dy * dy + dz * dz);
		float r = s.r();
		// גודל הפרטים ברעש יחסי לגודל הכתם, כדי שגם פצע רסיס קטן יהיה לא-עגול
		float k = Math.max(22f, 0.75f / r);
		float n = s.kind() == Kind.SOOT ? 0.5f : fbm(x * k, y * k, z * k);
		switch (s.kind()) {
			case BLOOD, SHRAPNEL, STUMP -> {
				// הפצוע שוכב על הגב: הדם זורם לכיוון הגב (Z שלילי) - נקודות שם נחשבות "קרובות" יותר
				float ddz = dz < 0 ? dz * 0.5f : dz;
				float d = FastMath.sqrt(dx * dx + dy * dy + ddz * ddz) + (n - 0.5f) * r * 0.7f;
				float a = smooth(r, r * 0.5f, d) * s.strength();
				// בד ספוג דם: כהה ואדום, לא "צבע אדום" מבריק
				mix(c, 0.2f + c[0] * 0.22f, 0.012f + c[1] * 0.03f, 0.012f + c[2] * 0.03f, a);
				float core = s.kind() == Kind.STUMP ? 0 : s.kind() == Kind.SHRAPNEL ? r * 0.16f : r * 0.11f;
				if (core > 0) {
					float hole = smooth(core * 1.8f, core * 0.9f, plain + (n - 0.5f) * core * 0.6f);
					mix(c, 0.3f, 0.03f, 0.025f, hole); // שוליים קרועים
					mix(c, 0.07f, 0.005f, 0.005f, smooth(core, core * 0.4f, plain)); // חור הכניסה
				}
			}
			case BURN -> {
				float d = plain + (n - 0.5f) * r * 1.1f;
				float a = smooth(r, r * 0.45f, d) * s.strength();
				float blister = smooth(0.62f, 0.75f, fbm(x * 70f, y * 70f, z * 70f));
				if (isSkin(c[0], c[1], c[2])) {
					// עור כוויה: אדום-חום, עם שלפוחיות בהירות
					mix(c, 0.62f, 0.24f, 0.17f, a);
					mix(c, 0.8f, 0.62f, 0.5f, a * blister * 0.7f);
				} else {
					// בד: טבעת חרוכה כהה, ובמרכז הבד נשרף ונחשף עור כווייה
					mix(c, c[0] * 0.45f + 0.04f, c[1] * 0.4f + 0.03f, c[2] * 0.36f + 0.02f, smooth(r * 1.15f, r * 0.75f, d));
					mix(c, 0.06f, 0.045f, 0.04f, a);
					float exposed = smooth(r * 0.55f, r * 0.3f, d) * s.strength();
					mix(c, 0.5f, 0.17f, 0.12f, exposed);
					mix(c, 0.72f, 0.52f, 0.42f, exposed * blister * 0.6f);
				}
			}
			case SOOT -> {
				float a = smooth(r, r * 0.2f, plain) * smooth(0.3f, 0.6f, fbm(x * 7f, y * 7f, z * 7f));
				float dim = 1f - 0.7f * a;
				c[0] *= dim;
				c[1] *= dim;
				c[2] *= dim;
			}
			case DIRT -> {
				float a = smooth(r, r * 0.3f, plain + (n - 0.5f) * r) * 0.55f * s.strength();
				mix(c, 0.45f, 0.4f, 0.32f, a);
			}
		}
	}

	/** עד כמה רחוק מהמרכז (ביחס לרדיוס) כתם מהסוג הזה יכול להגיע, כולל רעש וזליגה. */
	private static float reach(Kind kind) {
		return switch (kind) {
			case BLOOD, SHRAPNEL, STUMP -> 2.2f;
			case BURN -> 1.75f;
			case DIRT -> 1.55f;
			case SOOT -> 1f;
		};
	}

	/** עור (ורוד-אדמדם): אדום ברור מעל ירוק, וירוק וכחול קרובים. מבדיל מחום של מגפיים ומירוק המדים. */
	private static boolean isSkin(float r, float g, float b) {
		return r > 0.3f && r - g > 0.09f && Math.abs(g - b) < 0.09f;
	}

	private interface TexelVisitor {
		void visit(int pixel, float x, float y, float z);
	}

	/** שכבה אחת של הדמות (גוף, מדים, אפוד...) עם הטקסטורה ונתוני הרשת שלה בתנוחת המנוחה. */
	private static final class Layer {
		final String name;
		final boolean skin, uniform, helmet;
		final Texture texture;
		final Image image;
		final int texW, texH, bpp, rOff, gOff, bOff;
		final float[] pos, uv;
		final int[] tris;
		final int[] bone; // המפרק השולט בכל קודקוד

		static Layer of(Geometry g) {
			String n = g.getName().toLowerCase();
			if (n.contains("eye") || n.contains("low-poly") || n.contains("lash") || n.contains("brow"))
				return null;
			Mesh m = g.getMesh();
			MatParamTexture tp = g.getMaterial().getTextureParam("BaseColorMap");
			if (tp == null || m.getBuffer(Type.TexCoord) == null || m.getBuffer(Type.BoneIndex) == null)
				return null;
			return new Layer(g, tp.getTextureValue());
		}

		private Layer(Geometry g, Texture texture) {
			name = g.getName();
			String n = name.toLowerCase();
			skin = n.startsWith("base");
			uniform = n.contains("suit") || n.contains("shirt") || n.contains("pants");
			helmet = n.contains("helmet");
			this.texture = texture;
			image = texture.getImage();
			int w = image.getWidth(), h = image.getHeight(), b = 0, ro = 0, go = 1, bo = 2;
			switch (image.getFormat()) {
				case RGB8 -> b = 3;
				case RGBA8 -> b = 4;
				case BGR8 -> { b = 3; ro = 2; bo = 0; }
				case ABGR8 -> { b = 4; ro = 3; go = 2; bo = 1; }
				default -> b = 0; // פורמט לא מוכר - בלי צביעת פציעות
			}
			texW = w; texH = h; bpp = image.getData(0) == null ? 0 : b; rOff = ro; gOff = go; bOff = bo;

			Mesh mesh = g.getMesh();
			FloatBuffer p = (FloatBuffer) (mesh.getBuffer(Type.BindPosePosition) != null
					? mesh.getBuffer(Type.BindPosePosition) : mesh.getBuffer(Type.Position)).getData();
			pos = new float[p.limit()];
			p.rewind();
			p.get(pos);
			FloatBuffer t = (FloatBuffer) mesh.getBuffer(Type.TexCoord).getData();
			uv = new float[t.limit()];
			t.rewind();
			t.get(uv);
			IndexBuffer ib = mesh.getIndexBuffer();
			tris = new int[ib.size()];
			for (int i = 0; i < tris.length; i++)
				tris[i] = ib.get(i);

			int vn = pos.length / 3;
			bone = new int[vn];
			Buffer bi = mesh.getBuffer(Type.BoneIndex).getData();
			FloatBuffer bw = (FloatBuffer) mesh.getBuffer(Type.BoneWeight).getData();
			for (int v = 0; v < vn; v++) {
				int best = 0;
				float bestW = -1;
				for (int k = 0; k < 4; k++) {
					float wgt = bw.get(v * 4 + k);
					int idx = bi instanceof ByteBuffer bb ? bb.get(v * 4 + k) & 0xff
							: bi instanceof ShortBuffer sb ? sb.get(v * 4 + k) & 0xffff : 0;
					if (wgt > bestW) {
						bestW = wgt;
						best = idx;
					}
				}
				bone[v] = best;
			}
		}

		boolean touchedBy(List<Spot> spots) {
			for (Spot s : spots)
				for (int t = 0; t < tris.length; t += 3)
					if (triangleNear(t, s.c(), s.r() * reach(s.kind())))
						return true;
			return false;
		}

		void paintSpots(ByteBuffer img, List<Spot> spots) {
			BitSet done = new BitSet(texW * texH);
			float[] c = new float[3];
			for (int t = 0; t < tris.length; t += 3) {
				List<Spot> near = null;
				for (Spot s : spots)
					if (triangleNear(t, s.c(), s.r() * reach(s.kind()))) {
						if (near == null)
							near = new ArrayList<>(2);
						near.add(s);
					}
				if (near == null)
					continue;
				List<Spot> hits = near;
				rasterize(t, (px, x, y, z) -> {
					if (done.get(px))
						return;
					done.set(px);
					read(img, px, c);
					for (Spot s : hits)
						shade(s, x, y, z, c);
					write(img, px, c);
				});
			}
		}

		private boolean triangleNear(int t, Vector3f c, float reach) {
			for (int k = 0; k < 3; k++) {
				int v = tris[t + k] * 3;
				float dx = pos[v] - c.x, dy = pos[v + 1] - c.y, dz = pos[v + 2] - c.z;
				if (dx * dx + dy * dy + dz * dz < reach * reach)
					return true;
			}
			return false;
		}

		/**
		 * עובר על כל הטקסלים של משולש במפת ה-UV (עם שוליים של 1.5 פיקסל, כדי שלא
		 * יישארו קווים בתפרים) ומחשב לכל אחד את מיקומו התלת-ממדי על הגוף.
		 */
		private void rasterize(int t, TexelVisitor visitor) {
			int i0 = tris[t], i1 = tris[t + 1], i2 = tris[t + 2];
			float u0 = uv[i0 * 2] * texW, v0 = uv[i0 * 2 + 1] * texH;
			float u1 = uv[i1 * 2] * texW, v1 = uv[i1 * 2 + 1] * texH;
			float u2 = uv[i2 * 2] * texW, v2 = uv[i2 * 2 + 1] * texH;
			float area = (u1 - u0) * (v2 - v0) - (u2 - u0) * (v1 - v0);
			if (Math.abs(area) < 1e-6f)
				return;
			float e0 = 1.5f * len(u2 - u1, v2 - v1) / Math.abs(area);
			float e1 = 1.5f * len(u0 - u2, v0 - v2) / Math.abs(area);
			float e2 = 1.5f * len(u1 - u0, v1 - v0) / Math.abs(area);
			int minX = Math.max(0, (int) Math.floor(Math.min(u0, Math.min(u1, u2)) - 2));
			int maxX = Math.min(texW - 1, (int) Math.ceil(Math.max(u0, Math.max(u1, u2)) + 2));
			int minY = Math.max(0, (int) Math.floor(Math.min(v0, Math.min(v1, v2)) - 2));
			int maxY = Math.min(texH - 1, (int) Math.ceil(Math.max(v0, Math.max(v1, v2)) + 2));
			for (int py = minY; py <= maxY; py++) {
				for (int px = minX; px <= maxX; px++) {
					float x = px + 0.5f, y = py + 0.5f;
					float w0 = ((u1 - x) * (v2 - y) - (u2 - x) * (v1 - y)) / area;
					float w1 = ((u2 - x) * (v0 - y) - (u0 - x) * (v2 - y)) / area;
					float w2 = 1f - w0 - w1;
					if (w0 < -e0 || w1 < -e1 || w2 < -e2)
						continue;
					visitor.visit(py * texW + px,
							w0 * pos[i0 * 3] + w1 * pos[i1 * 3] + w2 * pos[i2 * 3],
							w0 * pos[i0 * 3 + 1] + w1 * pos[i1 * 3 + 1] + w2 * pos[i2 * 3 + 1],
							w0 * pos[i0 * 3 + 2] + w1 * pos[i1 * 3 + 2] + w2 * pos[i2 * 3 + 2]);
				}
			}
		}

		private void read(ByteBuffer img, int px, float[] c) {
			int o = px * bpp;
			c[0] = (img.get(o + rOff) & 0xff) / 255f;
			c[1] = (img.get(o + gOff) & 0xff) / 255f;
			c[2] = (img.get(o + bOff) & 0xff) / 255f;
		}

		private void write(ByteBuffer img, int px, float[] c) {
			int o = px * bpp;
			img.put(o + rOff, (byte) Math.round(FastMath.clamp(c[0], 0, 1) * 255));
			img.put(o + gOff, (byte) Math.round(FastMath.clamp(c[1], 0, 1) * 255));
			img.put(o + bOff, (byte) Math.round(FastMath.clamp(c[2], 0, 1) * 255));
		}
	}

	// ---------------------------------------------------------------- קטיעה

	/** מה נחתך משכבה אחת בקטיעה של אמה ויד: אילו משולשים נשארים, ושפת החתך. */
	private static final class AmputationCut {
		int[] keptTris;
		float[] capRim; // זוגות קודקודים על שפת החתך (במרחב המודל)
		Vector3f center;
		Vector3f dir; // כיוון הזרוע בנקודת החתך (החוצה מהגדם)
	}

	private static boolean amputated(String joint, String me) {
		return joint.startsWith(J + me + "ForeArm") || joint.startsWith(J + me + "Hand");
	}

	/** החתך בכל השכבות (גוף ושרוול) לצד אחד. */
	private Map<String, AmputationCut> cuts(int side) {
		return cuts.computeIfAbsent(side, sd -> {
			Map<String, AmputationCut> m = new HashMap<>();
			for (Layer l : layers.values()) {
				AmputationCut c = cut(l, sd);
				if (c != null)
					m.put(l.name, c);
			}
			return m;
		});
	}

	/** החתך שממנו בונים את הגדם: השכבה החיצונית (השרוול) אם יש לה שפה, אחרת הגוף. */
	private AmputationCut mainCut(int side) {
		AmputationCut best = null;
		for (Map.Entry<String, AmputationCut> e : cuts(side).entrySet()) {
			Layer l = layers.get(e.getKey());
			if (e.getValue().capRim.length == 0)
				continue;
			if (best == null || l.uniform)
				best = e.getValue();
		}
		if (best == null) {
			best = new AmputationCut();
			best.keptTris = new int[0];
			best.capRim = new float[0];
			String me = side > 0 ? "Left" : "Right";
			best.center = jointPos(J + me + "ForeArm");
			best.dir = best.center.subtract(jointPos(J + me + "Arm")).normalizeLocal();
		}
		return best;
	}

	private AmputationCut cut(Layer l, int side) {
		String me = side > 0 ? "Left" : "Right";
		float[] pos = l.pos;
		int[] tris = l.tris;
		// מאחדים קודקודים באותו מיקום (תפרי UV) כדי לזהות את שפת החתך נכון
		Map<Long, Integer> weld = new HashMap<>();
		int n = pos.length / 3;
		int[] id = new int[n];
		for (int v = 0; v < n; v++) {
			long key = (Math.round(pos[v * 3] * 2000) & 0x1fffffL) << 42 | (Math.round(pos[v * 3 + 1] * 2000) & 0x1fffffL) << 21
					| (Math.round(pos[v * 3 + 2] * 2000) & 0x1fffffL);
			final int vv = v;
			id[v] = weld.computeIfAbsent(key, k -> vv);
		}
		List<Integer> kept = new ArrayList<>();
		Map<Long, Integer> keptEdges = new HashMap<>();
		Set<Long> removedEdges = new HashSet<>();
		boolean any = false;
		for (int t = 0; t < tris.length; t += 3) {
			int cutVerts = 0;
			for (int k = 0; k < 3; k++)
				if (amputated(jointNames[l.bone[tris[t + k]]], me))
					cutVerts++;
			boolean remove = cutVerts >= 2;
			any |= remove;
			for (int k = 0; k < 3; k++) {
				int a = id[tris[t + k]], b = id[tris[t + (k + 1) % 3]];
				long e = Math.min(a, b) * 1000000L + Math.max(a, b);
				if (remove)
					removedEdges.add(e);
				else
					keptEdges.merge(e, 1, Integer::sum);
			}
			if (!remove)
				for (int k = 0; k < 3; k++)
					kept.add(tris[t + k]);
		}
		if (!any)
			return null;
		AmputationCut c = new AmputationCut();
		c.keptTris = kept.stream().mapToInt(Integer::intValue).toArray();
		List<Float> rim = new ArrayList<>();
		Vector3f sum = new Vector3f();
		int cnt = 0;
		for (Map.Entry<Long, Integer> e : keptEdges.entrySet()) {
			if (e.getValue() != 1 || !removedEdges.contains(e.getKey()))
				continue;
			int a = (int) (e.getKey() / 1000000L), b = (int) (e.getKey() % 1000000L);
			for (int v : new int[] { a, b }) {
				rim.add(pos[v * 3]);
				rim.add(pos[v * 3 + 1]);
				rim.add(pos[v * 3 + 2]);
				sum.addLocal(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2]);
				cnt++;
			}
		}
		c.capRim = new float[rim.size()];
		for (int i = 0; i < c.capRim.length; i++)
			c.capRim[i] = rim.get(i);
		c.center = cnt == 0 ? jointPos(J + me + "ForeArm").clone() : sum.divideLocal(cnt);
		c.dir = c.center.subtract(jointPos(J + me + "Arm")).normalizeLocal();
		return c;
	}

	/** מסיר את האמה והיד (גוף ושרוול) מהרשת של הפצוע הזה בלבד, ומוסיף גדם (בשר ועצם) בקצה. */
	private void amputate(Spatial model, SkinningControl sc, int side) {
		Map<String, AmputationCut> all = cuts(side);
		model.depthFirstTraversal(sp -> {
			if (!(sp instanceof Geometry g) || !all.containsKey(g.getName()))
				return;
			int[] kept = all.get(g.getName()).keptTris;
			Mesh m = g.getMesh().deepClone(); // שאר הפצועים ממשיכים להשתמש ברשת המקורית
			if (m.getVertexCount() < 65536) {
				short[] idx = new short[kept.length];
				for (int i = 0; i < idx.length; i++)
					idx[i] = (short) kept[i];
				m.setBuffer(Type.Index, 3, BufferUtils.createShortBuffer(idx));
			} else {
				m.setBuffer(Type.Index, 3, BufferUtils.createIntBuffer(kept));
			}
			m.updateCounts();
			m.setBound(g.getMesh().getBound().clone()); // הגבולות הקבועים של התבנית (ר' PatientRegistry)
			g.setMesh(m);
		});

		AmputationCut c = mainCut(side);
		String jointName = J + (side > 0 ? "LeftArm" : "RightArm");
		Joint joint = sc.getArmature().getJoint(jointName);
		Matrix4f toJoint = joint.getInverseModelBindMatrix();
		Node attach = sc.getAttachmentsNode(jointName);

		// בשר: מניפה של משולשים מהמרכז אל שפת החתך, מעט בולטת החוצה
		int edges = c.capRim.length / 6;
		if (edges > 0) {
			Vector3f tip = c.center.add(c.dir.mult(0.01f));
			float[] vb = new float[edges * 9];
			for (int e = 0; e < edges; e++) {
				Vector3f a = new Vector3f(c.capRim[e * 6], c.capRim[e * 6 + 1], c.capRim[e * 6 + 2]);
				Vector3f b = new Vector3f(c.capRim[e * 6 + 3], c.capRim[e * 6 + 4], c.capRim[e * 6 + 5]);
				if (a.subtract(tip).cross(b.subtract(tip)).dot(c.dir) < 0) {
					Vector3f tmp = a;
					a = b;
					b = tmp;
				}
				Vector3f[] tri = { tip, a, b };
				for (int k = 0; k < 3; k++) {
					Vector3f p = toJoint.mult(tri[k]);
					vb[e * 9 + k * 3] = p.x;
					vb[e * 9 + k * 3 + 1] = p.y;
					vb[e * 9 + k * 3 + 2] = p.z;
				}
			}
			Mesh cap = new Mesh();
			cap.setBuffer(Type.Position, 3, vb);
			float[] nb = new float[vb.length];
			Vector3f nLocal = toJoint.toRotationQuat().mult(c.dir);
			for (int i = 0; i < nb.length; i += 3) {
				nb[i] = nLocal.x;
				nb[i + 1] = nLocal.y;
				nb[i + 2] = nLocal.z;
			}
			cap.setBuffer(Type.Normal, 3, nb);
			cap.updateBound();
			Geometry flesh = new Geometry(model.getName() + "_Stump", cap);
			flesh.setMaterial(fleshMaterial(new ColorRGBA(0.32f, 0.02f, 0.02f, 1f), 0.35f));
			flesh.getMaterial().getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
			attach.attachChild(flesh);
		}

		// קצה העצם במרכז הגדם
		Geometry boneEnd = new Geometry(model.getName() + "_StumpBone", new Cylinder(2, 10, 0.01f, 0.018f, true));
		boneEnd.setMaterial(fleshMaterial(new ColorRGBA(0.78f, 0.72f, 0.6f, 1f), 0.6f));
		boneEnd.setLocalTranslation(toJoint.mult(c.center.add(c.dir.mult(0.007f))));
		boneEnd.setLocalRotation(toJoint.toRotationQuat().mult(lookAlong(c.dir)));
		attach.attachChild(boneEnd);
	}

	/** שבר פתוח: קצה עצם שבולט מהירך דרך המכנסיים. */
	private void attachBoneFragment(SkinningControl sc, Vector3f at, int side) {
		String jointName = J + (side > 0 ? "LeftUpLeg" : "RightUpLeg");
		Joint joint = sc.getArmature().getJoint(jointName);
		Matrix4f toJoint = joint.getInverseModelBindMatrix();
		// בולט קדימה מהבד, נוטה מעט לכיוון הברך
		Vector3f dir = new Vector3f(0.15f * side, -0.55f, 1f).normalizeLocal();
		Geometry frag = new Geometry("BoneFragment", new Cylinder(2, 8, 0.008f, 0.05f, true));
		frag.setMaterial(fleshMaterial(new ColorRGBA(0.8f, 0.74f, 0.62f, 1f), 0.55f));
		frag.setLocalTranslation(toJoint.mult(at.add(dir.mult(0.01f))));
		frag.setLocalRotation(toJoint.toRotationQuat().mult(lookAlong(dir)));
		sc.getAttachmentsNode(jointName).attachChild(frag);
	}

	/** סיבוב שמכוון את ציר Z (ציר הגליל) לכיוון dir. */
	private static Quaternion lookAlong(Vector3f dir) {
		Quaternion q = new Quaternion();
		Vector3f up = Math.abs(dir.y) > 0.9f ? Vector3f.UNIT_X : Vector3f.UNIT_Y;
		q.lookAt(dir, up);
		return q;
	}

	private Material fleshMaterial(ColorRGBA color, float roughness) {
		Material m = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
		m.setColor("BaseColor", color);
		m.setFloat("Metallic", 0f);
		m.setFloat("Roughness", roughness);
		return m;
	}

	// ---------------------------------------------------------------- עזרים

	private static SkinningControl skinning(Spatial s) {
		SkinningControl[] found = new SkinningControl[1];
		s.depthFirstTraversal(x -> {
			if (found[0] == null)
				found[0] = x.getControl(SkinningControl.class);
		});
		return found[0];
	}

	private static float len(float a, float b) {
		return FastMath.sqrt(a * a + b * b);
	}

	/** 1 כש-d קטן מ-inner, 0 כש-d גדול מ-outer, ומעבר רך ביניהם (עובד גם הפוך). */
	private static float smooth(float outer, float inner, float d) {
		float t = FastMath.clamp((outer - d) / (outer - inner), 0, 1);
		return t * t * (3 - 2 * t);
	}

	private static void mix(float[] c, float r, float g, float b, float a) {
		if (a <= 0)
			return;
		c[0] += (r - c[0]) * a;
		c[1] += (g - c[1]) * a;
		c[2] += (b - c[2]) * a;
	}

	private static float hash(int x, int y, int z) {
		int h = x * 374761393 + y * 668265263 + z * 1274126177;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xffff) / 65535f;
	}

	private static float noise(float x, float y, float z) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
		float fx = x - xi, fy = y - yi, fz = z - zi;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		fz = fz * fz * (3 - 2 * fz);
		float v = 0;
		for (int k = 0; k < 8; k++) {
			int dx = k & 1, dy = (k >> 1) & 1, dz = (k >> 2) & 1;
			v += hash(xi + dx, yi + dy, zi + dz) * (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy)
					* (dz == 1 ? fz : 1 - fz);
		}
		return v;
	}

	private static float fbm(float x, float y, float z) {
		return noise(x, y, z) * 0.55f + noise(x * 2.1f, y * 2.1f, z * 2.1f) * 0.3f
				+ noise(x * 4.3f, y * 4.3f, z * 4.3f) * 0.15f;
	}
}
