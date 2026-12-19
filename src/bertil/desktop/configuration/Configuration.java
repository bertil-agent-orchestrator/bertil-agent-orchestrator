package bertil.desktop.configuration;

// Every setting of the server, created once at startup by ConfigurationService from the files in config/.
public class Configuration {

    // The port the web server listens on, such as 8085
    private final int webserverPort;

    // The one exact origin browsers may call this server from, such as "http://localhost:8085"
    private final String webserverCORSAllowedOrigin;

    // The folder static files are served from, relative to the working directory
    private final String webserverPublicFolder;

    // The model every agent runs with, such as "opus"
    private final String agentModelName;

    // The effort level every agent's model runs with, such as "high"
    private final String agentModelEffort;

    // The working directory the front-end suggests for a new team: the folder the server runs from, absolute, which is the project folder
    private final String defaultWorkingDirectory;

    // Takes every setting, so a Configuration is always complete; use ConfigurationService.create() to make one.
    public Configuration(
            int webserverPort,
            String webserverCORSAllowedOrigin,
            String webserverPublicFolder,
            String agentModelName,
            String agentModelEffort,
            String defaultWorkingDirectory
    ) {
        this.webserverPort = webserverPort;
        this.webserverCORSAllowedOrigin = webserverCORSAllowedOrigin;
        this.webserverPublicFolder = webserverPublicFolder;
        this.agentModelName = agentModelName;
        this.agentModelEffort = agentModelEffort;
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

    // The model every agent runs with, such as "opus".
    public String getAgentModelName() {
        return this.agentModelName;
    }

    // The effort level every agent's model runs with, such as "high".
    public String getAgentModelEffort() {
        return this.agentModelEffort;
    }

    // The working directory the front-end suggests for a new team, absolute.
    public String getDefaultWorkingDirectory() {
        return this.defaultWorkingDirectory;
    }

}
