// The start page: every team, refreshed every few seconds, and a form to create a new team.
(() => {

    // How often the list of teams is fetched again, in milliseconds
    const REFRESH_INTERVAL_MS = 5000;

    // The cost in dollars with 4 decimals, such as "$0.1234", since the server's numbers can carry float noise such as 0.30000000000000004
    const formatCost = ( costUSD ) => {
        return `$${costUSD.toFixed(4)}`;
    };

    // Fills the container with a table of every team, each label linking to the team's page; shows the error instead when the request fails.
    const updateTeams = async ( container, errorParagraph ) => {

        let response;
        try {
            response = await bertilAPI.getAllTeams();
        } catch( error ) {
            errorParagraph.innerText = `Could not get the teams: ${error.message}`;
            return;
        }
        errorParagraph.innerText = "";

        // Built from scratch every time, since the table has no inputs that would lose what the user typed
        bertilComponents.clearChildren(container);

        if( response.teams.length === 0 ) {
            bertilComponents.appendParagraph(container, {
                label: "No teams yet. Create one below."
            });
            return;
        }

        const table = bertilComponents.appendTable(container);

        // The header row, styled by the stylesheet as the first row of the table
        const header = bertilComponents.appendTableRow(table);
        for( const label of ["Team", "ID", "Status", "Needs you", "Current task", "Members", "Turns", "Cost"] ) {
            bertilComponents.appendTableCell(header, {
                label: label
            });
        }

        // One row per team, in the order they were created
        for( const team of response.teams ) {
            const row = bertilComponents.appendTableRow(table);
            const labelCell = bertilComponents.appendTableCell(row);
            bertilComponents.appendLink(labelCell, {
                label: team.name,
                href: `/dashboard/team.html?id=${encodeURIComponent(team.id)}`
            });
            bertilComponents.appendTableCell(row, {
                label: team.id
            });
            bertilComponents.appendTableCell(row, {
                label: team.status
            });
            // What the team needs the user for, highlighted so it stands out among many teams
            bertilComponents.appendTableCell(row, {
                label: team.needsUser === "" ? "No" : team.needsUser,
                className: team.needsUser === "" ? "" : "needs-user"
            });
            // What the team says it is working on and how far it has come, if it has reported it
            bertilComponents.appendTableCell(row, {
                label: team.currentTask === "" ? "None" : team.currentTask,
                className: "current-task"
            });
            bertilComponents.appendTableCell(row, {
                label: String(team.memberCount)
            });
            bertilComponents.appendTableCell(row, {
                label: String(team.totalTurns)
            });
            bertilComponents.appendTableCell(row, {
                label: formatCost(team.totalCostUSD)
            });
        }
    };

    // Adds the form that creates a team, either empty or from a team template, then opens the new team's page.
    // The label and working directory are shared: whichever create button is pressed uses them.
    const appendCreateTeam = ( parent ) => {

        bertilComponents.appendHeader2(parent, {
            label: "Create team"
        });

        bertilComponents.appendParagraph(parent, {
            label: "Give the team a name and a working directory, then create it empty or from a team template. A team from a template is called after the template if the name is left empty."
        });

        const nameInput = bertilComponents.appendInputText(parent);
        nameInput.placeholder = "What the team is called, such as \"Trip planning\"";

        // The folder every member works in: where they read files, and what "ls" lists
        const workingDirectoryInput = bertilComponents.appendInputText(parent);
        workingDirectoryInput.placeholder = "Working directory on this machine, such as \"C:\\code\\my-repo\"";

        // With a text above it rather than a placeholder, which wouldn't show once the default is filled in
        bertilComponents.appendParagraph(parent, {
            label: "Max concurrent workers: how many members may work at the same time."
        });
        const maxConcurrentWorkersInput = bertilComponents.appendInputNumber(parent);
        maxConcurrentWorkersInput.min = "1";

        const errorParagraph = bertilComponents.appendParagraph(parent, {
            className: "error"
        });

        // Filled in with the server's defaults, such as the project folder, which only the server knows; left alone if the user has already typed something
        bertilAPI.getSettings().then(( settings ) => {
            if( workingDirectoryInput.value === "" ) {
                workingDirectoryInput.value = settings.defaultWorkingDirectory;
            }
            if( maxConcurrentWorkersInput.value === "" ) {
                maxConcurrentWorkersInput.value = String(settings.defaultMaxConcurrentWorkers);
            }
        }).catch(( error ) => {
            errorParagraph.innerText = `Could not get the settings: ${error.message}`;
        });

        // Whether a team is being created right now, so a double click or a second Enter doesn't create it twice
        let creating = false;

        // Creates the team, posts the user's first message (if any), then adds one member per template member (none for an empty team), and goes to its page.
        // The message goes in before the members, so every member's first turn answers it instead of starting without it.
        // The label, working directory and max concurrent workers are required by the server, so empty ones are stopped here first.
        const createTeam = async ( template, firstMessage = "", workingDirectoryOverride = undefined, maxConcurrentWorkersOverride = undefined ) => {
            if( creating ) {
                return;
            }
            creating = true;
            try {
                await createTeamOnce(template, firstMessage, workingDirectoryOverride, maxConcurrentWorkersOverride);
            } finally {
                creating = false;
            }
        };

        // Does the work of createTeam, once.
        const createTeamOnce = async ( template, firstMessage, workingDirectoryOverride, maxConcurrentWorkersOverride ) => {
            let teamName = nameInput.value.trim();
            // A team from a template is called after the template unless the user typed a name, so the name field can be left empty for templates
            if( teamName === "" && template !== undefined && template.name !== undefined && template.name !== null ) {
                teamName = template.name;
            }
            // A template row passes its own working directory and max concurrent workers; the empty team uses the form's fields
            const workingDirectory = workingDirectoryOverride === undefined ? workingDirectoryInput.value.trim() : workingDirectoryOverride;
            const maxConcurrentWorkers = maxConcurrentWorkersOverride === undefined ? maxConcurrentWorkersInput.value.trim() : maxConcurrentWorkersOverride;
            if( teamName === "" ) {
                errorParagraph.innerText = "Give the team a name.";
                return;
            }
            if( workingDirectory === "" ) {
                errorParagraph.innerText = "Give the team a working directory.";
                return;
            }
            // A number input gives "" for anything that isn't a number; the server checks the rest, such as 0
            if( maxConcurrentWorkers === "" ) {
                errorParagraph.innerText = "Give the team a number of max concurrent workers.";
                return;
            }
            const members = template === undefined ? [] : template.members;
            // The server refuses two members with the same name (ignoring case and spaces around it), and a blank title, model or effort, so a template like that is stopped here, before the team exists and is left half-built
            const memberNames = new Set();
            for( const member of members ) {
                if( member.title === undefined || member.title === null || member.title.trim() === "" ) {
                    errorParagraph.innerText = `The template's member ${member.name} has no title, so the team was not created.`;
                    return;
                }
                if( member.modelName === undefined || member.modelName === null || member.modelName.trim() === "" ) {
                    errorParagraph.innerText = `The template's member ${member.name} has no model, so the team was not created.`;
                    return;
                }
                if( member.modelEffort === undefined || member.modelEffort === null || member.modelEffort.trim() === "" ) {
                    errorParagraph.innerText = `The template's member ${member.name} has no effort, so the team was not created.`;
                    return;
                }
                const memberName = member.name.trim().toLowerCase();
                if( memberNames.has(memberName) ) {
                    errorParagraph.innerText = `The template has two members named "${member.name}", so the team was not created.`;
                    return;
                }
                memberNames.add(memberName);
            }
            // The template's prompt is the setting every member shares; an empty team, or a template without one, sends "", since the server never takes a missing prompt
            const teamPrompt = template === undefined || template.prompt === undefined || template.prompt === null ? "" : template.prompt;
            let team;
            try {
                team = await bertilAPI.createTeam(teamName, workingDirectory, teamPrompt, maxConcurrentWorkers);
            } catch( error ) {
                errorParagraph.innerText = `Could not create the team: ${error.message}`;
                return;
            }
            // A user message under the user's name, as if typed on the team's page; the name comes from the server's settings
            if( firstMessage !== "" ) {
                try {
                    const settings = await bertilAPI.getSettings();
                    await bertilAPI.createUserMessage(team.id, settings.userName, firstMessage);
                } catch( error ) {
                    errorParagraph.innerText = `The team "${teamName}" was created, but sending your message failed: ${error.message}`;
                    return;
                }
            }
            // One at a time, so the members join in the template's order; the template's prompt is the member's initial prompt, and its model and effort are the member's own
            // A template member without a prompt sends "", since the server never takes a missing prompt
            for( const member of members ) {
                try {
                    await bertilAPI.createTeamMember(team.id, member.name, member.title, member.prompt === undefined || member.prompt === null ? "" : member.prompt, member.modelName, member.modelEffort);
                } catch( error ) {
                    // The team exists by now, so the error says so instead of leaving the user to find a half-built team
                    errorParagraph.innerText = `The team "${teamName}" was created, but adding ${member.name} failed: ${error.message}`;
                    return;
                }
            }
            // The template's cron jobs, if it has any; a template without them has no cronJobs in its JSON
            const cronJobs = template === undefined || template.cronJobs === undefined || template.cronJobs === null ? [] : template.cronJobs;
            for( const cronJob of cronJobs ) {
                try {
                    await bertilAPI.createTeamCronJob(team.id, cronJob.name, cronJob.pattern, cronJob.prompt);
                } catch( error ) {
                    // The team exists by now, so the error says so instead of leaving the user to find a half-built team
                    errorParagraph.innerText = `The team "${teamName}" was created, but adding the cron job "${cronJob.name}" failed: ${error.message}`;
                    return;
                }
            }
            window.location.href = `/dashboard/team.html?id=${encodeURIComponent(team.id)}`;
        };

        bertilComponents.appendButton(parent, {
            label: "Create empty team",
            onclick: () => createTeam()
        });

        // Enter in any of the inputs creates an empty team, as people expect from a short form
        for( const input of [nameInput, workingDirectoryInput, maxConcurrentWorkersInput] ) {
            input.addEventListener("keydown", ( event ) => {
                if( event.key === "Enter" ) {
                    createTeam();
                }
            });
        }

        appendTeamTemplates(parent, createTeam, errorParagraph);
    };

    // Adds a table of every team template, its members, its own inputs for the working directory and max concurrent workers, and a Create button that creates a team from it with the form's label and that row's inputs.
    // Fetched once, since templates only change when the server restarts.
    const appendTeamTemplates = async ( parent, createTeam, errorParagraph ) => {

        bertilComponents.appendHeader2(parent, {
            label: "Team templates"
        });

        const container = bertilComponents.appendDiv(parent);

        let response;
        try {
            response = await bertilAPI.getAllTeamTemplates();
        } catch( error ) {
            errorParagraph.innerText = `Could not get the team templates: ${error.message}`;
            return;
        }

        if( response.teamTemplates.length === 0 ) {
            bertilComponents.appendParagraph(container, {
                label: "No team templates. Add them as YAML files in templates/teams/."
            });
            return;
        }

        // The project folder, which only the server knows, for templates without a working directory; empty if the settings can't be fetched, so the user fills it in
        let defaultWorkingDirectory = "";
        try {
            const settings = await bertilAPI.getSettings();
            defaultWorkingDirectory = settings.defaultWorkingDirectory;
        } catch( error ) {
            errorParagraph.innerText = `Could not get the settings: ${error.message}`;
        }

        const table = bertilComponents.appendTable(container);

        // The header row, styled by the stylesheet as the first row of the table
        const header = bertilComponents.appendTableRow(table);
        for( const label of ["Template", "Members", "Working directory", "Max concurrent workers", "Your first message", ""] ) {
            bertilComponents.appendTableCell(header, {
                label: label
            });
        }

        // One row per template: its name, its member names, in the order they join, the user's first message and its Create button
        for( const template of response.teamTemplates ) {
            const row = bertilComponents.appendTableRow(table);
            // A template without a name in its JSON still gets a row, so it can be told apart by its members
            bertilComponents.appendTableCell(row, {
                label: template.name === undefined || template.name === null ? "Unnamed" : template.name
            });
            bertilComponents.appendTableCell(row, {
                label: template.members.map(( member ) => `${member.name} (${member.title})`).join(", ")
            });
            // The folder the team's members work in, prefilled from the template, or from the project folder when the template has none
            const workingDirectoryCell = bertilComponents.appendTableCell(row);
            const templateWorkingDirectoryInput = bertilComponents.appendInputText(workingDirectoryCell);
            templateWorkingDirectoryInput.placeholder = "Working directory";
            templateWorkingDirectoryInput.value = template.workingDirectory === undefined || template.workingDirectory === null || template.workingDirectory.trim() === "" ? defaultWorkingDirectory : template.workingDirectory;
            // How many of the team's members may work at the same time, prefilled from the template, which always has it
            const maxConcurrentWorkersCell = bertilComponents.appendTableCell(row);
            const templateMaxConcurrentWorkersInput = bertilComponents.appendInputNumber(maxConcurrentWorkersCell);
            templateMaxConcurrentWorkersInput.min = "1";
            templateMaxConcurrentWorkersInput.value = String(template.maxConcurrentWorkers);
            const messageCell = bertilComponents.appendTableCell(row);
            // A text area, so the message can have several lines
            const messageInput = bertilComponents.appendTextArea(messageCell);
            messageInput.placeholder = "What the team should do, such as \"Plan two weeks in Kenya in March\" (Enter creates the team, Shift+Enter makes a new line)";

            // Required, since the members take their first turns as soon as they join, and without it they would start with nothing to work on
            const createFromTemplate = () => {
                const firstMessage = messageInput.value.trim();
                if( firstMessage === "" ) {
                    errorParagraph.innerText = "Write your first message to the team.";
                    return;
                }
                createTeam(template, firstMessage, templateWorkingDirectoryInput.value.trim(), templateMaxConcurrentWorkersInput.value.trim());
            };

            const buttonCell = bertilComponents.appendTableCell(row);
            bertilComponents.appendButton(buttonCell, {
                label: "Create",
                onclick: createFromTemplate
            });

            // Enter in the message creates the team too, like the other inputs on the page, and Shift+Enter makes a new line, which the text area does by itself.
            // An Enter that only confirms a word in an input method (such as for Japanese) is left alone
            messageInput.addEventListener("keydown", ( event ) => {
                if( event.key === "Enter" && !event.shiftKey && !event.isComposing ) {
                    // Keeps the text area from also adding a line break
                    event.preventDefault();
                    createFromTemplate();
                }
            });
        }
    };

    // Adds the Settings section: the authentication token, which bertilAPI saves in this browser and sends with every request; saving an empty field removes it
    const appendSettings = ( parent ) => {

        bertilComponents.appendHeader2(parent, {
            label: "Settings"
        });

        bertilComponents.appendParagraph(parent, {
            label: "The authentication token the server asks for. It is saved in this browser, so you only type it once. Save an empty field to remove it."
        });

        // A password field, so the token is not shown on the screen; it starts with the saved token, if there is one
        const tokenInput = bertilComponents.appendInputText(parent);
        tokenInput.type = "password";
        tokenInput.placeholder = "Authentication token";
        tokenInput.value = bertilAPI.getToken();

        // Says whether the token was saved, after Save is pressed
        const statusParagraph = bertilComponents.appendParagraph(parent);

        // Saves the token for the requests that follow and in this browser, then says so
        bertilComponents.appendButton(parent, {
            label: "Save",
            onclick: () => {
                bertilAPI.setToken(tokenInput.value.trim());
                statusParagraph.innerText = tokenInput.value.trim() === "" ? "The token was removed." : "The token was saved.";
            }
        });
    };

    // Builds the page, then refreshes the list of teams every few seconds, so new teams, statuses and costs show without reloading
    bertilComponents.appendHeader1(document.body, {
        label: "Bertil Agent Orchestrator"
    });

    bertilComponents.appendHeader2(document.body, {
        label: "Current Teams"
    });

    const errorParagraph = bertilComponents.appendParagraph(document.body, {
        className: "error"
    });
    const teamsContainer = bertilComponents.appendDiv(document.body);

    appendCreateTeam(document.body);

    // The settings come last, after the form and the templates
    appendSettings(document.body);

    updateTeams(teamsContainer, errorParagraph);
    setInterval(() => updateTeams(teamsContainer, errorParagraph), REFRESH_INTERVAL_MS);

})();
