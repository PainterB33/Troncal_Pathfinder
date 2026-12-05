package com.troncalpathfinder.api;

public final class FavoriteForbiddenException extends RuntimeException {
    public FavoriteForbiddenException() {
        super("This favorite belongs to another account");
    }
}
