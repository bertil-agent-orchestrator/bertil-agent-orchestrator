// Calls the server's endpoints. Available everywhere as bertilAPI.
window.bertilAPI = (() => {

    // The key the token is saved under in the browser's localStorage, so every page of the dashboard on this server shares it
    const TOKEN_STORAGE_KEY = "bertil.authenticationToken";

    // Reads the saved token; "" when none is saved, or when the browser refuses localStorage (such as in some private modes)
    const readStoredToken = () => {
        try {
            return localStorage.getItem(TOKEN_STORAGE_KEY) ?? "";
        } catch( error ) {
            return "";
        }
    };

    // The token the server asks for, sent as "Authorization: Bearer <token>"; "" when none is saved.
    let token = readStoredToken();

    // Returns the token the requests send, so a page can show what is saved
    const getToken = () => {
        return token;
    };

    // Sets the token sent with every request from now on and saves it in localStorage, so it survives a reload; "" removes it.
    // A browser that refuses localStorage keeps it for this page only.
    const setToken = ( newToken ) => {
        token = newToken;
        try {
            if( newToken === "" ) {
                localStorage.removeItem(TOKEN_STORAGE_KEY);
            } else {
                localStorage.setItem(TOKEN_STORAGE_KEY, newToken);
            }
        } catch( error ) {
            // Nothing to do: the token still works until the page is reloaded
        }
    };

    // Sends a request to the endpoint (such as "get-all-teams") on this server and resolves to the parsed JSON body; private.
    // options.body is the endpoint's data, sent as JSON; every call is a POST with a JSON body ({} when there is no data), the only kind of request the server's endpoints accept.
    // Every value in options.body must be a string (such as "true" or "42"); the server refuses booleans, numbers and nested objects.
    // Throws (rejects) when the request fails, with the server's message, so callers decide how to show it.
    const request = async ( method, options = {} ) => {

        // Only the endpoint's name and a new request ID (which the server requires) go in the URL; all data goes in the body
        const query = new URLSearchParams({
            method: method,
            rid: crypto.randomUUID()
        });

        // The token goes in the standard Authorization header, once the user has typed it in
        const headers = {
            "Content-Type": "application/json"
        };
        if( token !== "" ) {
            headers.Authorization = `Bearer ${token}`;
        }

        // fetch itself throws when there is no response at all, such as the server being down
        const response = await fetch(`/?${query.toString()}`, {
            method: "POST",
            headers: headers,
            body: JSON.stringify(options.body === undefined ? {} : options.body)
        });

        // A 401 means the token is missing or wrong; the hint is one line the pages show in their error line, since the token is set in Settings on the start page
        if( response.status === 401 ) {
            throw new Error("The token is missing or wrong. Set it in Settings on the start page.");
        }

        // The server answers errors (400, 404, 500) with a plain text message, so it is read as text and put in the error
        if( !response.ok ) {
            throw new Error(await response.text());
        }

        return await response.json();
    };

    // Every team, without members or events: { teams: [ { id, name, status, memberCount, totalTurns, totalCostUSD, ... } ] }.
    const getAllTeams = async () => {
        return await request("get-all-teams");
    };

    // One team with its members and events.
    const getTeam = async ( teamID ) => {
        return await request("get-team", {
            body: {
                teamID: teamID
            }
        });
    };

    // The server's settings the front-end needs: { defaultWorkingDirectory }, the project folder, suggested as a new team's working directory.
    const getSettings = async () => {
        return await request("get-settings");
    };

    // Every team template in team_templates/: { teamTemplates: [ { name, prompt, members: [ { name, prompt } ] } ] }.
    const getAllTeamTemplates = async () => {
        return await request("get-all-team-templates");
    };

    // Creates and starts a team with no members; workingDirectory is the folder every member works in, which must exist on the server. initialTeamPrompt is the setting every member shares, "" for none (never undefined or null).
    // maxConcurrentWorkers is how many members may work at the same time, as a number or the text the user typed; the server checks it. Resolves to the new team's summary, with its id.
    const createTeam = async ( name, workingDirectory, initialTeamPrompt, maxConcurrentWorkers ) => {
        return await request("create-team", {
            body: {
                name: name,
                workingDirectory: workingDirectory,
                initialTeamPrompt: initialTeamPrompt,
                maxConcurrentWorkers: String(maxConcurrentWorkers)
            }
        });
    };

    // Creates and starts a team from the template with the id teamTemplateID, with its members, named directories and cron jobs, all built by the server.
    // userMessage is the user's first message, posted before the members join. name may be "" to use the template's, and userMessage "" for none.
    // Resolves to the new team's summary, with its id.
    const createTeamFromTemplate = async ( teamTemplateID, name, userMessage ) => {
        return await request("create-team-from-template", {
            body: {
                teamTemplateID: teamTemplateID,
                name: name,
                userMessage: userMessage
            }
        });
    };

    // Adds a member called name, with the title it is known by (such as "Senior Engineer"), to the team; initialPrompt is its brief for its first turn, "" for none (never undefined or null).
    // title, modelName (such as "opus") and modelEffort (such as "high") are required and never blank; the server refuses the call without them.
    // ttsEnabled (true or false) is whether the member's messages are read aloud.
    const createTeamMember = async ( teamID, name, title, initialPrompt, modelName, modelEffort, ttsEnabled ) => {
        return await request("create-team-member", {
            body: {
                teamID: teamID,
                name: name,
                title: title,
                initialPrompt: initialPrompt,
                modelName: modelName,
                modelEffort: modelEffort,
                ttsEnabled: ttsEnabled ? "true" : "false"
            }
        });
    };

    // Puts a member on call or takes it off call (onCall is true or false); fails when it already has that value. Resolves to the member.
    const updateTeamMemberOnCall = async ( teamID, memberID, onCall ) => {
        return await request("update-team-member-on-call", {
            body: {
                teamID: teamID,
                memberID: memberID,
                onCall: onCall ? "true" : "false"
            }
        });
    };

    // Adds a message from a person the team works for, such as the user, under their name (such as "Christoffer", from get-settings): a team event of the type USER_MESSAGE,
    // which gives the members a turn and resumes a paused team.
    const createUserMessage = async ( teamID, userName, text ) => {
        return await request("create-team-event", {
            body: {
                teamID: teamID,
                type: "USER_MESSAGE",
                author: userName,
                text: text
            }
        });
    };

    // Adds a cron job called name (such as "Report weather") to a team: the team gets the prompt whenever the cron pattern (such as "0 * * * *") matches the server's local time.
    const createTeamCronJob = async ( teamID, name, pattern, prompt ) => {
        return await request("create-team-cron-job", {
            body: {
                teamID: teamID,
                name: name,
                pattern: pattern,
                prompt: prompt
            }
        });
    };

    // Adds a named directory to a team: name is the short label (such as "app"), directory the path it stands for, description what it is, "" for none (never undefined or null).
    // Add them before the members, since a member's system prompt lists the team's named directories when it joins.
    const createTeamNamedDirectory = async ( teamID, name, directory, description ) => {
        return await request("create-team-named-directory", {
            body: {
                teamID: teamID,
                name: name,
                directory: directory,
                description: description
            }
        });
    };

    // Sets what a team needs the user for; "" clears it. Resolves to the team's summary.
    const updateTeamNeedsUser = async ( teamID, needsUser ) => {
        return await request("update-team-needs-user", {
            body: {
                teamID: teamID,
                needsUser: needsUser
            }
        });
    };

    // Enables or disables a team's cron job (enabled is true or false); fails when it already has that value. Resolves to the cron job.
    const updateTeamCronJobEnabled = async ( teamID, cronJobID, enabled ) => {
        return await request("update-team-cron-job-enabled", {
            body: {
                teamID: teamID,
                cronJobID: cronJobID,
                enabled: enabled ? "true" : "false"
            }
        });
    };

    // Ends the team, killing every member's running claude, and removes it from the server; its log files stay. Answers the team's last summary.
    const deleteTeam = async ( teamID ) => {
        return await request("delete-team", {
            body: {
                teamID: teamID
            }
        });
    };

    // Only these functions are exposed on window.bertilAPI; request stays private to the self-invoking function
    return {
        setToken,
        getToken,
        getAllTeams,
        getTeam,
        getSettings,
        getAllTeamTemplates,
        createTeam,
        createTeamFromTemplate,
        createTeamMember,
        updateTeamMemberOnCall,
        createUserMessage,
        createTeamCronJob,
        createTeamNamedDirectory,
        updateTeamCronJobEnabled,
        deleteTeam,
        updateTeamNeedsUser
    };

})();
