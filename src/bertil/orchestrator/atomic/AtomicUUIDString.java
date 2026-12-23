package bertil.orchestrator.atomic;

import bertil.orchestrator.exceptions.BertilIllegalArgumentException;
import bertil.orchestrator.utils.UUIDUtil;

import java.util.UUID;

// An AtomicString that must be a UUID, such as "3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"; each kind of ID extends it, so one kind can't be passed as another.
public abstract class AtomicUUIDString extends AtomicString {

    // The length of a UUID written out, with its hyphens
    private static final int UUID_LENGTH = 36;

    // Takes the value, such as the ID a request sent.
    public AtomicUUIDString(String value) {
        super(value);
    }

    // Always the length of a UUID, so no kind of ID can change it.
    @Override
    public final int getMinLength() {
        return UUID_LENGTH;
    }

    // Always the length of a UUID, so no kind of ID can change it.
    @Override
    public final int getMaxLength() {
        return UUID_LENGTH;
    }

    // Also refuses a value of the right length that is not a UUID.
    @Override
    public void validate() throws BertilIllegalArgumentException {
        // Compared with how the UUID is written out, since parsing alone accepts groups of the wrong length
        super.validate();
        if (!UUIDUtil.valid(this.toString()) || !UUID.fromString(this.toString()).toString().equalsIgnoreCase(this.toString())) {
            throw new BertilIllegalArgumentException("The value is not a UUID.");
        }
    }

}
