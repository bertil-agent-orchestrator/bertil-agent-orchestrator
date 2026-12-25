package bertil.orchestrator.configuration;

import java.nio.file.Path;

// Every setting of the server, created once at startup by ConfigurationService from config/base.yaml and config/secrets.yaml.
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

    // The secrets file the token is read from, which the warning about a missing token names
    private final Path tokenFile;

    // The most Claude turns an agent may take per prompt, such as 20; every tool call is a turn
    private final int agentMaxTurns;

    // The most one prompt of an agent may cost in whole US dollars, as Claude Code estimates it
    private final int agentMaxBudgetUSD;

    // The most turns a team takes without the user before it pauses, a pass included; the user's next message starts the count over
    private final int teamMaxTurns;

    // What reads new messages aloud on the team page (text-to-speech); "none" for no speech, "browser", the browser's own speech, or "elevenlabs"
    private final String ttsEngine;

    // How fast messages are read aloud, in percent of normal speed
    private final int ttsSpeed;

    // How loud messages are read aloud, in percent of normal volume
    private final int ttsVolume;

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
            Path tokenFile,
            int agentMaxTurns,
            int agentMaxBudgetUSD,
            int teamMaxTurns,
            String ttsEngine,
            int ttsSpeed,
            int ttsVolume,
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
        this.tokenFile = tokenFile;
        this.agentMaxTurns = agentMaxTurns;
        this.agentMaxBudgetUSD = agentMaxBudgetUSD;
        this.teamMaxTurns = teamMaxTurns;
        this.ttsEngine = ttsEngine;
        this.ttsSpeed = ttsSpeed;
        this.ttsVolume = ttsVolume;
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

    // The absolute path of the file the token is read from, which may not exist
    public Path getTokenFile() {
        return this.tokenFile;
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

    // What reads new messages aloud on the team page, such as "browser".
    public String getTTSEngine() {
        return this.ttsEngine;
    }

    // How fast messages are read aloud, in percent of normal speed.
    public int getTTSSpeed() {
        return this.ttsSpeed;
    }

    // How loud messages are read aloud, in percent of normal volume.
    public int getTTSVolume() {
        return this.ttsVolume;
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
