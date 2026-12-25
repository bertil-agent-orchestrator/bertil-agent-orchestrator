package bertil.orchestrator.configuration;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.file.FileService;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.utils.NetworkUtil;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.utils.YAMLUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// Builds the Configuration from config/base.yaml, relative to the working directory, then config/secrets.yaml next to it, whose values override those of config/base.yaml.
public class ConfigurationService {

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

    // The names settings had before every one got the BERTIL_ prefix, each with its new name
    private static final Map<String, String> RENAMED_SETTINGS = Map.ofEntries(
            Map.entry("webserver.port", "BERTIL_WEBSERVER_PORT"),
            Map.entry("webserver.bindIP", "BERTIL_WEBSERVER_BIND_IP"),
            Map.entry("webserver.publicFolder", "BERTIL_WEBSERVER_PUBLIC_FOLDER"),
            Map.entry("webserver.corsAllowedOrigin", "BERTIL_WEBSERVER_CORS_ALLOWED_ORIGIN"),
            Map.entry("authenticationToken", "BERTIL_WEBSERVER_AUTHENTICATION_TOKEN"),
            Map.entry("agent.maxTurns", "BERTIL_AGENT_MAX_TURNS"),
            Map.entry("agent.maxBudgetUSD", "BERTIL_AGENT_MAX_BUDGET_USD"),
            Map.entry("team.maxTurns", "BERTIL_TEAM_MAX_TURNS"),
            Map.entry("tts.engine", "BERTIL_TTS_ENGINE"),
            Map.entry("tts.speed", "BERTIL_TTS_SPEED"),
            Map.entry("tts.volume", "BERTIL_TTS_VOLUME"),
            Map.entry("tts.elevenlabs.key", "BERTIL_TTS_ELEVENLABS_KEY"),
            Map.entry("tts.elevenlabs.voiceID", "BERTIL_TTS_ELEVENLABS_VOICE_ID"),
            Map.entry("user.name", "BERTIL_USER_NAME")
    );

    // Every setting there is: config/base.yaml must list each one, and neither file may have any other
    private static final List<String> SETTINGS = List.of(
            "BERTIL_WEBSERVER_PORT",
            "BERTIL_WEBSERVER_BIND_IP",
            "BERTIL_WEBSERVER_PUBLIC_FOLDER",
            "BERTIL_WEBSERVER_CORS_ALLOWED_ORIGIN",
            "BERTIL_WEBSERVER_AUTHENTICATION_TOKEN",
            "BERTIL_AGENT_MAX_TURNS",
            "BERTIL_AGENT_MAX_BUDGET_USD",
            "BERTIL_TEAM_MAX_TURNS",
            "BERTIL_TTS_ENGINE",
            "BERTIL_TTS_SPEED",
            "BERTIL_TTS_VOLUME",
            "BERTIL_TTS_ELEVENLABS_KEY",
            "BERTIL_TTS_ELEVENLABS_VOICE_ID",
            "BERTIL_USER_NAME"
    );

    private final LogService logService;

    private final FileService fileService;

    // Takes the LogService, so it is clear in the log which settings were loaded, and the FileService the files are read with.
    public ConfigurationService(LogService logService, FileService fileService) {
        this.logService = logService;
        this.fileService = fileService;
    }

