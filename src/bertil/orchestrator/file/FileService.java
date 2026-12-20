package bertil.orchestrator.file;

import bertil.claudewrapper.log.LogServiceInterface;
import bertil.orchestrator.exceptions.BertilException;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Reads and writes files for the other services, such as the team templates in templates/teams/.
// A service rather than static helpers, so it is created once in Main and handed to the services that need it.
public class FileService {

    private final LogServiceInterface logService;

    // Takes the log, as the interface, so any log service will do.
    public FileService(LogServiceInterface logService) {
        this.logService = logService;
    }

    // Every file with the extension (such as "json", with or without the dot) in the directory and all its subdirectories, sorted by path so the order is the same on every run.
    // A directory that doesn't exist is a BertilException, since it is a folder of the project that should be there.
    public List<File> listFiles(String directory, String extension) throws BertilException {
        File folder = new File(directory);
        if (!folder.isDirectory()) {
            throw new BertilException("The directory \"" + folder.getAbsolutePath() + "\" does not exist.");
        }
        // commons-io wants the extension without the dot, and true lists every subdirectory too
        String extensionWithoutDot = extension.startsWith(".") ? extension.substring(1) : extension;
        List<File> files = new ArrayList<>(FileUtils.listFiles(folder, new String[]{extensionWithoutDot}, true));
        files.sort(Comparator.comparing(File::getPath));
        this.logService.debug(FileService.class, "Found " + files.size() + " ." + extensionWithoutDot + " files in \"" + folder.getAbsolutePath() + "\".");
        return files;
    }

    // The whole file as UTF-8 text; a file that can't be read is a BertilException with its path.
    public String readFileAsString(File file) throws BertilException {
        try {
            return FileUtils.readFileToString(file, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new BertilException("Could not read the file \"" + file.getAbsolutePath() + "\": " + exception.getMessage());
        }
    }

}
