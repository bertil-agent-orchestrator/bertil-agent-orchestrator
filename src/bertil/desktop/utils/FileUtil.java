package bertil.desktop.utils;

import bertil.desktop.exceptions.BackendException;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

// Static file helpers for the classes that are created before FileService or don't have it, such as LogService and WebServerService.
public abstract class FileUtil {

    // Reads the whole file as bytes; the file name is added as metadata so the log shows which file failed.
    public static byte[] readFileToByteArray(File file) throws BackendException {
        try {
            return FileUtils.readFileToByteArray(file);
        } catch (IOException exception) {
            throw new BackendException(exception, Map.of(
                    "file", file.toString()
            ));
        }
    }

    // Appends the text as UTF-8 to the file at the path; the file and any missing parent folders are created.
    public static void appendFile(String filename, String data) throws BackendException {
        try {
            FileUtils.writeStringToFile(new File(filename), data, StandardCharsets.UTF_8, true);
        } catch (IOException exception) {
            throw new BackendException(exception);
        }
    }

}
