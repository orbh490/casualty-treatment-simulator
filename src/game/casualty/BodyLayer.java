package game.casualty;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import com.jme3.material.MatParamTexture;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.scene.mesh.IndexBuffer;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;

/** שכבה אחת של הדמות (גוף, מדים, אפוד...) עם הטקסטורה ונתוני הרשת שלה בתנוחת המנוחה. */
final class BodyLayer {

	private interface TexelVisitor {
		void visit(int pixel, float x, float y, float z);
	}

	final String name;
	final boolean skin, uniform, helmet;
	final Texture texture;
	final Image image;
	final int texW, texH, bpp, rOff, gOff, bOff;
	final float[] pos, uv;
	final int[] tris;
	final int[] bone; // המפרק השולט בכל קודקוד

	static BodyLayer of(Geometry g) {
		String n = g.getName().toLowerCase();
		if (n.contains("eye") || n.contains("low-poly") || n.contains("lash") || n.contains("brow"))
			return null;
		Mesh m = g.getMesh();
		MatParamTexture tp = g.getMaterial().getTextureParam("BaseColorMap");
		if (tp == null || m.getBuffer(Type.TexCoord) == null || m.getBuffer(Type.BoneIndex) == null)
			return null;
		return new BodyLayer(g, tp.getTextureValue());
	}

	private BodyLayer(Geometry g, Texture texture) {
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
			case BGR8 -> {
				b = 3;
				ro = 2;
				bo = 0;
			}
			case ABGR8 -> {
				b = 4;
				ro = 3;
				go = 2;
				bo = 1;
			}
			default -> b = 0; // פורמט לא מוכר - בלי צביעת פציעות
		}
		texW = w;
		texH = h;
		bpp = image.getData(0) == null ? 0 : b;
		rOff = ro;
		gOff = go;
		bOff = bo;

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

	/** האם אפשר לצבוע את השכבה, ואחד הכתמים מגיע אליה. */
	boolean touchedBy(List<Spot> spots) {
		if (bpp == 0)
			return false;
		for (Spot s : spots)
			for (int t = 0; t < tris.length; t += 3)
				if (triangleNear(t, s.center(), s.reach()))
					return true;
		return false;
	}

	/** עותק של הטקסטורה עם הכתמים. */
	Texture2D painted(List<Spot> spots) {
		ByteBuffer src = image.getData(0);
		ByteBuffer dst = BufferUtils.createByteBuffer(src.capacity());
		src.rewind();
		dst.put(src).rewind();
		src.rewind();
		paintSpots(dst, spots);

		Image img = new Image(image.getFormat(), texW, texH, dst, ColorSpace.sRGB);
		Texture2D tex = new Texture2D(img);
		tex.setWrap(texture.getWrap(Texture.WrapAxis.S));
		tex.setMinFilter(texture.getMinFilter());
		tex.setMagFilter(texture.getMagFilter());
		tex.setAnisotropicFilter(texture.getAnisotropicFilter());
		return tex;
	}

	private void paintSpots(ByteBuffer img, List<Spot> spots) {
		BitSet done = new BitSet(texW * texH);
		float[] c = new float[3];
		for (int t = 0; t < tris.length; t += 3) {
			List<Spot> near = null;
			for (Spot s : spots)
				if (triangleNear(t, s.center(), s.reach())) {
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
					s.shade(x, y, z, c);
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

	private static float len(float a, float b) {
		return FastMath.sqrt(a * a + b * b);
	}
}
