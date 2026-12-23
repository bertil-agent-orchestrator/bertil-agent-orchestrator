// Text-to-speech with the browser's own speech synthesis: the only place in the front-end that speaks. Its API is window.bertilTTSBrowser: speak(text, speed, volume), stop() and isSpeaking().
(() => {

    // The longest piece of text spoken as one utterance, in characters: Chrome stops an utterance after about 15 seconds, and 200 characters take about 11 seconds at normal speed
    const SPEECH_MAX_CHUNK_LENGTH = 200;

    // How often the speech is checked for being stuck, in milliseconds
    const SPEECH_WATCH_INTERVAL_MS = 5000;

    // How long speech may show no sign of life (no word, no start, no end) before it counts as stuck and is cancelled, in milliseconds
    const SPEECH_STUCK_MS = 60000;

    // Names of known female American English voices on macOS, Windows and Chrome, since browsers don't say which voices are female; any other voice name is not matched
    const FEMALE_VOICE_NAMES = ["Samantha", "Allison", "Ava", "Susan", "Victoria", "Zoe", "Nicky", "Joelle", "Kathy", "Shelley", "Sandy", "Flo", "Zira", "Aria", "Jenny", "Michelle", "Google US English"];

    // Whether this browser can speak at all
    const isSupported = "speechSynthesis" in window;

    // When the speech last showed a sign of life (an utterance starting, a word, or an utterance ending), so the watchdog below can tell stuck speech from long speech
    let lastSpeechActivity = Date.now();

    // Notes that the speech is alive
    const markSpeechActivity = () => {
        lastSpeechActivity = Date.now();
    };

    // The first American English voice with a known female name, in the browser's order, or else the first American English voice, or null for the browser's default.
    // Looked up for every call, since browsers load their voices after the page, so the list can be empty at first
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

    // Reads the text aloud as short utterances; the browser queues them, so texts are spoken one after another, in order.
    // The speed is 1 for the voice's normal speed; browsers allow 0.1 to 10, though most voices sound wrong above about 2.
    // The volume is 1 for full volume, which is also the most browsers allow, so anything higher is capped.
    // Does nothing in a browser without speech synthesis.
    const speak = ( text, speed, volume ) => {
        if( !isSupported ) {
            return;
        }
        const voice = findVoice();
        for( const chunk of splitForSpeech(text) ) {
            const utterance = new SpeechSynthesisUtterance(chunk);
            utterance.rate = speed;
            utterance.volume = Math.min(volume, 1);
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

    // Stops what is being spoken and empties the queue
    const stop = () => {
        if( !isSupported ) {
            return;
        }
        window.speechSynthesis.cancel();
    };

    // Whether something is being spoken or queued right now; false in a browser without speech synthesis
    const isSpeaking = () => {
        return isSupported && window.speechSynthesis.speaking;
    };

    // Cancels speech that is stuck: in Chrome, speech can stop while the browser keeps reporting that it is speaking. speak() keeps every utterance short to avoid that,
    // instead of pausing and resuming every few seconds, which made an audible gap. Speech with no sign of life for a long time is stuck, so it is cancelled;
    // otherwise the queue would never move again, and Talk would ignore the user forever, since it ignores everything heard while the page speaks
    if( isSupported ) {
        setInterval(() => {
            if( window.speechSynthesis.speaking && Date.now() - lastSpeechActivity > SPEECH_STUCK_MS ) {
                window.speechSynthesis.cancel();
                markSpeechActivity();
            }
        }, SPEECH_WATCH_INTERVAL_MS);
    }

    window.bertilTTSBrowser = {
        speak,
        stop,
        isSpeaking
    };

})();
