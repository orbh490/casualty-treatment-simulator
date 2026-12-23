package game.casualty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.jme3.anim.Joint;
import com.jme3.anim.SkinningControl;
import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Matrix4f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Cylinder;
import com.jme3.texture.Texture2D;

import game.casualty.Spot.Kind;

/**
 * המראה של כל פצוע: הפציעה נראית על הגוף לפי סוג הפציעה, ויש גיוון בין הפצועים
 * (גוון עור, מבנה גוף, גוון מדים וכיוון שכיבה) כדי שלא ייראו כמו אותה דמות משוכפלת.
 *
 * הדמות (MPFB, ר' Med-Project_Archive/tools/casualty_build) בנויה משכבות: גוף,
 * מדים, אפוד, קסדה ומגפיים, ולכל אחת טקסטורה משלה. הפציעות "נצבעות" לתוך עותק
 * של הטקסטורה לפי מיקום תלת-ממדי על הגוף ולא לפי מיקום בתמונה, כך שהדם ממשיך
 * ברצף גם מעבר לתפרים ומשכבה לשכבה. צובעים רק שכבה שהפצע מגיע אליה, וכל שילוב
 * של פציעה, צד ודימום נצבע פעם אחת ונשמר במטמון.
 */
public class CasualtyAppearance {

	/** מכפילי צבע לגוון העור (מבהיר לכהה), על טקסטורת העור של הדמות. */
	private static final float[][] SKIN_TONES = { { 1f, 1f, 1f }, { 0.93f, 0.84f, 0.76f }, { 0.78f, 0.63f, 0.52f },
			{ 0.58f, 0.44f, 0.36f } };

	private final AssetManager assetManager;
	private final Body body;
	private final Amputation amputation;
	private final Map<String, Texture2D> textures = new HashMap<>();

	public CasualtyAppearance(AssetManager assetManager, Spatial template) {
		this.assetManager = assetManager;
		body = new Body(template);
		amputation = new Amputation(assetManager, body);
	}

	/**
	 * מלביש על פצוע (עותק של התבנית) את הפציעה ואת המראה האישי שלו. מחזיר את מרכז
	 * הפצע במרחב המודל (תנוחת המנוחה) - {@link #worldOf} ממיר אותו למיקום בעולם.
	 */
	public Vector3f apply(Spatial model, String injuryDescription, boolean bleeding, Random rnd) {
		Wound wound = Wound.of(injuryDescription);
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
			BodyLayer l = body.layer(g.getName());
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

		SkinningControl sc = Body.skinning(model);
		if (wound == Wound.AMPUTATION && sc != null)
			amputation.apply(model, sc, side);
		if (wound == Wound.OPEN_FEMUR && sc != null)
			attachBoneFragment(sc, spots.get(0).center(), side);

		return spots.isEmpty() ? body.front(body.along("Hips", "Spine", 0.6f), 0) : spots.get(0).center().clone();
	}

	/** מיקום בעולם של נקודה על הגוף (במרחב המנוחה), לפי התנוחה הנוכחית. */
	public Vector3f worldOf(Spatial model, Vector3f bindPoint) {
		return body.worldOf(model, bindPoint);
	}

	// ---------------------------------------------------------------- כתמים

