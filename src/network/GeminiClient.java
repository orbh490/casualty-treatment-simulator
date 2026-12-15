package network;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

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
	private static final String API_URL_TEMPLATE = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=%s";

	private final String apiKey;

	public GeminiClient() {
		this.apiKey = System.getenv("GEMINI_API_KEY");
		if (apiKey == null || apiKey.isBlank()) {
			throw new IllegalStateException(
					"GEMINI_API_KEY environment variable is not set. הגדר אותו ב-Run Configuration > Environment ב-Eclipse.");
		}
	}

	public String sendPrompt(String prompt) throws IOException {
		return sendPrompt("call", prompt);
	}

	/** kind מזהה את סוג הקריאה (treatment / debrief) במדידת הטוקנים. */
	public String sendPrompt(String kind, String prompt) throws IOException {
		JsonObject part = new JsonObject();
		part.addProperty("text", prompt);
		JsonArray parts = new JsonArray();
		parts.add(part);
		JsonObject content = new JsonObject();
		content.add("parts", parts);
		JsonArray contents = new JsonArray();
		contents.add(content);
		JsonObject payload = new JsonObject();
		payload.add("contents", contents);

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
			os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
		}

		int responseCode = conn.getResponseCode();
		InputStream responseStream = (responseCode >= 200 && responseCode <= 299) ? conn.getInputStream()
				: conn.getErrorStream();

		String response;
		try (Scanner scanner = new Scanner(responseStream, StandardCharsets.UTF_8)) {
			response = scanner.useDelimiter("\\A").hasNext() ? scanner.next() : "";
		}

		if (responseCode < 200 || responseCode > 299) {
			throw new IOException("שגיאה מהשרת (" + responseCode + "): " + response);
		}

		JsonObject jsonObject = JsonParser.parseString(response).getAsJsonObject();
		TokenMeter.record(kind, jsonObject);
		return jsonObject.getAsJsonArray("candidates").get(0).getAsJsonObject().getAsJsonObject("content")
				.getAsJsonArray("parts").get(0).getAsJsonObject().get("text").getAsString();
	}
}
