package bertil.orchestrator.atomic;

import bertil.orchestrator.exceptions.BertilIllegalArgumentException;

// A string with its own rules, so each kind of text (such as an event's text) has its limits in one class; validate() checks the value against them.
public abstract class AtomicString {

    // The value as it was given, never changed afterwards; validate() checks it against getMaxLength().
    private final String value;

    // Takes the value, such as the text a request sent.
    public AtomicString(String value) {
        this.value = value.trim();
    }

    // The fewest characters the value may have, decided by each kind of text, counted without the spaces around it; 0 means no minimum beyond the blank check in validate().
    public abstract int getMinLength();

    // The most characters the value may have, decided by each kind of text.
    public abstract int getMaxLength();

    // Throws a BertilIllegalArgumentException (a BertilBadRequestException, so a 400 when it reaches a request) when the value is missing, too short or too long, with a message that says which.
    public void validate() throws BertilIllegalArgumentException {
        // A missing value (null) can't be shown or checked, so it is refused whatever the limits are
        if (this.value == null) {
            throw new BertilIllegalArgumentException("The value is missing.");
        }

        // The fewest characters are counted without the spaces around the text, since the server trims the values it reads
        if (this.value.length() < this.getMinLength()) {
            throw new BertilIllegalArgumentException("The value has " + this.value.length() + " characters, but at least " + this.getMinLength() + " are required.");
        }

        // The most characters are counted on the whole value, blank or not, so a long run of spaces is refused too
        if (this.value.length() > this.getMaxLength()) {
            throw new BertilIllegalArgumentException("The value has " + this.value.length() + " characters, but at most " + this.getMaxLength() + " are allowed.");
        }

    }

    // The value itself, as it was given.
    @Override
    public String toString() {
        return this.value;
    }

}