	private List<Spot> spotsFor(Wound wound, int side, boolean bleeding, Random rnd) {
		List<Spot> list = new ArrayList<>();
		float soak = bleeding ? 1f : 0.6f; // פצע שמדמם עכשיו - הדם ספג יותר
		float sx = side;
		String me = Body.side(side), other = Body.side(-side);
		switch (wound) {
			case GSW_ABDOMEN -> list.add(Spot.blood(body.front(body.along("Hips", "Spine", 0.75f), 0.06f * sx), 0.1f * soak));
			case GSW_CHEST -> list.add(Spot.blood(body.front(body.along("Spine1", "Spine2", 0.8f), 0.08f * sx), 0.1f * soak));
			case STAB_CHEST -> list.add(new Spot(Kind.BLOOD, body.front(body.along("Spine1", "Spine2", 0.4f), 0.05f * sx),
					0.075f * soak, 0.85f));
			case HEAD -> {
				Vector3f head = body.joint("Head");
				list.add(Spot.blood(body.face(head.add(0.045f * sx, 0.09f, 0)), 0.075f * soak));
				list.add(Spot.blood(body.face(head.add(0.07f * sx, 0.12f, 0)), 0.055f));
			}
			case OPEN_FEMUR -> list.add(Spot.blood(body.front(body.along(me + "UpLeg", me + "Leg", 0.45f), 0), 0.12f * soak));
			case SHRAPNEL_LEG -> {
				list.add(new Spot(Kind.SHRAPNEL, body.front(body.along(me + "Leg", me + "Foot", 0.25f), 0), 0.055f * soak, 1f));
				for (int i = 0; i < 4; i++)
					list.add(new Spot(Kind.SHRAPNEL, body.front(legPoint(me, rnd), (rnd.nextFloat() - 0.5f) * 0.05f),
							0.025f + rnd.nextFloat() * 0.025f, 1f));
			}
			case BURNS -> {
				list.add(new Spot(Kind.BURN, body.front(body.along(me + "ForeArm", me + "Hand", 0.4f), 0), 0.13f, 1f));
				list.add(new Spot(Kind.BURN, body.front(body.along(other + "Arm", other + "ForeArm", 0.7f), 0), 0.08f, 0.8f));
				list.add(new Spot(Kind.BURN, body.front(body.along(me + "Leg", me + "Foot", 0.35f), 0), 0.12f, 1f));
				list.add(new Spot(Kind.BURN, body.front(body.along(me + "UpLeg", me + "Leg", 0.6f), 0), 0.08f, 0.7f));
			}
			case BLAST -> {
				list.add(new Spot(Kind.SHRAPNEL, body.front(body.along(me + "UpLeg", me + "Leg", 0.5f), 0), 0.065f * soak, 1f));
				list.add(new Spot(Kind.SOOT, body.front(body.along("Spine", "Spine1", 0.5f), 0.12f * sx), 0.72f, 1f));
				String[][] segs = { { me + "UpLeg", me + "Leg" }, { me + "Leg", me + "Foot" }, { "Hips", "Spine1" },
						{ "Spine1", "Neck" }, { me + "Arm", me + "ForeArm" }, { me + "ForeArm", me + "Hand" },
						{ other + "UpLeg", other + "Leg" } };
				for (int i = 0; i < 9; i++) {
					String[] seg = segs[rnd.nextInt(segs.length)];
					float off = seg[0].startsWith("Hips") || seg[0].startsWith("Spine") ? (rnd.nextFloat() * 0.3f - 0.05f) * sx : 0;
					list.add(new Spot(Kind.SHRAPNEL, body.front(body.along(seg[0], seg[1], rnd.nextFloat()), off),
							0.016f + rnd.nextFloat() * 0.028f, 1f));
				}
			}
			case AMPUTATION -> list.add(new Spot(Kind.STUMP, amputation.center(side), 0.13f * soak, 1f));
			case BLUNT_ABDOMEN -> list.add(new Spot(Kind.DIRT, body.front(body.along("Hips", "Spine", 0.6f), 0.03f * sx), 0.13f, 0.8f));
			case NONE -> {
			}
		}
		return list;
	}

	private Vector3f legPoint(String me, Random rnd) {
		return rnd.nextBoolean() ? body.along(me + "UpLeg", me + "Leg", 0.3f + rnd.nextFloat() * 0.7f)
				: body.along(me + "Leg", me + "Foot", rnd.nextFloat() * 0.6f);
	}

	/** טקסטורה צבועה לשכבה, או null אם אף כתם לא מגיע אליה (אז נשארת הטקסטורה המקורית). */
	private Texture2D paintedTexture(BodyLayer l, Wound wound, int side, boolean bleeding, List<Spot> spots) {
		if (!l.touchedBy(spots))
			return null;
		// כתמי הרסיסים בפיצוץ/ברגל אקראיים - לכן הם לא נכנסים למטמון לפי סוג בלבד
		boolean random = wound == Wound.SHRAPNEL_LEG || wound == Wound.BLAST;
		String key = l.name + "/" + wound + "/" + side + "/" + bleeding;
		if (!random && textures.containsKey(key))
			return textures.get(key);

		Texture2D tex = l.painted(spots);
		if (!random)
			textures.put(key, tex);
		return tex;
	}

	/** שבר פתוח: קצה עצם שבולט מהירך דרך המכנסיים. */
	private void attachBoneFragment(SkinningControl sc, Vector3f at, int side) {
		String jointName = Body.jointName(Body.side(side) + "UpLeg");
		Joint joint = sc.getArmature().getJoint(jointName);
		Matrix4f toJoint = joint.getInverseModelBindMatrix();
		// בולט קדימה מהבד, נוטה מעט לכיוון הברך
		Vector3f dir = new Vector3f(0.15f * side, -0.55f, 1f).normalizeLocal();
		Geometry frag = new Geometry("BoneFragment", new Cylinder(2, 8, 0.008f, 0.05f, true));
		frag.setMaterial(Flesh.material(assetManager, new ColorRGBA(0.8f, 0.74f, 0.62f, 1f), 0.55f));
		frag.setLocalTranslation(toJoint.mult(at.add(dir.mult(0.01f))));
		frag.setLocalRotation(toJoint.toRotationQuat().mult(Flesh.lookAlong(dir)));
		sc.getAttachmentsNode(jointName).attachChild(frag);
	}
}
