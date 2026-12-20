package bertil.orchestrator.configuration;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.utils.YAMLUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

// Builds the Configuration from one file per setting, config/<name>.yaml, relative to the working directory.
public class ConfigurationService {

    // The folder the setting files are in
    private static final String CONFIG_FOLDER = "config";

    // The only text-to-speech engine so far: the browser's own speech
    private static final String TTS_ENGINE_BROWSER = "browser";

    private final LogService logService;

    // What every setting file holds: one field called value, with a comment above it in the file that explains the setting.
    // A text for every setting, also the numbers, so each one is checked here with a message that says what it must be
    public static class Value {

        public String value;

    }

    // Takes the LogService, so it is clear in the log which settings were loaded.
    public ConfigurationService(LogService logService) {
        this.logService = logService;
    }

    // Reads every setting and returns a complete Configuration; throws if any file is missing, empty or invalid, so the server never starts half configured.
    public Configuration create() throws BertilException {

        Configuration configuration = new Configuration(
                readPort("webserver.port"),
                readOrigin("webserver.cors.allowed.origin"),
                readString("webserver.public.folder"),
                readString("webserver.authentication.token", true),
                readString("agent.model.name"),
                readString("agent.model.effort"),
                readPositiveInteger("agent.max.turns"),
                readPositiveInteger("agent.max.budget.usd"),
                readPositiveInteger("team.max.turns"),
                readPositiveInteger("team.max.concurrent.workers"),
                readTTSEngine("tts.engine"),
                readString("user.name"),
                // Not a file: the folder the server runs from, which is the project folder (start.bat changes to it first), absolute
                Path.of("").toAbsolutePath().toString()
        );

        // Logged last, so the log shows that every setting was valid; readString has logged each value
        this.logService.info(ConfigurationService.class, "Configuration loaded from \"" + CONFIG_FOLDER + "/\"; the web server port is " + configuration.getWebserverPort() + ".");

        return configuration;
    }

    // The value of a setting that is not sensitive: the default, so only a secret read passes true to readString(name, secret).
    private String readString(String name) throws BertilException {
        return readString(name, false);
    }

    // The trimmed value in config/<name>.yaml; a secret, such as the token, is logged as [REDACTED] and may be empty, since empty means it is not used, while any other value is logged so the log shows what the server runs with.
    private String readString(String name, boolean secret) throws BertilException {
        String value = readValue(name, secret);
        // A secret is never logged, only that it was read; any other value is logged in full
        if (secret) {
            this.logService.info(ConfigurationService.class, "Read \"[REDACTED]\" from \"" + Path.of(CONFIG_FOLDER, name + ".yaml") + "\".");
        } else {
            this.logService.info(ConfigurationService.class, "Read \"" + value + "\" from \"" + Path.of(CONFIG_FOLDER, name + ".yaml") + "\".");
        }
        return value;
    }

    // The trimmed value in config/<name>.yaml, read without logging it; throws when the file is missing, unreadable or invalid, and when the value is missing or, unless allowBlank, empty.
    private String readValue(String name, boolean allowBlank) throws BertilException {

        Path file = Path.of(CONFIG_FOLDER, name + ".yaml");

        // Fail fast: every setting is required
        if (!Files.isRegularFile(file)) {
            throw new BertilException("The configuration file \"" + file + "\" does not exist.");
        }

        String yaml;
        try {
            yaml = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new BertilException("Could not read the configuration file \"" + file + "\".");
        }

        Value content;
        try {
            content = YAMLUtil.parse(yaml, Value.class);
        } catch (BertilException exception) {
            throw new BertilException("The configuration file \"" + file + "\" is not valid; it must hold one line such as value: \"...\". " + exception.getMessage());
        }

        // Null for a file with nothing but comments, and for "value:" with nothing after it; an empty value is refused unless the setting allows it
        if (content == null || content.value == null || (!allowBlank && content.value.isBlank())) {
            throw new BertilException("The configuration file \"" + file + "\" has no value.");
        }

        return content.value.trim();
    }

    // The value in config/<name>.yaml as a TCP port, 1 to 65535; anything else throws, so the server never starts on a port nobody asked for.
    private int readPort(String name) throws BertilException {
        String value = readString(name);
        int port;
        try {
            port = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            port = -1;
        }
        // A port outside the TCP range is as invalid as one that isn't a number
        if (port < 1 || port > 65535) {
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".yaml\" must hold a port from 1 to 65535, such as 8085, not \"" + value + "\".");
        }
        return port;
    }

    // The value in config/<name>.yaml as a whole number of at least 1, such as a limit; anything else throws, so a typo can't turn a limit off.
    private int readPositiveInteger(String name) throws BertilException {
        String value = readString(name);
        int number;
        try {
            number = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            number = -1;
        }
        // 0 or less is as invalid as something that isn't a whole number
        if (number < 1) {
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".yaml\" must hold a whole number from 1 to " + Integer.MAX_VALUE + ", such as 100, not \"" + value + "\".");
        }
        return number;
    }

    // The value in config/<name>.yaml as a text-to-speech engine; anything but "browser" throws, so a typo is found at startup rather than as missing speech.
    private String readTTSEngine(String name) throws BertilException {
        String value = readString(name);
        if (!value.equals(TTS_ENGINE_BROWSER)) {
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".yaml\" must hold \"" + TTS_ENGINE_BROWSER + "\", the only text-to-speech engine so far, not \"" + value + "\".");
        }
        return value;
    }

    // The value in config/<name>.yaml as one exact CORS origin, such as "http://localhost:8085"; "*" is not allowed, so every allowed origin is explicit.
    private String readOrigin(String name) throws BertilException {
        String value = readString(name);
        // An origin is only scheme, host and port: no "*", no path and no trailing slash, or the browser's Origin header would never match it
        if (!value.matches("https?://[^/*\\s]+")) {
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".yaml\" must hold one exact origin, such as \"http://localhost:8085\", not \"" + value + "\".");
        }
        return value;
    }

}
