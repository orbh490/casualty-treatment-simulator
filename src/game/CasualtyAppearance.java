package game;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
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
 * (גוון עור, מבנה גוף וכיוון שכיבה) כדי שלא ייראו כמו אותה דמות משוכפלת.
 *
 * הפציעות "נצבעות" לתוך עותק של טקסטורת הדמות לפי מיקום תלת-ממדי על הגוף ולא לפי
 * מיקום בתמונה, כך שהדם ממשיך ברצף גם מעבר לתפרים של הטקסטורה. כל שילוב של פציעה,
 * צד וגוון עור נצבע פעם אחת ונשמר במטמון.
 *
 * מערכת הצירים של המודל (תנוחת המנוחה, שוכב על הגב): Y למעלה (חזית הגוף), הראש
 * לכיוון Z שלילי והרגליים ל-Z חיובי, וצד שמאל של החייל ב-X חיובי.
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

	/** מכפילי צבע לגווני עור (מבהיר לכהה). הטקסטורה המקורית היא הגוון הבהיר. */
	private static final float[][] SKIN_TONES = { { 1f, 1f, 1f }, { 0.9f, 0.8f, 0.7f }, { 0.74f, 0.57f, 0.45f },
			{ 0.52f, 0.37f, 0.29f } };

	private enum Kind {
		BLOOD, SHRAPNEL, STUMP, BURN, SOOT, DIRT
	}

	/** כתם אחד על הגוף: מרכז במרחב המודל, רדיוס (מ') ועוצמה. */
	private record Spot(Kind kind, Vector3f c, float r, float strength) {
	}

	private final AssetManager assetManager;
	private final Material baseMaterial;
	private final Texture baseTexture;
	private final Image baseImage;
	private final int texW, texH, bpp, rOff, gOff, bOff;

	// נתוני הרשת בתנוחת המנוחה
	private final float[] pos, uv;
	private final int[] tris;
	private final int[] bone; // העצם הדומיננטית של כל קודקוד
	private final String[] jointNames;

	private final Map<String, Texture2D> textures = new HashMap<>();
	private final Map<Integer, AmputationCut> cuts = new HashMap<>();

	CasualtyAppearance(AssetManager assetManager, Spatial template) {
		this.assetManager = assetManager;
		Geometry g = firstGeometry(template);
		baseMaterial = g.getMaterial();
		MatParamTexture tp = baseMaterial.getTextureParam("BaseColorMap");
		baseTexture = tp == null ? null : tp.getTextureValue();
		baseImage = baseTexture == null ? null : baseTexture.getImage();

		int w = 0, h = 0, b = 0, ro = 0, go = 1, bo = 2;
		if (baseImage != null) {
			w = baseImage.getWidth();
			h = baseImage.getHeight();
			switch (baseImage.getFormat()) {
				case RGB8 -> b = 3;
				case RGBA8 -> b = 4;
				case BGR8 -> { b = 3; ro = 2; bo = 0; }
				case ABGR8 -> { b = 4; ro = 3; go = 2; bo = 1; }
				default -> b = 0; // פורמט לא מוכר - בלי צביעת פציעות
			}
		}
		texW = w; texH = h; bpp = b; rOff = ro; gOff = go; bOff = bo;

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

		int n = pos.length / 3;
		bone = new int[n];
		Buffer bi = mesh.getBuffer(Type.BoneIndex).getData();
		FloatBuffer bw = (FloatBuffer) mesh.getBuffer(Type.BoneWeight).getData();
		for (int v = 0; v < n; v++) {
			int best = 0;
			float bestW = -1;
			for (int k = 0; k < 4; k++) {
				float wgt = bw.get(v * 4 + k);
				int idx = bi instanceof ByteBuffer bb ? bb.get(v * 4 + k) & 0xff
						: bi instanceof ShortBuffer sb ? sb.get(v * 4 + k) : 0;
				if (wgt > bestW) {
					bestW = wgt;
					best = idx;
				}
			}
			bone[v] = best;
		}
		Armature arm = skinning(template).getArmature();
		jointNames = new String[arm.getJointCount()];
		for (int i = 0; i < jointNames.length; i++)
			jointNames[i] = arm.getJoint(i).getName();
	}

	/**
	 * מלביש על פצוע (עותק של התבנית) את הפציעה ואת המראה האישי שלו, ומחזיר את
	 * מיקום הפצע בעולם (לשלולית הדם).
	 */
	Vector3f apply(Spatial model, String injuryDescription, boolean bleeding, Random rnd) {
		Wound wound = woundFor(injuryDescription);
		int side = rnd.nextBoolean() ? 1 : -1; // באיזה צד של הגוף הפציעה
		int skin = rnd.nextInt(SKIN_TONES.length);

		// --- מבנה גוף וכיוון שכיבה ---
		float s = 0.94f + rnd.nextFloat() * 0.12f;
		model.setLocalScale(s * (0.96f + rnd.nextFloat() * 0.08f), s, s);
		model.rotate(0, (rnd.nextFloat() - 0.5f) * 1.1f, 0);

		List<Spot> spots = spotsFor(wound, side, bleeding, rnd);

		// --- טקסטורה עם הפציעה וגוון העור ---
		Material mat = baseMaterial.clone();
		Texture2D tex = paintedTexture(wound, side, skin, bleeding, spots);
		if (tex != null)
			mat.setTexture("BaseColorMap", tex);
		// הבדלים קלים בגוון המדים (בלאי, אבק)
		float tint = 0.9f + rnd.nextFloat() * 0.14f;
		mat.setColor("BaseColor", new ColorRGBA(tint, tint * (0.98f + rnd.nextFloat() * 0.04f), tint * 0.97f, 1f));
		model.setMaterial(mat);

		SkinningControl sc = skinning(model);
		if (wound == Wound.AMPUTATION && sc != null)
			amputate(model, sc, side);
		if (wound == Wound.OPEN_FEMUR && sc != null)
			attachBoneFragment(sc, spots.get(0).c(), side);

		model.updateGeometricState();
		Vector3f center = spots.isEmpty() ? surfacePoint(0, -0.35f) : spots.get(0).c();
		return model.localToWorld(center, null);
	}

	// ---------------------------------------------------------------- כתמים

	private List<Spot> spotsFor(Wound wound, int side, boolean bleeding, Random rnd) {
		List<Spot> list = new ArrayList<>();
		float soak = bleeding ? 1f : 0.6f; // פצע שמדמם עכשיו - הדם ספג יותר
		float sx = side;
		switch (wound) {
			case GSW_ABDOMEN -> list.add(blood(0.07f * sx, -0.37f, 0.13f * soak));
			case GSW_CHEST -> list.add(blood(0.09f * sx, -0.67f, 0.12f * soak));
			case STAB_CHEST -> list.add(new Spot(Kind.BLOOD, surfacePoint(0.06f * sx, -0.62f), 0.09f * soak, 0.85f));
			case HEAD -> {
				list.add(blood(0.07f * sx, -1.0f, 0.1f * soak));
				list.add(blood(0.11f * sx, -1.08f, 0.07f));
			}
			case OPEN_FEMUR -> list.add(blood(0.24f * sx, 0.1f, 0.15f * soak));
			case SHRAPNEL_LEG -> {
				list.add(new Spot(Kind.SHRAPNEL, surfacePoint(0.27f * sx, 0.5f), 0.07f * soak, 1f));
				for (int i = 0; i < 4; i++)
					list.add(new Spot(Kind.SHRAPNEL,
							surfacePoint((0.2f + rnd.nextFloat() * 0.12f) * sx, 0.05f + rnd.nextFloat() * 0.7f),
							0.03f + rnd.nextFloat() * 0.03f, 1f));
			}
			case BURNS -> {
				list.add(new Spot(Kind.BURN, surfacePoint(0.45f * sx, -0.22f), 0.16f, 1f));
				list.add(new Spot(Kind.BURN, surfacePoint(-0.44f * sx, -0.25f), 0.1f, 0.8f));
				list.add(new Spot(Kind.BURN, surfacePoint(0.28f * sx, 0.55f), 0.15f, 1f));
				list.add(new Spot(Kind.BURN, surfacePoint(0.3f * sx, 0.2f), 0.1f, 0.7f));
			}
			case BLAST -> {
				list.add(new Spot(Kind.SHRAPNEL, surfacePoint(0.25f * sx, 0.3f), 0.08f * soak, 1f));
				list.add(new Spot(Kind.SOOT, surfacePoint(0.15f * sx, -0.3f), 0.9f, 1f));
				for (int i = 0; i < 9; i++)
					list.add(new Spot(Kind.SHRAPNEL,
							surfacePoint((rnd.nextFloat() * 0.5f - 0.05f) * sx, -0.9f + rnd.nextFloat() * 1.7f),
							0.02f + rnd.nextFloat() * 0.035f, 1f));
			}
			case AMPUTATION -> {
				AmputationCut cut = cut(side);
				list.add(new Spot(Kind.STUMP, cut.center, 0.16f * soak, 1f));
			}
			case BLUNT_ABDOMEN -> list.add(new Spot(Kind.DIRT, surfacePoint(0.03f * sx, -0.4f), 0.16f, 0.8f));
			case NONE -> {
			}
		}
		return list;
	}

	private Spot blood(float x, float z, float r) {
		return new Spot(Kind.BLOOD, surfacePoint(x, z), r, 1f);
	}

	/** הנקודה העליונה על פני הגוף מעל (x, z) - הצד שפונה למעלה אצל פצוע ששוכב על הגב. */
	private Vector3f surfacePoint(float x, float z) {
		for (float reach = 0.03f; reach < 0.3f; reach *= 1.6f) {
			int best = -1;
			for (int v = 0; v < pos.length / 3; v++) {
				if (Math.abs(pos[v * 3] - x) < reach && Math.abs(pos[v * 3 + 2] - z) < reach
						&& (best < 0 || pos[v * 3 + 1] > pos[best * 3 + 1]))
					best = v;
			}
			if (best >= 0)
				return new Vector3f(pos[best * 3], pos[best * 3 + 1], pos[best * 3 + 2]);
		}
		return new Vector3f(x, 0.3f, z);
	}

	// ---------------------------------------------------------------- צביעת הטקסטורה

	private Texture2D paintedTexture(Wound wound, int side, int skin, boolean bleeding, List<Spot> spots) {
		if (bpp == 0)
			return null;
		// כתמי הרסיסים בפיצוץ/ברגל אקראיים - לכן הם לא נכנסים למטמון לפי סוג בלבד
		boolean random = wound == Wound.SHRAPNEL_LEG || wound == Wound.BLAST;
		String key = wound + "/" + side + "/" + skin + "/" + bleeding;
		if (!random && textures.containsKey(key))
			return textures.get(key);

		ByteBuffer src = baseImage.getData(0);
		ByteBuffer dst = BufferUtils.createByteBuffer(src.capacity());
		src.rewind();
		dst.put(src).rewind();
		src.rewind();

		if (skin != 0)
			paintSkin(dst, SKIN_TONES[skin]);
		if (!spots.isEmpty())
			paintSpots(dst, spots);

		Image img = new Image(baseImage.getFormat(), texW, texH, dst, ColorSpace.sRGB);
		Texture2D tex = new Texture2D(img);
		tex.setWrap(baseTexture.getWrap(Texture.WrapAxis.S));
		tex.setMinFilter(baseTexture.getMinFilter());
		tex.setMagFilter(baseTexture.getMagFilter());
		tex.setAnisotropicFilter(baseTexture.getAnisotropicFilter());
		if (!random)
			textures.put(key, tex);
		return tex;
	}

	/** משנה את גוון העור בפנים ובכפות הידיים בלבד (המדים והקסדה לא משתנים). */
	private void paintSkin(ByteBuffer img, float[] tone) {
		Set<String> skinBones = Set.of("head", "neck", "hand.L", "hand.R");
		BitSet done = new BitSet(texW * texH);
		float[] c = new float[3];
		for (int t = 0; t < tris.length; t += 3) {
			if (!skinBones.contains(jointNames[bone[tris[t]]]))
				continue;
			rasterize(t, (px, x, y, z) -> {
				if (done.get(px))
					return;
				done.set(px);
				read(img, px, c);
				float r = c[0], g = c[1], b = c[2];
				if (isSkin(r, g, b)) {
					c[0] = r * tone[0];
					c[1] = g * tone[1];
					c[2] = b * tone[2];
					write(img, px, c);
				}
			});
		}
	}

	private void paintSpots(ByteBuffer img, List<Spot> spots) {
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

	/** הצבע של נקודה אחת על הגוף ליד כתם. c נכנס עם צבע הבסיס ויוצא צבוע. */
	private static void shade(Spot s, float x, float y, float z, float[] c) {
		float dx = x - s.c().x, dy = y - s.c().y, dz = z - s.c().z;
		float plain = FastMath.sqrt(dx * dx + dy * dy + dz * dz);
		float r = s.r();
		// גודל הפרטים ברעש יחסי לגודל הכתם, כדי שגם פצע רסיס קטן יהיה לא-עגול
		float k = Math.max(18f, 0.9f / r);
		float n = s.kind() == Kind.SOOT ? 0.5f : fbm(x * k, y * k, z * k);
		switch (s.kind()) {
			case BLOOD, SHRAPNEL, STUMP -> {
				// הדם זורם למטה (Y שלילי) - נקודות שמתחת לפצע נחשבות "קרובות" יותר
				float ddy = dy < 0 ? dy * 0.5f : dy;
				float d = FastMath.sqrt(dx * dx + ddy * ddy + dz * dz) + (n - 0.5f) * r * 0.7f;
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
				float blister = smooth(0.62f, 0.75f, fbm(x * 55f, y * 55f, z * 55f));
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
				float a = smooth(r, r * 0.2f, plain) * smooth(0.3f, 0.6f, fbm(x * 6f, y * 6f, z * 6f));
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

	/** עד כמה רחוק מהמרכז (ביחס לרדיוס) כתם מהסוג הזה יכול להגיע, כולל רעש וזליגה למטה. */
	private static float reach(Kind kind) {
		return switch (kind) {
			case BLOOD, SHRAPNEL, STUMP -> 2.2f;
			case BURN -> 1.75f;
			case DIRT -> 1.55f;
			case SOOT -> 1f;
		};
	}

	/** עור (ורוד-אדמדם): אדום ברור מעל ירוק, וירוק וכחול קרובים. מבדיל מחום של מגפיים ומחאקי של המדים. */
	private static boolean isSkin(float r, float g, float b) {
		return r > 0.3f && r - g > 0.09f && Math.abs(g - b) < 0.09f;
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

	private interface TexelVisitor {
		void visit(int pixel, float x, float y, float z);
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
		// גובה המשולש מעל כל צלע (בפיקסלים) - להמרת שוליים בפיקסלים למשקל בריצנטרי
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

	// ---------------------------------------------------------------- קטיעה

	/** מה נחתך בקטיעה של אמה ויד: אילו משולשים נשארים, וקצה הגדם. */
	private static final class AmputationCut {
		int[] keptTris;
		float[] capRim; // זוגות קודקודים על שפת החתך (במרחב המודל)
		Vector3f center;
		Vector3f dir; // כיוון הזרוע בנקודת החתך (החוצה מהגדם)
	}

	private AmputationCut cut(int side) {
		return cuts.computeIfAbsent(side, sd -> {
			String sfx = sd > 0 ? ".L" : ".R";
			Set<String> gone = Set.of("forearm" + sfx, "hand" + sfx);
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
			for (int t = 0; t < tris.length; t += 3) {
				int cutVerts = 0;
				for (int k = 0; k < 3; k++)
					if (gone.contains(jointNames[bone[tris[t + k]]]))
						cutVerts++;
				boolean remove = cutVerts >= 2;
				for (int k = 0; k < 3; k++) {
					int a = id[tris[t + k]], b = id[tris[t + (k + 1) % 3]];
					long e = Math.min(a, b) * 100000L + Math.max(a, b);
					if (remove)
						removedEdges.add(e);
					else
						keptEdges.merge(e, 1, Integer::sum);
				}
				if (!remove)
					for (int k = 0; k < 3; k++)
						kept.add(tris[t + k]);
			}
			AmputationCut c = new AmputationCut();
			c.keptTris = kept.stream().mapToInt(Integer::intValue).toArray();
			List<Float> rim = new ArrayList<>();
			Vector3f sum = new Vector3f();
			int cnt = 0;
			for (Map.Entry<Long, Integer> e : keptEdges.entrySet()) {
				if (e.getValue() != 1 || !removedEdges.contains(e.getKey()))
					continue;
				int a = (int) (e.getKey() / 100000L), b = (int) (e.getKey() % 100000L);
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
			c.center = cnt == 0 ? new Vector3f(0.43f * sd, 0.2f, -0.4f) : sum.divideLocal(cnt);
			c.dir = c.center.subtract(centroidOf("upper_arm" + sfx)).normalizeLocal();
			return c;
		});
	}

	private Vector3f centroidOf(String jointName) {
		Vector3f sum = new Vector3f();
		int cnt = 0;
		for (int v = 0; v < bone.length; v++)
			if (jointNames[bone[v]].equals(jointName)) {
				sum.addLocal(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2]);
				cnt++;
			}
		return cnt == 0 ? sum : sum.divideLocal(cnt);
	}

	/** מסיר את האמה והיד מהרשת של הפצוע הזה בלבד, ומוסיף גדם (בשר ועצם) בקצה. */
	private void amputate(Spatial model, SkinningControl sc, int side) {
		AmputationCut c = cut(side);
		Geometry g = firstGeometry(model);
		Mesh m = g.getMesh().deepClone(); // שאר הפצועים ממשיכים להשתמש ברשת המקורית
		if (c.keptTris.length < 65536 * 3 && pos.length / 3 < 65536) {
			short[] idx = new short[c.keptTris.length];
			for (int i = 0; i < idx.length; i++)
				idx[i] = (short) c.keptTris[i];
			m.setBuffer(Type.Index, 3, BufferUtils.createShortBuffer(idx));
		} else {
			m.setBuffer(Type.Index, 3, BufferUtils.createIntBuffer(c.keptTris));
		}
		m.updateCounts();
		m.updateBound();
		g.setMesh(m);

		String jointName = "upper_arm" + (side > 0 ? ".L" : ".R");
		Joint joint = sc.getArmature().getJoint(jointName);
		Matrix4f toJoint = joint.getInverseModelBindMatrix();

		// בשר: מניפה של משולשים מהמרכז אל שפת החתך, מעט בולטת החוצה
		Vector3f tip = c.center.add(c.dir.mult(0.012f));
		int edges = c.capRim.length / 6;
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
		Node attach = sc.getAttachmentsNode(jointName);
		attach.attachChild(flesh);

		// קצה העצם במרכז הגדם
		Geometry boneEnd = new Geometry(model.getName() + "_StumpBone", new Cylinder(2, 10, 0.011f, 0.02f, true));
		boneEnd.setMaterial(fleshMaterial(new ColorRGBA(0.78f, 0.72f, 0.6f, 1f), 0.6f));
		boneEnd.setLocalTranslation(toJoint.mult(c.center.add(c.dir.mult(0.008f))));
		boneEnd.setLocalRotation(toJoint.toRotationQuat().mult(lookAlong(c.dir)));
		attach.attachChild(boneEnd);
	}

	/** שבר פתוח: קצה עצם שבולט מהירך דרך המכנסיים. */
	private void attachBoneFragment(SkinningControl sc, Vector3f at, int side) {
		String jointName = "thigh" + (side > 0 ? ".L" : ".R");
		Joint joint = sc.getArmature().getJoint(jointName);
		Matrix4f toJoint = joint.getInverseModelBindMatrix();
		// נוטה מעט לכיוון הברך, רוב הגוף למעלה מעל הבד
		Vector3f dir = new Vector3f(0.15f * side, 1f, 0.55f).normalizeLocal();
		Geometry frag = new Geometry("BoneFragment", new Cylinder(2, 8, 0.0085f, 0.055f, true));
		frag.setMaterial(fleshMaterial(new ColorRGBA(0.8f, 0.74f, 0.62f, 1f), 0.55f));
		frag.setLocalTranslation(toJoint.mult(at.add(dir.mult(0.012f))));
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

	private static Geometry firstGeometry(Spatial s) {
		Geometry[] found = new Geometry[1];
		s.depthFirstTraversal(x -> {
			if (found[0] == null && x instanceof Geometry g)
				found[0] = g;
		});
		return found[0];
	}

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
