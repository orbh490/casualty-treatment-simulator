package network;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * מודד צריכת טוקנים מול Gemini: כל תשובה מחזירה usageMetadata, ואנחנו רושמים
 * שורה אחת לקונסולה לכל קריאה ושומרים סכום מצטבר. זו נקודת ההשוואה לפני
 * שמתחילים לחסוך (חבילת ידע, systemInstruction, תקרת פלט וכו').
 */
public final class TokenMeter {

	private static int calls;
	private static long input, cached, output, thoughts, total;
	private static boolean hookInstalled;

	private TokenMeter() {
	}

	/** רושם קריאה אחת. kind הוא סוג הקריאה (treatment / debrief) לצורך הדפסה בלבד. */
	public static synchronized void record(String kind, JsonObject response) {
		JsonObject u = response.has("usageMetadata") ? response.getAsJsonObject("usageMetadata") : new JsonObject();
		int in = num(u, "promptTokenCount"), ca = num(u, "cachedContentTokenCount");
		int out = num(u, "candidatesTokenCount"), th = num(u, "thoughtsTokenCount"), tot = num(u, "totalTokenCount");
		calls++;
		input += in;
		cached += ca;
		output += out;
		thoughts += th;
		total += tot;
		System.out.printf("[TOKENS] %-9s in=%d cached=%d out=%d thoughts=%d total=%d | sum %d calls, %d total%n",
				kind, in, ca, out, th, tot, calls, total);
		if (!hookInstalled) {
			// התחקיר מסתיים אחרי שהמשחק נסגר, ולכן הסיכום מודפס ביציאה מהתוכנה
			hookInstalled = true;
			Runtime.getRuntime().addShutdownHook(new Thread(TokenMeter::printSummary));
		}
	}

	public static synchronized String summary() {
		return String.format("[TOKENS] SUMMARY calls=%d in=%d cached=%d out=%d thoughts=%d total=%d", calls, input,
				cached, output, thoughts, total);
	}

	public static void printSummary() {
		System.out.println(summary());
	}

	private static int num(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? 0 : e.getAsInt();
	}
}
