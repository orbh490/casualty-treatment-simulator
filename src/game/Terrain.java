package game;

import java.nio.ByteBuffer;
import java.util.Random;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.scene.shape.Sphere;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import com.jme3.util.mikktspace.MikktspaceTangentGenerator;

/** הקרקע של הזירה: שדה חול פתוח, טבעת גבעות באופק וסלעים מפוזרים. הכול נוצר בקוד. */
final class Terrain {

	private static final int TEXTURE_SIZE = 512;
	private static final float HILL_TINT = 0.8f;

	private final AssetManager assetManager;
	private final Node rootNode;
	private final Random random;
	private Material groundMaterial, hillMaterial;

	/** random קובע את פיזור הסלעים. */
	Terrain(AssetManager assetManager, Node rootNode, Random random) {
		this.assetManager = assetManager;
		this.rootNode = rootNode;
		this.random = random;
	}

	void build() {
		createMaterials();
		buildGround();
		buildHills();
		buildRocks();
	}

	/** מכין יחד את החומר של הקרקע ואת החומר הכהה יותר של הגבעות, על אותה מפת גבהים. */
	private void createMaterials() {
		int n = TEXTURE_SIZE;
		ByteBuffer groundPixels = BufferUtils.createByteBuffer(n * n * 4);
		ByteBuffer hillPixels = BufferUtils.createByteBuffer(n * n * 4);
		float[] height = new float[n * n];
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				float u = (float) x / n, v = (float) y / n;
				float base = Noise.fbm(u * 6, v * 6, 5, 11, 6); // כתמי אדמה גדולים
				float grit = Noise.fbm(u * 48, v * 48, 3, 23, 48); // גרגירי חול
				float pebbles = Math.max(0f, Noise.fbm(u * 40, v * 40, 2, 37, 40) - 0.66f) * 3f; // חלוקי אבן קטנים
				height[y * n + x] = base * 0.4f + grit * 0.35f + pebbles * 0.9f;
				// חול בהיר מול אדמה כהה יותר, עם רעש עדין
				ColorRGBA sand = Arena.rgb(0.74f, 0.65f, 0.48f), dirt = Arena.rgb(0.52f, 0.43f, 0.32f);
				ColorRGBA c = sand.interpolateLocal(dirt, FastMath.clamp((base - 0.4f) * 1.6f, 0f, 0.8f));
				c.multLocal(0.88f + grit * 0.22f);
				if (pebbles > 0.05f)
					c.interpolateLocal(Arena.rgb(0.58f, 0.53f, 0.46f), Math.min(0.8f, pebbles * 2.5f));
				Arena.putRGBA(groundPixels, c);
				Arena.putRGBA(hillPixels, c.multLocal(HILL_TINT));
			}
		}
		Texture2D normals = texture(normalMap(height, n), ColorSpace.Linear);
		groundMaterial = material(texture(groundPixels, ColorSpace.sRGB), normals);
		hillMaterial = material(texture(hillPixels, ColorSpace.sRGB), normals);
		hillMaterial.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
	}

	/** מפת normal מהגבהים: שיפוע מקומי, עם חזרה בקצוות כי הטקסטורה חוזרת. */
	private static ByteBuffer normalMap(float[] height, int n) {
		ByteBuffer normal = BufferUtils.createByteBuffer(n * n * 4);
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				float dx = height[y * n + (x + 1) % n] - height[y * n + (x + n - 1) % n];
				float dy = height[((y + 1) % n) * n + x] - height[((y + n - 1) % n) * n + x];
				Vector3f nn = new Vector3f(-dx * 2.5f, -dy * 2.5f, 1f).normalizeLocal();
				normal.put((byte) (int) ((nn.x * 0.5f + 0.5f) * 255)).put((byte) (int) ((nn.y * 0.5f + 0.5f) * 255))
						.put((byte) (int) ((nn.z * 0.5f + 0.5f) * 255)).put((byte) 255);
			}
		}
		return normal;
	}

	private static Texture2D texture(ByteBuffer pixels, ColorSpace space) {
		pixels.flip();
		Texture2D t = new Texture2D(new Image(Image.Format.RGBA8, TEXTURE_SIZE, TEXTURE_SIZE, pixels, space));
		t.setWrap(Texture.WrapMode.Repeat);
		t.setMinFilter(Texture.MinFilter.Trilinear);
		t.setAnisotropicFilter(8);
		return t;
	}

	private Material material(Texture2D albedo, Texture2D normals) {
		Material m = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
		m.setTexture("BaseColorMap", albedo);
		m.setTexture("NormalMap", normals);
		m.setFloat("NormalType", 1.0f);
		m.setFloat("Metallic", 0f);
		m.setFloat("Roughness", 0.95f);
		return m;
	}

	/**
	 * קרקע 400x400 מ' כרשת של משבצות 4 מ'. רשת ולא מלבן אחד, כי ה-ערפל של jME מחושב
	 * לפי מרחק בכל קודקוד - מלבן ענק עם פינות רחוקות היה מקבל ערפל מלא בכל מקום.
	 */
	private void buildGround() {
		int cells = 100;
		float size = 400f, cell = size / cells;
		int vpr = cells + 1;
		float[] pos = new float[vpr * vpr * 3], nrm = new float[vpr * vpr * 3], uv = new float[vpr * vpr * 2];
		int[] idx = new int[cells * cells * 6];
		for (int z = 0; z <= cells; z++) {
			for (int x = 0; x <= cells; x++) {
				int v = z * vpr + x;
				pos[v * 3] = -size / 2 + x * cell;
				pos[v * 3 + 2] = -size / 2 + z * cell;
				nrm[v * 3 + 1] = 1f;
				uv[v * 2] = x * 0.5f; // אריח טקסטורה = 8 מ'
				uv[v * 2 + 1] = z * 0.5f;
			}
		}
		int k = 0;
		for (int z = 0; z < cells; z++) {
			for (int x = 0; x < cells; x++) {
				int v = z * vpr + x;
				idx[k++] = v;
				idx[k++] = v + vpr;
				idx[k++] = v + 1;
				idx[k++] = v + 1;
				idx[k++] = v + vpr;
				idx[k++] = v + vpr + 1;
			}
		}
		Mesh mesh = new Mesh();
		mesh.setBuffer(Type.Position, 3, pos);
		mesh.setBuffer(Type.Normal, 3, nrm);
		mesh.setBuffer(Type.TexCoord, 2, uv);
		mesh.setBuffer(Type.Index, 3, idx);
		mesh.updateBound();
		Geometry ground = new Geometry("OpenField", mesh);
		ground.setMaterial(groundMaterial);
		MikktspaceTangentGenerator.generate(ground);
		ground.setShadowMode(ShadowMode.Receive);
		rootNode.attachChild(ground);
	}

	/** טבעת גבעות באופק (רדיוס ~150 מ'), שהערפל מרכך - נותן עומק לזירה. */
	private void buildHills() {
		int seg = 160;
		float[] pos = new float[(seg + 1) * 2 * 3];
		float[] uv = new float[(seg + 1) * 2 * 2];
		int[] idx = new int[seg * 6];
		for (int i = 0; i <= seg; i++) {
			float a = (float) i / seg * FastMath.TWO_PI;
			float r = 150f + 25f * Noise.fbm(i * 0.05f, 3.3f, 3, 51);
			float hgt = 3f + 20f * FastMath.pow(Noise.fbm(i * 0.06f, 7.7f, 4, 61), 1.6f);
			float cx = FastMath.cos(a), cz = FastMath.sin(a);
			int b = i * 6;
			pos[b] = cx * (r + 20f);
			pos[b + 1] = -0.5f;
			pos[b + 2] = cz * (r + 20f);
			pos[b + 3] = cx * r;
			pos[b + 4] = hgt;
			pos[b + 5] = cz * r;
			uv[i * 4] = i * 0.6f;
			uv[i * 4 + 1] = 0f;
			uv[i * 4 + 2] = i * 0.6f;
			uv[i * 4 + 3] = hgt * 0.15f;
			if (i < seg) {
				int k = i * 6, p = i * 2;
				idx[k] = p;
				idx[k + 1] = p + 1;
				idx[k + 2] = p + 2;
				idx[k + 3] = p + 1;
				idx[k + 4] = p + 3;
				idx[k + 5] = p + 2;
			}
		}
		Mesh mesh = new Mesh();
		mesh.setBuffer(Type.Position, 3, pos);
		mesh.setBuffer(Type.TexCoord, 2, uv);
		mesh.setBuffer(Type.Index, 3, idx);
		computeNormals(mesh);
		mesh.updateBound();
		Geometry hills = new Geometry("Hills", mesh);
		hills.setMaterial(hillMaterial);
		MikktspaceTangentGenerator.generate(hills);
		hills.setShadowMode(ShadowMode.Off);
		rootNode.attachChild(hills);
	}

	/** סלעים מפוזרים מסביב (לא באזור הפצועים) - כדורים מעוותים ברעש. */
	private void buildRocks() {
		Node rocks = new Node("Rocks");
		for (int i = 0; i < 70; i++) {
			float x, z;
			do {
				x = (random.nextFloat() - 0.5f) * 90f;
				z = (random.nextFloat() - 0.5f) * 90f + 8f;
			} while (Math.abs(x) < 9f && z > -3f && z < 22f); // משאירים את זירת הפצועים פנויה
			float size = 0.15f + FastMath.pow(random.nextFloat(), 3f) * 1.4f;
			Sphere s = new Sphere(9, 12, 1f);
			displace(s, random.nextInt(1000));
			computeNormals(s);
			Geometry rock = new Geometry("Rock" + i, s);
			Material m = new Material(assetManager, "Common/MatDefs/Light/PBRLighting.j3md");
			float g = 0.13f + random.nextFloat() * 0.09f; // BaseColor לינארי - ערכים נמוכים = אבן כהה
			m.setColor("BaseColor", Arena.rgb(g * 1.15f, g, g * 0.8f));
			m.setFloat("Metallic", 0f);
			m.setFloat("Roughness", 0.9f);
			rock.setMaterial(m);
			rock.setLocalScale(size * (0.8f + random.nextFloat() * 0.6f), size * (0.45f + random.nextFloat() * 0.3f),
					size * (0.8f + random.nextFloat() * 0.6f));
			rock.setLocalTranslation(x, size * 0.12f, z);
			rock.rotate(0, random.nextFloat() * FastMath.TWO_PI, 0);
			rocks.attachChild(rock);
		}
		rootNode.attachChild(rocks);
	}

	/** נורמלים חלקים מחדש מתוך המשולשים (אחרי עיוות הגיאומטריה). */
	static void computeNormals(Mesh mesh) {
		var pb = mesh.getFloatBuffer(Type.Position);
		int vc = pb.limit() / 3;
		float[] p = new float[vc * 3];
		pb.rewind();
		pb.get(p);
		float[] nrm = new float[vc * 3];
		var ib = mesh.getIndexBuffer();
		Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
		for (int t = 0; t < ib.size(); t += 3) {
			int i0 = ib.get(t), i1 = ib.get(t + 1), i2 = ib.get(t + 2);
			a.set(p[i0 * 3], p[i0 * 3 + 1], p[i0 * 3 + 2]);
			b.set(p[i1 * 3], p[i1 * 3 + 1], p[i1 * 3 + 2]).subtractLocal(a);
			c.set(p[i2 * 3], p[i2 * 3 + 1], p[i2 * 3 + 2]).subtractLocal(a);
			Vector3f fn = b.cross(c);
			for (int i : new int[] { i0, i1, i2 }) {
				nrm[i * 3] += fn.x;
				nrm[i * 3 + 1] += fn.y;
				nrm[i * 3 + 2] += fn.z;
			}
		}
		for (int i = 0; i < vc; i++) {
			Vector3f n = new Vector3f(nrm[i * 3], nrm[i * 3 + 1], nrm[i * 3 + 2]).normalizeLocal();
			nrm[i * 3] = n.x;
			nrm[i * 3 + 1] = n.y;
			nrm[i * 3 + 2] = n.z;
		}
		mesh.setBuffer(Type.Normal, 3, nrm);
	}

	/** עיוות כדור לצורת סלע: דחיפת כל קודקוד לאורך הכיוון שלו לפי רעש. */
	private static void displace(Mesh mesh, int seed) {
		var pb = mesh.getFloatBuffer(Type.Position);
		pb.rewind();
		for (int i = 0; i < pb.limit(); i += 3) {
			float x = pb.get(i), y = pb.get(i + 1), z = pb.get(i + 2);
			float n = Noise.fbm(x * 1.7f + 5f, (y + z) * 1.7f + 5f, 3, seed);
			float k = 0.7f + n * 0.6f;
			pb.put(i, x * k).put(i + 1, y * k).put(i + 2, z * k);
		}
		mesh.getBuffer(Type.Position).setUpdateNeeded();
		mesh.updateBound();
	}
}
