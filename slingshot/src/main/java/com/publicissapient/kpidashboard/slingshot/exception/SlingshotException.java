package com.publicissapient.kpidashboard.slingshot.exception;

/**
 * Raised when data for a single Slingshot project cannot be fetched (API failure, missing
 * connection/PAT). The batch step skips the affected project and continues with the others.
 */
public class SlingshotException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public SlingshotException(String message) {
		super(message);
	}

	public SlingshotException(String message, Throwable cause) {
		super(message, cause);
	}
}
