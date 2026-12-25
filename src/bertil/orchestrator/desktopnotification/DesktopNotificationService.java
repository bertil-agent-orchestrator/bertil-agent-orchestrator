package bertil.orchestrator.desktopnotification;

import bertil.orchestrator.atomic.AtomicString;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.team.Team;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;
import javax.swing.*;
import javax.swing.border.Border;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.util.ArrayList;
import java.util.List;

// Shows toasts as small windows of our own in the bottom right corner of the screen, stacked on top of each other, so they look and work the same on every operating system.
// A toast that isn't silent plays a short ping. A toast that isn't persistent closes by itself after a few seconds; a persistent one stays until the user clicks it. A click closes either kind.
public class DesktopNotificationService {

    // How wide a toast is, in pixels; its height follows from the wrapped text
    private static final int WIDTH = 420;

    // The space between the toasts and the edge of the screen, in pixels
    private static final int MARGIN = 16;

    // The space between two stacked toasts, in pixels
    private static final int GAP = 8;

    // The space between a toast's edge and its text, in pixels
    private static final int PADDING = 12;

    // How long a toast that isn't persistent stays, in milliseconds
    private static final int NON_PERSISTENT_DURATION_MS = 8000;

    // The font of the team name, title and body; Java falls back to its own when Arial isn't installed
    private static final String FONT_NAME = "Arial";
    private static final int TEAM_FONT_SIZE = 12;
    private static final int TITLE_FONT_SIZE = 16;
    private static final int BODY_FONT_SIZE = 14;

    // The ping: a tone and its fifth above, fading out, generated in code so it needs no sound file and sounds the same everywhere
    private static final float PING_SAMPLE_RATE = 44100f;
    private static final double PING_FREQUENCY_HZ = 880;
    private static final double PING_DURATION_SECONDS = 0.4;
    private static final double PING_VOLUME = 0.4;

    // The colors, light mode: a light background with dark text
    private static final Color BACKGROUND_COLOR = new Color(250, 250, 252);
    private static final Color BORDER_COLOR = new Color(200, 200, 208);
    private static final Color TEAM_COLOR = new Color(110, 110, 122);
    private static final Color TITLE_COLOR = new Color(20, 20, 24);
    private static final Color BODY_COLOR = new Color(60, 60, 68);

    private final LogService logService;

    // The toasts on the screen, from the bottom up. Only read and changed on Swing's event dispatch thread, so it needs no lock.
    private final List<JFrame> frames = new ArrayList<>();

    // Takes the log, where every toast shown is noted.
    public DesktopNotificationService(LogService logService) {
        this.logService = logService;
    }

    // Shows a toast with three lines, the name of the team it is from, the title and the text, above the ones already shown, with a ping unless it is silent; a persistent one stays until it is clicked.
    // Returns at once, since Swing builds it on its own thread. A BertilBadRequestException (a 400) on a machine without a screen, such as a server reached over SSH, where Swing can't open windows.
    // The title and text are checked first, so one that is too long gives a 400 and no toast; the team name was checked when the team got it.
    public void showToast(Team.TeamName teamName, ToastTitle title, ToastText text, boolean silent, boolean persistent) throws BertilBadRequestException {
        title.validate();
        text.validate();
        if (GraphicsEnvironment.isHeadless()) {
            throw new BertilBadRequestException("The toast can't be shown, since this machine has no screen.");
        }
        this.logService.info(DesktopNotificationService.class, "Showing a " + (silent ? "silent" : "sounding") + ", " + (persistent ? "persistent" : "non-persistent") + " toast from \"" + teamName + "\": " + title + ": " + text);
        SwingUtilities.invokeLater(() -> {
            this.addFrame(teamName.toString(), title.toString(), text.toString(), persistent);
            // Played when the toast appears. Not Toolkit.beep(), which macOS doesn't play for a background app
            if (!silent) {
                this.playPing();
            }
        });
    }

    // Creates the toast's window, adds it at the top of the stack, and closes it on a click, or after a while when it isn't persistent. Runs on the event dispatch thread.
    private void addFrame(String teamName, String title, String body, boolean persistent) {
        JFrame frame = createFrame(teamName, title, body);
        this.frames.add(frame);

        // A click anywhere on the toast closes it; the listener goes on every component, since the text areas take their own mouse events
        addMouseListenerToAll(frame.getContentPane(), new MouseAdapter() {

            // Closes the toast it was clicked on.
            @Override
            public void mouseClicked(MouseEvent event) {
                removeFrame(frame);
            }

        });

        // A Swing timer, so it fires on the event dispatch thread like everything else that touches the list
        if (!persistent) {
            Timer timer = new Timer(NON_PERSISTENT_DURATION_MS, event -> this.removeFrame(frame));
            timer.setRepeats(false);
            timer.start();
        }

        this.layoutFrames();
        frame.setVisible(true);
    }

