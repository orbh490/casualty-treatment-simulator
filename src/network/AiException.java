package network;

import java.io.IOException;

/** תקלה מול Gemini עם קוד יציב (AiError) לתצוגה. */
public class AiException extends IOException {

	private final AiError error;

	public AiException(AiError error, String message) {
		super(message);
		this.error = error;
	}

	public AiError error() {
		return error;
	}
}
