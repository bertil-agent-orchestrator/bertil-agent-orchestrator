package bertil.desktop.team;

// How a team's members take turns. Only stored on the team for now: nothing reads it yet, since every team goes round robin
public enum TeamType {
    // One member at a time, in the order they were added, over and over
    ROUND_ROBIN,
    // For the future, not supported yet: only the members a message mentions, such as "@Sarah", get a turn
    MENTIONS
}
