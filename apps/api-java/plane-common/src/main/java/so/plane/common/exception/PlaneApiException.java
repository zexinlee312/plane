/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.exception;

import java.util.Collections;
import java.util.Map;
import org.springframework.http.HttpStatus;

public class PlaneApiException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;
    private final Map<String, Object> details;

    public PlaneApiException(HttpStatus status, String message) {
        this(status, message, null, Collections.emptyMap());
    }

    public PlaneApiException(HttpStatus status, String message, String errorCode) {
        this(status, message, errorCode, Collections.emptyMap());
    }

    public PlaneApiException(
            HttpStatus status, String message, String errorCode, Map<String, Object> details) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.details = details == null ? Collections.emptyMap() : Map.copyOf(details);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    public static PlaneApiException badRequest(String message) {
        return new PlaneApiException(HttpStatus.BAD_REQUEST, message);
    }

    public static PlaneApiException unauthorized(String message) {
        return new PlaneApiException(HttpStatus.UNAUTHORIZED, message);
    }

    public static PlaneApiException forbidden(String message) {
        return new PlaneApiException(HttpStatus.FORBIDDEN, message);
    }

    public static PlaneApiException notFound(String message) {
        return new PlaneApiException(HttpStatus.NOT_FOUND, message);
    }

    public static PlaneApiException conflict(String message) {
        return new PlaneApiException(HttpStatus.CONFLICT, message);
    }
}
