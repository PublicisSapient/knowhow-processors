package com.publicissapient.kpidashboard.slingshot.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

	private static final String GENERIC_ERROR_MESSAGE = "An unexpected error occurred";

	/** Simple JSON error body. */
	public record ErrorResponse(String message) {}

	@ExceptionHandler(SlingshotException.class)
	public ResponseEntity<ErrorResponse> handleSlingshotException(SlingshotException exception) {
		log.error("Slingshot error: {}", exception.getMessage(), exception);
		return new ResponseEntity<>(
				new ErrorResponse(exception.getMessage()), HttpStatus.INTERNAL_SERVER_ERROR);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleGeneralException(Exception exception) {
		log.error("Unexpected error: {}", exception.getMessage(), exception);
		return new ResponseEntity<>(
				new ErrorResponse(GENERIC_ERROR_MESSAGE), HttpStatus.INTERNAL_SERVER_ERROR);
	}
}
