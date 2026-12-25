# Bertil Agent Orchestrator

Bertil Agent Orchestrator runs **teams of Claude Code agents** on your own machine and lets you follow and join their discussion in the browser.

Each team member (a "Bertil") is its own [Claude Code](https://code.claude.com/) conversation, run through the `claude` command line tool with your own login. The members work at the same time: each one gets what is new in the discussion since its last turn, and answers or passes. You join in by writing (or talking) to the team. New messages can be read aloud in the browser, and the team page shows what each member is doing, such as `Working: Editing team.js`, and the model and effort it runs with.

- **Teams** have a name, a working directory that every member works in, and an optional shared setting.
- **Team templates** (`team_templates/*.yaml`) are predefined teams, such as a trip planning team with a leader and two experts, each member with its own model and effort. The start page creates a team from one with your first message; you can give it a name of its own, and everything else comes from the template.
- **"Needs you"**: when a team can't go on without you, a member asks in the discussion and you get a toast with the question. The start page and the team page highlight the team until you answer or dismiss it, and the team isn't paused meanwhile.
- **Cron jobs** give a team a prompt on a schedule, such as a weather update every 10 minutes. You can add them on the team page, and disable and enable them.
- **Members can manage their own team** through the server's API with `curl`: look up the team, add members and put them on call or take them off call. Every member is told the server's address and its team ID; a team template explains the calls, such as the software development team, whose lead developer hires specialists, hands out tasks and reports back.
- **A system tray icon** shows that the server is running, opens the web page and can stop the server. A member (or any program on your machine) can show you a toast, a small window in the bottom right corner of your screen, such as when the work is done. Toasts stack on top of each other, play a short ping unless they are silent, and close by themselves after a few seconds unless they are persistent, which stay until you click them.

## ⚠️ Before you run it

- **Members are general coding agents.** `claude-settings.json` lets them read and edit files, search and fetch from the web, and run **any shell command** in the team's working directory, without asking. Only `git push` is denied, and that rule is not a security boundary (the same command in another form is not matched). Only give a team a working directory you are fine with an agent changing.
- **Every turn uses your Claude plan.** Each member's turn is a real `claude` run with your login, and all members share your plan's usage limits. The limits are set in `config/` and are very high by default, so don't count on them to stop a costly team: a team stops after 240,000 turns, and each turn is capped at 10,000 Claude turns and $100 (Claude Code's own estimate). Lower them in `BERTIL_TEAM_MAX_TURNS`, `BERTIL_AGENT_MAX_TURNS` and `BERTIL_AGENT_MAX_BUDGET_USD` in `config/base.yaml`, for example to 100, 20 and 2.
- **The server is for this machine only, unless you change `BERTIL_WEBSERVER_BIND_IP`.** It always listens on `127.0.0.1`, by default only there, refuses requests that name another host, and refuses endpoint calls from other web pages. There is no login, so anything that can reach it can call it. If you let others on the network reach it, set a token first (`config/secrets.yaml`, see Configuration): whoever can call the server can run commands on your machine. The connection is plain http, so the token is sent unencrypted; only do this on a network you trust. The dashboard works on `localhost`, `127.0.0.1` or https, but not over plain http on a network IP, where browsers lack `crypto.randomUUID()`, so its calls fail; other programs, such as curl, still work there. The server itself only speaks http.

## Requirements

