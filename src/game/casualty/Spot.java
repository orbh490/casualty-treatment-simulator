package game.casualty;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;

import game.Noise;

/**
 * כתם אחד על הגוף: מרכז במרחב המודל, רדיוס (מ') ועוצמה. shade מחשב איך הוא נראה בכל
 * נקודה לפי המרחק ממנו, עם רעש שמשבש את השוליים.
 */
record Spot(Kind kind, Vector3f center, float r, float strength) {

	enum Kind {
		BLOOD, SHRAPNEL, STUMP, BURN, SOOT, DIRT
	}

	static Spot blood(Vector3f center, float r) {
		return new Spot(Kind.BLOOD, center, r, 1f);
	}

	/** צובע נקודה אחת על הגוף. rgb נכנס עם צבע הבסיס ויוצא צבוע. */
	void shade(float x, float y, float z, float[] rgb) {
		float dx = x - center.x, dy = y - center.y, dz = z - center.z;
		float plain = FastMath.sqrt(dx * dx + dy * dy + dz * dz);
		// גודל הפרטים ברעש יחסי לגודל הכתם, כדי שגם פצע רסיס קטן יהיה לא-עגול
		float k = Math.max(22f, 0.75f / r);
		float n = kind == Kind.SOOT ? 0.5f : Noise.fbm(x * k, y * k, z * k);
		switch (kind) {
			case BLOOD, SHRAPNEL, STUMP -> {
				// הפצוע שוכב על הגב: הדם זורם לכיוון הגב (Z שלילי) - נקודות שם נחשבות "קרובות" יותר
				float ddz = dz < 0 ? dz * 0.5f : dz;
				float d = FastMath.sqrt(dx * dx + dy * dy + ddz * ddz) + (n - 0.5f) * r * 0.7f;
				float a = smooth(r, r * 0.5f, d) * strength;
				// בד ספוג דם: כהה ואדום, לא "צבע אדום" מבריק
				mix(rgb, 0.2f + rgb[0] * 0.22f, 0.012f + rgb[1] * 0.03f, 0.012f + rgb[2] * 0.03f, a);
				float core = kind == Kind.STUMP ? 0 : kind == Kind.SHRAPNEL ? r * 0.16f : r * 0.11f;
				if (core > 0) {
					float hole = smooth(core * 1.8f, core * 0.9f, plain + (n - 0.5f) * core * 0.6f);
					mix(rgb, 0.3f, 0.03f, 0.025f, hole); // שוליים קרועים
					mix(rgb, 0.07f, 0.005f, 0.005f, smooth(core, core * 0.4f, plain)); // חור הכניסה
				}
			}
			case BURN -> {
				float d = plain + (n - 0.5f) * r * 1.1f;
				float a = smooth(r, r * 0.45f, d) * strength;
				float blister = smooth(0.62f, 0.75f, Noise.fbm(x * 70f, y * 70f, z * 70f));
				if (isSkin(rgb[0], rgb[1], rgb[2])) {
					// עור כוויה: אדום-חום, עם שלפוחיות בהירות
					mix(rgb, 0.62f, 0.24f, 0.17f, a);
					mix(rgb, 0.8f, 0.62f, 0.5f, a * blister * 0.7f);
				} else {
					// בד: טבעת חרוכה כהה, ובמרכז הבד נשרף ונחשף עור כווייה
					mix(rgb, rgb[0] * 0.45f + 0.04f, rgb[1] * 0.4f + 0.03f, rgb[2] * 0.36f + 0.02f, smooth(r * 1.15f, r * 0.75f, d));
					mix(rgb, 0.06f, 0.045f, 0.04f, a);
					float exposed = smooth(r * 0.55f, r * 0.3f, d) * strength;
					mix(rgb, 0.5f, 0.17f, 0.12f, exposed);
					mix(rgb, 0.72f, 0.52f, 0.42f, exposed * blister * 0.6f);
				}
			}
			case SOOT -> {
				float a = smooth(r, r * 0.2f, plain) * smooth(0.3f, 0.6f, Noise.fbm(x * 7f, y * 7f, z * 7f));
				float dim = 1f - 0.7f * a;
				rgb[0] *= dim;
				rgb[1] *= dim;
				rgb[2] *= dim;
			}
			case DIRT -> {
				float a = smooth(r, r * 0.3f, plain + (n - 0.5f) * r) * 0.55f * strength;
				mix(rgb, 0.45f, 0.4f, 0.32f, a);
			}
		}
	}

	/** עד כמה רחוק מהמרכז כתם מהסוג הזה יכול להגיע, כולל רעש וזליגה. */
	float reach() {
		return r * switch (kind) {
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
}
