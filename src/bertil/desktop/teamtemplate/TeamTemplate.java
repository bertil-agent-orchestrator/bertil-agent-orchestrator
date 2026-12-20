package bertil.desktop.teamtemplate;

import java.util.List;

// A team template as it is stored in templates/teams/<name>.json, such as templates/teams/example_trip_planner.json.
// A data model only: public fields that Gson fills in from the JSON, and no methods.
public class TeamTemplate {

    // What the template is called, such as "Trip planning"; required. Shown on the start page, and the label of a team made from it when the user gives none
    public String name;

    // The setting every member shares, such as "We are planning a trip for the user."; it becomes the team's initial team prompt, its first event. Missing in the JSON means none (""), filled in by TeamTemplateService
    public String prompt;

    // The folder every member of a team made from the template works in, such as "C:\code\my-repo" or "." for the project folder; optional. Missing in the JSON means none (""), and the start page then uses the project folder.
    // TeamTemplateService makes a relative folder absolute, so the start page gets a full path
    public String workingDirectory;

    // The members a team made from the template starts with, in the order they take turns; missing in the JSON means none (an empty list)
    public List<Member> members;

    // The prompts a team made from the template gets on a schedule; missing in the JSON means none (an empty list)
    public List<CronJob> cronJobs;

    // One member of the template: { "name": "Sarah", "title": "Travel expert", "prompt": "You are Sarah, an expert on travel in Africa." }
    public static class Member {

        // What the member is called, such as "Sarah"; required
        public String name;

        // What the member does in the team, such as "Travel expert"; required, like the name
        public String title;

        // Who the member is and what it should do, such as "You are Sarah, an expert on travel in Africa."; missing in the JSON means none ("")
        public String prompt;

    }

    // One scheduled prompt of the template: { "name": "Report weather", "pattern": "0 * * * *", "prompt": "Give the user a weather update." }
    public static class CronJob {

        // What the job is called, such as "Report weather"
        public String name;

        // When the job runs, as a five-field cron pattern, such as "0 * * * *" for every hour
        public String pattern;

        // What the team is told each time the job runs
        public String prompt;

    }

}
