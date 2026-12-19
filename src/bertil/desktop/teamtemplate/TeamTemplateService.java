package bertil.desktop.teamtemplate;

import bertil.claudewrapper.log.LogServiceInterface;
import bertil.desktop.cron.CronPattern;
import bertil.desktop.cron.CronUtil;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.file.FileService;
import bertil.desktop.utils.JSONUtil;
import bertil.desktop.utils.StringUtil;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Team templates: predefined teams kept in the project as JSON files in templates/teams/, such as templates/teams/example_trip_planner.json,
// so a team can be created from a template instead of adding every member by hand. They are read once, at startup.
public class TeamTemplateService {

    // Where the team templates are, relative to the project folder the server runs from
    private static final String TEMPLATES_DIRECTORY = "templates/teams";

    private final LogServiceInterface logService;

    // Every template read from the templates folder and its subfolders, in path order
    private final List<TeamTemplate> templates;

    // Takes the log and the file service, and reads every template; a missing templates folder or a broken template stops the server, like a broken config file.
    public TeamTemplateService(LogServiceInterface logService, FileService fileService) throws BertilException {
        this.logService = logService;
        this.templates = new ArrayList<>();
        for (File file : fileService.listFiles(TEMPLATES_DIRECTORY, "json")) {
            this.templates.add(this.readTemplate(fileService, file));
            this.logService.info(TeamTemplateService.class, "Read the team template \"" + file.getPath() + "\".");
        }
    }

    // Reads one template file and checks it, so a mistake in it stops the server with the file's name instead of failing later when a team is made from it.
    // Optional fields that are missing are filled in (a prompt becomes "", a list becomes empty), so the front-end never gets null.
    private TeamTemplate readTemplate(FileService fileService, File file) throws BertilException {

        TeamTemplate template;
        try {
            template = JSONUtil.parse(fileService.readFileAsString(file), TeamTemplate.class);
        } catch (BertilException exception) {
            throw new BertilException("The team template \"" + file.getPath() + "\" is not valid JSON: " + exception.getMessage());
        }
        // Gson gives null for an empty file
        if (template == null) {
            throw new BertilException("The team template \"" + file.getPath() + "\" is empty.");
        }

        // The start page shows the name, and uses it as the label of a team made from the template
        if (StringUtil.isEmpty(template.name)) {
            throw new BertilException("The team template \"" + file.getPath() + "\" has no name.");
        }
        template.prompt = StringUtil.coalesce(template.prompt, "");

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
            member.prompt = StringUtil.coalesce(member.prompt, "");
        }

        if (template.cronJobs == null) {
            template.cronJobs = new ArrayList<>();
        }
        for (TeamTemplate.CronJob cronJob : template.cronJobs) {
            if (StringUtil.isEmpty(cronJob.pattern) || StringUtil.isEmpty(cronJob.prompt)) {
                throw new BertilException("A cron job in the team template \"" + file.getPath() + "\" needs both a pattern and a prompt.");
            }
            try {
                CronUtil.validate(new CronPattern(cronJob.pattern));
            } catch (BertilException exception) {
                throw new BertilException("A cron job in the team template \"" + file.getPath() + "\" is invalid: " + exception.getMessage());
            }
        }

        return template;
    }

    // Every team template, read-only, since they only change when the server restarts.
    public List<TeamTemplate> getTemplates() {
        return Collections.unmodifiableList(this.templates);
    }

}
