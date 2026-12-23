package game.casualty;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;

/** בשר ועצם חשופים: החומר, והכיוון של קצה עצם. */
final class Flesh {

	private Flesh() {
	}

	static Material material(AssetManager assetManager, ColorRGBA color, float roughness) {
		Material m = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
		m.setColor("BaseColor", color);
		m.setFloat("Metallic", 0f);
		m.setFloat("Roughness", roughness);
		return m;
	}

	/** סיבוב שמכוון את ציר Z (ציר הגליל) לכיוון dir. */
	static Quaternion lookAlong(Vector3f dir) {
		Quaternion q = new Quaternion();
		Vector3f up = Math.abs(dir.y) > 0.9f ? Vector3f.UNIT_X : Vector3f.UNIT_Y;
		q.lookAt(dir, up);
		return q;
	}
}
