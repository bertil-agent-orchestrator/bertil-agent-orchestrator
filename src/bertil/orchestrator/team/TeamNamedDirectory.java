package bertil.orchestrator.team;

import bertil.orchestrator.atomic.AtomicString;
import bertil.orchestrator.exceptions.BertilBadRequestException;

// A directory a team works in besides its working directory, with a short name that the members' prompts use, such as "app" for "C:\git_repos\app1".
// Immutable, so it can be shared between the team and the threads that read it.
public class TeamNamedDirectory {

    // The most characters a description may have, so it can't fill every member's system prompt
    private static final int MAX_DESCRIPTION_LENGTH = 256;

    // The short label the members use, such as "app"; never blank
    private final String name;

    // The directory it stands for, absolute, such as "C:\git_repos\app1"; an existing directory
    private final String directory;

    // What the directory is for, such as "The front end"; "" for none, never null
    private final String description;

    // Takes the three parts; the caller has checked them (TeamService does), so a blank name or directory is a programming mistake.
    public TeamNamedDirectory(String name, String directory, String description) {
        // Fail fast: a directory without a name or a path would give the members nothing to use
        if (name == null || name.isBlank() || directory == null || directory.isBlank()) {
            throw new IllegalArgumentException("A named directory needs a name and a directory.");
        }
        this.name = name.trim();
        this.directory = directory;
        // Line breaks are collapsed to spaces, so a description can never add lines to a member's system prompt
        this.description = description == null ? "" : description.replaceAll("\\s*[\\r\\n]+\\s*", " ").trim();
    }

    // The short label, such as "app".
    public String getName() {
        return this.name;
    }

    // The absolute directory.
    public String getDirectory() {
        return this.directory;
    }

    // What the directory is for; "" when there is no description.
    public String getDescription() {
        return this.description;
    }

    // Checks the name and description of a named directory that comes from a request or a template: the name's own rules (see Name) and a description of at most MAX_DESCRIPTION_LENGTH characters.
    // Throws a BertilBadRequestException (a 400) saying which is wrong.
    public static void validate(String name, String description) throws BertilBadRequestException {
        Name nameType = new Name(name);
        // The name's own limits are checked by its type
        nameType.validate();
        // A line break would let the name add lines to a member's system prompt
        if (name.contains("\n") || name.contains("\r")) {
            throw new BertilBadRequestException("The name of a named directory can't contain line breaks.");
        }
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new BertilBadRequestException("The description of the named directory \"" + name + "\" has " + description.length() + " characters, but at most " + MAX_DESCRIPTION_LENGTH + " are allowed.");
        }
    }

    // The name of a named directory, such as "app": 1 to 64 characters, so it can't fill a member's system prompt
    public static class Name extends AtomicString {

        // Takes the name as the request or the template gave it.
        public Name(String value) {
            super(value);
        }

        // The fewest characters the name may have.
        @Override
        public int getMinLength() {
            return 1;
        }

        // The most characters the name may have.
        @Override
        public int getMaxLength() {
            return 64;
        }

    }

}