    // Reads and checks every setting and returns a complete Configuration; throws if config/base.yaml is missing, empty or invalid or lacks a setting, secrets.yaml is there but invalid, or either has an unknown or old name, so the server never starts half configured.
    public Configuration create() throws BertilException {

        // Each file is read into a map of its own first, so its names are checked and an error can name the file
        Map<String, Object> values = new HashMap<>();
        Path baseFile = readFile(values, "base");
        // This file is required, unlike the one read after it
        if (values.isEmpty()) {
            throw new BertilException("The configuration file \"" + baseFile + "\" is missing or empty.");
        }
        checkNames(values, baseFile);
        // Every setting is listed in base.yaml, so none is hidden; checked before secrets.yaml is added, which can't make up for one
        for (String setting : SETTINGS) {
            if (!values.containsKey(setting)) {
                throw new BertilException("The setting \"" + setting + "\" is missing from \"" + baseFile + "\".");
            }
        }

        // The secrets are optional: a missing file or setting means none
        Map<String, Object> secrets = new HashMap<>();
        Path secretsFile = readFile(secrets, "secrets");
        checkNames(secrets, secretsFile);
        values.putAll(secrets);

        Configuration configuration = new Configuration(
                getWebserverPort(values),
                getWebserverBindIP(values),
                getWebserverCORSAllowedOrigin(values),
                getWebserverPublicFolder(values),
                // The token may be empty, which turns the check off, and is never logged
                getOptionalString(values, "BERTIL_WEBSERVER_AUTHENTICATION_TOKEN"),
                // Named in the warning about a missing token
                secretsFile,
                getAgentMaxTurns(values),
                getAgentMaxBudgetUSD(values),
                getTeamMaxTurns(values),
                getTTSEngine(values),
                getTTSSpeed(values),
                getTTSVolume(values),
                getUserName(values),
                // Both may be empty, for running without ElevenLabs
                getOptionalString(values, "BERTIL_TTS_ELEVENLABS_KEY"),
                getOptionalString(values, "BERTIL_TTS_ELEVENLABS_VOICE_ID"),
                // Not a setting: the folder the server runs from, which is the project folder (start.bat changes to it first), absolute
                Path.of("").toAbsolutePath().toString()
        );

        // Logs what the server runs with, except the secrets, which are only said to be set or not
        this.logService.info(ConfigurationService.class, "Configuration loaded from \"" + baseFile + "\": web server port " + configuration.getWebserverPort()
                + ", bind IP \"" + configuration.getWebserverBindIP() + "\""
                + ", public folder \"" + configuration.getWebserverPublicFolder() + "\", CORS origin \"" + configuration.getWebserverCORSAllowedOrigin()
                + "\", authentication token " + (configuration.getWebserverAuthenticationToken().isEmpty() ? "not set" : "set [REDACTED]")
                + ", agent max turns " + configuration.getAgentMaxTurns() + ", agent max budget " + configuration.getAgentMaxBudgetUSD()
                + " USD, team max turns " + configuration.getTeamMaxTurns()
                + ", tts engine \"" + configuration.getTTSEngine() + "\", tts speed " + configuration.getTTSSpeed() + " percent, tts volume " + configuration.getTTSVolume() + " percent, user name \"" + configuration.getUserName()
                + "\", ElevenLabs key " + (configuration.getTTSElevenLabsKey().isEmpty() ? "not set" : "set [REDACTED]")
                + ", ElevenLabs voice ID " + (configuration.getTTSElevenLabsVoiceID().isEmpty() ? "not set" : "set [REDACTED]")
                + ", secrets file \"" + secretsFile + "\".");

        return configuration;
    }

    // Adds the keys and values of config/<name>.yaml to the values, replacing those already there; adds none when the file is missing or has nothing but comments. Throws when it can't be read or isn't a list of keys and values.
    // Answers the file's absolute path, so messages can name it. Only for base.yaml is the parser's message passed on: secrets.yaml holds secrets, and the message quotes the file.
    private Path readFile(Map<String, Object> values, String name) throws BertilException {

        Path file = Path.of("config", name + ".yaml").toAbsolutePath();

        // Only a file that is surely not there counts as missing; one that can't be read is an error below
        if (Files.notExists(file)) {
            return file;
        }

        String yaml = this.fileService.readFileAsString(file.toFile());

        try {
            values.putAll(YAMLUtil.parseMap(yaml));
        } catch (BertilException exception) {
            // The parser quotes the bad line, indented by four spaces; leaving those lines out keeps a secret out of the log
            String details = name.equals("base") ? ": " + exception.getMessage().lines().filter(line -> !line.startsWith("    ")).collect(Collectors.joining("\n")) : "";
            throw new BertilException("The file \"" + file + "\" is not a valid YAML list of keys and values" + details);
        }

        return file;
    }

    // Throws when the file has a name that is no setting, such as a typo, which would otherwise quietly drop its value, such as the token, turning the check off.
    // An old name is answered with the new one. Only the name is in the message, never the value, since it may be a secret.
    private void checkNames(Map<String, Object> values, Path file) throws BertilException {
        for (String name : values.keySet()) {
            if (RENAMED_SETTINGS.containsKey(name)) {
                throw new BertilException("The setting \"" + name + "\" in \"" + file + "\" is now called \"" + RENAMED_SETTINGS.get(name) + "\"; rename it.");
            }
            if (!SETTINGS.contains(name)) {
                throw new BertilException("The file \"" + file + "\" has an unknown setting \"" + name + "\".");
            }
        }
    }

    // The port the server listens on; anything but a TCP port throws, so the server never starts on a port nobody asked for.
    private int getWebserverPort(Map<String, Object> values) throws BertilException {
        int port = getInteger(values, "BERTIL_WEBSERVER_PORT");
        if (port < 1 || port > 65535) {
            throw invalid("BERTIL_WEBSERVER_PORT", "must be a port from 1 to 65535, such as 8085");
        }
        return port;
    }

    // The one IPv4 address to bind to; anything else, such as a host name, throws, so the server only listens where the user said.
    private String getWebserverBindIP(Map<String, Object> values) throws BertilException {
        String ip = getString(values, "BERTIL_WEBSERVER_BIND_IP");
        if (!NetworkUtil.isIPv4(ip)) {
            throw invalid("BERTIL_WEBSERVER_BIND_IP", "must be one IPv4 address, such as \"127.0.0.1\" or \"0.0.0.0\"");
        }
        return ip;
    }

