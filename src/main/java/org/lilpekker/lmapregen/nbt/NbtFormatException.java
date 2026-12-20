package org.lilpekker.lmapregen.nbt;

import java.io.IOException;

public class NbtFormatException extends IOException {

    public NbtFormatException(String message) {
        super(message);
    }

    public NbtFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
