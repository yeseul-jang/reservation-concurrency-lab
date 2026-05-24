package io.reservation.system.common.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    SLOT_NOT_FOUND(HttpStatus.NOT_FOUND, "SLOT_NOT_FOUND", "Slot not found"),
    NO_REMAINING_CAPACITY(HttpStatus.CONFLICT, "NO_REMAINING_CAPACITY", "No remaining capacity"),
    DUPLICATE_RESERVATION(HttpStatus.CONFLICT, "DUPLICATE_RESERVATION", "Reservation already exists"),
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Invalid request"),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "Internal server error"),
    CONFLICT_RESERVATION(HttpStatus.CONFLICT, "CONFLICT_RESERVATION","Reservation conflict, please try again");

    private final HttpStatus status;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
