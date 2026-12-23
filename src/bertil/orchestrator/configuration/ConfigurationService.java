package bertil.orchestrator.configuration;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.utils.NetworkUtil;
import bertil.orchestrator.utils.YAMLUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

// Builds the Configuration from config/base.yaml, relative to the working directory.
public class ConfigurationService {

    // The one file all the settings are in
    private static final Path CONFIG_FILE = Path.of("config", "base.yaml");

    // The text-to-speech engines: none at all, the browser's own speech, or ElevenLabs
    private static final String TTS_ENGINE_NONE = "none";
    private static final String TTS_ENGINE_BROWSER = "browser";
    private static final String TTS_ENGINE_ELEVENLABS = "elevenlabs";

    // The slowest and fastest text-to-speech speeds allowed, in percent of normal speed
    private static final int TTS_SPEED_MIN = 50;
    private static final int TTS_SPEED_MAX = 200;

    // The quietest and loudest text-to-speech volumes allowed, in percent of normal volume
    private static final int TTS_VOLUME_MIN = 10;
    private static final int TTS_VOLUME_MAX = 100;

    private final LogService logService;

    // Takes the LogService, so it is clear in the log which settings were loaded.
    public ConfigurationService(LogService logService) {
        this.logService = logService;
    }

    // Reads and checks every setting and returns a complete Configuration; throws if the file is missing, empty or invalid, so the server never starts half configured.
    public Configuration create() throws BertilException {

        ConfigurationFile file = readFile();

        // Every group is required, so a missing one is reported by name instead of as a null pointer
        ConfigurationFile.Webserver webserver = requireGroup(file.webserver, "webserver");
        ConfigurationFile.Agent agent = requireGroup(file.agent, "agent");
        ConfigurationFile.Team team = requireGroup(file.team, "team");
        ConfigurationFile.TTS tts = requireGroup(file.tts, "tts");
        ConfigurationFile.ElevenLabs elevenlabs = requireGroup(tts.elevenlabs, "tts.elevenlabs");
        ConfigurationFile.User user = requireGroup(file.user, "user");

        Configuration configuration = new Configuration(
                checkPort(webserver.port, "webserver.port"),
                checkIPv4(webserver.bindIP, "webserver.bindIP"),
                checkOrigin(webserver.corsAllowedOrigin, "webserver.corsAllowedOrigin"),
                checkText(webserver.publicFolder, "webserver.publicFolder", false),
                // The token may be empty, which turns the check off, and is never logged
                checkText(webserver.authenticationToken, "webserver.authenticationToken", true),
                checkPositiveInteger(agent.maxTurns, "agent.maxTurns"),
                checkPositiveInteger(agent.maxBudgetUSD, "agent.maxBudgetUSD"),
                checkPositiveInteger(team.maxTurns, "team.maxTurns"),
                checkTTSEngine(tts.engine, "tts.engine"),
                checkTTSSpeed(tts.speed, "tts.speed"),
                checkTTSVolume(tts.volume, "tts.volume"),
                checkText(user.name, "user.name", false),
                // Both may be empty, for running without ElevenLabs; the key is never logged
                checkText(elevenlabs.key, "tts.elevenlabs.key", true),
                checkText(elevenlabs.voiceID, "tts.elevenlabs.voiceID", true),
                // Not a setting: the folder the server runs from, which is the project folder (start.bat changes to it first), absolute
                Path.of("").toAbsolutePath().toString()
        );

        // Logs what the server runs with, except the token and the ElevenLabs key, which are only said to be set or not
        this.logService.info(ConfigurationService.class, "Configuration loaded from \"" + CONFIG_FILE + "\": web server port " + configuration.getWebserverPort()
                + ", bind IP \"" + configuration.getWebserverBindIP() + "\""
                + ", public folder \"" + configuration.getWebserverPublicFolder() + "\", CORS origin \"" + configuration.getWebserverCORSAllowedOrigin()
                + "\", authentication token " + (configuration.getWebserverAuthenticationToken().isEmpty() ? "not set" : "set [REDACTED]")
                + ", agent max turns " + configuration.getAgentMaxTurns() + ", agent max budget " + configuration.getAgentMaxBudgetUSD()
                + " USD, team max turns " + configuration.getTeamMaxTurns()
                + ", tts engine \"" + configuration.getTTSEngine() + "\", tts speed " + configuration.getTTSSpeed() + " percent, tts volume " + configuration.getTTSVolume() + " percent, user name \"" + configuration.getUserName()
                + "\", ElevenLabs key " + (configuration.getTTSElevenLabsKey().isEmpty() ? "not set" : "set [REDACTED]")
                + ", ElevenLabs voice ID \"" + configuration.getTTSElevenLabsVoiceID() + "\".");

        return configuration;
    }

