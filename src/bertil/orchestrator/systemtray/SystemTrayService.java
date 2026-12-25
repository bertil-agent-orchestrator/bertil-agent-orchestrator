package bertil.orchestrator.systemtray;

import bertil.orchestrator.Version;
import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.desktopnotification.DesktopNotificationService;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.utils.DesktopUtil;
import bertil.orchestrator.web.WebServerService;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

// The server's icon in the system tray: a double click opens the dashboard and the menu stops the server. Toasts are shown through it, by DesktopNotificationService, so they work without a tray too.
public class SystemTrayService {

    // The PNG shown as the icon, relative to the working directory like config/; not in public/, since the web pages have their own icon.
    private static final String ICON_PATH = "assets/images/system_tray_icon.png";

    private final Configuration configuration;
    private final LogService logService;

    // Shows the toasts, as windows of our own
    private final DesktopNotificationService desktopNotificationService;

    // The icon in its original size; start() scales it to the tray's
    private final BufferedImage image;

    // Takes the settings (the port in the URL), the log and the service that shows the toasts; the icon is not shown until start() is called.
    // The PNG is read here already, before the web server runs, so a missing or broken file stops the whole program: once the web server is up, its threads would keep it running. There is no fallback image.
    public SystemTrayService(Configuration configuration, LogService logService, DesktopNotificationService desktopNotificationService) throws BertilException {
        this.configuration = configuration;
        this.logService = logService;
        this.desktopNotificationService = desktopNotificationService;
        this.image = loadImage();
    }

    // Adds the icon to the system tray. Without a tray it only logs a warning, since the server works without the icon.
    public void start() {

        if (!SystemTray.isSupported()) {
            this.logService.warning(SystemTrayService.class, "There is no system tray on this machine, so the server runs without an icon.");
            return;
        }

        SystemTray systemTray = SystemTray.getSystemTray();

        // The PNG at the size the tray asks for
        Image scaledImage = scaleImage(this.image, systemTray.getTrayIconSize());

        // The tooltip shows the name and the version, such as "Bertil Agent Orchestrator v9", so the user can see which server is running when hovering over the icon
        TrayIcon icon = new TrayIcon(scaledImage, "Bertil Agent Orchestrator v" + Version.VERSION, this.createMenu());

        // A mouse listener rather than an action listener, since an action is also sent when the user clicks one of the tray's own notifications; a single click does nothing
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
            this.logService.warning(SystemTrayService.class, "Could not add the icon to the system tray, so the server runs without it: " + exception.getMessage());
            return;
        }

        this.logService.info(SystemTrayService.class, "Added the icon to the system tray.");
    }

    // Shows a toast in the bottom right corner of the screen, with the system's alert sound unless it is silent; a persistent one stays until the user clicks it, any other closes by itself after a few seconds.
    // A BertilBadRequestException (a 400) when the title or text is too long, or the machine has no screen.
    public void showToast(Team.TeamName teamName, DesktopNotificationService.ToastTitle title, DesktopNotificationService.ToastText text, boolean silent, boolean persistent) throws BertilBadRequestException {
        this.desktopNotificationService.showToast(teamName, title, text, silent, persistent);
    }

    // The icon's menu (right click on Windows, any click on macOS): Open dashboard, a divider, then Exit, which stops the server through the shutdown hook in Main, so every team is deleted too.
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