- Java 17 or newer (the JDK, for `javac`)
- [Claude Code](https://code.claude.com/) installed as `claude` on your `PATH`, and logged in
- A browser; talking to the team and having messages read aloud work best in Chrome or Edge

The dependencies (Undertow, Gson, SnakeYAML, Apache Commons IO and Lang) are checked in as jars in `libs/`, so there is no build tool to install.

## Start

On Windows, run `start.bat`; on macOS (or Linux), run `./start.sh`. Both compile the server into `out/` and start it.

Or compile and run by hand from the project folder (the classpath separator is `:` there, `;` on Windows):

```sh
CP=$(ls libs/*/*.jar | tr '\n' ':')
javac -encoding UTF-8 -d out -cp "$CP" $(find src -name '*.java')
java -cp "out:$CP" bertil.orchestrator.Main
```

When the server is up, it logs "Bertil Agent Orchestrator is started" with the dashboard's address. Open http://localhost:8085/dashboard/, or use the Bertil Agent Orchestrator icon (a white octopus) in the system tray: on Windows, double-click it; on macOS, click it and choose **Open dashboard**. Its menu (right-click on Windows, click on macOS) also has **Exit**, which stops the server and ends every team. On a system without a system tray, the server runs without the icon, but toasts still work.

Always start the server from the project folder, since it reads `assets/`, `config/`, `public/` and `team_templates/` from there.

To try it out, create a team from the **Example - Trip planning** template, with a first message such as "Plan two weeks in Kenya in March".

## Configuration

The settings are in one YAML file, `config/base.yaml`, as a flat list of names such as `BERTIL_WEBSERVER_PORT: 8085`, with a comment above each. Every setting there is is listed in that file. A missing or invalid setting, or a name that is no setting (in `base.yaml` or `secrets.yaml`), stops the server at startup, with a message that names it. If you have a `secrets.yaml` with the old names, rename them: `authenticationToken` is now `BERTIL_WEBSERVER_AUTHENTICATION_TOKEN`, `tts.elevenlabs.key` is `BERTIL_TTS_ELEVENLABS_KEY` and `tts.elevenlabs.voiceID` is `BERTIL_TTS_ELEVENLABS_VOICE_ID`.

The secrets are kept out of the repository, in `config/secrets.yaml` next to `base.yaml` (git-ignored), a flat list like `base.yaml`. The file and every setting in it are optional, and a file that is not valid YAML stops the server with its path. It may also set any setting of `config/base.yaml` again, such as `BERTIL_USER_NAME`, and then its value is used.

The server passes its token to each member's `claude` in the environment variable `BERTIL_WEBSERVER_AUTHENTICATION_TOKEN`, which is where they read it from. Put your values in the file, in double quotes:

```yaml
BERTIL_WEBSERVER_AUTHENTICATION_TOKEN: "a long random value"
BERTIL_TTS_ELEVENLABS_KEY: "your API key"
BERTIL_TTS_ELEVENLABS_VOICE_ID: "the voice ID"
```

| Setting | Default | What it is |
| --- | --- | --- |
| `BERTIL_WEBSERVER_PORT` | `8085` | The port the server listens on |
| `BERTIL_WEBSERVER_BIND_IP` | `127.0.0.1` | The IPv4 address the server binds to besides `127.0.0.1`, which it always listens on: `127.0.0.1` for this machine only, a network address of this machine, or `0.0.0.0` for all |
| `BERTIL_WEBSERVER_PUBLIC_FOLDER` | `public` | The folder the web files are served from; the dashboard is in its `dashboard/` folder |
| `BERTIL_WEBSERVER_CORS_ALLOWED_ORIGIN` | `http://localhost:8085` | The one other origin allowed to call the endpoints from a browser; change it along with the port |
| `BERTIL_AGENT_MAX_TURNS` | `10000` | The most Claude turns a member may take per turn in the discussion; every tool call is one |
| `BERTIL_AGENT_MAX_BUDGET_USD` | `100` | The most a member's turn may cost, in whole US dollars (Claude Code's own estimate) |
| `BERTIL_TEAM_MAX_TURNS` | `240000` | The most turns a team takes without you before it pauses; your next message resumes it |
| `BERTIL_TTS_ENGINE` | `browser` | What reads new messages aloud on the team page; `none` to read nothing aloud, `browser`, the browser's own text-to-speech, or `elevenlabs` |
| `BERTIL_TTS_SPEED` | `100` | How fast messages are read aloud, in percent; a whole number from `50` to `200`, where `100` is normal speed |
| `BERTIL_TTS_VOLUME` | `100` | How loud messages are read aloud, in percent; a whole number from `10` to `100`, where `100` is full volume |
| `BERTIL_WEBSERVER_AUTHENTICATION_TOKEN` | empty | The bearer token every endpoint call must send, as `Authorization: Bearer <token>`; empty (the default) means it is ignored. `config/base.yaml` lists it empty; put your own in `config/secrets.yaml`, which overrides it |
| `BERTIL_TTS_ELEVENLABS_KEY` (in `config/secrets.yaml`) | empty | Your ElevenLabs API key, which `get-settings` sends to the web pages |
| `BERTIL_TTS_ELEVENLABS_VOICE_ID` (in `config/secrets.yaml`) | empty | The ID of the ElevenLabs voice to speak with |
| `BERTIL_USER_NAME` | `Ducky McDuckface` | Your name, which every member is told; change it to your own |

The members' permissions are in `claude-settings.json`. Teams live only in the server's memory, so they are gone after a restart. Every run writes a log to `logs/`, with every prompt and answer. Each team's chat is also saved on its own, in `logs/teams/<teamID>/chat_events.txt` (with the team's name at the top), which is kept after a restart.

