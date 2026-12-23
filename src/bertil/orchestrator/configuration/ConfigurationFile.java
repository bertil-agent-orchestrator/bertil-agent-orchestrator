package bertil.orchestrator.configuration;

// The settings as they are stored in config/base.yaml, grouped the way the file is.
// A data model only: public fields that YAMLUtil fills in from the YAML, and no methods; ConfigurationService checks them and builds the Configuration.
// Every field is a boxed type, so a missing one is null rather than 0.
public class ConfigurationFile {

    // The settings for the web server; required
    public Webserver webserver;

    // The limits for the agents; required
    public Agent agent;

    // The settings for the teams; required
    public Team team;

    // The settings for text-to-speech; required
    public TTS tts;

    // The settings about the user; required
    public User user;

    // The settings for the web server
    public static class Webserver {

        // The port the server listens on, 1 to 65535; required
        public Integer port;

        // The one IPv4 address the server binds to, such as "127.0.0.1", or "0.0.0.0" for every network interface; required
        public String bindIP;

        // The folder the web files are served from, relative to the project folder; required
        public String publicFolder;

        // The token every endpoint call must send; required, but may be empty, which turns the check off. Never logged
        public String authenticationToken;

        // The one exact origin allowed to call the endpoints from a browser, such as "http://localhost:8085"; required, no "*"
        public String corsAllowedOrigin;

    }

    // The limits for the agents
    public static class Agent {

        // The most Claude turns a member may take per prompt, at least 1; required
        public Integer maxTurns;

        // The most one prompt may cost, in whole US dollars, at least 1; required
        public Integer maxBudgetUSD;

    }

    // The settings for the teams
    public static class Team {

        // The most turns a team takes without the user before it pauses, at least 1; required
        public Integer maxTurns;

        // The default for how many members of a team may work at the same time, at least 1; required
        public Integer maxConcurrentWorkers;

    }

    // The settings for text-to-speech
    public static class TTS {

        // What reads new messages aloud; required, "none" (nothing is read aloud), "browser" or "elevenlabs"
        public String engine;

        // How fast messages are read aloud, in percent of normal speed, such as 110; required, 50 to 200
        public Integer speed;

        // The settings for ElevenLabs; required
        public ElevenLabs elevenlabs;

    }

    // The settings about the user
    public static class User {

        // What the user is called, which every member is told; required
        public String name;

    }

    // The settings for ElevenLabs text-to-speech
    public static class ElevenLabs {

        // The ElevenLabs API key; required, but may be empty, which means none. Never logged
        public String key;

        // The ID of the ElevenLabs voice to speak with; required, but may be empty, which means none
        public String voiceID;

    }

}
