// Calls the server's endpoints. Available everywhere as bertilAPI.
window.bertilAPI = (() => {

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

        // fetch itself throws when there is no response at all, such as the server being down
        const response = await fetch(`/?${query.toString()}`, {
            method: "POST",
            headers: {
                "Content-Type": "application/json"
            },
            body: JSON.stringify(options.body === undefined ? {} : options.body)
        });

        // The server answers errors (400, 404, 500) with a plain text message, so it is read as text and put in the error
        if( !response.ok ) {
            throw new Error(await response.text());
        }

        return await response.json();
    };

    // Every team, without members or events: { teams: [ { id, label, status, ended, memberCount, totalTurns, totalCostUSD, ... } ] }.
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

    // Every team template in templates/teams/: { teamTemplates: [ { name, prompt, members: [ { name, prompt } ] } ] }.
    const getAllTeamTemplates = async () => {
        return await request("get-all-team-templates");
    };

    // Creates and starts a team with no members; workingDirectory is the folder every member works in, which must exist on the server. initialTeamPrompt is the setting every member shares, "" for none (never undefined or null).
    // maxConcurrentWorkers is how many members may work at the same time, as a number or the text the user typed; the server checks it. Resolves to the new team's summary, with its id.
    const createTeam = async ( label, workingDirectory, initialTeamPrompt, maxConcurrentWorkers ) => {
        return await request("create-team", {
            body: {
                label: label,
                workingDirectory: workingDirectory,
                initialTeamPrompt: initialTeamPrompt,
                maxConcurrentWorkers: String(maxConcurrentWorkers)
            }
        });
    };

    // Adds a member called name, with the title it is known by (such as "Senior Engineer"), to the team; initialPrompt is its brief for its first turn, "" for none (never undefined or null).
    // title, modelName (such as "opus") and modelEffort (such as "high") are required and never blank; the server refuses the call without them.
    const createTeamMember = async ( teamID, name, title, initialPrompt, modelName, modelEffort ) => {
        return await request("create-team-member", {
            body: {
                teamID: teamID,
                name: name,
                title: title,
                initialPrompt: initialPrompt,
                modelName: modelName,
                modelEffort: modelEffort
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

    // Adds an event from outside the discussion, such as the user's message; source is who it is from, such as "User".
    const createExternalEvent = async ( teamID, source, text ) => {
        return await request("create-external-event", {
            body: {
                teamID: teamID,
                source: source,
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

    // Only these functions are exposed on window.bertilAPI; request stays private to the self-invoking function
    return {
        getAllTeams,
        getTeam,
        getSettings,
        getAllTeamTemplates,
        createTeam,
        createTeamMember,
        updateTeamMemberOnCall,
        createExternalEvent,
        createTeamCronJob,
        updateTeamCronJobEnabled,
        updateTeamNeedsUser
    };

})();
