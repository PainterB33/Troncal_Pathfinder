package com.troncalpathfinder.api;

public final class FavoriteNotFoundException extends RuntimeException {
    public FavoriteNotFoundException(long favoriteId) {
        super("Favorite " + favoriteId + " does not exist");
    }
}
