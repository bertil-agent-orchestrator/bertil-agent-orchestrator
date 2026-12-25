package bertil.orchestrator.atomic;

import bertil.orchestrator.exceptions.BertilIllegalArgumentException;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

// An AtomicString that must be written like a directory path, such as "C:\code\my-repo" or "app/"; each kind of directory extends it.
// Only the syntax is checked, not that the directory exists, since some paths are created later.
public abstract class AtomicDirectoryString extends AtomicString {

    // The most characters a path may have: far more than a normal one needs, while a huge value is still refused
    private static final int MAX_PATH_LENGTH = 1024;

    // Takes the value, such as the path a request sent.
    public AtomicDirectoryString(String value) {
        super(value);
    }

    // A path has at least one character, such as ".".
    @Override
    public final int getMinLength() {
        return 1;
    }

    // Always the same limit, so no kind of directory can change it.
    @Override
    public final int getMaxLength() {
        return MAX_PATH_LENGTH;
    }

    // Also refuses a value this operating system can't read as a path.
    @Override
    public void validate() throws BertilIllegalArgumentException {
        super.validate();
        // Path.of only parses the text, and throws for characters the system doesn't allow in a path
        try {
            Path.of(this.toString());
        } catch (InvalidPathException exception) {
            throw new BertilIllegalArgumentException("The directory must be a valid path, such as \"C:\\code\\my-repo\", not \"" + this + "\".");
        }
    }

}
