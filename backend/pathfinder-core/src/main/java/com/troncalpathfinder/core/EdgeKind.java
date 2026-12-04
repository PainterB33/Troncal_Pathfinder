package com.troncalpathfinder.core;

/** The two kinds of connections in the transit network. */
public enum EdgeKind {
    RIDE((byte) 0),
    TRANSFER((byte) 1);

    private final byte code;

    EdgeKind(byte code) {
        this.code = code;
    }

    byte code() {
        return code;
    }

    static EdgeKind fromCode(byte code) {
        return switch (code) {
            case 0 -> RIDE;
            case 1 -> TRANSFER;
            default -> throw new IllegalArgumentException("Unknown edge kind: " + code);
        };
    }
}
