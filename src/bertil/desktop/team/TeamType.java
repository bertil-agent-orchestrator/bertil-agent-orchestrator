package bertil.desktop.team;

// How a team's members take turns. Only stored on the team for now: nothing reads it yet, since there is only one way
public enum TeamType {
    // One member at a time, in the order they were added, over and over
    ROUND_ROBIN
}