    // The one exact CORS origin, such as "http://localhost:8085"; "*" is not allowed, so every allowed origin is explicit.
    private String getWebserverCORSAllowedOrigin(Map<String, Object> values) throws BertilException {
        String origin = getString(values, "BERTIL_WEBSERVER_CORS_ALLOWED_ORIGIN");
        // An origin is only scheme, host and port: no "*", no path and no trailing slash, or the browser's Origin header would never match it
        if (!origin.matches("https?://[^/*\\s]+")) {
            throw invalid("BERTIL_WEBSERVER_CORS_ALLOWED_ORIGIN", "must be one exact origin, such as \"http://localhost:8085\"");
        }
        return origin;
    }

    // The folder the web files are served from.
    private String getWebserverPublicFolder(Map<String, Object> values) throws BertilException {
        return getString(values, "BERTIL_WEBSERVER_PUBLIC_FOLDER");
    }

    // The most Claude turns per prompt.
    private int getAgentMaxTurns(Map<String, Object> values) throws BertilException {
        return getPositiveInteger(values, "BERTIL_AGENT_MAX_TURNS");
    }

    // The most one prompt may cost, in whole US dollars.
    private int getAgentMaxBudgetUSD(Map<String, Object> values) throws BertilException {
        return getPositiveInteger(values, "BERTIL_AGENT_MAX_BUDGET_USD");
    }

    // The most turns a team takes without the user.
    private int getTeamMaxTurns(Map<String, Object> values) throws BertilException {
        return getPositiveInteger(values, "BERTIL_TEAM_MAX_TURNS");
    }

    // The text-to-speech engine; a typo is found at startup rather than as missing speech.
    private String getTTSEngine(Map<String, Object> values) throws BertilException {
        String engine = getString(values, "BERTIL_TTS_ENGINE");
        if (!engine.equals(TTS_ENGINE_BROWSER) && !engine.equals(TTS_ENGINE_ELEVENLABS) && !engine.equals(TTS_ENGINE_NONE)) {
            throw invalid("BERTIL_TTS_ENGINE", "must be \"" + TTS_ENGINE_NONE + "\", \"" + TTS_ENGINE_BROWSER + "\" or \"" + TTS_ENGINE_ELEVENLABS + "\"");
        }
        return engine;
    }

    // The text-to-speech speed, so speech is never too slow or fast to follow.
    private int getTTSSpeed(Map<String, Object> values) throws BertilException {
        int speed = getInteger(values, "BERTIL_TTS_SPEED");
        if (speed < TTS_SPEED_MIN || speed > TTS_SPEED_MAX) {
            throw invalid("BERTIL_TTS_SPEED", "must be a whole number from " + TTS_SPEED_MIN + " to " + TTS_SPEED_MAX + ", in percent, such as 110");
        }
        return speed;
    }

    // The text-to-speech volume, so a typo can't silence speech.
    private int getTTSVolume(Map<String, Object> values) throws BertilException {
        int volume = getInteger(values, "BERTIL_TTS_VOLUME");
        if (volume < TTS_VOLUME_MIN || volume > TTS_VOLUME_MAX) {
            throw invalid("BERTIL_TTS_VOLUME", "must be a whole number from " + TTS_VOLUME_MIN + " to " + TTS_VOLUME_MAX + ", in percent, such as 80");
        }
        return volume;
    }

    // What the user is called.
    private String getUserName(Map<String, Object> values) throws BertilException {
        return getString(values, "BERTIL_USER_NAME");
    }

    // A whole number of at least 1, such as a limit, so a typo can't turn a limit off.
    private int getPositiveInteger(Map<String, Object> values, String key) throws BertilException {
        int number = getInteger(values, key);
        if (number < 1) {
            throw invalid(key, "must be a whole number from 1 to " + Integer.MAX_VALUE + ", such as 100");
        }
        return number;
    }

    // The required setting as a whole number.
    private int getInteger(Map<String, Object> values, String key) throws BertilException {
        String value = getString(values, key);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw invalid(key, "must be a whole number");
        }
    }

    // The required setting as trimmed text; throws when it is missing or blank. YAML reads an unquoted number as a number, so it is turned back into text.
    private String getString(Map<String, Object> values, String key) throws BertilException {
        Object value = values.get(key);
        if (value == null || value.toString().isBlank()) {
            throw invalid(key, "has no value");
        }
        return value.toString().trim();
    }

    // The setting that may be empty, as trimmed text, "" when it has no value. Anything but text throws, since YAML may read a token or key without quotes as a number and change it.
    private String getOptionalString(Map<String, Object> values, String key) throws BertilException {
        Object value = values.get(key);
        if (value != null && !(value instanceof String)) {
            throw invalid(key, "must be text, in double quotes");
        }
        return StringUtil.coalesce((String) value, "").trim();
    }

    // The error for a setting with a bad value. The value is not echoed, since it may come from secrets.yaml.
    private BertilException invalid(String key, String requirement) {
        return new BertilException("The setting \"" + key + "\" " + requirement + ".");
    }

}
