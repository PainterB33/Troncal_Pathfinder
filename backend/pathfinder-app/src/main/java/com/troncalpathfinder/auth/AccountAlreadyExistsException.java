package com.troncalpathfinder.auth;

public final class AccountAlreadyExistsException extends RuntimeException {
    public AccountAlreadyExistsException() {
        super("An account with this email already exists");
    }
}
