package bertil.orchestrator.configuration;

// Every setting of the server, created once at startup by ConfigurationService from the files in config/.
public class Configuration {

    // The port the web server listens on, such as 8085
    private final int webserverPort;

    // The IPv4 address the web server binds to, "0.0.0.0" for every network interface
    private final String webserverBindIP;

    // The one exact origin browsers may call this server from, such as "http://localhost:8085"
    private final String webserverCORSAllowedOrigin;

    // The folder static files are served from, relative to the working directory
    private final String webserverPublicFolder;

    // The token every endpoint call must send as "Authorization: Bearer <token>"; never sent back to a client
    private final String webserverAuthenticationToken;

    // The most Claude turns an agent may take per prompt, such as 20; every tool call is a turn
    private final int agentMaxTurns;

    // The most one prompt of an agent may cost in whole US dollars, as Claude Code estimates it
    private final int agentMaxBudgetUSD;

    // The most turns a team takes without the user before it pauses, a pass included; the user's next message starts the count over
    private final int teamMaxTurns;

    // The default for how many of a team's members may work at the same time; every team sets its own when it is created
    private final int teamMaxConcurrentWorkers;

    // What reads new messages aloud on the team page (text-to-speech); "none" for no speech, "browser", the browser's own speech, or "elevenlabs"
    private final String ttsEngine;

    // How fast messages are read aloud, in percent of normal speed
    private final int ttsSpeed;

    // What the user is called, such as "Quacky McDuckface"; every member is told, so it knows who it works for
    private final String userName;

    // The ElevenLabs API key, "" for none; sent to the front-end by get-settings, never logged
    private final String elevenLabsKey;

    // The ID of the ElevenLabs voice the front-end speaks with, "" for none
    private final String elevenLabsVoiceID;

    // The working directory the front-end suggests for a new team: the folder the server runs from, absolute, which is the project folder
    private final String defaultWorkingDirectory;

    // Takes every setting, so a Configuration is always complete; use ConfigurationService.create() to make one.
    public Configuration(
            int webserverPort,
            String webserverBindIP,
            String webserverCORSAllowedOrigin,
            String webserverPublicFolder,
            String webserverAuthenticationToken,
            int agentMaxTurns,
            int agentMaxBudgetUSD,
            int teamMaxTurns,
            int teamMaxConcurrentWorkers,
            String ttsEngine,
            int ttsSpeed,
            String userName,
            String elevenLabsKey,
            String elevenLabsVoiceID,
            String defaultWorkingDirectory
    ) {
        this.webserverPort = webserverPort;
        this.webserverBindIP = webserverBindIP;
        this.webserverCORSAllowedOrigin = webserverCORSAllowedOrigin;
        this.webserverPublicFolder = webserverPublicFolder;
        this.webserverAuthenticationToken = webserverAuthenticationToken;
        this.agentMaxTurns = agentMaxTurns;
        this.agentMaxBudgetUSD = agentMaxBudgetUSD;
        this.teamMaxTurns = teamMaxTurns;
        this.teamMaxConcurrentWorkers = teamMaxConcurrentWorkers;
        this.ttsEngine = ttsEngine;
        this.ttsSpeed = ttsSpeed;
        this.userName = userName;
        this.elevenLabsKey = elevenLabsKey;
        this.elevenLabsVoiceID = elevenLabsVoiceID;
        this.defaultWorkingDirectory = defaultWorkingDirectory;
    }

    // The port the web server listens on.
    public int getWebserverPort() {
        return this.webserverPort;
    }

    // The IPv4 address the web server binds to.
    public String getWebserverBindIP() {
        return this.webserverBindIP;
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

    // The most Claude turns an agent may take per prompt.
    public int getAgentMaxTurns() {
        return this.agentMaxTurns;
    }

    // The most one prompt of an agent may cost, in whole US dollars.
    public int getAgentMaxBudgetUSD() {
        return this.agentMaxBudgetUSD;
    }

    // The most turns a team takes without the user before it pauses.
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

    // How fast messages are read aloud, in percent of normal speed.
    public int getTTSSpeed() {
        return this.ttsSpeed;
    }

    // What the user is called, such as "Quacky McDuckface".
    public String getUserName() {
        return this.userName;
    }

    // The ElevenLabs API key, "" for none.
    public String getTTSElevenLabsKey() {
        return this.elevenLabsKey;
    }

    // The ID of the ElevenLabs voice, "" for none.
    public String getTTSElevenLabsVoiceID() {
        return this.elevenLabsVoiceID;
    }

    // The working directory the front-end suggests for a new team, absolute.
    public String getDefaultWorkingDirectory() {
        return this.defaultWorkingDirectory;
    }

}
