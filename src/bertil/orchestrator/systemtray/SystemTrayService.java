package bertil.orchestrator.systemtray;

import bertil.orchestrator.Version;
import bertil.orchestrator.atomic.AtomicString;
import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.utils.DesktopUtil;
import bertil.orchestrator.web.WebServerService;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

// The server's icon in the system tray: a double click opens the dashboard, the right-click menu stops the server, and toasts are shown through it.
public class SystemTrayService {

    // The title of a toast, such as "Team X needs you"; validate() checks its length, so a long one is refused rather than shown cut off.
    public static class ToastTitle extends AtomicString {

        // Takes the title of the toast, as the request sent it.
        public ToastTitle(String value) {
            super(value);
        }

        // The fewest characters the title may have.
        @Override
        public int getMinLength() {
            // The fewest characters a toast's title may have: 0, since 3 would refuse a short title such as "OK"; a blank one is refused by validate() and by create-toast's RequestData.getOptionalPostData.
            return 1;
        }

        // The most characters the title may have.
        @Override
        public int getMaxLength() {
            // The most characters a toast's title may have: 63, since NOTIFYICONDATA's szInfoTitle is a 64-element array (shellapi.h) and one element is the terminating null.
            return 63;
        }

    }

    // The text of a toast, such as a question for the user; validate() checks its length, so one long text can't fill the notification or the memory.
    public static class ToastText extends AtomicString {

        // Takes the text of the toast, as the request sent it.
        public ToastText(String value) {
            super(value);
        }

        // The fewest characters the text may have.
        @Override
        public int getMinLength() {
            return 1;
        }

        // The most characters the text may have.
        @Override
        public int getMaxLength() {
            // The most characters a toast's text may have: 255, since NOTIFYICONDATA's szInfo is a 256-element array (shellapi.h) and one element is the terminating null.
            return 255;
        }

    }

    // The PNG shown as the icon, relative to the working directory like config/; not in public/, since the web pages have their own icon.
    private static final String ICON_PATH = "assets/images/system_tray_icon.png";

    private final Configuration configuration;
    private final LogService logService;

    // The icon in its original size; start() scales it to the tray's
    private final BufferedImage image;

    // The icon in the tray, or null when there is none (not started yet, or no system tray).
    // Volatile, since the main thread sets it while the web server's threads read it.
    private volatile TrayIcon trayIcon;

    // Takes the settings (the port in the URL) and the log; the icon is not shown until start() is called.
    // The PNG is read here already, before the web server runs, so a missing or broken file stops the whole program: once the web server is up, its threads would keep it running. There is no fallback image.
    public SystemTrayService(Configuration configuration, LogService logService) throws BertilException {
        this.configuration = configuration;
        this.logService = logService;
        this.image = loadImage();
    }

    // Adds the icon to the system tray. Without a tray it only logs a warning, since the server works without the icon.
    public void start() {

        if (!SystemTray.isSupported()) {
            this.logService.warning(SystemTrayService.class, "There is no system tray on this machine, so the server runs without an icon and can't show toasts.");
            return;
        }

        SystemTray systemTray = SystemTray.getSystemTray();

        // The PNG at the size the tray asks for
        Image scaledImage = scaleImage(this.image, systemTray.getTrayIconSize());

        // The tooltip shows the name and the version, such as "Bertil Agent Orchestrator v9", so the user can see which server is running when hovering over the icon
        TrayIcon icon = new TrayIcon(scaledImage, "Bertil Agent Orchestrator v" + Version.VERSION, this.createMenu());

        // A mouse listener rather than an action listener, since an action is also sent when the user clicks a toast; a single click does nothing
        icon.addMouseListener(new MouseAdapter() {

            // Opens the dashboard on the second click of a left double click.
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1 && event.getClickCount() == 2) {
                    openDashboard();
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

    // Shows a toast, the short notification in the bottom right corner of Windows, with the icon of its type; a BertilBadRequestException (a 400) when the title or text is too long, or there is no icon to show it through.
    public void showToast(ToastTitle title, ToastText text, ToastType type) throws BertilBadRequestException {
        // Both are checked before anything is shown, so a title or text that is too long gives a 400 and no toast
        title.validate();
        text.validate();
        TrayIcon icon = this.trayIcon;
        if (icon == null) {
            throw new BertilBadRequestException("The toast can't be shown, since the server has no icon in the system tray.");
        }
        icon.displayMessage(title.toString(), text.toString(), type.getValue());
    }

    // The icon's menu (right click on Windows, any click on macOS): Open dashboard, a divider, then Exit, which stops the server through the shutdown hook in Main, so every team is ended too.
    private PopupMenu createMenu() {

        // Also in the menu, since on macOS the first click opens the menu, so a double click never reaches the icon
        MenuItem open = new MenuItem("Open dashboard");
        open.addActionListener(event -> openDashboard());

        MenuItem close = new MenuItem("Exit");
        close.addActionListener(event -> {
            this.logService.info(SystemTrayService.class, "Exit was chosen in the system tray.");
            System.exit(0);
        });

        PopupMenu menu = new PopupMenu();
        menu.add(open);
        menu.addSeparator();
        menu.add(close);
        return menu;
    }

    // Opens the dashboard in the default browser; a failure is logged, since there is nobody to answer.
    private void openDashboard() {
        try {
            DesktopUtil.openInDefaultBrowser(WebServerService.getDashboardURL(this.configuration));
        } catch (BertilException exception) {
            this.logService.exception(exception);
        }
    }

    // Reads the PNG at ICON_PATH; a BertilException when the file is missing or can't be read as an image.
    private static BufferedImage loadImage() throws BertilException {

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

        return original;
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
