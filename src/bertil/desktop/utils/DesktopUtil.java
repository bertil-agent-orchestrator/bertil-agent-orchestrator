package bertil.desktop.utils;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

// Small helpers for the user's desktop, outside the server's own pages.
public abstract class DesktopUtil {

    // Opens the URL, such as "http://localhost:8085/", in the user's default browser; throws when this machine has no browser Java can open.
    public static void openInDefaultBrowser(String url) throws IOException {
        // isDesktopSupported is checked first, since getDesktop throws without a desktop
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            throw new IOException("Could not open \"" + url + "\", since Java can't open the default browser on this machine.");
        }
        Desktop.getDesktop().browse(URI.create(url));
    }

}
