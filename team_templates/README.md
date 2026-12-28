# Team templates

This is where all team templates are kept: predefined teams, one YAML file per template, such as `example_trip_planner.yaml`. The start page lists them, and creates a team from one with your first message. There you only choose the team's name; everything else comes from the template.

The server reads every `.yaml` file in this folder and its subfolders once, at startup, so restart it after adding or changing a template. A broken template stops the server from starting, with a message that names the file, and so does a missing folder. The endpoint `get-all-team-templates` returns them all.

A template has:

- `id` (required): a UUID, such as `"3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"`, that tells the template apart even if you rename it. Give every new or copied template a new random one (such as from `uuidgen`, or `[guid]::NewGuid()` in PowerShell); a missing one, one that isn't a UUID, or two templates with the same one (ignoring case) stop the server, with a message that names the file or files.
- `name` (required): shown on the start page (the examples are all named `Example - ...`), and the name of a team made from it when you don't give one. It must be different from every other template's name, ignoring case; two templates with the same name stop the server, with a message that names both files.
- `prompt` (optional): the setting every member shares; it becomes the team's first event.
- `workingDirectory` (optional): the folder every member works in, such as `'C:\code\my-repo'`, or `"."` for the folder the server runs from (the project folder). A relative folder is relative to that folder too. When it is missing, the project folder is used. You can't change it on the start page, so for another folder make a copy of the template (with a new `id` and `name`) and restart the server. It isn't checked at startup, so a folder that doesn't exist gives an error only when a team is made from the template. To give every team a folder of its own, put `{teamID}` in the path, such as `"team-workspaces/{teamID}"`: the server fills in the new team's ID and creates the folder, which stays after the team is deleted. Only a path with `{teamID}` is created for you. A folder inside the project folder also makes the members read the project's `CLAUDE.md`. See `example_philosophers.yaml`.
- `maxConcurrentWorkers` (required): how many members may work at the same time, a whole number of at least 1, such as `"3"`. The start page shows it, but you can't change it there; for another number, make your own template. When that many are working, a member with something to answer is WAITING; a free place goes to the one whose last turn ended longest ago.
- `autoCreate` (required): `"true"` to have the server create a team from the template by itself every time it starts, such as for a team that only runs cron jobs, or `"false"` to create it from the start page. An auto-created team gets the template's name as its name, its working directory (or the project folder) and its members and cron jobs, with no first message from you. If it can't be created, such as when its working directory doesn't exist, the server doesn't start and says why.
- `members` (optional): the members, in the order they join, each with a `name` (required), a `title` (required), such as "Travel expert", which shows in the members table, a `modelName` (required), the model its agent runs, such as `"opus"`, `"sonnet"` or `"haiku"`, a `modelEffort` (required), how hard the model thinks, such as `"low"`, `"medium"` or `"high"`, a `ttsEnabled` (required), `"true"` to read the member's messages aloud on the team page or `"false"` not to, and a `prompt` (optional), its brief for its first turn. The model and effort can be anything the `claude` command accepts; they aren't checked at startup, so a wrong one gives an error only when the member runs.
- `namedDirectories` (required, `[]` for none): the named directories a team works in, each with a `name` (required), a `directory` (required, relative to the working directory or absolute) and a `description` (optional). When a team is made from the template, each one is added to it before the members, since a member's system prompt lists them and each directory is passed to `claude` with `--add-dir` when it starts, so "be" always means the same directory. A name is 1 to 64 characters with no line breaks, a description at most 256 (line breaks become spaces), names must differ ignoring case and there are at most 24, or the server stops at startup with the file's name. A team that uses no named directories writes `namedDirectories: []`. See `example_cross_project_team.yaml`.
- `cronJobs` (optional): prompts the team gets on a schedule, each with a short `name` (such as `"Report weather"`), a five-field cron `pattern` (such as `"0 * * * *"` for every hour, in the server's local time) and a `prompt`, all required. See `example_scheduled_weather.yaml`.

```yaml
id: "3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"
name: "Example - Trip planning"
maxConcurrentWorkers: "3"
autoCreate: "false"
namedDirectories: []
prompt: "We are a team planning a trip for the user."

members:
  - name: "Sarah"
    title: "Travel expert"
    modelName: "sonnet"
    modelEffort: "medium"
    ttsEnabled: "true"
    prompt: |-
      You are Sarah, an expert on travel in Africa.
      Give concrete facts, such as the best month to go.
```

Some things to know about YAML:

- Put every short value in double quotes, and write long texts, such as prompts, as blocks with `|-` or `>-`. Then no character in them has a special meaning by accident: without quotes, a cron pattern that starts with `*` stops the server, and a ` #` quietly cuts off the rest of the text as a comment.
- `|-` starts a text that keeps its line breaks. `>-` starts one whose lines are joined into one paragraph, so a long text can be wrapped. Both need the text to be indented, and need no quotes or escaping inside it.
- Write a Windows path in single quotes, such as `'C:\code\my-repo'`; in double quotes every `\` must be doubled.
- A misspelled field, such as `promt`, stops the server too, with the line it is on.
- A line that starts with `#` is a comment.

Every member's system prompt tells it its team's ID and the server's address (`http://127.0.0.1:<port>/`), but not how to call the team API: a template can't know the ID or the port, so its prompts refer to them. Every member also gets the server's token in the environment variable `BERTIL_WEBSERVER_AUTHENTICATION_TOKEN` (empty when there is none), and every curl call sends it with the header `Authorization: Bearer $BERTIL_WEBSERVER_AUTHENTICATION_TOKEN`, so the token is never written into a prompt. `example_software_team.yaml` shows how: its lead developer's prompt documents the curl calls to see the team, hire members, put them on call or take them off call, add a named directory (`create-team-named-directory`) and show the user a toast.

Every member is also told its own ID and the call to show what it is working on, which the team page shows in the "Current task" column. Each turn reminds the member of what it last reported, so it can correct or clear it. Reporting is optional by default; a template can require it in its `prompt`, as `example_software_team.yaml` does.

A team has a current task too, for what the whole team is working on and how far it has come, shown at the top of the team page and on the start page. The server doesn't tell the members about it: have the team leader's prompt explain the call (`update-team-current-task`), as `example_software_team.yaml` does.

Every member is also told how to say that the team needs the user (`update-team-needs-user`), which shows a toast and marks the team on the web pages until the user answers. In a team with a leader, have the prompts say that only the leader does this, as `example_software_team.yaml` and `example_trip_planner.yaml` do.

Messages are read aloud on the team page, so the examples ask the members for short answers in plain text, without markdown.
