package com.runb.api.exception;

import com.runb.api.response.DataResponse;
import com.runb.api.response.ResponseDTO;
import com.runb.api.response.StatusCode;
import com.runb.api.response.StatusResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<StatusResponse> handleBadRequest(BadRequestException e) {
        StatusResponse response = StatusResponse.of(400, e);
        log.error(String.valueOf(e));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<StatusResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        String errorMessage = e.getBindingResult().getAllErrors().isEmpty() ?
            "Invalid arguments" :
            e.getBindingResult().getAllErrors().getFirst().getDefaultMessage();
        StatusResponse response = StatusResponse.of(400, errorMessage);
        log.error(errorMessage);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<StatusResponse> handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException e) {
        String parameterName = e.getName();
        String parameterType = e.getRequiredType() != null ? e.getRequiredType().getSimpleName() : "unknown";
        String value = e.getValue() != null ? e.getValue().toString() : "null";
        String message = String.format("Parameter '%s' with value '%s' could not be converted to type '%s'", parameterName, value, parameterType);

        StatusResponse response = StatusResponse.of(400, message);
        log.error(message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<StatusResponse> handleMissingParam(MissingServletRequestParameterException e) {
        StatusResponse response = StatusResponse.of(400, "Required parameter not found.");
        log.error("Required parameter not found.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<StatusResponse> handleMissingHeader(MissingRequestHeaderException e) {
        StatusResponse response = StatusResponse.of(400, "Required header '" + e.getHeaderName() + "' not found.");
        log.error("Required header '{}' not found.", e.getHeaderName());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<StatusResponse> handleMessageNotReadable(HttpMessageNotReadableException e) {
        StatusResponse response = StatusResponse.of(400, "Message format is incorrect.");
        log.error("Message format is incorrect: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<StatusResponse> handleUnauthorized(UnauthorizedException e) {
        StatusResponse response = StatusResponse.of(401, e);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<StatusResponse> handleForbidden(ForbiddenException e) {
        StatusResponse response = StatusResponse.of(403, e);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<StatusResponse> handleNotFound(NotFoundException e) {
        StatusResponse response = StatusResponse.of(404, e);
        log.error(String.valueOf(e));
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    // data 가 있으면 { code, message, data } 모양으로, 없으면 기존처럼 { code, message } 로 내려준다
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ResponseDTO> handleConflict(ConflictException e) {
        ResponseDTO response = e.getData() == null
                ? StatusResponse.of(409, e)
                : DataResponse.of(StatusCode.CONFLICT, e.getMessage(), e.getData());
        log.error(String.valueOf(e));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<StatusResponse> handleTooManyRequests(TooManyRequestsException e) {
        StatusResponse response = StatusResponse.of(StatusCode.TOO_MANY_REQUESTS, e);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(response);
    }

    @ExceptionHandler(BadGatewayException.class)
    public ResponseEntity<StatusResponse> handleBadGateway(BadGatewayException e) {
        StatusResponse response = StatusResponse.of(StatusCode.BAD_GATEWAY, e);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(response);
    }

    @ExceptionHandler(ServerException.class)
    public ResponseEntity<StatusResponse> handleServer(ServerException e) {
        StatusResponse response = StatusResponse.of(500, e);
        log.error("Server exception", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<StatusResponse> handleRuntime(RuntimeException e) {
        StatusResponse response = StatusResponse.of(500, e);
        log.error("Unhandled exception", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

}
