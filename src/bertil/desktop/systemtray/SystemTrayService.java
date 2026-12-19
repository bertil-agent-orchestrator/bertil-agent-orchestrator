package bertil.desktop.systemtray;

import bertil.desktop.configuration.Configuration;
import bertil.desktop.exceptions.BadRequestException;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.log.LogService;
import bertil.desktop.utils.DesktopUtil;

import java.awt.AWTException;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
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

// The server's icon in the system tray: a double click opens the web page, the right-click menu stops the server, and toasts are shown through it.
public class SystemTrayService {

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

    // Adds the icon to the system tray. Without a tray it only logs a warning, since the server works without the icon.
    public void start() {

        if (!SystemTray.isSupported()) {
            this.logService.warning(SystemTrayService.class, "There is no system tray on this machine, so the server runs without an icon and can't show toasts.");
            return;
        }

        SystemTray systemTray = SystemTray.getSystemTray();

        TrayIcon icon = new TrayIcon(createImage(systemTray.getTrayIconSize()), "Bertil Desktop", this.createMenu());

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

    // The right-click menu, with one option: Kill, which stops the server through the shutdown hook in Main, so every team is ended too.
    private PopupMenu createMenu() {
        MenuItem kill = new MenuItem("Kill");
        kill.addActionListener(event -> {
            this.logService.info(SystemTrayService.class, "Kill was chosen in the system tray.");
            System.exit(0);
        });
        PopupMenu menu = new PopupMenu();
        menu.add(kill);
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

    // Draws the icon in code, so there is no image file to ship: a white "B" on a teal disc, in the size the tray asks for so it isn't scaled.
    private static Image createImage(Dimension size) {
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        graphics.setColor(new Color(0x00, 0x80, 0x80));
        graphics.fillOval(0, 0, size.width, size.height);

        // Centered by the letter's own measurements, so it fits whatever size the tray has
        graphics.setColor(Color.WHITE);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, size.height * 3 / 4));
        FontMetrics metrics = graphics.getFontMetrics();
        graphics.drawString("B", (size.width - metrics.stringWidth("B")) / 2, (size.height - metrics.getHeight()) / 2 + metrics.getAscent());

        graphics.dispose();
        return image;
    }

}
