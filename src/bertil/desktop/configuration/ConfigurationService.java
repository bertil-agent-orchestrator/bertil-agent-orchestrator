package bertil.desktop.configuration;

import bertil.desktop.exceptions.BertilException;
import bertil.desktop.log.LogService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

// Builds the Configuration from one file per setting, config/<name>.cnf, relative to the working directory.
public class ConfigurationService {

    // The folder the setting files are in
    private static final String CONFIG_FOLDER = "config";

    // The only text-to-speech engine so far: the browser's own speech
    private static final String TTS_ENGINE_BROWSER = "browser";

    private final LogService logService;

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
                readString("agent.model.name"),
                readString("agent.model.effort"),
                readPositiveInteger("agent.max.turns"),
                readPositiveInteger("agent.max.budget.usd"),
                readPositiveInteger("team.max.turns"),
                readTTSEngine("tts.engine"),
                readString("user.name"),
                // Not a file: the folder the server runs from, which is the project folder (start.bat changes to it first), absolute
                Path.of("").toAbsolutePath().toString()
        );

        // Only that it loaded is logged, not the values, so a secret setting added later can't end up in the log
        this.logService.info(ConfigurationService.class, "Configuration loaded from \"" + CONFIG_FOLDER + "/\"; the web server port is " + configuration.getWebserverPort() + ".");

        return configuration;
    }

    // The trimmed content of config/<name>.cnf; trimmed, so a trailing newline from an editor is not part of the value.
    private String readString(String name) throws BertilException {

        Path file = Path.of(CONFIG_FOLDER, name + ".cnf");

        // Fail fast: every setting is required
        if (!Files.isRegularFile(file)) {
            throw new BertilException("The configuration file \"" + file + "\" does not exist.");
        }

        String value;
        try {
            value = Files.readString(file, StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            throw new BertilException("Could not read the configuration file \"" + file + "\".");
        }

        // An empty file is treated like a missing one, since an empty value is never a valid setting
        if (value.isEmpty()) {
            throw new BertilException("The configuration file \"" + file + "\" is empty.");
        }

        return value;
    }

    // The content of config/<name>.cnf as a TCP port, 1 to 65535; anything else throws, so the server never starts on a port nobody asked for.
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
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".cnf\" must hold a port from 1 to 65535, such as 8085, not \"" + value + "\".");
        }
        return port;
    }

    // The content of config/<name>.cnf as a whole number of at least 1, such as a limit; anything else throws, so a typo can't turn a limit off.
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
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".cnf\" must hold a whole number from 1 to " + Integer.MAX_VALUE + ", such as 100, not \"" + value + "\".");
        }
        return number;
    }

    // The content of config/<name>.cnf as a text-to-speech engine; anything but "browser" throws, so a typo is found at startup rather than as missing speech.
    private String readTTSEngine(String name) throws BertilException {
        String value = readString(name);
        if (!value.equals(TTS_ENGINE_BROWSER)) {
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".cnf\" must hold \"" + TTS_ENGINE_BROWSER + "\", the only text-to-speech engine so far, not \"" + value + "\".");
        }
        return value;
    }

    // The content of config/<name>.cnf as one exact CORS origin, such as "http://localhost:8085"; "*" is not allowed, so every allowed origin is explicit.
    private String readOrigin(String name) throws BertilException {
        String value = readString(name);
        // An origin is only scheme, host and port: no "*", no path and no trailing slash, or the browser's Origin header would never match it
        if (!value.matches("https?://[^/*\\s]+")) {
            throw new BertilException("The configuration file \"" + CONFIG_FOLDER + "/" + name + ".cnf\" must hold one exact origin, such as \"http://localhost:8085\", not \"" + value + "\".");
        }
        return value;
    }

}
