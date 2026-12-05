package com.troncalpathfinder.api;

import com.troncalpathfinder.auth.AccountAlreadyExistsException;
import com.troncalpathfinder.auth.InvalidCredentialsException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public final class ApiExceptionHandler {
    @ExceptionHandler(StationNotFoundException.class)
    public ResponseEntity<ProblemDetail> stationNotFound(StationNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "STATION_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler({InvalidRequestException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ProblemDetail> invalidRequest(Exception exception) {
        String detail = exception instanceof InvalidRequestException
                ? exception.getMessage() : "Request body must be valid JSON matching the route request schema";
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", detail);
    }

    @ExceptionHandler(AlgorithmMismatchException.class)
    public ResponseEntity<ProblemDetail> algorithmMismatch(AlgorithmMismatchException exception) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "ALGORITHM_MISMATCH",
                "Dijkstra and A* returned different reachability or route costs");
    }

    @ExceptionHandler(AccountAlreadyExistsException.class)
    public ResponseEntity<ProblemDetail> accountAlreadyExists(AccountAlreadyExistsException exception) {
        return problem(HttpStatus.CONFLICT, "EMAIL_TAKEN", exception.getMessage());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ProblemDetail> invalidCredentials(InvalidCredentialsException exception) {
        return problem(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", exception.getMessage());
    }

    @ExceptionHandler(FavoriteForbiddenException.class)
    public ResponseEntity<ProblemDetail> favoriteForbidden(FavoriteForbiddenException exception) {
        return problem(HttpStatus.FORBIDDEN, "FAVORITE_FORBIDDEN", exception.getMessage());
    }

    @ExceptionHandler(FavoriteNotFoundException.class)
    public ResponseEntity<ProblemDetail> favoriteNotFound(FavoriteNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "FAVORITE_NOT_FOUND", exception.getMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setTitle(status.getReasonPhrase());
        body.setProperty("code", code);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }
}
