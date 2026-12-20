package bertil.orchestrator.configuration;

// Every setting of the server, created once at startup by ConfigurationService from the files in config/.
public class Configuration {

    // The port the web server listens on, such as 8085
    private final int webserverPort;

    // The one exact origin browsers may call this server from, such as "http://localhost:8085"
    private final String webserverCORSAllowedOrigin;

    // The folder static files are served from, relative to the working directory
    private final String webserverPublicFolder;

    // The token every endpoint call must send as "Authorization: Bearer <token>"; never sent back to a client
    private final String webserverAuthenticationToken;

    // The model every agent runs with, such as "opus"
    private final String agentModelName;

    // The effort level every agent's model runs with, such as "high"
    private final String agentModelEffort;

    // The most Claude turns an agent may take per prompt, such as 20; every tool call is a turn
    private final int agentMaxTurns;

    // The most one prompt of an agent may cost in whole US dollars, as Claude Code estimates it
    private final int agentMaxBudgetUSD;

    // The most turns a team runs for before it ends itself, a pass included
    private final int teamMaxTurns;

    // The default for how many of a team's members may work at the same time; every team sets its own when it is created
    private final int teamMaxConcurrentWorkers;

    // What reads new messages aloud on the team page (text-to-speech); "browser", the browser's own speech, is the only one so far
    private final String ttsEngine;

    // What the user is called, such as "Quacky McDuckface"; every member is told, so it knows who it works for
    private final String userName;

    // The working directory the front-end suggests for a new team: the folder the server runs from, absolute, which is the project folder
    private final String defaultWorkingDirectory;

    // Takes every setting, so a Configuration is always complete; use ConfigurationService.create() to make one.
    public Configuration(
            int webserverPort,
            String webserverCORSAllowedOrigin,
            String webserverPublicFolder,
            String webserverAuthenticationToken,
            String agentModelName,
            String agentModelEffort,
            int agentMaxTurns,
            int agentMaxBudgetUSD,
            int teamMaxTurns,
            int teamMaxConcurrentWorkers,
            String ttsEngine,
            String userName,
            String defaultWorkingDirectory
    ) {
        this.webserverPort = webserverPort;
        this.webserverCORSAllowedOrigin = webserverCORSAllowedOrigin;
        this.webserverPublicFolder = webserverPublicFolder;
        this.webserverAuthenticationToken = webserverAuthenticationToken;
        this.agentModelName = agentModelName;
        this.agentModelEffort = agentModelEffort;
        this.agentMaxTurns = agentMaxTurns;
        this.agentMaxBudgetUSD = agentMaxBudgetUSD;
        this.teamMaxTurns = teamMaxTurns;
        this.teamMaxConcurrentWorkers = teamMaxConcurrentWorkers;
        this.ttsEngine = ttsEngine;
        this.userName = userName;
        this.defaultWorkingDirectory = defaultWorkingDirectory;
    }

    // The port the web server listens on.
    public int getWebserverPort() {
        return this.webserverPort;
    }

    // The one exact origin browsers may call this server from.
    public String getWebserverCORSAllowedOrigin() {
        return this.webserverCORSAllowedOrigin;
    }

    // The folder static files are served from, relative to the working directory.
    public String getWebserverPublicFolder() {
        return this.webserverPublicFolder;
    }

    // The token every endpoint call must send as "Authorization: Bearer <token>".
    public String getWebserverAuthenticationToken() {
        return this.webserverAuthenticationToken;
    }

    // The model every agent runs with, such as "opus".
    public String getAgentModelName() {
        return this.agentModelName;
    }

    // The effort level every agent's model runs with, such as "high".
    public String getAgentModelEffort() {
        return this.agentModelEffort;
    }

    // The most Claude turns an agent may take per prompt.
    public int getAgentMaxTurns() {
        return this.agentMaxTurns;
    }

    // The most one prompt of an agent may cost, in whole US dollars.
    public int getAgentMaxBudgetUSD() {
        return this.agentMaxBudgetUSD;
    }

    // The most turns a team runs for before it ends itself.
    public int getTeamMaxTurns() {
        return this.teamMaxTurns;
    }

    // The default for how many of a team's members may work at the same time.
    public int getTeamMaxConcurrentWorkers() {
        return this.teamMaxConcurrentWorkers;
    }

    // What reads new messages aloud on the team page, such as "browser".
    public String getTTSEngine() {
        return this.ttsEngine;
    }

    // What the user is called, such as "Quacky McDuckface".
    public String getUserName() {
        return this.userName;
    }

    // The working directory the front-end suggests for a new team, absolute.
    public String getDefaultWorkingDirectory() {
        return this.defaultWorkingDirectory;
    }

}
