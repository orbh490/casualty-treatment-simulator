package network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

import org.junit.jupiter.api.Test;

/** B6: מיפוי חריגות לקוד שגיאה יציב. */
class AiErrorTest {

	@Test
	void mapsExceptionsToStableCodes() {
		assertEquals(AiError.RATE_LIMIT, AiError.from(new GeminiClient.RateLimitException("quota")));
		assertEquals(AiError.BUSY, AiError.from(new AiException(AiError.BUSY, "503")));
		assertEquals(AiError.NO_KEY, AiError.from(new IllegalStateException("GEMINI_API_KEY environment variable is not set")));
		assertEquals(AiError.NETWORK, AiError.from(new UnknownHostException("generativelanguage.googleapis.com")));
		assertEquals(AiError.NETWORK, AiError.from(new IOException("wrapped", new SocketTimeoutException("read"))));
		assertEquals(AiError.OTHER, AiError.from(new IOException("bad json")));
	}

	@Test
	void retryDelayIsReadFromTheServerHint() {
		assertEquals(17_000, GeminiClient.retryDelayMs("{\"retryDelay\": \"17s\"}"));
		assertEquals(5_000, GeminiClient.retryDelayMs("no hint"));
	}
}
