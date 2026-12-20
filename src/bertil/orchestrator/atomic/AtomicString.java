package bertil.orchestrator.atomic;

import bertil.orchestrator.exceptions.BertilIllegalArgumentException;

// A string with its own rules, so each kind of text (such as an event's text) has its limits in one class; validate() checks the value against them.
public abstract class AtomicString {

    // The value as it was given, never changed afterwards; validate() checks it against getMaxLength().
    private final String value;

    // Takes the value, such as the text a request sent.
    public AtomicString(String value) {
        this.value = value;
    }

    // The most characters the value may have, decided by each kind of text.
    public abstract int getMaxLength();

    // Throws a BertilIllegalArgumentException (a 400 when it reaches a request) when the value is missing or longer than getMaxLength() allows.
    public void validate() throws BertilIllegalArgumentException {
        // A missing value can't be checked, so it is refused the same way as a value that is too long
        if (this.value == null) {
            throw new BertilIllegalArgumentException("The value is missing.");
        }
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
