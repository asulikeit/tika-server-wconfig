package kr.rootuser.apache.tika.server.wconfig.logic.impl;

public class TikaServerException extends Exception {
	
	private static final long serialVersionUID = 1948750772286612422L;

	public enum ErrorType {
		FILE_OPEN, PDF_PARSE, OCR_CONFIGURATION, OCR_EXECUTION
	}

	private final ErrorType type;

	public TikaServerException(ErrorType type, String message) {
		this(type, message, null);
	}

	public TikaServerException(ErrorType type, String message, Throwable cause) {
		super(message, cause);
		this.type = type;
	}

	public ErrorType getType() {
		return type;
	}
}