    // Plays the ping without waiting for it; a machine without sound only gets a warning in the log, since the toast itself still shows.
    private void playPing() {
        try {
            byte[] samples = createPingSamples();
            Clip clip = AudioSystem.getClip();
            clip.open(new AudioFormat(PING_SAMPLE_RATE, 16, 1, true, false), samples, 0, samples.length);
            // Closed once it has played, so every ping frees its audio line
            clip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP) {
                    clip.close();
                }
            });
            clip.start();
        } catch (Exception exception) {
            this.logService.warning(DesktopNotificationService.class, "Could not play the toast's ping: " + exception.getMessage());
        }
    }

    // The ping as 16-bit mono little-endian samples: the tone and its fifth above, starting at full volume and fading out fast, like a small bell.
    private static byte[] createPingSamples() {
        int count = (int) (PING_SAMPLE_RATE * PING_DURATION_SECONDS);
        byte[] samples = new byte[count * 2];
        for (int i = 0; i < count; i++) {
            double time = i / PING_SAMPLE_RATE;
            double fade = Math.exp(-time * 10);
            double value = (Math.sin(2 * Math.PI * PING_FREQUENCY_HZ * time) * 0.7 + Math.sin(2 * Math.PI * PING_FREQUENCY_HZ * 1.5 * time) * 0.3) * fade * PING_VOLUME;
            short sample = (short) (value * Short.MAX_VALUE);
            samples[i * 2] = (byte) sample;
            samples[i * 2 + 1] = (byte) (sample >> 8);
        }
        return samples;
    }

    // Closes the toast and moves the ones above it down. Does nothing when it is already gone, such as when a toast is clicked just before its timer runs out.
    private void removeFrame(JFrame frame) {
        if (!this.frames.remove(frame)) {
            return;
        }
        frame.dispose();
        this.layoutFrames();
    }

    // Places every toast in the bottom right corner of the screen's usable area (without the taskbar or the menu bar), from the bottom up, in the order they were shown.
    private void layoutFrames() {
        Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int y = bounds.y + bounds.height - MARGIN;
        for (JFrame frame : this.frames) {
            y -= frame.getHeight();
            frame.setLocation(bounds.x + bounds.width - frame.getWidth() - MARGIN, y);
            y -= GAP;
        }
    }

    // A window without a title bar, always on top, that never takes the focus from what the user is typing in, with the team's name on top, the title in bold under it and then the body, each wrapped.
    private static JFrame createFrame(String teamName, String title, String body) {

        JFrame frame = new JFrame(title);
        frame.setUndecorated(true);
        // A utility window, so it gets no button of its own in the Windows taskbar
        frame.setType(Window.Type.UTILITY);
        frame.setAlwaysOnTop(true);
        frame.setFocusableWindowState(false);
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        // The text is as wide as the toast, without its border (1 pixel on each side) and padding
        int textWidth = WIDTH - 2 * PADDING - 2;

        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setBackground(BACKGROUND_COLOR);
        Border border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_COLOR),
                BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING)
        );
        panel.setBorder(border);

        // Text areas rather than labels, since a label reads text that starts with "<html>" as HTML, and the text comes from the team
        JTextArea teamArea = createTextArea(teamName, TEAM_COLOR, Font.PLAIN, TEAM_FONT_SIZE, textWidth);
        JTextArea titleArea = createTextArea(title, TITLE_COLOR, Font.BOLD, TITLE_FONT_SIZE, textWidth);
        JTextArea bodyArea = createTextArea(body, BODY_COLOR, Font.PLAIN, BODY_FONT_SIZE, textWidth);
        // The team name and the title share the top, since the layout has only one place there
        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setOpaque(false);
        header.add(teamArea, BorderLayout.NORTH);
        header.add(titleArea, BorderLayout.CENTER);
        panel.add(header, BorderLayout.NORTH);
        panel.add(bodyArea, BorderLayout.CENTER);

        frame.setContentPane(panel);
        frame.pack();
        // Exactly WIDTH wide, whatever pack() made of it, so the stack lines up
        frame.setSize(WIDTH, frame.getHeight());
        return frame;
    }

    // A text area that only shows the text, wrapped between words at the given width, so its preferred height fits the whole text.
    private static JTextArea createTextArea(String text, Color color, int style, int size, int width) {
        JTextArea area = new JTextArea(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setForeground(color);
        area.setFont(new Font(FONT_NAME, style, size));
        // Its width must be known before pack(), or the wrapped text's height can't be worked out
        area.setSize(new Dimension(width, Short.MAX_VALUE));
        return area;
    }

    // Adds the listener to the component and everything in it, with a hand cursor, so the whole toast shows that it can be clicked.
    private static void addMouseListenerToAll(Component component, MouseListener listener) {
        component.addMouseListener(listener);
        component.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                addMouseListenerToAll(child, listener);
            }
        }
    }

    // The title of a toast, such as "Team X needs you"; validate() checks its length, so a long one is refused rather than filling the screen.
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
            // The most characters a toast's title may have: 128, about four lines in the toast's window.
            return 128;
        }

    }

    // The text of a toast, such as a question for the user; validate() checks its length, so one long text can't fill the screen or the memory.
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
            // The most characters a toast's text may have: 512, about twelve lines in the toast's window.
            return 512;
        }

    }

}
