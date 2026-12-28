package bertil.orchestrator.teamtemplate;

import bertil.claudewrapper.log.LogServiceInterface;
import bertil.orchestrator.atomic.AtomicUUIDString;
import bertil.orchestrator.cron.CronPattern;
import bertil.orchestrator.cron.CronUtil;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.exceptions.BertilIllegalArgumentException;
import bertil.orchestrator.file.FileService;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamNamedDirectory;
import bertil.orchestrator.teamtemplate.exceptions.BertilDuplicateTeamTemplateIDException;
import bertil.orchestrator.teamtemplate.exceptions.BertilDuplicateTeamTemplateNameException;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.utils.YAMLUtil;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Team templates: predefined teams kept in the project as YAML files in team_templates/, such as team_templates/example_trip_planner.yaml,
// so a team can be created from a template instead of adding every member by hand. They are read once, at startup.
public class TeamTemplateService {

    // Where the team templates are, relative to the project folder the server runs from
    private static final String TEMPLATES_DIRECTORY = "team_templates";

    private final LogServiceInterface logService;

    // Every template read from the templates folder and its subfolders, in path order
    private final List<TeamTemplate> templates;

    // The file each template was read from, in the same order as templates, so an error can name both files of a duplicate ID or name
    private final List<File> files;

    // Takes the log and the file service, and reads every template; a missing templates folder or a broken template stops the server, like a broken config file.
    public TeamTemplateService(LogServiceInterface logService, FileService fileService) throws BertilException {
        this.logService = logService;
        this.templates = new ArrayList<>();
        this.files = new ArrayList<>();
        for (File file : fileService.listFiles(TEMPLATES_DIRECTORY, "yaml")) {

            TeamTemplate template = this.readTemplate(fileService, file);

            // IDs are unique, ignoring case since a UUID may be written in either, so a copied template file needs an ID of its own
            File sameID = this.getFileByTemplateID(template.id.toString());
            if (sameID != null) {
                throw new BertilDuplicateTeamTemplateIDException("The team templates \"" + sameID.getPath() + "\" and \"" + file.getPath() + "\" both have the id \"" + template.id + "\"; every template needs a UUID of its own.");
            }

            // Template names are unique, ignoring case, like team names, so two templates with the same name stop the server and the user knows at startup which files to fix
            File existing = this.getFileByTemplateName(template.name);
            if (existing != null) {
                throw new BertilDuplicateTeamTemplateNameException("The team templates \"" + existing.getPath() + "\" and \"" + file.getPath() + "\" are both called \"" + template.name.trim() + "\"; template names must be different, ignoring case.");
            }

            this.templates.add(template);
            this.files.add(file);
            this.logService.info(TeamTemplateService.class, "Read the team template \"" + file.getPath() + "\".");
        }
    }

