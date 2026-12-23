package bertil.orchestrator;

import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.configuration.ConfigurationService;
import bertil.orchestrator.desktopnotification.DesktopNotificationService;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.file.FileService;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.systemtray.SystemTrayService;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.TeamService;
import bertil.orchestrator.teamtemplate.TeamTemplate;
import bertil.orchestrator.teamtemplate.TeamTemplateService;
import bertil.orchestrator.utils.DateUtil;
import bertil.orchestrator.utils.UUIDUtil;
import bertil.orchestrator.web.EndpointsService;
import bertil.orchestrator.web.StaticFileService;
import bertil.orchestrator.web.WebServerService;

import org.apache.commons.lang3.exception.ExceptionUtils;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public class Main {

    // Created by start() as soon as it can, and read by main() when startup fails; null until then, when stderr is the only output
    private static LogService logService = null;

    // A new random ID for this run of the server; LogService writes everything it logs to logs/<sessionID>.txt
    private static final String SESSION_ID = System.currentTimeMillis() + "_" + UUIDUtil.generate();

    // Starts the server; the arguments are not used. Anything that goes wrong at startup (a missing or invalid configuration file, a broken team template, a missing tray icon image, the port already in use) is logged, shown in a popup and ends the JVM, so a half-started server never keeps running.
    public static void main(String[] args) {

        // On macOS, run as a background app, so AWT (the system tray icon) adds no "Java" Dock icon or menu bar; must be set before anything loads AWT, and other systems ignore it
        System.setProperty("apple.awt.UIElement", "true");

        // Throwable, not only BertilException, so an unexpected error is shown too instead of being lost when there is no console
        try {
            start();
        } catch (Throwable throwable) {
            onStartupFailed(throwable);
        }

    }

    // Logs a startup error to stderr and the log file, shows it in a popup unless there is no screen, and exits with 1; the shutdown hook, if it was registered, ends every team and kills any child process left.
    private static void onStartupFailed(Throwable throwable) {

        // stderr first, for the terminal, and the only output when LogService itself failed
        throwable.printStackTrace();

        // The BertilException overload includes its metadata in the log file
        if (logService != null) {
            if (throwable instanceof BertilException bertilException) {
                logService.exception(bertilException);
            } else {
                logService.exception(throwable);
            }
        }

        // No popup without a screen (SSH, a Linux server), where Swing would throw a HeadlessException; caught, so a failing popup never hides the original error
        if (!GraphicsEnvironment.isHeadless()) {
            try {
                String text = ExceptionUtils.getMessage(throwable);
                if (logService != null) {
                    text += "\n\nSee the log file for details:\n" + Path.of("logs", SESSION_ID + ".txt").toAbsolutePath();
                }
                // A dialog that is always on top, since a background app's popup on macOS could otherwise open behind other windows
                JDialog dialog = new JOptionPane(text, JOptionPane.ERROR_MESSAGE).createDialog(null, "Bertil Agent Orchestrator could not start");
                dialog.setAlwaysOnTop(true);
                dialog.setVisible(true);
                dialog.dispose();
            } catch (Throwable popupThrowable) {
                popupThrowable.printStackTrace();
            }
        }

        // Ends the JVM even when Undertow's non-daemon threads are already running
        System.exit(1);

    }

    // Creates every service by hand (no framework) and starts the web server. Throws if anything fails, which main() catches.
    private static void start() throws BertilException {

        logService = new LogService(
                SESSION_ID
        );

        logService.info(Main.class, "Starting Bertil Agent Orchestrator \"" + Version.VERSION + "\".");
        logService.info(Main.class, "Session ID is \"" + SESSION_ID + "\".");

        // Reads and writes files for the other services, such as the team templates
        FileService fileService = new FileService(
                logService
        );

        ConfigurationService configurationService = new ConfigurationService(
                logService,
                fileService
        );

        Configuration configuration = configurationService.create();

        // The predefined teams in team_templates/; a missing folder stops the server
        TeamTemplateService teamTemplateService = new TeamTemplateService(
                logService,
                fileService
        );

        // Every team lives here; created before the endpoints, which read and change the teams in it
        TeamPool pool = new TeamPool();

        // Runs the claude processes of every member; one is enough, since every prompt runs its own claude process
        bertil.claudewrapper.process.ProcessService claudeProcessService = new bertil.claudewrapper.process.ProcessService();

        // Creates teams and members with the standard settings, for the endpoints
        TeamService teamService = new TeamService(
                configuration,
                logService,
                pool,
                claudeProcessService
        );

        // Shows the toasts as windows of our own in the bottom right corner of the screen, the same on every operating system
        DesktopNotificationService desktopNotificationService = new DesktopNotificationService(
                logService
        );

        // The icon in the system tray; created before the endpoints, which show toasts through it, but not shown until the web server is up
        SystemTrayService systemTrayService = new SystemTrayService(
                configuration,
                logService,
                desktopNotificationService
        );

        EndpointsService endpointsService = new EndpointsService(
                configuration,
                logService,
                pool,
                teamService,
                teamTemplateService,
                systemTrayService
        );

        StaticFileService staticFileService = new StaticFileService(
                configuration,
                logService
        );

        // Runs when the JVM shuts down (Ctrl+C, closing the window, IntelliJ's stop button), but not on a hard kill such as "taskkill /F".
        // Registered before any member starts, so no claude process can start without the hook in place.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {

            // Logged first, so the log shows the server stopped on purpose
            logService.info(Main.class, "Shutdown hook initiated.");

            // Deletes every team the normal way first, which kills each member's running claude and its thread
            pool.deleteAllTeams();

            // Fail-safe for anything the pool missed: a child process does not die with the JVM on Windows, so a claude in the middle of a prompt would keep running (and using Claude) with nobody reading its answer.
            // descendants() includes the children's own children, such as the commands a claude was running.
            ProcessHandle.current().descendants().forEach(process -> {
                logService.warning(Main.class, "Stopping child process " + process.pid() + " (" + process.info().command().orElse("unknown command") + ").");
                process.destroyForcibly();
            });

        }));

        WebServerService webServerService = new WebServerService(
                configuration,
                logService,
                endpointsService,
                staticFileService
        );

        webServerService.start();

        // After the web server, so the page the icon opens is there when the icon is
        systemTrayService.start();

        // Every team template with autoCreate becomes a team now, after the web server, since its members' prompts call the server; a team that can't be created stops the server, like a broken template
        for (TeamTemplate template : teamTemplateService.getTemplates()) {
            if (template.autoCreate) {
                // Logged before, so a team that fails to be created is easy to tie to its template
                logService.info(Main.class, "Auto creating the team \"" + template.name + "\" from its team template, since its autoCreate is true.");
                teamService.createTeamFromTemplate(template);
            }
        }

        // Ticks once a minute, at the start of each minute, and runs every team's cron jobs that match it, in the user's local time.
        // A daemon thread, so it never keeps the JVM alive on shutdown.
        Thread cronJobsThread = new Thread(() -> {
            while (true) {
                // The next whole minute is worked out before sleeping and passed on as is, so a sleep that wakes a little early or late can't skip or repeat a minute
                LocalDateTime nextMinute = DateUtil.nowLocal().truncatedTo(ChronoUnit.MINUTES).plusMinutes(1);
                try {
                    Thread.sleep(Math.max(0, Duration.between(DateUtil.nowLocal(), nextMinute).toMillis()));
                } catch (InterruptedException exception) {
                    return;
                }
                // Caught, so one failing tick doesn't stop every later cron job
                try {
                    pool.triggerCronJobs(nextMinute);
                } catch (RuntimeException exception) {
                    logService.exception(exception);
                }
            }
        }, "Cron jobs");
        cronJobsThread.setDaemon(true);
        cronJobsThread.start();

        // Logged last, so it is the line the user sees once everything is up, with the address to open
        logService.info(Main.class, "Bertil Agent Orchestrator v" + Version.VERSION + " is started. Open the dashboard at " + WebServerService.getDashboardURL(configuration) + ".");

    }

}
