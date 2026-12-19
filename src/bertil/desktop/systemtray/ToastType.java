package bertil.desktop.systemtray;

import bertil.desktop.exceptions.ControlledException;

import java.awt.TrayIcon;
import java.util.Arrays;

// What kind of message a toast is, which decides the icon Windows shows in it. Our own enum around Java's TrayIcon.MessageType, so only this package depends on AWT.
public enum ToastType {

    // A simple message, without an icon for its kind
    NONE(TrayIcon.MessageType.NONE),

    // An information message
    INFO(TrayIcon.MessageType.INFO),

    // A warning message
    WARNING(TrayIcon.MessageType.WARNING),

    // An error message
    ERROR(TrayIcon.MessageType.ERROR);

    private final TrayIcon.MessageType value;

    // Takes the AWT type it stands for.
    ToastType(TrayIcon.MessageType value) {
        this.value = value;
    }

    // The AWT type to show the toast with. Package-private, since only SystemTrayService talks to AWT.
    TrayIcon.MessageType getValue() {
        return this.value;
    }

    // The type with exactly that name, such as "INFO"; a ControlledException (a 400) that lists the valid names when there is none.
    public static ToastType fromName(String name) throws ControlledException {
        for (ToastType type : values()) {
            if (type.name().equals(name)) {
                return type;
            }
        }
        throw new ControlledException("The toast type must be one of " + Arrays.toString(values()) + ", not \"" + name + "\".");
    }

}
