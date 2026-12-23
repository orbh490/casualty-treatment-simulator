package game.casualty;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.jme3.anim.Armature;
import com.jme3.anim.Joint;
import com.jme3.anim.SkinningControl;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Spatial;

/**
 * הדמות בתנוחת המנוחה: המפרקים, השכבות, ושאלות על פני הגוף ("איפה החזית של הירך").
 * משותף לכל הפצועים, כי כולם עותקים של אותה תבנית.
 *
 * מערכת הצירים (הדמות עומדת): Y למעלה, החזית לכיוון Z חיובי, וצד שמאל של החייל ב-X
 * חיובי. הפצוע שוכב על הגב (האנימציות מניחות אותו), ולכן "למטה" מבחינת זליגת הדם
 * הוא Z שלילי - לכיוון הגב.
 */
final class Body {

	private static final String PREFIX = "mixamorig:";

	private final Map<String, BodyLayer> layers = new LinkedHashMap<>(); // לפי שם הגאומטריה
	private final String[] jointNames;
	private final Map<String, Vector3f> joints = new HashMap<>();

	Body(Spatial template) {
		Armature arm = skinning(template).getArmature();
		jointNames = new String[arm.getJointCount()];
		for (int i = 0; i < jointNames.length; i++) {
			Joint j = arm.getJoint(i);
			jointNames[i] = j.getName();
			joints.put(j.getName(), j.getInverseModelBindMatrix().invert().toTranslationVector());
		}
		template.depthFirstTraversal(s -> {
			if (s instanceof Geometry g) {
				BodyLayer l = BodyLayer.of(g);
				if (l != null)
					layers.put(g.getName(), l);
			}
		});
	}

	/** צד הגוף בשמות המפרקים: 1 שמאל, 1- ימין. */
	static String side(int side) {
		return side > 0 ? "Left" : "Right";
	}

	static String jointName(String shortName) {
		return PREFIX + shortName;
	}

	static SkinningControl skinning(Spatial s) {
		SkinningControl[] found = new SkinningControl[1];
		s.depthFirstTraversal(x -> {
			if (found[0] == null)
				found[0] = x.getControl(SkinningControl.class);
		});
		return found[0];
	}

	BodyLayer layer(String geometryName) {
		return layers.get(geometryName);
	}

	Collection<BodyLayer> layers() {
		return layers.values();
	}

	/** המפרק ששולט בקודקוד. */
	String jointOf(BodyLayer l, int vertex) {
		return jointNames[l.bone[vertex]];
	}

	Vector3f joint(String shortName) {
		Vector3f p = joints.get(jointName(shortName));
		return p == null ? new Vector3f(0, 1f, 0) : p;
	}

	/** נקודה על הקו בין שני מפרקים (t=0 הראשון, t=1 השני). */
	Vector3f along(String a, String b, float t) {
		return joint(a).clone().interpolateLocal(joint(b), t);
	}

	/** הנקודה הקדמית ביותר על פני הלבוש (בלי הקסדה) מול (x, y) - הצד שפונה למעלה אצל פצוע ששוכב על הגב. */
	Vector3f front(Vector3f p, float dx) {
		return surface(p.x + dx, p.y, false);
	}

	/** כמו front, אבל על העור בלבד (פנים) - כדי שפצע ראש לא ינחת על שוליים של הקסדה. */
	Vector3f face(Vector3f p) {
		return surface(p.x, p.y, true);
	}

	private Vector3f surface(float x, float y, boolean skinOnly) {
		for (float reach = 0.02f; reach < 0.3f; reach *= 1.6f) {
			BodyLayer bl = null;
			int best = -1;
			for (BodyLayer l : layers.values()) {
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

	/**
	 * מיקום בעולם של נקודה על הגוף (במרחב המנוחה), לפי התנוחה הנוכחית של השלד:
	 * הנקודה נצמדת למפרק השולט בקודקוד הקרוב אליה.
	 */
	Vector3f worldOf(Spatial model, Vector3f bindPoint) {
		SkinningControl sc = skinning(model);
		if (sc == null)
			return model.localToWorld(bindPoint, null);
		BodyLayer best = null;
		int bestV = -1;
		float bestD = Float.MAX_VALUE;
		for (BodyLayer l : layers.values()) {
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
		Joint joint = best == null ? arm.getJoint(jointName("Hips")) : arm.getJoint(best.bone[bestV]);
		Vector3f local = joint.getInverseModelBindMatrix().mult(bindPoint);
		Vector3f posed = joint.getModelTransform().toTransformMatrix().mult(local);
		model.updateGeometricState();
		return model.localToWorld(posed, null);
	}
}
