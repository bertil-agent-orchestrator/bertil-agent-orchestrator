package bertil.orchestrator.team;

// What a team member can be doing. Its own enum rather than the agent's, since only the team knows that a member is waiting
public enum TeamMemberStatus {
    // No turn is running, and there is nothing the member should start one for now
    IDLE,
    // The member has something new to answer, but the team's maxConcurrentWorkers members are already working; it starts when there is a free place and nobody else waiting has been quiet longer
    WAITING,
    // The member has something new to answer, but it has passed on its last turns, so it rests for a while first and gets more messages in one turn; a message from the user ends the rest
    RESTING,
    // The member's agent is answering a prompt
    WORKING,
    // The member was killed (its team is being deleted), so it never gets another turn
    KILLED
}
