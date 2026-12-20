package bertil.orchestrator.utils;

import java.util.UUID;

public abstract class UUIDUtil {

    // Whether the text is a valid UUID; UUID.fromString throws for anything else, so that is caught and turned into false.
    public static boolean valid(String s) {
        try {
            UUID.fromString(s);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // A new random UUID, for example "3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11".
    public static String generate() {
        return UUID.randomUUID().toString();
    }

}
