package bertil.orchestrator.utils;

import bertil.orchestrator.exceptions.BertilException;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

// Small helpers for the user's desktop, outside the server's own pages.
public abstract class DesktopUtil {

    // Opens the URL, such as "http://localhost:8085/", in the user's default browser; throws when this machine has no browser Java can open.
    public static void openInDefaultBrowser(String url) throws BertilException {
        // isDesktopSupported is checked first, since getDesktop throws without a desktop
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            throw new BertilException("Could not open \"" + url + "\", since Java can't open the default browser on this machine.");
        }
        // Java's own exception is turned into ours, with the URL that could not be opened in the message
        try {
            Desktop.getDesktop().browse(URI.create(url));
        } catch (IOException exception) {
            throw new BertilException("Could not open \"" + url + "\" in the default browser: " + exception.getMessage());
        }
    }

}
