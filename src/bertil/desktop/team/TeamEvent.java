package bertil.desktop.team;

import bertil.desktop.utils.DateUtil;
import bertil.desktop.utils.UUIDUtil;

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
        // A member's current task was set, replaced or cleared; its recipient is that member and its text says what the task is now
        MEMBER_TASK_UPDATED,
        // A member was put on call or taken off call; its text says which
        MEMBER_ON_CALL_UPDATED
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

    private final String text;

    // Whether the members should act on it: an unseen event that should be acted on gives a member a turn.
    // One that shouldn't (such as a join or a failed run) is still in the history and sent with the next prompt, but wakes nobody
    private final boolean shouldBeActedOn;

    // The only member that should act on the event, such as the one who got a new task; null when every member should. The others are still sent it with their next prompt
    private final TeamMember recipient;

    // Creates an event for every member that happened now; source is only for external events and cron jobs, null otherwise.
    public TeamEvent(Type type, TeamMember author, String source, String text, boolean shouldBeActedOn) {
        this(type, author, source, text, shouldBeActedOn, null);
    }

    // Creates an event that happened now and that only the recipient should act on; a null recipient means every member.
    public TeamEvent(Type type, TeamMember author, String source, String text, boolean shouldBeActedOn, TeamMember recipient) {
        this.id = UUIDUtil.generate();
        this.type = type;
        this.time = DateUtil.nowUTC();
        this.author = author;
        this.source = source;
        this.text = text;
        this.shouldBeActedOn = shouldBeActedOn;
        this.recipient = recipient;
    }

    // Whether the members should act on it, that is, whether it gives a member that hasn't seen it a turn.
    public boolean shouldBeActedOn() {
        return this.shouldBeActedOn;
    }

    // Whether this member should act on it, that is, whether it gives the member a turn: it should be acted on, and it is for everyone or for this member.
    public boolean shouldBeActedOnBy(TeamMember member) {
        return this.shouldBeActedOn && (this.recipient == null || this.recipient == member);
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

    // Who said it; null for events nobody in the team said (the initial team prompt, external events, cron jobs, and task and on call updates).
    public TeamMember getAuthor() {
        return this.author;
    }

    public String getText() {
        return this.text;
    }

}
