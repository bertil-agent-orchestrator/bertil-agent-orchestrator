package bertil.orchestrator.team;

import bertil.orchestrator.atomic.AtomicString;
import bertil.orchestrator.atomic.AtomicUUIDString;
import bertil.orchestrator.utils.DateUtil;
import bertil.orchestrator.utils.UUIDUtil;

import java.time.LocalDateTime;

// One thing that happened in a team, such as the team's initial prompt or a member saying something.
// The team's list of events is the truth of the discussion: members are sent the events they have not seen yet.
public class TeamEvent {

    // The kinds of event a team has. Each decides whether its events give a member a turn (shouldBeActedOn) and whether agents are told about them at all (visibleForAgents).
    public enum Type {
        // The setting every member shares, added when the team is created
        INITIAL_TEAM_PROMPT(true, true),
        // What a member said on its turn
        MEMBER_MESSAGE(true, true),
        // A member was added to the team; its author is the new member
        MEMBER_JOINED(false, true),
        // A member's run failed (such as on a rate limit); its author is that member and its text is the reason
        MEMBER_ERROR(false, true),
        // Something from outside the discussion, such as a game feed or a script; its source says who or what it came from. Never a human the team works for, who writes USER_MESSAGE events
        EXTERNAL_EVENT(true, true),
        // A message from a human the team works for, such as the user writing on the team page; its source is that person's name, such as "Christoffer". Several people may write in the same team
        USER_MESSAGE(true, true),
        // One of the team's cron jobs ran; its text is the job's prompt and its source is "Cron job"
        CRON_JOB(true, true),
        // A member was put on call or taken off call; its text says which
        MEMBER_ON_CALL_UPDATED(false, false),
        // A cron job was enabled or disabled; its text says which
        CRON_JOB_ENABLED_UPDATED(false, false),
        // A member reported a new current task or cleared it; its text says which. Only for the people watching, since a note about another member's task could mislead the agents
        MEMBER_TASK_UPDATED(false, false);

        // Whether the members should act on it: an unseen event that should be acted on gives a member a turn.
        // One that shouldn't (such as a join or a failed run) is still in the history and sent with the next prompt, but gives nobody a turn
        private final boolean shouldBeActedOn;

        // Whether agents are told about it: one that isn't visible is only for the people watching (the team page and the chat log), is never part of a member's prompt and gives nobody a turn
        private final boolean visibleForAgents;

        // Takes the two rules every event of the type follows
        Type(boolean shouldBeActedOn, boolean visibleForAgents) {
            this.shouldBeActedOn = shouldBeActedOn;
            this.visibleForAgents = visibleForAgents;
        }
    }

    // A random UUID, so every event can be told apart, such as by the front-end keeping track of which events it has already spoken
    private final EventID id;

    private final Type type;

    // When it happened, in UTC like every other date in the project
    private final LocalDateTime time;

    // The member behind it, set only for member events: a member's message, join or failed run; null for every other type
    private final TeamMember author;

    // Where one without an author came from: "Setting" for the initial team prompt, such as "Game feed" for an external event, the person's name, such as "Christoffer", for a user message, or "Cron job"; null for member events and the on call and cron job enabled updates
    private final EventSource source;

    // What was said, as an EventText so its type holds the rules of the text
    private final EventText text;

    // Creates an event that happened now; source is only for the initial team prompt, external events, user messages and cron jobs, null otherwise.
    public TeamEvent(Type type, TeamMember author, EventSource source, EventText text) {
        this.id = new EventID(UUIDUtil.generate());
        this.type = type;
        this.time = DateUtil.nowUTC();
        this.author = author;
        this.source = source;
        this.text = text;
    }

    // Whether the members should act on it, that is, whether it gives a member that hasn't seen it a turn.
    public boolean shouldBeActedOn() {
        return this.type.shouldBeActedOn;
    }

    // Whether agents are told about it.
    public boolean isVisibleForAgents() {
        return this.type.visibleForAgents;
    }

    // Who or what an external event, user message or cron job came from, as an EventSource; "Setting" for the initial team prompt, null for the other types.
    public EventSource getSource() {
        return this.source;
    }

    // The event's unique ID.
    public EventID getID() {
        return this.id;
    }

    public Type getType() {
        return this.type;
    }

    public LocalDateTime getTime() {
        return this.time;
    }

    // The member behind a member's message, join or failed run; null for every other type.
    public TeamMember getAuthor() {
        return this.author;
    }

    // What was said, as an EventText; call toString() where a plain String is needed, such as the prompts, the web API and the logs.
    public EventText getText() {
        return this.text;
    }

    // The text of an event, such as a message from the user, which every member reads on its next turn; validate() checks its length.
    public static class EventText extends AtomicString {

        // Takes the text of the event, as the request sent it.
        public EventText(String value) {
            super(value);
        }

        // The fewest characters the text may have.
        @Override
        public int getMinLength() {
            // 2, since 3 would refuse a short message such as "OK"; a blank one is also refused by create-team-event's RequestData.getPostData.
            return 2;
        }

        // The most characters the text may have.
        @Override
        public int getMaxLength() {
            // The most characters an event's text may have, so one message can't fill the memory or every member's prompt.
            return 8192;
        }

    }

    // Who or what an event came from, such as "Game feed", "Christoffer" or "Cron job"; validate() checks its length. Its own type, since it may come from the request.
    public static class EventSource extends AtomicString {

        // Takes the source, as the server names it or the request sent it.
        public EventSource(String value) {
            super(value);
        }

        // The fewest characters the source may have.
        @Override
        public int getMinLength() {
            // 2 for a script or feed; only those are validated, so a person's shorter name, checked as a UserName, is still fine here
            return 2;
        }

        // The most characters the source may have.
        @Override
        public int getMaxLength() {
            // So it can't fill a log line or every prompt it is in
            return 128;
        }

    }

    // The name of a person who writes a user message, such as "Christoffer"; validate() checks its length. Its own type, since it comes from the request.
    public static class UserName extends AtomicString {

        // Takes the name, as the request sent it.
        public UserName(String value) {
            super(value);
        }

        // The fewest characters the name may have.
        @Override
        public int getMinLength() {
            // The fewest characters a person's name may have: 2, since the blank check in validate() already refuses an empty one
            return 2;
        }

        // The most characters the name may have.
        @Override
        public int getMaxLength() {
            // The most characters a person's name may have, like a member's, so it can't fill a log line or every prompt it is in
            return 100;
        }

    }

    // An event's unique ID, its own type so another kind of ID can't be passed as one.
    public static class EventID extends AtomicUUIDString {

        // Takes the ID, such as a newly generated UUID.
        public EventID(String value) {
            super(value);
        }

    }

}