    // Reads one template file and checks it, so a mistake in it stops the server with the file's name instead of failing later when a team is made from it.
    // Optional fields that are missing are filled in (a prompt becomes "", a list becomes empty), so the front-end never gets null.
    private TeamTemplate readTemplate(FileService fileService, File file) throws BertilException {

        TeamTemplate template;
        try {
            template = YAMLUtil.parse(fileService.readFileAsString(file), TeamTemplate.class);
        } catch (BertilException exception) {
            throw new BertilException("The team template \"" + file.getPath() + "\" is not valid: " + exception.getMessage());
        }
        // SnakeYAML gives null for an empty file
        if (template == null) {
            throw new BertilException("The team template \"" + file.getPath() + "\" is empty.");
        }

        // Required, so every template can be told apart even when it is renamed
        if (template.id == null) {
            throw new BertilException("The team template \"" + file.getPath() + "\" has no id: a UUID of its own, such as \"3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11\".");
        }
        // Checked here so a mistake stops the server at startup with the file's name
        try {
            template.id.validate();
        } catch (BertilException exception) {
            throw new BertilException("The id of the team template \"" + file.getPath() + "\" is not valid: " + exception.getMessage());
        }

        // The start page shows the name, and uses it as the name of a team made from the template
        if (StringUtil.isEmpty(template.name)) {
            throw new BertilException("The team template \"" + file.getPath() + "\" has no name.");
        }
        // It becomes the name of a team made from the template, so it must follow the rules of a team's name, checked here so a mistake stops the server at startup
        try {
            new Team.TeamName(template.name).validate();
        } catch (BertilException exception) {
            throw new BertilException("The name of the team template \"" + file.getPath() + "\" can't be a team's name: " + exception.getMessage());
        }
        // The server refuses a team without it, so the template would make no team at all
        if (template.maxConcurrentWorkers == null || template.maxConcurrentWorkers < 1) {
            throw new BertilException("The team template \"" + file.getPath() + "\" needs maxConcurrentWorkers: how many members may work at the same time, a whole number of at least 1.");
        }
        // Required, so every template says whether the server starts it by itself rather than leaving it to a default
        if (template.autoCreate == null) {
            throw new BertilException("The team template \"" + file.getPath() + "\" needs autoCreate: \"true\" to create a team from it at startup, or \"false\" to leave it to the start page.");
        }
        // Required, like create-team's, so every template says whether it has named directories; an empty list means none
        if (template.namedDirectories == null) {
            throw new BertilException("The team template \"" + file.getPath() + "\" needs namedDirectories: a list of the team's named directories, or [] for none.");
        }
        for (TeamTemplate.NamedDirectory namedDirectory : template.namedDirectories) {
            // The server refuses a named directory without a name or a directory, so the template would make no team at all
            if (namedDirectory == null || StringUtil.isEmpty(namedDirectory.name) || StringUtil.isEmpty(namedDirectory.directory)) {
                throw new BertilException("A named directory in the team template \"" + file.getPath() + "\" needs a name and a directory.");
            }
            namedDirectory.description = StringUtil.coalesce(namedDirectory.description, "");
        }
        // The same limits as create-team-named-directory, so a mistake stops the server at startup with the file's name instead of failing when a team is made
        if (template.namedDirectories.size() > 24) {
            throw new BertilException("The team template \"" + file.getPath() + "\" has " + template.namedDirectories.size() + " named directories, but at most 24 are allowed.");
        }
        Set<String> namedDirectoryNames = new HashSet<>();
        for (TeamTemplate.NamedDirectory namedDirectory : template.namedDirectories) {
            try {
                TeamNamedDirectory.validate(namedDirectory.name, namedDirectory.description);
            } catch (BertilException exception) {
                throw new BertilException("The named directory \"" + namedDirectory.name + "\" in the team template \"" + file.getPath() + "\" is invalid: " + exception.getMessage());
            }
            // Names are how the prompts refer to a directory, so two the same would be ambiguous
            if (!namedDirectoryNames.add(namedDirectory.name.trim().toLowerCase())) {
                throw new BertilException("The team template \"" + file.getPath() + "\" has two named directories called \"" + namedDirectory.name + "\"; the names must differ, ignoring case.");
            }
        }
        template.prompt = StringUtil.coalesce(template.prompt, "");
        // Optional: a missing folder stays "" for the start page to fill in with the project folder
        template.workingDirectory = this.readWorkingDirectory(file, template.workingDirectory);

        if (template.members == null) {
            template.members = new ArrayList<>();
        }
        for (TeamTemplate.Member member : template.members) {
            // The server refuses a member without a name, so the template would make half a team
            if (StringUtil.isEmpty(member.name)) {
                throw new BertilException("A member in the team template \"" + file.getPath() + "\" has no name.");
            }
            // The server refuses a member without a title too, so the template would make half a team
            if (StringUtil.isEmpty(member.title)) {
                throw new BertilException("A member in the team template \"" + file.getPath() + "\" has no title.");
            }
            // The server refuses a member without a model or effort, so the template would make half a team; the claude command checks the values themselves
            if (StringUtil.isEmpty(member.modelName)) {
                throw new BertilException("The member \"" + member.name + "\" in the team template \"" + file.getPath() + "\" has no modelName, such as \"opus\".");
            }
            if (StringUtil.isEmpty(member.modelEffort)) {
                throw new BertilException("The member \"" + member.name + "\" in the team template \"" + file.getPath() + "\" has no modelEffort, such as \"high\".");
            }
            if (member.ttsEnabled == null) {
                throw new BertilException("The member \"" + member.name + "\" in the team template \"" + file.getPath() + "\" needs ttsEnabled: \"true\" to read its messages aloud, or \"false\" not to.");
            }
            member.modelName = member.modelName.trim();
            member.modelEffort = member.modelEffort.trim();
            member.prompt = StringUtil.coalesce(member.prompt, "");
        }

        if (template.cronJobs == null) {
            template.cronJobs = new ArrayList<>();
        }
        for (TeamTemplate.CronJob cronJob : template.cronJobs) {
            if (StringUtil.isEmpty(cronJob.name) || StringUtil.isEmpty(cronJob.pattern) || StringUtil.isEmpty(cronJob.prompt)) {
                throw new BertilException("A cron job in the team template \"" + file.getPath() + "\" needs a name, a pattern and a prompt.");
            }
            try {
                CronUtil.validate(new CronPattern(cronJob.pattern));
            } catch (BertilException exception) {
                throw new BertilException("The cron job \"" + cronJob.name + "\" in the team template \"" + file.getPath() + "\" is invalid: " + exception.getMessage());
            }
        }

        return template;
    }

