package bertil.orchestrator;

import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.configuration.ConfigurationService;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.file.FileService;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.systemtray.SystemTrayService;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.TeamService;
import bertil.orchestrator.teamtemplate.TeamTemplateService;
import bertil.orchestrator.utils.DateUtil;
import bertil.orchestrator.utils.UUIDUtil;
import bertil.orchestrator.web.EndpointsService;
import bertil.orchestrator.web.StaticFileService;
import bertil.orchestrator.web.WebServerService;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

public class Main {

    // Creates every service by hand (no framework) and starts the web server; the arguments are not used. A missing or invalid configuration file, or a missing tray icon image, throws, which stops the server before it starts.
    public static void main(String[] args) throws BertilException {

        // A new random ID for this run of the server; LogService writes everything it logs to logs/<sessionID>.txt
        String sessionID = System.currentTimeMillis() + "_" + UUIDUtil.generate();

        LogService logService = new LogService(
                sessionID
        );

        logService.info(Main.class, "Starting Bertil Agent Orchestrator \"" + Version.VERSION + "\".");
        logService.info(Main.class, "Session ID is \"" + sessionID + "\".");

        ConfigurationService configurationService = new ConfigurationService(
                logService
        );

        Configuration configuration = configurationService.create();

        // Reads and writes files for the other services, such as the team templates
        FileService fileService = new FileService(
                logService
        );

        // The predefined teams in templates/teams/; a missing folder stops the server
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

        // The icon in the system tray; created before the endpoints, which show toasts through it, but not shown until the web server is up
        SystemTrayService systemTrayService = new SystemTrayService(
                configuration,
                logService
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

            // Ends every team the normal way first, which kills each member's running claude
            pool.endAll();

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
