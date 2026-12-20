package bertil.orchestrator.utils;

import bertil.orchestrator.exceptions.BertilException;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

// Static file helpers for the classes that are created before FileService or don't have it, such as LogService and WebServerService.
public abstract class FileUtil {

    // Reads the whole file as bytes; the file name is added as metadata so the log shows which file failed.
    public static byte[] readFileToByteArray(File file) throws BertilException {
        try {
            return FileUtils.readFileToByteArray(file);
        } catch (IOException exception) {
            BertilException bertilException = new BertilException("Could not read the file \"" + file + "\": " + exception.getMessage());
            bertilException.addMetadata("file", file.toString());
            throw bertilException;
        }
    }

    // Appends the text as UTF-8 to the file at the path; the file and any missing parent folders are created.
    public static void appendFile(String filename, String data) throws BertilException {
        try {
            FileUtils.writeStringToFile(new File(filename), data, StandardCharsets.UTF_8, true);
        } catch (IOException exception) {
            throw new BertilException(exception);
        }
    }

}
