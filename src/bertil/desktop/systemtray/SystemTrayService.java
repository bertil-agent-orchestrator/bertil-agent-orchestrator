package bertil.desktop.systemtray;

import bertil.desktop.Main;
import bertil.desktop.configuration.Configuration;
import bertil.desktop.exceptions.BadRequestException;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.log.LogService;
import bertil.desktop.utils.DesktopUtil;

import javax.imageio.ImageIO;
import java.awt.AWTException;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

// The server's icon in the system tray: a double click opens the web page, the right-click menu stops the server, and toasts are shown through it.
public class SystemTrayService {

    // The PNG shown as the icon, relative to the working directory like config/; it is also the page icon of the web server, so it lives in public/.
    private static final String ICON_PATH = "public/favicon.png";

    private final Configuration configuration;
    private final LogService logService;

    // The icon in the tray, or null when there is none (not started yet, or no system tray).
    // Volatile, since the main thread sets it while the web server's threads read it.
    private volatile TrayIcon trayIcon;

    // Takes the settings (the port in the URL) and the log; the icon is not shown until start() is called.
    public SystemTrayService(Configuration configuration, LogService logService) {
        this.configuration = configuration;
        this.logService = logService;
    }

    // Adds the icon to the system tray. Without a tray it only logs a warning, since the server works without the icon; a BertilException when the icon PNG can't be loaded, which stops the server before it starts.
    public void start() throws BertilException {

        if (!SystemTray.isSupported()) {
            this.logService.warning(SystemTrayService.class, "There is no system tray on this machine, so the server runs without an icon and can't show toasts.");
            return;
        }

        SystemTray systemTray = SystemTray.getSystemTray();

        // The PNG at the size the tray asks for; there is no fallback image, so a failure here stops the server
        Image image = loadImage(systemTray.getTrayIconSize());

        // The tooltip shows the name and the version, such as "Bertil Desktop v8", so the user can see which server is running when hovering over the icon
        TrayIcon icon = new TrayIcon(image, "Bertil Desktop v" + Main.VERSION, this.createMenu());

        // A mouse listener rather than an action listener, since an action is also sent when the user clicks a toast; a single click does nothing
        icon.addMouseListener(new MouseAdapter() {

            // Opens the web page on the second click of a left double click.
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1 && event.getClickCount() == 2) {
                    openWebPage();
                }
            }

        });

        try {
            systemTray.add(icon);
        } catch (AWTException exception) {
            this.logService.warning(SystemTrayService.class, "Could not add the icon to the system tray, so the server runs without it and can't show toasts: " + exception.getMessage());
            return;
        }

        // Only kept once it is in the tray, since an icon outside it can't show toasts
        this.trayIcon = icon;
        this.logService.info(SystemTrayService.class, "Added the icon to the system tray.");
    }

    // Shows a toast, the short notification in the bottom right corner of Windows, with the icon of its type; a BadRequestException (a 400) when there is no icon to show it through.
    public void showToast(String title, String text, ToastType type) throws BadRequestException {
        TrayIcon icon = this.trayIcon;
        if (icon == null) {
            throw new BadRequestException("The toast can't be shown, since the server has no icon in the system tray.");
        }
        icon.displayMessage(title, text, type.getValue());
    }

    // The right-click menu, with one option: Exit Bertil Desktop, which stops the server through the shutdown hook in Main, so every team is ended too.
    private PopupMenu createMenu() {
        MenuItem close = new MenuItem("Exit Bertil Desktop");
        close.addActionListener(event -> {
            this.logService.info(SystemTrayService.class, "Exit Bertil Desktop was chosen in the system tray.");
            System.exit(0);
        });
        PopupMenu menu = new PopupMenu();
        menu.add(close);
        return menu;
    }

    // Opens the server's start page in the default browser; a failure is logged, since there is nobody to answer.
    private void openWebPage() {
        try {
            DesktopUtil.openInDefaultBrowser("http://localhost:" + this.configuration.getWebserverPort() + "/");
        } catch (BertilException exception) {
            this.logService.exception(exception);
        }
    }

    // Reads the PNG at ICON_PATH and scales it to the tray's size; a BertilException when the file is missing or can't be read as an image.
    private static Image loadImage(Dimension size) throws BertilException {

        // Checked first, so a missing file gets its own clear message instead of a null image
        File file = new File(ICON_PATH);
        if (!file.isFile()) {
            BertilException exception = new BertilException("The icon file is missing.");
            exception.addMetadata("path", file.getAbsolutePath());
            throw exception;
        }

        // ImageIO returns null, rather than throwing, for a file it has no reader for
        BufferedImage original;
        try {
            original = ImageIO.read(file);
        } catch (IOException exception) {
            BertilException bertilException = new BertilException("The icon file could not be read.");
            bertilException.addMetadata("path", file.getAbsolutePath());
            bertilException.addMetadata("reason", exception.getMessage());
            throw bertilException;
        }
        if (original == null) {
            BertilException exception = new BertilException("The icon file is not a PNG or another image format that can be read.");
            exception.addMetadata("path", file.getAbsolutePath());
            throw exception;
        }

        return scaleImage(original, size);
    }

    // Scales the image down to the tray's size in steps of half, so each step is a small shrink and the result is smooth rather than aliased.
    private static BufferedImage scaleImage(BufferedImage original, Dimension size) {
        BufferedImage current = original;
        int width = original.getWidth();
        int height = original.getHeight();

        // Halve while one more halving still stays at or above the target, then finish with one step to the exact size
        while (width / 2 >= size.width && height / 2 >= size.height) {
            width /= 2;
            height /= 2;
            current = drawScaled(current, width, height);
        }
        return drawScaled(current, size.width, size.height);
    }

    // Draws the source into a new image of the given size with bicubic interpolation at render quality, keeping the transparency of the PNG.
    private static BufferedImage drawScaled(BufferedImage source, int width, int height) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = target.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return target;
    }

}
