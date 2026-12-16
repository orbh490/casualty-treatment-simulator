package network;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * אחראית בלעדית על שיחת HTTP+JSON מול Gemini API - בניית הבקשה, שליחה,
 * ופענוח הטקסט הגולמי מהתשובה. אין כאן שום ידע על תוכן הפרומפט.
 */
public class GeminiClient {

	// gemini-3.5-flash-lite: מודל קל/מהיר יותר, מיועד בדיוק למשימות פשוטות
	// כמו יצירת JSON קצר - וגם מכסת ה-free tier נספרת בנפרד לכל מודל, אז זו
	// מכסה טרייה משלו, לא קשורה למה שכבר נוצל מול gemini-3.6-flash
	private static final String MODEL_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite";
	private static final String API_URL_TEMPLATE = MODEL_URL + ":generateContent?key=%s";

	/** המתנה מקסימלית לפני הניסיון החוזר היחיד אחרי 429; מעבר לזה עדיף להודיע לשחקן. */
	private static final long MAX_RETRY_WAIT_MS = 20_000;

	/** נזרק כשהמכסה נגמרה גם אחרי הניסיון החוזר, כדי שהקוד הקורא יציג הודעה ברורה. */
	public static class RateLimitException extends AiException {
		public RateLimitException(String message) {
			super(AiError.RATE_LIMIT, message);
		}
	}

	/**
	 * בקשה אחת. systemInstruction הוא ההקשר הקבוע (זהה בין קריאות, כדי שהמטמון
	 * האוטומטי של Gemini יעבוד), ו-userText הוא החלק המשתנה. responseSchema
	 * (אופציונלי) מחייב תשובת JSON במבנה קבוע.
	 */
	public record Request(String kind, String systemInstruction, String userText, JsonObject responseSchema,
			int maxOutputTokens, double temperature) {
	}

	private final String apiKey;

	public GeminiClient() {
		this.apiKey = System.getenv("GEMINI_API_KEY");
		if (apiKey == null || apiKey.isBlank()) {
			throw new IllegalStateException(
					"GEMINI_API_KEY environment variable is not set. הגדר אותו ב-Run Configuration > Environment ב-Eclipse.");
		}
	}

	/**
	 * בדיקת חיבור למסך הפתיחה: GET למידע על המודל, בלי יצירה ובלי טוקנים.
	 * זורק IOException עם הסבר קצר אם המפתח לא תקין או שאין רשת.
	 */
	public void checkModel() throws IOException {
		HttpURLConnection conn = (HttpURLConnection) URI.create(MODEL_URL + "?key=" + apiKey).toURL().openConnection();
		conn.setConnectTimeout(8_000);
		conn.setReadTimeout(8_000);
		int code;
		try {
			code = conn.getResponseCode();
		} finally {
			conn.disconnect();
		}
		if (code == 400 || code == 401 || code == 403) {
			throw new AiException(AiError.NO_KEY, "API key rejected (" + code + ")");
		}
		if (code >= 500) {
			throw new AiException(AiError.BUSY, "Gemini answered " + code);
		}
		if (code < 200 || code > 299) {
			throw new AiException(AiError.OTHER, "Gemini answered " + code);
		}
	}

	/** פרומפט חופשי בלי הגדרות, כמו קודם. */
	public String sendPrompt(String kind, String prompt) throws IOException {
		return generate(new Request(kind, null, prompt, null, 0, -1));
	}

	public String generate(Request req) throws IOException {
		String body = buildPayload(req).toString();
		HttpResult res = postWithRetries(body);
		if (res.code == 429) {
			long waitMs = retryDelayMs(res.body);
			if (waitMs > MAX_RETRY_WAIT_MS) {
				throw new RateLimitException("Gemini quota exhausted (retry in " + waitMs / 1000 + "s)");
			}
			System.out.println("[GEMINI] 429 - retrying once in " + waitMs / 1000.0 + "s");
			sleep(waitMs);
			res = postWithRetries(body);
			if (res.code == 429) {
				throw new RateLimitException("Gemini quota exhausted");
			}
		}
		if (res.code < 200 || res.code > 299) {
			AiError kind = res.code >= 500 ? AiError.BUSY
					: res.code == 401 || res.code == 403 || res.body.contains("API_KEY_INVALID") ? AiError.NO_KEY
							: AiError.OTHER;
			throw new AiException(kind, "שגיאה מהשרת (" + res.code + "): " + res.body);
		}

		JsonObject json = JsonParser.parseString(res.body).getAsJsonObject();
		TokenMeter.record(req.kind(), json);
		JsonObject candidate = json.getAsJsonArray("candidates").get(0).getAsJsonObject();
		String finish = candidate.has("finishReason") ? candidate.get("finishReason").getAsString() : "?";
		if (!"STOP".equals(finish)) {
			System.out.println("[GEMINI] " + req.kind() + " finishReason=" + finish + " (maxOutputTokens="
					+ req.maxOutputTokens() + ")");
		}
		// תשובה ארוכה יכולה להגיע בכמה parts; מחברים את כולם (חוץ מחלקי "מחשבה")
		StringBuilder text = new StringBuilder();
		if (candidate.has("content") && candidate.getAsJsonObject("content").has("parts")) {
			for (var el : candidate.getAsJsonObject("content").getAsJsonArray("parts")) {
				JsonObject part = el.getAsJsonObject();
				boolean thought = part.has("thought") && part.get("thought").getAsBoolean();
				if (!thought && part.has("text")) {
					text.append(part.get("text").getAsString());
				}
			}
		}
		if (text.length() == 0) {
			throw new IOException("empty response (finishReason=" + finish + ")");
		}
		return text.toString();
	}

