package game;

import com.jme3.math.FastMath;

/** רעש חלק ודטרמיניסטי (0..1) למרקמים: קרקע, סלעים, שלוליות דם ופציעות. */
public final class Noise {

	private Noise() {
	}

	// ---------------------------------------------------------------- דו-ממד

	/** רעש ערכים חלק (0..1), מחזורי על הריבוע [0,period) כדי שהטקסטורה תחזור בלי תפרים. */
	public static float fbm(float x, float y, int octaves, int seed) {
		return fbm(x, y, octaves, seed, 0);
	}

	/** period>0: הרעש חוזר כל period יחידות (בתדר הבסיס) - לטקסטורות שחוזרות בלי תפר. */
	public static float fbm(float x, float y, int octaves, int seed, int period) {
		float sum = 0, amp = 0.5f, norm = 0;
		for (int o = 0; o < octaves; o++) {
			sum += amp * valueNoise(x, y, seed + o * 101, period << o);
			norm += amp;
			x *= 2f;
			y *= 2f;
			amp *= 0.5f;
		}
		return sum / norm;
	}

	private static float valueNoise(float x, float y, int seed, int period) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
		float xf = x - xi, yf = y - yi;
		float u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
		int x1 = xi + 1, y1 = yi + 1;
		if (period > 0) {
			xi = Math.floorMod(xi, period);
			yi = Math.floorMod(yi, period);
			x1 = Math.floorMod(x1, period);
			y1 = Math.floorMod(y1, period);
		}
		float a = hash(xi, yi, seed), b = hash(x1, yi, seed), c = hash(xi, y1, seed), d = hash(x1, y1, seed);
		return FastMath.interpolateLinear(v, FastMath.interpolateLinear(u, a, b), FastMath.interpolateLinear(u, c, d));
	}

	private static float hash(int x, int y, int seed) {
		int h = x * 374761393 + y * 668265263 + seed * 2147483647;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xffffff) / (float) 0xffffff;
	}

	// ---------------------------------------------------------------- תלת-ממד

	/** שלוש אוקטבות, לפי מיקום על הגוף. */
	public static float fbm(float x, float y, float z) {
		return valueNoise(x, y, z) * 0.55f + valueNoise(x * 2.1f, y * 2.1f, z * 2.1f) * 0.3f
				+ valueNoise(x * 4.3f, y * 4.3f, z * 4.3f) * 0.15f;
	}

	private static float hash3(int x, int y, int z) {
		int h = x * 374761393 + y * 668265263 + z * 1274126177;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0xffff) / 65535f;
	}

	private static float valueNoise(float x, float y, float z) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
		float fx = x - xi, fy = y - yi, fz = z - zi;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		fz = fz * fz * (3 - 2 * fz);
		float v = 0;
		for (int k = 0; k < 8; k++) {
			int dx = k & 1, dy = (k >> 1) & 1, dz = (k >> 2) & 1;
			v += hash3(xi + dx, yi + dy, zi + dz) * (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy)
					* (dz == 1 ? fz : 1 - fz);
		}
		return v;
	}
}
