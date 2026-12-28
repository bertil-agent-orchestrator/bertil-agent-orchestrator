package bertil.orchestrator.teamtemplate;

import java.util.List;

// A team template as it is stored in team_templates/<name>.yaml, such as team_templates/example_trip_planner.yaml.
// A data model only: public fields that YAMLUtil fills in from the YAML, and no methods.
public class TeamTemplate {

    // A UUID that tells the template apart from every other one, even when it is renamed; required. TeamTemplateService checks that it is a UUID no other template has
    public TeamTemplateService.TeamTemplateID id;

    // What the template is called, such as "Trip planning"; required. Shown on the start page, and the name of a team made from it when the user gives none
    public String name;

    // The setting every member shares, such as "We are planning a trip for the user."; it becomes the team's initial team prompt, its first event. Missing in the file means none (""), filled in by TeamTemplateService
    public String prompt;

    // The folder every member of a team made from the template works in, such as "C:\code\my-repo" or "." for the project folder; optional. Missing in the file means none (""), and the start page then uses the project folder.
    // TeamTemplateService makes a relative folder absolute, so the start page gets a full path
    public String workingDirectory;

    // How many members of a team made from the template may work at the same time, such as 3; required, at least 1. An Integer, so a missing one is null rather than 0
    public Integer maxConcurrentWorkers;

    // Whether the server creates a team from the template by itself at startup, such as for a team that only runs cron jobs; required. A Boolean, so a missing one is null rather than false
    public Boolean autoCreate;

    // The other directories every member of a team made from the template works in, each with a name the prompts use; required, and an empty list (`[]`) for none
    public List<NamedDirectory> namedDirectories;

    // The members a team made from the template starts with, in the order they join; missing in the file means none (an empty list)
    public List<Member> members;

    // The prompts a team made from the template gets on a schedule; missing in the file means none (an empty list)
    public List<CronJob> cronJobs;

    // One named directory of the template: its name, directory and description
    public static class NamedDirectory {

        // The short label the prompts use, such as "app"; required
        public String name;

        // The directory it stands for, such as "app/" (read from the team's working directory) or "C:\git_repos\app1"; required
        public String directory;

        // What the directory is for, such as "The front end"; missing in the file means none ("")
        public String description;

    }

    // One member of the template: its name, title, model, effort and prompt
    public static class Member {

        // What the member is called, such as "Sarah"; required
        public String name;

        // What the member does in the team, such as "Travel expert"; required, like the name
        public String title;

        // The model the member's agent runs, such as "opus"; required, any model name the claude command accepts, like create-team-member's modelName
        public String modelName;

        // How hard the model thinks, such as "high"; required, any level the claude command accepts for the model, like create-team-member's modelEffort
        public String modelEffort;

        // Whether the member's messages are read aloud on the team page; required, written "true" or "false", like create-team-member's ttsEnabled
        public Boolean ttsEnabled;

        // Who the member is and what it should do, such as "You are Sarah, an expert on travel in Africa."; missing in the file means none ("")
        public String prompt;

    }

    // One scheduled prompt of the template: its name, pattern and prompt
    public static class CronJob {

        // What the job is called, such as "Report weather"
        public String name;

        // When the job runs, as a five-field cron pattern, such as "0 * * * *" for every hour
        public String pattern;

        // What the team is told each time the job runs
        public String prompt;

    }

}
