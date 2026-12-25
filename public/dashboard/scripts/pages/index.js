// The start page: every team, refreshed every few seconds, and a form to create a new team.
(() => {

    // How often the list of teams is fetched again, in milliseconds
    const REFRESH_INTERVAL_MS = 5000;

    // The cost in dollars with 4 decimals, such as "$0.1234", since the server's numbers can carry float noise such as 0.30000000000000004
    const formatCost = ( costUSD ) => {
        return `$${costUSD.toFixed(4)}`;
    };

    // One named directory as "name: directory (description)", leaving out the description when it has none
    const formatNamedDirectory = ( namedDirectory ) => {
        const hasDescription = namedDirectory.description !== undefined && namedDirectory.description !== null && namedDirectory.description !== "";
        return `${namedDirectory.name}: ${namedDirectory.directory}${hasDescription ? ` (${namedDirectory.description})` : ""}`;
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
        for( const label of ["Team", "ID", "Status", "Needs you", "Current task", "Named directories", "Members", "Turns", "Cost"] ) {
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
            // The team's named directories, one per line as "name: directory (description)", or "None"; a summary without the field counts as none
            const teamNamedDirectories = team.namedDirectories === undefined || team.namedDirectories === null ? [] : team.namedDirectories;
            bertilComponents.appendTableCell(row, {
                label: teamNamedDirectories.length === 0 ? "None" : teamNamedDirectories.map(formatNamedDirectory).join("\n")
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

    // Adds an editor for named directories (a name, a directory and an optional description each, as many as wanted) and returns { getNamedDirectories }.
    // getNamedDirectories gives { error, namedDirectories }, skipping rows left blank and giving an error text when a row has only one of name and directory.
    const appendNamedDirectories = ( parent ) => {

        const container = bertilComponents.appendDiv(parent);
        const rowsContainer = bertilComponents.appendDiv(container);
        // The rows' inputs, kept so their values can be read back
        const rows = [];

        // Adds one empty row of inputs with a Remove button
        const addRow = () => {
            const rowDiv = bertilComponents.appendDiv(rowsContainer);
            const nameInput = bertilComponents.appendInputText(rowDiv);
            nameInput.placeholder = "Name, such as \"app\"";
            // The server refuses a name over 64 characters, so the input stops it first
            nameInput.maxLength = 64;
            const directoryInput = bertilComponents.appendInputText(rowDiv);
            directoryInput.placeholder = "Directory, such as \"git_repos/app1\"";
            const descriptionInput = bertilComponents.appendInputText(rowDiv);
            descriptionInput.placeholder = "Description (optional)";
            // The server refuses a description over 256 characters, so the input stops it first
            descriptionInput.maxLength = 256;
            const row = {
                nameInput: nameInput,
                directoryInput: directoryInput,
                descriptionInput: descriptionInput
            };
            rows.push(row);
            bertilComponents.appendButton(rowDiv, {
                label: "Remove",
                onclick: () => {
                    rows.splice(rows.indexOf(row), 1);
                    rowDiv.remove();
                }
            });
        };

        bertilComponents.appendButton(container, {
            label: "Add named directory",
            onclick: () => addRow()
        });

        // Reads the rows; the description is "" when left out, since the server never takes a missing value
        const getNamedDirectories = () => {
            const namedDirectories = [];
            for( const row of rows ) {
                const name = row.nameInput.value.trim();
                const directory = row.directoryInput.value.trim();
                const description = row.descriptionInput.value.trim();
                if( name === "" && directory === "" && description === "" ) {
                    continue;
                }
                if( name === "" || directory === "" ) {
                    return {
                        error: "Every named directory needs a name and a directory.",
                        namedDirectories: []
                    };
                }
                namedDirectories.push({
                    name: name,
                    directory: directory,
                    description: description
                });
            }
            return {
                error: "",
                namedDirectories: namedDirectories
            };
        };

        return {
            getNamedDirectories
        };
    };

    // Adds the form that creates a team, either empty or from a team template, then opens the new team's page.
    // The name is shared: whichever create button is pressed uses it.
    const appendCreateTeam = ( parent ) => {

        bertilComponents.appendHeader2(parent, {
            label: "Create team"
        });

        bertilComponents.appendParagraph(parent, {
            label: "Create an empty team with a name and a working directory, or create one from a team template, which has its own working directory. A team from a template is called after the template if the name is left empty."
        });

        const nameInput = bertilComponents.appendInputText(parent);
        nameInput.placeholder = "What the team is called, such as \"Kenya in March\"";

        // The folder every member works in: where they read files, and what "ls" lists
        const workingDirectoryInput = bertilComponents.appendInputText(parent);
        workingDirectoryInput.placeholder = "Working directory on this machine, such as \"C:\\code\\my-repo\"";

        // Named directories: short labels the members are told about, each pointing at a directory they may also work in; none is fine
        bertilComponents.appendParagraph(parent, {
            label: "Named directories (optional): a name for each extra directory the members should know about."
        });
        const namedDirectoriesEditor = appendNamedDirectories(parent);

        // With a text above it rather than a placeholder, which wouldn't show once the default is filled in
        bertilComponents.appendParagraph(parent, {
            label: "Max concurrent workers: how many members may work at the same time."
        });
        const maxConcurrentWorkersInput = bertilComponents.appendInputNumber(parent);
        maxConcurrentWorkersInput.min = "1";
        // An empty team starts with a fixed number, which the user can change; a template has its own
        maxConcurrentWorkersInput.value = "4";

        const errorParagraph = bertilComponents.appendParagraph(parent, {
            className: "error"
        });

        // Filled in with the server's defaults, such as the project folder, which only the server knows; left alone if the user has already typed something
        bertilAPI.getSettings().then(( settings ) => {
            if( workingDirectoryInput.value === "" ) {
                workingDirectoryInput.value = settings.defaultWorkingDirectory;
            }
        }).catch(( error ) => {
            errorParagraph.innerText = `Could not get the settings: ${error.message}`;
        });

        // Whether a team is being created right now, so a double click or a second Enter doesn't create it twice
        let creating = false;

        // Runs one of the two ways to create a team, unless one is already running
        const createOnce = async ( create ) => {
            if( creating ) {
                return;
            }
            creating = true;
            try {
                await create();
            } finally {
                creating = false;
            }
        };

        // Creates an empty team from the form's fields, adds its named directories and goes to its page.
        // The name, working directory and max concurrent workers are required by the server, so empty ones are stopped here first.
        const createEmptyTeam = async () => {
            const teamName = nameInput.value.trim();
            const workingDirectory = workingDirectoryInput.value.trim();
            const maxConcurrentWorkers = maxConcurrentWorkersInput.value.trim();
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
            const namedDirectoriesResult = namedDirectoriesEditor.getNamedDirectories();
            if( namedDirectoriesResult.error !== "" ) {
                errorParagraph.innerText = namedDirectoriesResult.error;
                return;
            }
            let team;
            try {
                // An empty team has no shared setting, so it sends "", since the server never takes a missing prompt
                team = await bertilAPI.createTeam(teamName, workingDirectory, "", maxConcurrentWorkers);
            } catch( error ) {
                errorParagraph.innerText = `Could not create the team: ${error.message}`;
                return;
            }
            // The named directories, one call each
            for( const namedDirectory of namedDirectoriesResult.namedDirectories ) {
                try {
                    await bertilAPI.createTeamNamedDirectory(team.id, namedDirectory.name, namedDirectory.directory, namedDirectory.description);
                } catch( error ) {
                    // The team exists by now, so the error says so instead of leaving the user to find a half-built team
                    errorParagraph.innerText = `The team "${teamName}" was created, but adding the named directory "${namedDirectory.name}" failed: ${error.message}`;
                    return;
                }
            }
            window.location.href = `/dashboard/team.html?id=${encodeURIComponent(team.id)}`;
        };

        // Has the server create a team from a template, with the row's message, and goes to its page.
        // The server builds everything from the template and posts the first message before the members join; an empty name means the template's.
        const createTeamFromTemplate = async ( template, userMessage ) => {
            let team;
            try {
                // The name field is shared with the empty team; left empty, the team is called after the template
                team = await bertilAPI.createTeamFromTemplate(template.id, nameInput.value.trim(), userMessage);
            } catch( error ) {
                errorParagraph.innerText = `Could not create the team: ${error.message}`;
                return;
            }
            window.location.href = `/dashboard/team.html?id=${encodeURIComponent(team.id)}`;
        };

        bertilComponents.appendButton(parent, {
            label: "Create empty team",
            onclick: () => createOnce(createEmptyTeam)
        });

        // Enter in any of the inputs creates an empty team, as people expect from a short form
        for( const input of [nameInput, workingDirectoryInput, maxConcurrentWorkersInput] ) {
            input.addEventListener("keydown", ( event ) => {
                if( event.key === "Enter" ) {
                    createOnce(createEmptyTeam);
                }
            });
        }

        // A template row's Create goes through the same double-click guard
        const createFromTemplateOnce = ( template, userMessage ) => {
            createOnce(() => createTeamFromTemplate(template, userMessage));
        };

        appendTeamTemplates(parent, createFromTemplateOnce, errorParagraph);
    };

    // Adds a table of every team template, its members, its working directory, named directories and max concurrent workers, and a Create button that creates a team from it with the form's name and that row's message.
    // Fetched once, since templates only change when the server restarts.
    const appendTeamTemplates = async ( parent, createFromRow, errorParagraph ) => {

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
                label: "No team templates. Add them as YAML files in team_templates/."
            });
            return;
        }

        // The project folder, which only the server knows, shown for templates without a working directory; described in words if the settings can't be fetched
        let defaultWorkingDirectory = "The project folder";
        try {
            const settings = await bertilAPI.getSettings();
            defaultWorkingDirectory = settings.defaultWorkingDirectory;
        } catch( error ) {
            errorParagraph.innerText = `Could not get the settings: ${error.message}`;
        }

        const table = bertilComponents.appendTable(container);

        // The header row, styled by the stylesheet as the first row of the table
        const header = bertilComponents.appendTableRow(table);
        for( const label of ["Template", "Members", "Working directory", "Named directories", "Max concurrent workers", "Your first message", ""] ) {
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
            // The folder the team's members work in: the template's, or the project folder when it has none; only shown, since it always applies
            bertilComponents.appendTableCell(row, {
                label: template.workingDirectory === undefined || template.workingDirectory === null || template.workingDirectory.trim() === "" ? defaultWorkingDirectory : template.workingDirectory
            });
            // The template's named directories; only shown, since the template's own always apply
            bertilComponents.appendTableCell(row, {
                label: template.namedDirectories.length === 0 ? "None" : template.namedDirectories.map(formatNamedDirectory).join("\n")
            });
            // How many of the team's members may work at the same time; only shown, since the template's number always applies
            bertilComponents.appendTableCell(row, {
                label: String(template.maxConcurrentWorkers)
            });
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
                createFromRow(template, firstMessage);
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