	/** המתנות בין ניסיונות חוזרים בתקלה זמנית (503/500/502/504 או ניתוק רשת). */
	private static final long[] BACKOFF_MS = { 2_000, 4_000, 8_000 };

	/**
	 * עומס זמני בצד של Google ("model overloaded") עובר בדרך כלל תוך שניות, אבל
	 * ניסיון אחד אחרי 2 שניות לא הספיק (2 מ-46 קריאות נכשלו בבדיקה). עד 3 ניסיונות
	 * נוספים עם המתנה כפולה כל פעם - כ-14 שניות לכל היותר.
	 */
	private HttpResult postWithRetries(String body) throws IOException {
		for (int attempt = 0;; attempt++) {
			HttpResult res;
			try {
				res = post(body);
			} catch (IOException e) {
				if (attempt >= BACKOFF_MS.length) {
					throw e;
				}
				System.out.println("[GEMINI] " + e.getClass().getSimpleName() + " - retry " + (attempt + 1) + " in "
						+ BACKOFF_MS[attempt] / 1000 + "s");
				sleep(BACKOFF_MS[attempt]);
				continue;
			}
			boolean transient_ = res.code == 500 || res.code == 502 || res.code == 503 || res.code == 504;
			if (!transient_ || attempt >= BACKOFF_MS.length) {
				return res;
			}
			System.out.println("[GEMINI] " + res.code + " - retry " + (attempt + 1) + " in " + BACKOFF_MS[attempt] / 1000
					+ "s");
			sleep(BACKOFF_MS[attempt]);
		}
	}

	private static void sleep(long ms) throws IOException {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("interrupted while waiting to retry", e);
		}
	}

	private static JsonObject buildPayload(Request req) {
		JsonObject payload = new JsonObject();
		// ההקשר הקבוע קודם, החלק המשתנה בסוף - כך תחילת הבקשה זהה בין קריאות
		if (req.systemInstruction() != null) {
			payload.add("systemInstruction", textContent(req.systemInstruction()));
		}
		JsonArray contents = new JsonArray();
		JsonObject user = textContent(req.userText());
		user.addProperty("role", "user");
		contents.add(user);
		payload.add("contents", contents);

		JsonObject gen = new JsonObject();
		if (req.responseSchema() != null) {
			gen.addProperty("responseMimeType", "application/json");
			gen.add("responseSchema", req.responseSchema());
		}
		if (req.maxOutputTokens() > 0) {
			gen.addProperty("maxOutputTokens", req.maxOutputTokens());
		}
		if (req.temperature() >= 0) {
			gen.addProperty("temperature", req.temperature());
		}
		if (gen.size() > 0) {
			payload.add("generationConfig", gen);
		}
		return payload;
	}

	private static JsonObject textContent(String text) {
		JsonObject part = new JsonObject();
		part.addProperty("text", text);
		JsonArray parts = new JsonArray();
		parts.add(part);
		JsonObject content = new JsonObject();
		content.add("parts", parts);
		return content;
	}

	private record HttpResult(int code, String body) {
	}

	private HttpResult post(String body) throws IOException {
		URL url = URI.create(String.format(API_URL_TEMPLATE, apiKey)).toURL();
		HttpURLConnection conn = (HttpURLConnection) url.openConnection();
		conn.setRequestMethod("POST");
		conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
		conn.setDoOutput(true);
		// בלי timeout מפורש, קריאה תקועה (רשת/שרת) יכולה "להיתלות" ללא הגבלה ובלי
		// שום הודעת שגיאה למשתמש
		conn.setConnectTimeout(15_000);
		conn.setReadTimeout(45_000);

		try (OutputStream os = conn.getOutputStream()) {
			os.write(body.getBytes(StandardCharsets.UTF_8));
		}

		int code = conn.getResponseCode();
		InputStream stream = (code >= 200 && code <= 299) ? conn.getInputStream() : conn.getErrorStream();
		if (stream == null) {
			return new HttpResult(code, "");
		}
		try (Scanner scanner = new Scanner(stream, StandardCharsets.UTF_8)) {
			return new HttpResult(code, scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "");
		}
	}

	/** השרת מציין ב-RetryInfo כמה לחכות (למשל "retryDelay": "17s"); בלי זה מחכים 5 שניות. */
	static long retryDelayMs(String errorBody) {
		Matcher m = Pattern.compile("\"retryDelay\"\\s*:\\s*\"([0-9.]+)s\"").matcher(errorBody == null ? "" : errorBody);
		return m.find() ? (long) Math.ceil(Double.parseDouble(m.group(1)) * 1000) : 5_000;
	}
}
