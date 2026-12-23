// One team's page, team.html?id=<teamID>: its status, the chat (its events), a message box, and forms to add a cron job and a member.
// The team is fetched again every few seconds; only the parts showing its data are rebuilt, so the inputs keep what the user is typing.
(() => {

    // How long after showing the team it is fetched again, in milliseconds
    const REFRESH_INTERVAL_MS = 5000;

    // The same while a member is working, shorter so its current activity can be followed live
    const WORKING_REFRESH_INTERVAL_MS = 1000;

    // How fast events are spoken: 1 is the voice's normal speed, and browsers allow 0.1 to 10, though most voices sound wrong above about 2
    const SPEECH_RATE = 1.10;

    // The longest piece of text spoken as one utterance, in characters: Chrome stops an utterance after about 15 seconds, and 200 characters take about 10 seconds at SPEECH_RATE
    const SPEECH_MAX_CHUNK_LENGTH = 200;

    // How often the speech is checked for being stuck, in milliseconds
    const SPEECH_WATCH_INTERVAL_MS = 5000;

    // How long speech may show no sign of life (no word, no start, no end) before it counts as stuck and is cancelled, in milliseconds
    const SPEECH_STUCK_MS = 60000;

    // Names of known female American English voices on macOS, Windows and Chrome, since browsers don't say which voices are female; any other voice name is not matched
    const FEMALE_VOICE_NAMES = ["Samantha", "Allison", "Ava", "Susan", "Victoria", "Zoe", "Nicky", "Joelle", "Kathy", "Shelley", "Sandy", "Flo", "Zira", "Aria", "Jenny", "Michelle", "Google US English"];

    // The events that are notes about the team rather than something said; their text says it all, so they are shown and spoken without an author
    const NOTE_EVENT_TYPES = ["MEMBER_JOINED", "MEMBER_ON_CALL_UPDATED", "CRON_JOB_ENABLED_UPDATED", "MEMBER_TASK_UPDATED"];

    // The cost in dollars with 4 decimals, such as "$0.1234", since the server's numbers can carry float noise such as 0.30000000000000004
    const formatCost = ( costUSD ) => {
        return `$${costUSD.toFixed(4)}`;
    };

    // The event's time in the user's own time zone, such as "21:14:03"; the server sends UTC
    const formatTime = ( time ) => {
        return new Date(time).toLocaleTimeString();
    };

    // The name to show for an author: "name (title)" when the author is a member of the team, otherwise the name as it is (such as "Game feed").
    // The match ignores case and spaces at the ends, the same as the server's duplicate check, so "John " and "john" find the member "John".
    const toAuthorLabel = ( members, author ) => {
        const key = author.trim().toLowerCase();
        const member = members.find(( candidate ) => candidate.name.trim().toLowerCase() === key);
        return member === undefined ? author : `${member.name} (${member.title})`;
    };

    // Adds one event to the chat: who said it and what, styled by its type; members are the team's members, for the authors' titles
    const appendEvent = ( parent, event, members ) => {

        const line = bertilComponents.appendDiv(parent, {
            className: `event event-${event.type.toLowerCase()}`
        });

        bertilComponents.appendSpan(line, {
            label: formatTime(event.time),
            className: "event-time"
        });

        // An event the members never get is dimmed and labeled, so the user knows they haven't read it; compared with false, so an event without the flag counts as visible
        if( event.visibleForAgents === false ) {
            line.classList.add("event-hidden-from-agents");
            bertilComponents.appendSpan(line, {
                label: "Hidden from agents",
                className: "event-hidden-label"
            });
        }

        // A note, such as a member joining or a cron job being disabled, is, not something said, so it has no author in front
        if( NOTE_EVENT_TYPES.includes(event.type) ) {
            bertilComponents.appendSpan(line, {
                label: event.text
            });
            return;
        }

        // The initial team prompt has no author; it is the setting everyone shares. A failed run names whose run it was, so it isn't read as something they said
        // Members show their title too, such as "John (senior backend developer)"; a person the team works for shows "(User)", from the event's type, such as "Christoffer (User)"; other sources keep their name
        let author = toAuthorLabel(members, event.author);
        if( event.type === "USER_MESSAGE" ) {
            author = `${event.author} (User)`;
        } else if( event.type === "INITIAL_TEAM_PROMPT" ) {
            author = "Setting";
        } else if( event.type === "MEMBER_ERROR" ) {
            author = `Run failed for ${author}`;
        }
        bertilComponents.appendSpan(line, {
            label: author,
            className: "event-author"
        });

        // What a person typed is shown as it is, in a paragraph that keeps its line breaks; everything else can come from agents, so it is rendered as Markdown (cleaned by DOMPurify)
        if( event.type === "USER_MESSAGE" ) {
            bertilComponents.appendParagraph(line, {
                label: event.text
            });
        } else {
            bertilComponents.appendMarkdown(line, {
                label: event.text
            });
        }
    };

    // Whether the data differs from what the named part of the page was last built from, which it is remembered as; true the first time.
    // A part is only rebuilt when it has, since rebuilding every second would undo the user's text selection and lose a click on a button replaced halfway through it.
    const hasChanged = ( parts, name, data ) => {
        const json = JSON.stringify(data);
        if( parts.shownData[name] === json ) {
            return false;
        }
        parts.shownData[name] = json;
        return true;
    };

    // Shows what the team needs the user for, with a button that dismisses it when no answer is needed; nothing when it doesn't need the user.
    // Writing a message clears it too, which the server does itself.
    const showNeedsUser = ( team, teamID, parts ) => {
        if( !hasChanged(parts, "needsUser", team.needsUser) ) {
            return;
        }
        bertilComponents.clearChildren(parts.needsUser);
        parts.needsUserError.innerText = "";
        if( team.needsUser === "" ) {
            return;
        }
        const box = bertilComponents.appendDiv(parts.needsUser, {
            className: "needs-user"
        });
        bertilComponents.appendParagraph(box, {
            label: `The team needs you: ${team.needsUser}`
        });
        bertilComponents.appendButton(box, {
            label: "Dismiss",
            onclick: async () => {
                try {
                    await bertilAPI.updateTeamNeedsUser(teamID, "");
                    await updateTeam(teamID, parts, WORKING_REFRESH_INTERVAL_MS);
                } catch( error ) {
                    parts.needsUserError.innerText = `Could not dismiss it: ${error.message}`;
                }
            }
        });
    };

    // Shows the team's label, status, members, turns and cost, and its events; returns how many events there are.
    const showTeam = ( team, parts ) => {

        document.title = `${team.name} - Bertil Agent Orchestrator (localhost)`;
        parts.title.innerText = team.name;

        // One line with what the team says it is working on, one with what it is doing right now and what it has cost, one with where it works, and one with how many members may work at the same time
        const summaryLines = [
            `Current task: ${team.currentTask === "" ? "None" : team.currentTask}`,
            `Status: ${team.status} · Turns: ${team.totalTurns} · Cost: ${formatCost(team.totalCostUSD)} · ID: ${team.id}`,
            `Working directory: ${team.workingDirectory}`,
            `Max concurrent workers: ${team.maxConcurrentWorkers}`
        ];
        // One line per named directory, with its description if it has one; a team without any shows nothing extra
        const namedDirectories = team.namedDirectories === undefined || team.namedDirectories === null ? [] : team.namedDirectories;
        for( const namedDirectory of namedDirectories ) {
            const description = namedDirectory.description === undefined || namedDirectory.description === null || namedDirectory.description === "" ? "" : ` (${namedDirectory.description})`;
            summaryLines.push(`Named directory ${namedDirectory.name}: ${namedDirectory.directory}${description}`);
        }
        if( hasChanged(parts, "summary", summaryLines) ) {
            bertilComponents.clearChildren(parts.summary);
            for( const line of summaryLines ) {
                bertilComponents.appendParagraph(parts.summary, {
                    label: line
                });
            }
        }

        // The chat is only rebuilt when there are new events, so it doesn't flicker or jump while nothing happens
        if( team.events.length === parts.shownEvents ) {
            return;
        }
        bertilComponents.clearChildren(parts.chat);
        for( const event of team.events ) {
            appendEvent(parts.chat, event, team.members);
        }
        parts.shownEvents = team.events.length;

        // Scrolled to the newest event, like a chat
        parts.chat.scrollTop = parts.chat.scrollHeight;
    };

    // What is said aloud for an event: who said it, then what, such as "Bertil says: Hello"; a note, such as a join, is spoken as is ("Viktor joined the team.")
    const toSpokenText = ( event ) => {
        if( NOTE_EVENT_TYPES.includes(event.type) ) {
            return event.text;
        }
        if( event.type === "INITIAL_TEAM_PROMPT" ) {
            return `The setting: ${event.text}`;
        }
        if( event.type === "MEMBER_ERROR" ) {
            return `${event.author}'s run failed: ${event.text}`;
        }
        return `${event.author} says: ${event.text}`;
    };

    // When the speech last showed a sign of life (an utterance starting, a word, or an utterance ending), so the watchdog below can tell stuck speech from long speech
    let lastSpeechActivity = Date.now();

    // Notes that the speech is alive
    const markSpeechActivity = () => {
        lastSpeechActivity = Date.now();
    };

    // The first American English voice with a known female name, in the browser's order, or else the first American English voice, or null for the browser's default.
    // Looked up for every event, since browsers load their voices after the page, so the list can be empty at first
    const findVoice = () => {
        const voices = window.speechSynthesis.getVoices().filter(( voice ) => voice.lang.replace("_", "-").toLowerCase() === "en-us");
        const female = voices.find(( voice ) => FEMALE_VOICE_NAMES.some(( name ) => new RegExp(`\\b${name}\\b`).test(voice.name)));
        return female || voices[0] || null;
    };

    // Splits the text into pieces of at most SPEECH_MAX_CHUNK_LENGTH characters, at sentence ends where it can and between words otherwise,
    // so no single utterance runs long enough for Chrome to cut it off.
    const splitForSpeech = ( text ) => {
        const chunks = [];
        let current = "";
        // Adds a piece to the current chunk, or starts a new chunk when it wouldn't fit
        const add = ( piece ) => {
            if( current === "" ) {
                current = piece;
            } else if( current.length + 1 + piece.length <= SPEECH_MAX_CHUNK_LENGTH ) {
                current += " " + piece;
            } else {
                chunks.push(current);
                current = piece;
            }
        };
        for( const sentence of text.split(/(?<=[.!?:;])\s+|\n+/) ) {
            const trimmed = sentence.trim();
            if( trimmed === "" ) {
                continue;
            }
            // A sentence that fits is kept whole; a longer one is added word by word, so it breaks between words
            if( trimmed.length <= SPEECH_MAX_CHUNK_LENGTH ) {
                add(trimmed);
            } else {
                for( const word of trimmed.split(/\s+/) ) {
                    add(word);
                }
            }
        }
        if( current !== "" ) {
            chunks.push(current);
        }
        return chunks;
    };

    // Reads the text aloud with the browser's text-to-speech, as short utterances; the browser queues them, so events are spoken one after another, in order.
    // Does nothing in a browser without speech synthesis.
    const speak = ( text ) => {
        if( !("speechSynthesis" in window) ) {
            return;
        }
        const voice = findVoice();
        for( const chunk of splitForSpeech(text) ) {
            const utterance = new SpeechSynthesisUtterance(chunk);
            utterance.rate = SPEECH_RATE;
            // Without a voice the browser uses its default; lang is set with it, since some browsers read the text in the page's language otherwise
            if( voice !== null ) {
                utterance.voice = voice;
                utterance.lang = voice.lang;
            }
            utterance.onstart = markSpeechActivity;
            utterance.onboundary = markSpeechActivity;
            utterance.onend = markSpeechActivity;
            utterance.onerror = markSpeechActivity;
            window.speechSynthesis.speak(utterance);
        }
        markSpeechActivity();
    };

    // Cancels speech that is stuck: in Chrome, speech can stop while the browser keeps reporting that it is speaking. speak() keeps every utterance short to avoid that,
    // instead of pausing and resuming every few seconds, which made an audible gap. Speech with no sign of life for a long time is stuck, so it is cancelled;
    // otherwise the queue would never move again, and Talk would ignore the user forever, since it ignores everything heard while the page speaks
    const watchSpeech = () => {
        if( !("speechSynthesis" in window) ) {
            return;
        }
        setInterval(() => {
            if( !window.speechSynthesis.speaking ) {
                return;
            }
            if( Date.now() - lastSpeechActivity > SPEECH_STUCK_MS ) {
                window.speechSynthesis.cancel();
                markSpeechActivity();
                return;
            }
        }, SPEECH_WATCH_INTERVAL_MS);
    };

    // Speaks the most recent new event (one whose ID is not in the list yet) and adds every new event to the list, so none is spoken later.
    // A new event cuts off whatever is being spoken, so the page always reads the latest message instead of falling behind a long queue.
    // On the first load the list is null: every event already there is only added, not spoken, so opening the page doesn't read out the whole history.
    const speakNewEvents = ( events, parts ) => {

        if( parts.spokenEventIDs === null ) {
            parts.spokenEventIDs = events.map(( event ) => event.id);
            return;
        }

        // The events are in order, so the last new one to keep is the most recent
        let latest = null;
        for( const event of events ) {
            if( parts.spokenEventIDs.includes(event.id) ) {
                continue;
            }
            parts.spokenEventIDs.push(event.id);
            // The user's own messages are not read back, since the user just wrote or said them; they are still added to the list, so they are never spoken later.
            // Recognized by their type and this page's user name, so messages from other people in the team are still spoken
            if( event.type === "USER_MESSAGE" && event.author === parts.userName ) {
                continue;
            }
            // Task notes are only for reading: members report often, so they would talk over everything else
            if( event.type === "MEMBER_TASK_UPDATED" ) {
                continue;
            }
            latest = event;
        }
        if( latest === null ) {
            return;
        }
        // cancel() stops the current utterance and empties the queue, so only the latest event is heard
        if( "speechSynthesis" in window ) {
            window.speechSynthesis.cancel();
        }
        speak(toSpokenText(latest));
    };

    // What a member's Claude is doing, for the Activity column: "🔴 Working: Editing team.js", "🟡 Waiting for its turn", "🔵 Resting (12 s)", "🟢 Idle" or "⚪ Killed" (its team is being deleted).
    // The circles show at a glance who is busy; white for killed, since a black one can't be seen on the dark page.
    // Says nothing about being on call, which has its own column, since a member taken off call during its turn still finishes it.
    const toActivityText = ( member ) => {
        if( member.status === "KILLED" ) {
            return "⚪ Killed";
        }
        if( member.status === "WORKING" ) {
            // The activity is empty when the prompt ended just as the server answered
            return member.currentTechnicalActivity === "" ? "🔴 Working" : `🔴 Working: ${member.currentTechnicalActivity}`;
        }
        // It has something to answer, but the team's max concurrent workers are already running
        if( member.status === "WAITING" ) {
            return "🟡 Waiting for its turn";
        }
        // It has passed on its last turns, so it waits a little before it reads the new messages
        if( member.status === "RESTING" ) {
            return `🔵 Resting (${member.restingSecondsLeft} s)`;
        }
        return "🟢 Idle";
    };

    // Shows one quick button for each different, non-empty prompt suggestion; clicking one sends it as the user's message. The row is hidden when there are none.
    // Rebuilt only when the suggestions change, so a click isn't lost to a rebuild.
    const showSuggestions = ( team, parts ) => {

        // Empty ones are skipped and identical texts are kept once, in member order, with the names of the members who suggested it
        const suggestions = [];
        for( const member of team.members ) {
            const text = member.promptSuggestion === undefined || member.promptSuggestion === null ? "" : member.promptSuggestion;
            if( text === "" ) {
                continue;
            }
            const existing = suggestions.find(( suggestion ) => suggestion.text === text);
            if( existing === undefined ) {
                suggestions.push({
                    text: text,
                    names: [member.name]
                });
            } else {
                existing.names.push(member.name);
            }
        }

        if( !hasChanged(parts, "suggestions", suggestions) ) {
            return;
        }
        bertilComponents.clearChildren(parts.suggestions);
        parts.suggestions.style.display = suggestions.length === 0 ? "none" : "";
        for( const suggestion of suggestions ) {
            bertilComponents.appendButton(parts.suggestions, {
                label: "Suggestion from " + suggestion.names.join(" and ") + ": " + suggestion.text,
                onclick: () => parts.sendText(suggestion.text)
            });
        }
    };

    // Fills the members table: each member's name, whether it is on call (whether it gets turns) with a button that changes it, its current task, what it is doing, when its last turn ended, the model and effort it runs with, and its initial prompt.
    // Rebuilt when a member has changed; it has no inputs that would lose what the user typed.
    const showMembers = ( team, teamID, parts ) => {

        if( !hasChanged(parts, "members", team.members) ) {
            return;
        }
        bertilComponents.clearChildren(parts.members);

        const table = bertilComponents.appendTable(parts.members);

        // The header row, styled by the stylesheet as the first row of the table
        const header = bertilComponents.appendTableRow(table);
        for( const label of ["Name", "Title", "On call", "Current task", "Activity", "Last turn ended", "Model", "Effort", "Initial prompt"] ) {
            bertilComponents.appendTableCell(header, {
                label: label
            });
        }

        // One row per member, in the order they joined
        for( const member of team.members ) {
            const row = bertilComponents.appendTableRow(table);
            bertilComponents.appendTableCell(row, {
                label: member.name,
                className: "name"
            });

            // What the member does in the team, such as "Senior backend developer"
            bertilComponents.appendTableCell(row, {
                label: member.title
            });

            // Yes or No, and a button that switches the member to the other one, then shows the team at once, without waiting for the next refresh
            const onCallCell = bertilComponents.appendTableCell(row, {
                className: "yes-no"
            });
            bertilComponents.appendSpan(onCallCell, {
                label: member.onCall ? "🟢 Yes" : "🔴 No"
            });
            bertilComponents.appendButton(onCallCell, {
                label: member.onCall ? "Take off call" : "Put on call",
                onclick: async () => {
                    try {
                        await bertilAPI.updateTeamMemberOnCall(teamID, member.id, !member.onCall);
                        parts.membersError.innerText = "";
                        await updateTeam(teamID, parts, WORKING_REFRESH_INTERVAL_MS);
                    } catch( error ) {
                        parts.membersError.innerText = `Could not update ${member.name}: ${error.message}`;
                    }
                }
            });

            // What the member says it is working on, if it has reported it; it stays until the member changes it, unlike the activity, which is the technical step it is on
            bertilComponents.appendTableCell(row, {
                label: member.currentTask === "" ? "None" : member.currentTask,
                className: "current-task"
            });

            bertilComponents.appendTableCell(row, {
                label: toActivityText(member),
                className: "member-activity"
            });

            // The date too, since a member can be quiet for days; in the user's own time zone
            bertilComponents.appendTableCell(row, {
                label: member.lastTurnEnded === "" ? "Never" : new Date(member.lastTurnEnded).toLocaleString()
            });
            bertilComponents.appendTableCell(row, {
                label: member.modelName
            });
            bertilComponents.appendTableCell(row, {
                label: member.modelEffort
            });

            // A member without an initial prompt waits until there is something to answer
            bertilComponents.appendTableCell(row, {
                label: member.initialPrompt === "" ? "None" : member.initialPrompt,
                className: "initial-prompt"
            });
        }
    };

    // Fills the cron jobs table: each job's name, its pattern, the prompt the team gets when it runs, whether it is enabled with a button that changes it, and when it last ran.
    // Rebuilt when a cron job has been added or changed, or has run; it has no inputs that would lose what the user typed.
    const showCronJobs = ( team, teamID, parts ) => {

        if( !hasChanged(parts, "cronJobs", team.cronJobs) ) {
            return;
        }
        bertilComponents.clearChildren(parts.cronJobs);

        // A team without cron jobs says so instead of showing an empty table
        if( team.cronJobs.length === 0 ) {
            bertilComponents.appendParagraph(parts.cronJobs, {
                label: "No cron jobs."
            });
            return;
        }

        const table = bertilComponents.appendTable(parts.cronJobs);

        // The header row, styled by the stylesheet as the first row of the table
        const header = bertilComponents.appendTableRow(table);
        for( const label of ["Name", "Pattern", "Prompt", "Enabled", "Last run"] ) {
            bertilComponents.appendTableCell(header, {
                label: label
            });
        }

        // One row per cron job, in the order they were added
        for( const cronJob of team.cronJobs ) {
            const row = bertilComponents.appendTableRow(table);
            bertilComponents.appendTableCell(row, {
                label: cronJob.name,
                className: "name"
            });
            bertilComponents.appendTableCell(row, {
                label: cronJob.pattern
            });
            bertilComponents.appendTableCell(row, {
                label: cronJob.prompt,
                className: "initial-prompt"
            });

            // Yes or No, and a button that switches the job to the other one, then shows the team at once, without waiting for the next refresh
            const enabledCell = bertilComponents.appendTableCell(row, {
                className: "yes-no"
            });
            bertilComponents.appendSpan(enabledCell, {
                label: cronJob.enabled ? "Yes" : "No"
            });
            bertilComponents.appendButton(enabledCell, {
                label: cronJob.enabled ? "Disable" : "Enable",
                onclick: async () => {
                    try {
                        await bertilAPI.updateTeamCronJobEnabled(teamID, cronJob.id, !cronJob.enabled);
                        parts.cronJobsError.innerText = "";
                        await updateTeam(teamID, parts, WORKING_REFRESH_INTERVAL_MS);
                    } catch( error ) {
                        parts.cronJobsError.innerText = `Could not update ${cronJob.name}: ${error.message}`;
                    }
                }
            });

            // The date too, since a job may run only once a day or month; in the user's own time zone
            bertilComponents.appendTableCell(row, {
                label: cronJob.lastRun === "" ? "Never" : new Date(cronJob.lastRun).toLocaleString()
            });
        }
    };

    // Fetches the team, shows it and speaks its new events; shows the error instead when the request fails, such as the server having restarted and the team being gone.
    // Then plans the next refresh, sooner while a member is working. Planned here rather than with setInterval, so the time can change and a slow answer never makes requests pile up.
    // idleInterval is the time to the next refresh when nobody is working; shorter after the user did something, since a member often starts working just after this answer.
    const updateTeam = async ( teamID, parts, idleInterval = REFRESH_INTERVAL_MS ) => {
        let refreshInterval = idleInterval;
        try {
            const team = await bertilAPI.getTeam(teamID);
            if( team.members.some(( member ) => member.status === "WORKING" || member.status === "RESTING") ) {
                refreshInterval = WORKING_REFRESH_INTERVAL_MS;
            }
            showTeam(team, parts);
            showNeedsUser(team, teamID, parts);
            showSuggestions(team, parts);
            showMembers(team, teamID, parts);
            showCronJobs(team, teamID, parts);
            speakNewEvents(team.events, parts);
            parts.error.innerText = "";
        } catch( error ) {
            parts.error.innerText = `Could not get the team: ${error.message}`;
        }
        // Replaces a refresh that was already planned, since sending a message or pressing a button also updates the team
        clearTimeout(parts.refreshTimer);
        parts.refreshTimer = setTimeout(() => updateTeam(teamID, parts), refreshInterval);
    };

    // Adds the message box: what the user writes goes to the team as a user message under the user's name (from get-settings), which gives the members a turn.
    const appendMessageBox = ( parent, teamID, parts ) => {

        // A text area, so a message can have several lines
        const input = bertilComponents.appendTextArea(parent);
        input.placeholder = "Write a message to the members (Enter sends, Shift+Enter makes a new line)";

        const errorParagraph = bertilComponents.appendParagraph(parent, {
            className: "error"
        });

        // Sends the text as a user message and shows the team at once, without waiting for the next refresh; returns whether it was sent
        const sendText = async ( text ) => {
            // The name comes from the server's settings, fetched when the page opens; without it the message can't say who wrote it
            if( parts.userName === "" ) {
                errorParagraph.innerText = "Could not get your name from the server, so the message was not sent. Reload the page to try again.";
                return false;
            }
            try {
                await bertilAPI.createUserMessage(teamID, parts.userName, text);
                errorParagraph.innerText = "";
                await updateTeam(teamID, parts, WORKING_REFRESH_INTERVAL_MS);
                return true;
            } catch( error ) {
                errorParagraph.innerText = `Could not send the message: ${error.message}`;
                return false;
            }
        };

        // Sends what is in the box and empties it
        const send = async () => {
            const text = input.value.trim();
            if( text === "" ) {
                return;
            }
            if( await sendText(text) ) {
                // Only the sent text is removed: while talking, more words may have been dictated into the box during the request, and those are kept
                const current = input.value.trim();
                input.value = current.startsWith(text) ? current.slice(text.length).trim() : current;
            }
        };

        // The quick buttons send their text the same way, without touching the box
        parts.sendText = sendText;

        bertilComponents.appendButton(parent, {
            label: "Send",
            onclick: send
        });

        appendTalkButton(parent, input, send, errorParagraph);

        // Enter sends, as in any chat, and Shift+Enter makes a new line, which the text area does by itself.
        // An Enter that only confirms a word in an input method (such as for Japanese) is left alone
        input.addEventListener("keydown", ( event ) => {
            if( event.key === "Enter" && !event.shiftKey && !event.isComposing ) {
                // Keeps the text area from also adding a line break
                event.preventDefault();
                send();
            }
        });
    };

    // Adds the "Talk" button: while it is on, what the user says is dictated into the input with the browser's speech recognition,
    // and the input is sent as soon as the user pauses. Pressing it again stops. Without speech recognition (such as in Firefox) the button is disabled.
    const appendTalkButton = ( parent, input, send, errorParagraph ) => {

        // Chrome and Edge only have the prefixed name
        const Recognition = window.SpeechRecognition || window.webkitSpeechRecognition;

        // How long the user must be silent before the dictated text is sent, in milliseconds; shorter cuts people off mid-thought, longer feels slow
        const PAUSE_BEFORE_SEND_MS = 1500;

        // How long to wait before listening again after recognition ended, in milliseconds; restarting at once can fail, and a lost network would make it spin
        const RESTART_DELAY_MS = 500;

        // How often the watchdog checks that recognition is still listening, in milliseconds
        const WATCHDOG_INTERVAL_MS = 3000;

        // How long recognition may show no sign of life before it counts as dead and is restarted, in milliseconds; a quiet user only costs a harmless restart
        const RECOGNITION_STUCK_MS = 60000;

        // Whether talking is on, the recognition while it is, the timer that sends the input after a pause, and the watchdog
        let talking = false;
        let recognition = null;
        let pauseTimer = null;
        let watchdogTimer = null;

        // Whether recognition is listening right now (between its start and end events), and when it last showed a sign of life
        let listening = false;
        let lastRecognitionActivity = Date.now();

        // Starts listening, unless talking has been turned off meanwhile; start() throws when recognition is already running, which only means there is nothing to do
        const startListening = () => {
            if( !talking || recognition === null ) {
                return;
            }
            try {
                recognition.start();
            } catch( error ) {
                // Already listening
            }
        };

        // Reconnects when recognition has stopped by itself or gone silent: started again when it isn't listening,
        // and aborted when it has shown no sign of life for a long time (Chrome can stay "listening" without hearing anything), so its end event starts it again
        const checkRecognition = () => {
            if( !talking ) {
                return;
            }
            if( !listening ) {
                startListening();
                return;
            }
            if( Date.now() - lastRecognitionActivity > RECOGNITION_STUCK_MS ) {
                lastRecognitionActivity = Date.now();
                recognition.abort();
            }
        };

        // Starts the pause timer over: it only runs out, and sends, once nothing has been heard for the whole pause
        const restartPauseTimer = () => {
            clearTimeout(pauseTimer);
            pauseTimer = setTimeout(send, PAUSE_BEFORE_SEND_MS);
        };

        // Every word heard, finished or not, starts the pause timer over, so nothing is sent while the user is still talking.
        // Only finished phrases are added to the input. Everything heard while the page is speaking an event is dropped,
        // since the microphone would otherwise pick up the page's own voice and send it back to the team
        const onResult = ( event ) => {
            lastRecognitionActivity = Date.now();
            if( "speechSynthesis" in window && window.speechSynthesis.speaking ) {
                return;
            }
            restartPauseTimer();
            for( let i = event.resultIndex; i < event.results.length; i++ ) {
                const result = event.results[i];
                if( !result.isFinal ) {
                    continue;
                }
                // A space goes between the phrases, unless the input is empty or already ends with one or with a line break, which is kept
                const separator = input.value === "" || /\s$/.test(input.value) ? "" : " ";
                input.value = `${input.value}${separator}${result[0].transcript.trim()}`;
            }
        };

        // Turns talking off: stops listening and sending, and leaves what was dictated in the input
        const stopTalking = () => {
            talking = false;
            button.innerText = "Talk";
            button.classList.remove("talking");
            clearTimeout(pauseTimer);
            clearInterval(watchdogTimer);
            if( recognition !== null ) {
                recognition.stop();
                recognition = null;
            }
            listening = false;
        };

        // Turns talking on: listens continuously, with words in progress too, so a pause can be told from someone still talking; send() does nothing while the input is empty
        const startTalking = () => {
            talking = true;
            button.innerText = "Stop talking";
            button.classList.add("talking");
            errorParagraph.innerText = "";

            recognition = new Recognition();
            // This recognition, so its handlers can ignore events that arrive after Talk was stopped and started again with a new one
            const current = recognition;
            recognition.continuous = true;
            recognition.interimResults = true;
            recognition.lang = navigator.language;
            recognition.onresult = onResult;

            // Listening began; a sign of life for the watchdog
            recognition.onstart = () => {
                if( recognition !== current ) {
                    return;
                }
                listening = true;
                lastRecognitionActivity = Date.now();
            };

            // Hearing speech or sound is a sign of life too, even before any words are recognized
            recognition.onsoundstart = () => {
                lastRecognitionActivity = Date.now();
            };

            // The browser ends recognition by itself after silence or an error (such as a lost network), so it reconnects after a short delay
            // for as long as talking is on; if that fails, the watchdog tries again
            recognition.onend = () => {
                if( recognition !== current ) {
                    return;
                }
                listening = false;
                if( talking ) {
                    setTimeout(startListening, RESTART_DELAY_MS);
                }
            };

            // A denied microphone can't be fixed by trying again, so talking is turned off with the reason shown; other errors (such as no speech) are left to onend
            recognition.onerror = ( event ) => {
                if( event.error === "not-allowed" || event.error === "service-not-allowed" ) {
                    errorParagraph.innerText = "The browser was not allowed to use the microphone.";
                    stopTalking();
                }
            };

            listening = false;
            lastRecognitionActivity = Date.now();
            startListening();

            // Checks every few seconds that recognition still listens, and reconnects it when it doesn't
            watchdogTimer = setInterval(checkRecognition, WATCHDOG_INTERVAL_MS);
        };

        const button = bertilComponents.appendButton(parent, {
            label: "Talk",
            onclick: () => {
                if( talking ) {
                    stopTalking();
                } else {
                    startTalking();
                }
            }
        });

        // Without speech recognition the button can't work, so it says why instead
        if( !Recognition ) {
            button.disabled = true;
            button.title = "This browser has no speech recognition; use Chrome or Edge.";
        }
    };

    // Adds the "Add cron job" form: a short name, a cron pattern and the prompt the team gets every time the pattern matches.
    const appendAddCronJob = ( parent, teamID, parts ) => {

        bertilComponents.appendHeader2(parent, {
            label: "Add cron job"
        });

        bertilComponents.appendParagraph(parent, {
            label: "The team gets the prompt every time the pattern matches. The pattern has five fields: minute, hour, day of month, month and day of week, in the server's local time."
        });

        const nameInput = bertilComponents.appendInputText(parent);
        nameInput.placeholder = "Name, such as \"Report weather\"";

        const patternInput = bertilComponents.appendInputText(parent);
        patternInput.placeholder = "Pattern, such as \"0 * * * *\" for every hour";

        const promptInput = bertilComponents.appendTextArea(parent);
        promptInput.placeholder = "Prompt, such as \"Give me a short status update.\"";

        const errorParagraph = bertilComponents.appendParagraph(parent, {
            className: "error"
        });

        // Adds the cron job, empties the form and shows the job in the table at once
        const addCronJob = async () => {
            const name = nameInput.value.trim();
            if( name === "" ) {
                errorParagraph.innerText = "Give the cron job a name.";
                return;
            }
            const pattern = patternInput.value.trim();
            if( pattern === "" ) {
                errorParagraph.innerText = "Give the cron job a pattern.";
                return;
            }
            const prompt = promptInput.value.trim();
            if( prompt === "" ) {
                errorParagraph.innerText = "Give the cron job a prompt.";
                return;
            }
            try {
                // The server checks the pattern itself, and its message says what is wrong with it
                await bertilAPI.createTeamCronJob(teamID, name, pattern, prompt);
                nameInput.value = "";
                patternInput.value = "";
                promptInput.value = "";
                errorParagraph.innerText = "";
                await updateTeam(teamID, parts, WORKING_REFRESH_INTERVAL_MS);
            } catch( error ) {
                errorParagraph.innerText = `Could not add the cron job: ${error.message}`;
            }
        };

        bertilComponents.appendButton(parent, {
            label: "Add cron job",
            onclick: addCronJob
        });
    };

    // Adds the "Add member" form: a name and an optional initial prompt, which is the new member's brief for its first turn.
    const appendAddMember = ( parent, teamID, parts ) => {

        bertilComponents.appendHeader2(parent, {
            label: "Add team member"
        });

        bertilComponents.appendParagraph(parent, {
            label: "The new member gets the whole discussion so far on its first turn."
        });

        const nameInput = bertilComponents.appendInputText(parent);
        nameInput.placeholder = "Name, such as \"Viktor\"";

        // The title the member is known by, such as "Senior Engineer"; required, like the name
        const titleInput = bertilComponents.appendInputText(parent);
        titleInput.placeholder = "Title, such as \"Senior Engineer\"";

        // The model and effort the member's claude runs with, both required, since the server has no default; kept after a member is added, so several can be added with the same
        const modelNameInput = bertilComponents.appendInputText(parent);
        modelNameInput.placeholder = "Model, such as \"sonnet\"";

        const modelEffortInput = bertilComponents.appendInputText(parent);
        modelEffortInput.placeholder = "Effort, such as \"medium\"";

        const promptInput = bertilComponents.appendTextArea(parent);
        promptInput.placeholder = "Initial prompt (optional), such as \"You are a web security specialist. Review what the others suggest.\"";

        const errorParagraph = bertilComponents.appendParagraph(parent, {
            className: "error"
        });

        // Adds the member, empties the form and shows the "joined" event at once
        const addMember = async () => {
            const name = nameInput.value.trim();
            if( name === "" ) {
                errorParagraph.innerText = "Give the member a name.";
                return;
            }
            // The server refuses a blank title, model or effort, so each is stopped here with a clear message
            const title = titleInput.value.trim();
            if( title === "" ) {
                errorParagraph.innerText = "Give the member a title.";
                return;
            }
            const modelName = modelNameInput.value.trim();
            if( modelName === "" ) {
                errorParagraph.innerText = "Give the member a model.";
                return;
            }
            const modelEffort = modelEffortInput.value.trim();
            if( modelEffort === "" ) {
                errorParagraph.innerText = "Give the member an effort.";
                return;
            }
            try {
                await bertilAPI.createTeamMember(teamID, name, title, promptInput.value.trim(), modelName, modelEffort);
                nameInput.value = "";
                titleInput.value = "";
                promptInput.value = "";
                errorParagraph.innerText = "";
                await updateTeam(teamID, parts, WORKING_REFRESH_INTERVAL_MS);
            } catch( error ) {
                errorParagraph.innerText = `Could not add the member: ${error.message}`;
            }
        };

        bertilComponents.appendButton(parent, {
            label: "Add team member",
            onclick: addMember
        });
    };

    // Adds the "Delete team" section: a button that, after the user confirms, ends the team and removes it from the server, then goes back to the start page, since the team's page has nothing left to show.
    // The team's log files stay on the server.
    const appendDeleteTeam = ( parent, teamID, parts ) => {

        bertilComponents.appendHeader2(parent, {
            label: "Delete team"
        });

        bertilComponents.appendParagraph(parent, {
            label: "Stops every member at once and removes the team from the server. The chat log stays in the server's log folder. This can't be undone."
        });

        const errorParagraph = bertilComponents.appendParagraph(parent, {
            className: "error"
        });

        // Asks first, since a deleted team can't be brought back; the refresh and the speech are stopped before leaving, so nothing asks for the deleted team or keeps talking
        const deleteTeam = async () => {
            const label = parts.title.innerText;
            if( !window.confirm(`Delete the team "${label}"? Every member is stopped at once, and this can't be undone.`) ) {
                return;
            }
            try {
                await bertilAPI.deleteTeam(teamID);
            } catch( error ) {
                errorParagraph.innerText = `Could not delete the team: ${error.message}`;
                return;
            }
            clearTimeout(parts.refreshTimer);
            if( "speechSynthesis" in window ) {
                window.speechSynthesis.cancel();
            }
            window.location.href = "/dashboard/";
        };

        bertilComponents.appendButton(parent, {
            label: "Delete team",
            onclick: deleteTeam
        });
    };

    // Builds the page for the team in the URL, then shows the team, which keeps refreshing it
    const teamID = bertilQPS.getQueryParameter("id");

    bertilComponents.appendLink(document.body, {
        label: "← All teams",
        href: "/dashboard/"
    });

    // Without an ID there is no team to show
    if( teamID === undefined || teamID === "" ) {
        bertilComponents.appendParagraph(document.body, {
            label: "No team ID in the URL.",
            className: "error"
        });
        return;
    }

    // The parts that show the team's data, rebuilt when it changes; shownEvents is how many events the chat shows, shownData what the other parts show (see hasChanged),
    // spokenEventIDs the IDs of the events already spoken or already there when the page opened (null until the first load), refreshTimer the next planned refresh, and userName the user's name ("" until the settings are fetched)
    const parts = {
        title: bertilComponents.appendHeader1(document.body, {
            label: "Loading..."
        }),
        error: bertilComponents.appendParagraph(document.body, {
            className: "error"
        }),
        needsUser: bertilComponents.appendDiv(document.body),
        needsUserError: bertilComponents.appendParagraph(document.body, {
            className: "error"
        }),
        summary: bertilComponents.appendDiv(document.body),
        chat: bertilComponents.appendDiv(document.body, {
            className: "chat"
        }),
        shownEvents: -1,
        shownData: {},
        spokenEventIDs: null,
        refreshTimer: null,
        userName: ""
    };

    // The user's name, which this page sends its messages under and recognizes them by; only the server knows it (user.name in config/base.yaml)
    bertilAPI.getSettings().then(( settings ) => {
        parts.userName = settings.userName;
    }).catch(( error ) => {
        parts.error.innerText = `Could not get the settings: ${error.message}`;
    });

    // The quick buttons for the members' prompt suggestions, above the message box; filled when the team is shown
    parts.suggestions = bertilComponents.appendDiv(document.body, {
        className: "suggestions"
    });

    appendMessageBox(document.body, teamID, parts);

    // The members section, between the chat and the form that adds members; its table is filled when the team is shown
    bertilComponents.appendHeader2(document.body, {
        label: "Members"
    });
    parts.membersError = bertilComponents.appendParagraph(document.body, {
        className: "error"
    });
    parts.members = bertilComponents.appendDiv(document.body);

    // The cron jobs section, after the members; its table is filled when the team is shown
    bertilComponents.appendHeader2(document.body, {
        label: "Cron jobs"
    });
    parts.cronJobsError = bertilComponents.appendParagraph(document.body, {
        className: "error"
    });
    parts.cronJobs = bertilComponents.appendDiv(document.body);

    appendAddCronJob(document.body, teamID, parts);

    appendAddMember(document.body, teamID, parts);

    // Last on the page, away from the everyday controls, since it can't be undone
    appendDeleteTeam(document.body, teamID, parts);

    // Keeps the page's speech from getting stuck for as long as the page is open
    watchSpeech();

    updateTeam(teamID, parts);

})();