    // Makes the working directory of a template absolute and normalized, so "." becomes the folder the server runs from, the same as get-settings; "" when missing or blank.
    // The folder isn't checked to exist here: a team made from the template with a missing folder gets a 400 from create-team, which says so.
    private String readWorkingDirectory(File file, String workingDirectory) throws BertilException {
        if (StringUtil.isEmpty(workingDirectory)) {
            return "";
        }
        try {
            return Path.of(workingDirectory.trim()).toAbsolutePath().normalize().toString();
        } catch (InvalidPathException exception) {
            throw new BertilException("The working directory \"" + workingDirectory + "\" in the team template \"" + file.getPath() + "\" is not a valid path.");
        }
    }

    // The file of the template already read with the ID, ignoring case, or null when there is none.
    private File getFileByTemplateID(String id) {
        for (int i = 0; i < this.templates.size(); i++) {
            if (this.templates.get(i).id.toString().equalsIgnoreCase(id)) {
                return this.files.get(i);
            }
        }
        return null;
    }

    // The file of the template already read with the name, ignoring case and spaces around it, or null when there is none.
    private File getFileByTemplateName(String name) {
        for (int i = 0; i < this.templates.size(); i++) {
            if (this.templates.get(i).name.trim().equalsIgnoreCase(name.trim())) {
                return this.files.get(i);
            }
        }
        return null;
    }

    // The team template with the name, ignoring case and spaces around it, or null when there is none; names are unique, so there is at most one.
    public TeamTemplate getTemplateByName(String name) {
        for (TeamTemplate template : this.templates) {
            if (template.name.trim().equalsIgnoreCase(name.trim())) {
                return template;
            }
        }
        return null;
    }

    // The team template with the ID, ignoring case, or null when there is none; IDs are unique, so there is at most one.
    public TeamTemplate getTemplateByID(TeamTemplateID id) {
        for (TeamTemplate template : this.templates) {
            if (template.id.toString().equalsIgnoreCase(id.toString())) {
                return template;
            }
        }
        return null;
    }

    // Every team template, read-only, since they only change when the server restarts.
    public List<TeamTemplate> getTemplates() {
        return Collections.unmodifiableList(this.templates);
    }

    // The ID of a team template, a UUID, so it can't be passed as another kind of ID.
    public static class TeamTemplateID extends AtomicUUIDString {

        // Takes the ID as the template file has it.
        public TeamTemplateID(String value) {
            super(value);
        }

        // Replaces the general messages of the checks, so whoever sent or wrote the value learns which ID is wrong and what it should look like.
        @Override
        public void validate() throws BertilIllegalArgumentException {
            try {
                super.validate();
            } catch (BertilIllegalArgumentException exception) {
                throw new BertilIllegalArgumentException("The team template ID must be a UUID, such as \"3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11\", not \"" + this + "\".");
            }
        }

    }

}