## How it works

The server is a small Java web server (Undertow) with no framework. It serves the files in `public/`, with the dashboard's web pages in `public/dashboard/` (plain HTML, CSS and JavaScript, no build step; the third-party scripts marked and DOMPurify, which render the chat as markdown, are in `public/dashboard/scripts/external/`), and a JSON API: every endpoint is a POST to `/?method=<name>&rid=<a random UUID>`, with a JSON object of string values as the body.

| Endpoint | Body | Answer |
| --- | --- | --- |
| `uptime` | | The plain text `ok` |
| `get-settings` | | `defaultWorkingDirectory`, `ttsEngine` (from `BERTIL_TTS_ENGINE`), `ttsSpeed` (a whole number in percent, from `BERTIL_TTS_SPEED`), `ttsVolume` (a whole number in percent, from `BERTIL_TTS_VOLUME`) and `userName` (from `BERTIL_USER_NAME`, which the pages send your messages under), `elevenlabsKey` and `elevenlabsVoiceID` (from `BERTIL_TTS_ELEVENLABS_KEY` and `BERTIL_TTS_ELEVENLABS_VOICE_ID`, `""` for none) |
| `get-all-teams` | | `teams`, a list of team summaries |
| `get-team` | `teamID` | The team summary, plus `initialTeamPrompt`, `members`, `events` and `cronJobs` |
| `create-team` | `name` (3 to 128 characters, and not another team's name, ignoring case), `workingDirectory`, `maxConcurrentWorkers`, `initialTeamPrompt` (optional) | The team summary |
| `create-team-from-template` | `teamTemplateID` (the template's `id`), and optional `name` and `userMessage` (your first message). A missing or `""` value means the template's own (no message for `userMessage`) | The team summary |
| `update-team-current-task` | `teamID`, `currentTask` (`""` clears it) | The team summary |
| `update-team-needs-user` | `teamID`, `needsUser` (`""` clears it); a new question also shows a toast | The team summary |
| `create-team-member` | `teamID`, `name`, `title`, `modelName`, `modelEffort`, `initialPrompt` (optional) | The team summary |
| `update-team-member-on-call` | `teamID`, `memberID`, `onCall` (`"true"` or `"false"`) | The member |
| `update-team-member-current-task` | `teamID`, `memberID`, `currentTask` (`""` clears it) | The member |
| `create-team-event` | `teamID`, `type`, `author`, `text`. `type` `"USER_MESSAGE"` is a message from a person the team works for, with their name as `author` (such as `"Christoffer"`), shown as `"Christoffer (User)"`; it answers what the team needs you for, resets the turns without the user and resumes a paused team. `type` `"EXTERNAL_EVENT"` is from a script or feed, such as `author` `"Game feed"` (3 to 128 characters; a shorter or longer one, or one ending in `"(User)"`, is a 400). Any other type is a 400. | The team summary |
| `create-team-cron-job` | `teamID`, `name`, `pattern` (five-field cron), `prompt` | The team summary |
| `create-team-named-directory` | `teamID`, `name` (the short label the prompts use, such as `app`), `directory` (must exist; a relative one is read from the working directory), `description` (optional) | The named directory: `name`, `directory` (absolute), `description` |
| `update-team-cron-job-enabled` | `teamID`, `cronJobID`, `enabled` (`"true"` or `"false"`) | The cron job |
| `get-team-by-name` | `name`, such as an auto-created team's template name (ignoring case); no team with that name is a 400 | `teamID` |
| `update-team-name` | `teamID`, `name` (3 to 128 characters, and not another team's name) | The team summary |
| `delete-team` | `teamID`; kills every member's `claude` and thread and removes the team from the server (its log files stay) | The team's last summary |
| `get-all-team-templates` | | `teamTemplates`, a list of templates as in [team_templates/README.md](team_templates/README.md) |
| `get-team-template-by-name` | `name` (ignoring case); no template with that name is a 400 | The template, as in [team_templates/README.md](team_templates/README.md) |
| `create-toast` | `teamID` (the team it is from, whose name the toast shows above the title), `title`, `text`, `silent` (optional, `"true"` for no sound, `"false"` by default), `persistent` (optional, `"true"` to stay until clicked, `"false"` by default) | The plain text `ok` |

`create-team` requires `workingDirectory`: the folder every member of the team works in, such as `C:\code\my-repo`. It must be an existing folder on this machine; a missing, blank or non-existing one gets a 400 that says so, and no team is created. The exception is a path with `{teamID}` in it, such as `team-workspaces/{teamID}`: the server fills in the new team's ID and creates the folder, which stays after the team is deleted. It also requires `maxConcurrentWorkers`: how many members may work at the same time, a whole number of at least 1, sent as a string such as `"3"`. When that many are working, a member with something to answer is `WAITING`; a free place goes to the one whose last turn ended longest ago.

`create-team-named-directory` adds a named directory to a team: a short name the prompts use (such as `app`) for a directory the team works in besides its working directory, such as `git_repos/app1`. Add them before the first member, since a member gets them when it is created: every member's system prompt lists them, and each directory is passed to `claude` with `--add-dir`. A 400 when the team already has members, when the directory does not exist, when the name is taken (ignoring case), or when the team has 24 already. A team made from a team template gets the template's `namedDirectories` this way, before its members.

`create-team-from-template` makes a whole team from a team template in one call: the team, its named directories, your first message (posted under `BERTIL_USER_NAME` before any member joins), its members and its cron jobs. Apart from the message, only `name` can replace a value of the template: for another working directory, number of workers or named directories, make your own template. A template ID that isn't a UUID or is unknown, or a bad value, gets a 400, and no team is left behind.

Apart from `uptime` and `create-toast`, every answer is a JSON object. A mistake in the request, such as an unknown team ID, gets a 400 with the reason as plain text, and so does `create-toast` on a machine without a screen.

- **A team summary** has `id`, `name`, `workingDirectory`, `status` (such as `"Max and Sarah are thinking..."`, `"Idle"`, or `"Paused: Max's run failed"` and `"Paused: 200 turns without the user"`, which your next message resumes), `currentTask` (what the team says it is working on and how far it has come, such as `"Reviewing version 9, 2 of 3 parts done"`, or `""`), `needsUser` (what it needs you for, such as `"Should I use Postgres or SQLite?"`, or `""`; cleared when a user message is created), `maxTurns`, `maxConcurrentWorkers`, `memberCount`, `eventCount`, `totalCostUSD` and `totalTurns` (Claude turns, not the turns that `maxTurns` limits).
- **An event** has `id`, `type` (such as `"MEMBER_MESSAGE"` or `"EXTERNAL_EVENT"`), `time` (ISO 8601, UTC), `author` (left out for an on call, cron job or task update), `text`, `shouldBeActedOn` and `visibleForAgents` (fixed per type; `false` for an event members never get, which the team page marks as hidden from agents). Putting a member on call or taking it off call is a `"MEMBER_ON_CALL_UPDATED"` event, and enabling or disabling a cron job is a `"CRON_JOB_ENABLED_UPDATED"` event; a member reporting a new current task, or clearing it, is a `"MEMBER_TASK_UPDATED"` event, which the team page never reads aloud. All three are hidden from agents and give nobody a turn.
- **A cron job** has `id`, `name` (such as `"Report weather"`), `pattern`, `prompt`, `enabled` (`true` by default; a disabled one is skipped until it is enabled again) and `lastRun` (ISO 8601, UTC, or `""` when it has not run yet).
- **A member** has:

| Field | What it is |
| --- | --- |
| `id` | The member's ID, which `update-team-member-on-call` and `update-team-member-current-task` take as `memberID` |
| `name` | The member's name |
| `title` | What the member does in the team, such as `"Back-end developer"`, or `""` |
| `onCall` | `true` or `false`; a member that is off call gets no turns until it is put on call again |
| `status` | `"WAITING"` (it has something to answer, but `maxConcurrentWorkers` members are already working), `"RESTING"` (it passed on its last turns, so it rests for 2 to 64 seconds before it reads what is new; a message from you ends the rest), `"WORKING"` while its `claude` runs, `"IDLE"` when it doesn't, or `"KILLED"` while its team is being deleted |
| `currentTechnicalActivity` | The low-level step it is on right now, such as `"Editing team.js"`, `"Running git status"` or `"Thinking"`; `""` unless it is working |
| `currentTask` | What it says it is working on, such as `"Reviewing WebServerService for security issues"`, or `""`; every member may report its own, and work is given out in the discussion; a change adds a hidden `"MEMBER_TASK_UPDATED"` event |
| `modelName` | The model it runs with, chosen when it was added, such as `"sonnet"` |
| `modelEffort` | The effort level it runs with, chosen when it was added, such as `"medium"` |
| `restingSecondsLeft` | How many seconds it still rests when its `status` is `"RESTING"`; `0` otherwise |
| `lastTurnEnded` | When its last turn ended, whether it answered, passed or failed (ISO 8601, UTC); `""` before its first turn has ended |
| `agentInstanceSessionID` | The Claude Code session ID of its conversation, which `claude --resume` takes when run in the team's working directory; `""` before its first answer, and it can change later |
| `promptSuggestion` | The next prompt its agent predicts you will write, from its last answered prompt; `""` for none |
| `initialPrompt` | Its brief for its first turn, or `""` |
| `totalCostUSD` | What it has cost so far (Claude Code's own estimate) |
| `totalTurns` | The Claude turns it has taken so far |

Members work at the same time, and `"IDLE"` means that a member has finished its last turn, not that it is done with its task.

The examples below send the token from the environment variable `BERTIL_WEBSERVER_AUTHENTICATION_TOKEN`. The server sets it for its members only, so to run them yourself, first set it in your own shell to the same value (leave it unset if you have no token), such as with `export BERTIL_WEBSERVER_AUTHENTICATION_TOKEN="a long random value"`.

For example, to get every team:

```sh
curl -s -X POST -H "Content-Type: application/json" -H "Authorization: Bearer $BERTIL_WEBSERVER_AUTHENTICATION_TOKEN" -d '{}' "http://localhost:8085/?method=get-all-teams&rid=3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"
```

To add a member called John with the title "senior backend developer" to a team, running sonnet with medium effort (both are required; the server has no default):

```sh
curl -s -X POST -H "Content-Type: application/json" -H "Authorization: Bearer $BERTIL_WEBSERVER_AUTHENTICATION_TOKEN" -d '{"teamID":"<teamID>","name":"john","title":"senior backend developer","modelName":"sonnet","modelEffort":"medium"}' "http://localhost:8085/?method=create-team-member&rid=7b2e9d4a-5c1f-4e8b-a3d6-9f0c2b1e8d47"
```

To show what a member is working on, which every member is told how to do for itself (send `""` to clear it; it is only shown on the team page, not in the discussion):

```sh
curl -s -X POST -H "Content-Type: application/json" -H "Authorization: Bearer $BERTIL_WEBSERVER_AUTHENTICATION_TOKEN" -d '{"teamID":"<teamID>","memberID":"<memberID>","currentTask":"Reviewing WebServerService for security issues"}' "http://localhost:8085/?method=update-team-member-current-task&rid=c4a1f7e2-8b3d-4f6a-9e05-1d2b3c4d5e6f"
```

The server runs every agent through the interface `bertil.agentinstance.AgentInstance`, so other agents can be added; Claude Code is the only one for now. `src/bertil/claudewrapper/` is a copy of [Bertil Claude Wrapper](https://github.com/bertil-agents/bertil-claude-wrapper), which runs `claude` and reads its answers. [CLAUDE.md](CLAUDE.md) describes the architecture in detail.

## Team templates

See [team_templates/README.md](team_templates/README.md) for the format. Every template has its own `id`, a UUID, so give a copied template a new one. These examples ship with the project:

- `example_trip_planner.yaml`: a leader and two travel experts.
- `example_scheduled_weather.yaml`: a weather reporter with a cron job.
- `example_philosophers.yaml`: a discussion between philosophers, where every team gets a workspace folder of its own.
- `example_cross_project_team.yaml`: a back-end and a front-end developer, each in a named directory. Before you use it, set its `workingDirectory` to a folder that has `be/` and `app/` in it, and restart the server.
- `example_software_team.yaml`: a single lead developer who doesn't code, but hires a specialist per domain (such as a back-end developer, a front-end developer or a test engineer) through the team API, puts them on call and takes them off call, hands out tasks in the discussion, follows up and reports back to you, with a toast when the work is done or you are needed. Its prompt documents the API calls, so copy it for your own self-managing teams. Every member shows what it is working on before it starts on a task, so you can follow the work in the "Current task" column on the team page. The lead also keeps the whole team's current task up to date, which is shown at the top of the team page and on the start page. The specialists it hires change files and run commands in the team's working directory.

## Contributing and license

Contributions are welcome; see [CONTRIBUTING.md](CONTRIBUTING.md).

Bertil Agent Orchestrator is licensed under the [Apache License 2.0](LICENSE). The libraries in `libs/` are under the same license; see [NOTICE](NOTICE).
