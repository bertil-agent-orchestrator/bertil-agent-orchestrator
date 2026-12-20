package bertil.orchestrator.team;

import bertil.orchestrator.atomic.AtomicString;
import bertil.orchestrator.utils.DateUtil;
import bertil.orchestrator.utils.UUIDUtil;

import java.time.LocalDateTime;

// One thing that happened in a team, such as the team's initial prompt or a member saying something.
// The team's list of events is the truth of the discussion: members are sent the events they have not seen yet.
public class TeamEvent {

    // The kinds of event a team has
    public enum Type {
        // The setting every member shares, added when the team is created
        INITIAL_TEAM_PROMPT,
        // What a member said on its turn
        MEMBER_MESSAGE,
        // A member was added to the team; its author is the new member
        MEMBER_JOINED,
        // A member's run failed (such as on a rate limit); its author is that member and its text is the reason
        MEMBER_ERROR,
        // Something from outside the discussion, such as a message from the user or a game feed; its source says who or what it came from
        EXTERNAL_EVENT,
        // One of the team's cron jobs ran; its text is the job's prompt and its source is "Cron job"
        CRON_JOB,
        // A member was put on call or taken off call; its text says which
        MEMBER_ON_CALL_UPDATED,
        // A cron job was enabled or disabled; its text says which
        CRON_JOB_ENABLED_UPDATED
    }

    // A random UUID, so every event can be told apart, such as by the front-end keeping track of which events it has already spoken
    private final String id;

    private final Type type;

    // When it happened, in UTC like every other date in the project
    private final LocalDateTime time;

    // Who said it; null for events nobody in the team said (the initial team prompt and external events)
    private final TeamMember author;

    // Who or what an external event came from, such as "Game feed" or the user's name, or "Cron job" for a cron job; null for the other types
    private final String source;

    // What was said, as an EventText so its type holds the rules of the text
    private final EventText text;

    // Whether the members should act on it: an unseen event that should be acted on gives a member a turn.
    // One that shouldn't (such as a join or a failed run) is still in the history and sent with the next prompt, but gives nobody a turn
    private final boolean shouldBeActedOn;

    // Creates an event that happened now; source is only for external events and cron jobs, null otherwise.
    public TeamEvent(Type type, TeamMember author, String source, EventText text, boolean shouldBeActedOn) {
        this.id = UUIDUtil.generate();
        this.type = type;
        this.time = DateUtil.nowUTC();
        this.author = author;
        this.source = source;
        this.text = text;
        this.shouldBeActedOn = shouldBeActedOn;
    }

    // Whether the members should act on it, that is, whether it gives a member that hasn't seen it a turn.
    public boolean shouldBeActedOn() {
        return this.shouldBeActedOn;
    }

    // Who or what an external event came from; null for the other types.
    public String getSource() {
        return this.source;
    }

    // The event's unique ID.
    public String getID() {
        return this.id;
    }

    public Type getType() {
        return this.type;
    }

    public LocalDateTime getTime() {
        return this.time;
    }

    // Who said it; null for events nobody in the team said (the initial team prompt, external events, cron jobs, and on call and cron job updates).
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
            // The fewest characters an event's text may have: 0, since 3 would refuse a short message such as "OK"; a blank one is refused by validate() and by create-external-event's RequestData.getOptionalPostData.
            return 1;
        }

        // The most characters the text may have.
        @Override
        public int getMaxLength() {
            // The most characters an event's text may have, so one message can't fill the memory or every member's prompt.
            return 10000;
        }

    }

}