    // Reads and parses config/base.yaml; throws when it is missing, unreadable, empty or not valid YAML for the ConfigurationFile.
    private ConfigurationFile readFile() throws BertilException {

        // Fail fast: the file is required
        if (!Files.isRegularFile(CONFIG_FILE)) {
            throw new BertilException("The configuration file \"" + CONFIG_FILE + "\" does not exist.");
        }

        String yaml;
        try {
            yaml = Files.readString(CONFIG_FILE, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new BertilException("Could not read the configuration file \"" + CONFIG_FILE + "\".");
        }

        ConfigurationFile file;
        try {
            file = YAMLUtil.parse(yaml, ConfigurationFile.class);
        } catch (BertilException exception) {
            throw new BertilException("The configuration file \"" + CONFIG_FILE + "\" is not valid: " + exception.getMessage());
        }
        // SnakeYAML gives null for a file with nothing but comments
        if (file == null) {
            throw new BertilException("The configuration file \"" + CONFIG_FILE + "\" is empty.");
        }
        return file;
    }

    // The group itself, or a BertilException naming it when the file has none.
    private <T> T requireGroup(T group, String name) throws BertilException {
        if (group == null) {
            throw new BertilException("The configuration file \"" + CONFIG_FILE + "\" has no \"" + name + "\" group.");
        }
        return group;
    }

    // The trimmed text of a setting; throws when it is missing or, unless allowBlank, blank. The value is not echoed, since it may be the token.
    private String checkText(String value, String name, boolean allowBlank) throws BertilException {
        if (value == null || (!allowBlank && value.isBlank())) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" has no value.");
        }
        return value.trim();
    }

    // The value as a TCP port, 1 to 65535; anything else throws, so the server never starts on a port nobody asked for.
    private int checkPort(Integer value, String name) throws BertilException {
        // A missing port is as invalid as one outside the TCP range
        if (value == null || value < 1 || value > 65535) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" must be a port from 1 to 65535, such as 8085, not \"" + value + "\".");
        }
        return value;
    }

    // The value as one IPv4 address; anything else, such as a host name, throws, so the server only listens where the user said.
    private String checkIPv4(String value, String name) throws BertilException {
        String ip = value == null ? "" : value.trim();
        if (!NetworkUtil.isIPv4(ip)) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" must be one IPv4 address, such as \"127.0.0.1\" or \"0.0.0.0\", not \"" + value + "\".");
        }
        return ip;
    }

    // The value as a whole number of at least 1, such as a limit; anything else throws, so a typo can't turn a limit off.
    private int checkPositiveInteger(Integer value, String name) throws BertilException {
        // 0 or less is as invalid as a missing value
        if (value == null || value < 1) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" must be a whole number from 1 to " + Integer.MAX_VALUE + ", such as 100, not \"" + value + "\".");
        }
        return value;
    }

    // The value as a text-to-speech engine; anything but "none", "browser" or "elevenlabs" throws, so a typo is found at startup rather than as missing speech.
    private String checkTTSEngine(String value, String name) throws BertilException {
        String engine = value == null ? "" : value.trim();
        if (!engine.equals(TTS_ENGINE_BROWSER) && !engine.equals(TTS_ENGINE_ELEVENLABS) && !engine.equals(TTS_ENGINE_NONE)) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" must be \"" + TTS_ENGINE_NONE + "\", \"" + TTS_ENGINE_BROWSER + "\" or \"" + TTS_ENGINE_ELEVENLABS + "\", not \"" + value + "\".");
        }
        return engine;
    }

    // The value as a text-to-speech speed; a missing one or one outside the range throws, so speech is never too slow or fast to follow.
    private int checkTTSSpeed(Integer value, String name) throws BertilException {
        // A missing speed is as invalid as one outside the range
        if (value == null || value < TTS_SPEED_MIN || value > TTS_SPEED_MAX) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" must be a whole number from " + TTS_SPEED_MIN + " to " + TTS_SPEED_MAX + ", in percent, such as 110, not \"" + value + "\".");
        }
        return value;
    }

    // The value as a text-to-speech volume; a missing one or one outside the range throws, so a typo can't silence speech.
    private int checkTTSVolume(Integer value, String name) throws BertilException {
        // A missing volume is as invalid as one outside the range
        if (value == null || value < TTS_VOLUME_MIN || value > TTS_VOLUME_MAX) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" must be a whole number from " + TTS_VOLUME_MIN + " to " + TTS_VOLUME_MAX + ", in percent, such as 80, not \"" + value + "\".");
        }
        return value;
    }

    // The value as one exact CORS origin, such as "http://localhost:8085"; "*" is not allowed, so every allowed origin is explicit.
    private String checkOrigin(String value, String name) throws BertilException {
        String origin = value == null ? "" : value.trim();
        // An origin is only scheme, host and port: no "*", no path and no trailing slash, or the browser's Origin header would never match it
        if (!origin.matches("https?://[^/*\\s]+")) {
            throw new BertilException("The setting \"" + name + "\" in \"" + CONFIG_FILE + "\" must be one exact origin, such as \"http://localhost:8085\", not \"" + value + "\".");
        }
        return origin;
    }

}
