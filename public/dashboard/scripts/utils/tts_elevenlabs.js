// Text-to-speech with ElevenLabs: its API is window.bertilTTSElevenLabs, with speak(key, voiceID, text, speed, volume), which answers the audio element that is playing the text, stop() and isSpeaking().
(() => {

    // The ElevenLabs model that generates the speech; the flash model answers fastest and speaks many languages
    const ELEVENLABS_MODEL_ID = "eleven_flash_v2_5";

    // The audio format ElevenLabs answers with: MP3, 44.1 kHz, 128 kbps, which every browser plays
    const ELEVENLABS_OUTPUT_FORMAT = "mp3_44100_128";

    // The language of the text, so ElevenLabs pronounces it as that language
    const ELEVENLABS_LANGUAGE_CODE = "en";

    // The audio that is playing now, or null; kept so stop() can cut it off
    let currentAudio = null;

    // Releases the blob URL of the audio that is playing now, or null; kept so stop() can free it
    let currentRelease = null;

    // Counts the calls to speak() and stop(), so a text that ElevenLabs is still generating is dropped once a newer call has replaced it
    let latestRequest = 0;

    // Speaks the text with the ElevenLabs voice and resolves with the audio element once the sound has started playing, after ElevenLabs has generated it.
    // The caller can follow it with the element's events (such as "ended"), or cut it off with pause(). Resolves with null when stop() or a newer speak() came first. Rejects when there is no key, ElevenLabs answers with an error, or the audio can't be played.
    const speak = async ( key, voiceID, text, speed, volume ) => {
        latestRequest++;
        const request = latestRequest;
        try {
            return await generateAndPlay(request, key, voiceID, text, speed, volume);
        } catch( error ) {
            // A failure of a text that was already replaced doesn't matter, and must not make the caller speak it some other way
            if( request !== latestRequest ) {
                return null;
            }
            throw error;
        }
    };

    // Does the work of speak() for the call with this number
    const generateAndPlay = async ( request, key, voiceID, text, speed, volume ) => {

        // Fail fast, before calling ElevenLabs without a key
        if( key === undefined || key === null || key === "" ) {
            throw new Error("No ElevenLabs API key.");
        }

        const response = await window.fetch(`https://api.elevenlabs.io/v1/text-to-speech/${encodeURIComponent(voiceID)}?output_format=${ELEVENLABS_OUTPUT_FORMAT}`, {
            method: "POST",
            headers: {
                "xi-api-key": key,
                "Content-Type": "application/json"
            },
            body: JSON.stringify({
                text: text,
                model_id: ELEVENLABS_MODEL_ID,
                language_code: ELEVENLABS_LANGUAGE_CODE
            })
        });

        // ElevenLabs answers errors (such as a wrong key or no credits left) with a JSON message, read as text to put it in the error
        if( !response.ok ) {
            const message = await response.text();
            throw new Error(`ElevenLabs failed with status ${response.status}: ${message}`);
        }

        // The audio is played from a temporary blob URL, released once it has ended or failed
        const blob = await response.blob();
        if( request !== latestRequest ) {
            return null;
        }
        const url = URL.createObjectURL(blob);
        const audio = new Audio(url);
        // The speed is set on the player, which keeps the pitch and takes any value, unlike the narrow range ElevenLabs can generate
        audio.playbackRate = speed;
        // The volume is 1 for full volume, which is the loudest the element can play; anything higher would throw, so it is capped
        audio.volume = Math.min(volume, 1);
        const release = () => {
            URL.revokeObjectURL(url);
            if( currentAudio === audio ) {
                currentAudio = null;
            }
        };
        audio.addEventListener("ended", release, { once: true });
        audio.addEventListener("error", release, { once: true });

        // A new text cuts off the one still playing, so two voices never talk at once
        dropCurrentAudio();

        // play() rejects by itself when the browser blocks audio, such as before the user has clicked on the page
        try {
            currentAudio = audio;
            currentRelease = release;
            await audio.play();
        } catch( error ) {
            release();
            throw error;
        }
        return request === latestRequest ? audio : null;
    };

    // Pauses and drops the audio that is playing, and releases its blob URL; does nothing when nothing plays
    const dropCurrentAudio = () => {
        if( currentAudio === null ) {
            return;
        }
        const audio = currentAudio;
        currentAudio = null;
        audio.pause();
        // Dropping the source and releasing the URL frees the blob at once, since pausing fires neither "ended" nor "error"
        currentRelease();
        audio.removeAttribute("src");
        audio.load();
    };

    // Cuts off what is playing and drops what is still being generated
    const stop = () => {
        latestRequest++;
        dropCurrentAudio();
    };

    // Whether something is being heard right now; false while ElevenLabs is still generating
    const isSpeaking = () => {
        return currentAudio !== null && !currentAudio.paused;
    };

    window.bertilTTSElevenLabs = {
        speak,
        stop,
        isSpeaking
    };

})();
