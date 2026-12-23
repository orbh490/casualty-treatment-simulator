package game.casualty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jme3.anim.Joint;
import com.jme3.anim.SkinningControl;
import com.jme3.asset.AssetManager;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Matrix4f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.scene.shape.Cylinder;
import com.jme3.util.BufferUtils;

/**
 * קטיעה של אמה ויד: מסירה אותן מהגוף ומהשרוול של פצוע אחד, ובונה גדם בקצה הזרוע.
 * החתך עצמו מחושב פעם אחת לכל צד.
 */
final class Amputation {

	private final AssetManager assetManager;
	private final Body body;
	private final Map<Integer, Map<String, Cut>> cuts = new HashMap<>();

	Amputation(AssetManager assetManager, Body body) {
		this.assetManager = assetManager;
		this.body = body;
	}

	/** מה נחתך משכבה אחת בקטיעה של אמה ויד: אילו משולשים נשארים, ושפת החתך. */
	private static final class Cut {
		int[] keptTris;
		float[] capRim; // זוגות קודקודים על שפת החתך (במרחב המודל)
		Vector3f center;
		Vector3f dir; // כיוון הזרוע בנקודת החתך (החוצה מהגדם)
	}

	private static boolean amputated(String joint, String me) {
		return joint.startsWith(Body.jointName(me + "ForeArm")) || joint.startsWith(Body.jointName(me + "Hand"));
	}

	/** החתך בכל השכבות (גוף ושרוול) לצד אחד. */
	private Map<String, Cut> cuts(int side) {
		return cuts.computeIfAbsent(side, sd -> {
			Map<String, Cut> m = new HashMap<>();
			for (BodyLayer l : body.layers()) {
				Cut c = cut(l, sd);
				if (c != null)
					m.put(l.name, c);
			}
			return m;
		});
	}

	/** מרכז הגדם, במרחב המודל. */
	Vector3f center(int side) {
		return mainCut(side).center;
	}

	/** החתך שממנו בונים את הגדם: השכבה החיצונית (השרוול) אם יש לה שפה, אחרת הגוף. */
	private Cut mainCut(int side) {
		Cut best = null;
		for (Map.Entry<String, Cut> e : cuts(side).entrySet()) {
			BodyLayer l = body.layer(e.getKey());
			if (e.getValue().capRim.length == 0)
				continue;
			if (best == null || l.uniform)
				best = e.getValue();
		}
		if (best == null) {
			best = new Cut();
			best.keptTris = new int[0];
			best.capRim = new float[0];
			String me = Body.side(side);
			best.center = body.joint(me + "ForeArm");
			best.dir = best.center.subtract(body.joint(me + "Arm")).normalizeLocal();
		}
		return best;
	}

	private Cut cut(BodyLayer l, int side) {
		String me = Body.side(side);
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
				if (amputated(body.jointOf(l, tris[t + k]), me))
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
		Cut c = new Cut();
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
		c.center = cnt == 0 ? body.joint(me + "ForeArm").clone() : sum.divideLocal(cnt);
		c.dir = c.center.subtract(body.joint(me + "Arm")).normalizeLocal();
		return c;
	}

	/** מסיר את האמה והיד (גוף ושרוול) מהרשת של הפצוע הזה בלבד, ומוסיף גדם (בשר ועצם) בקצה. */
	void apply(Spatial model, SkinningControl sc, int side) {
		Map<String, Cut> all = cuts(side);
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

		Cut c = mainCut(side);
		String jointName = Body.jointName(Body.side(side) + "Arm");
		Joint joint = sc.getArmature().getJoint(jointName);
		Matrix4f toJoint = joint.getInverseModelBindMatrix();
		Node attach = sc.getAttachmentsNode(jointName);

		if (c.capRim.length > 0) {
			attach.attachChild(flesh(model.getName() + "_Stump", c, toJoint));
		}

		// קצה העצם במרכז הגדם
		Geometry boneEnd = new Geometry(model.getName() + "_StumpBone", new Cylinder(2, 10, 0.01f, 0.018f, true));
		boneEnd.setMaterial(Flesh.material(assetManager, new ColorRGBA(0.78f, 0.72f, 0.6f, 1f), 0.6f));
		boneEnd.setLocalTranslation(toJoint.mult(c.center.add(c.dir.mult(0.007f))));
		boneEnd.setLocalRotation(toJoint.toRotationQuat().mult(Flesh.lookAlong(c.dir)));
		attach.attachChild(boneEnd);
	}

	/** בשר: מניפה של משולשים מהמרכז אל שפת החתך, מעט בולטת החוצה. */
	private Geometry flesh(String name, Cut c, Matrix4f toJoint) {
		int edges = c.capRim.length / 6;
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
		Geometry flesh = new Geometry(name, cap);
		flesh.setMaterial(Flesh.material(assetManager, new ColorRGBA(0.32f, 0.02f, 0.02f, 1f), 0.35f));
		flesh.getMaterial().getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
		return flesh;
	}
}
