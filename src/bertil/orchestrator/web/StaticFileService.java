package bertil.orchestrator.web;

import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.log.LogService;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

// Finds the files the server serves from the public folder.
public class StaticFileService {

    private final Path publicFolder;

    // Resolves the public folder to a normalized absolute path once, so find() can check that files stay inside it.
    public StaticFileService(Configuration configuration, LogService logService) {
        this.publicFolder = Path.of(configuration.getWebserverPublicFolder()).toAbsolutePath().normalize();
        logService.info(StaticFileService.class, "Serving static files from \"" + this.publicFolder + "\".");
    }

    // The file in the public folder for a request path, or null when there is none; a path that ends with "/" means the index.html in that folder, such as "/dashboard/".
    // A path that would end up outside the public folder (such as "/../secret.txt") never matches.
    public Path find(String requestPath) {

        String path = requestPath.endsWith("/") ? requestPath + "index.html" : requestPath;

        Path file;
        try {
            // The leading slashes are removed, since resolving an absolute path would replace the public folder entirely
            file = this.publicFolder.resolve(path.replaceFirst("^[/\\\\]+", "")).normalize();
        } catch (InvalidPathException exception) {
            return null;
        }

        if (!file.startsWith(this.publicFolder) || !Files.isRegularFile(file)) {
            return null;
        }

        return file;
    }

}
