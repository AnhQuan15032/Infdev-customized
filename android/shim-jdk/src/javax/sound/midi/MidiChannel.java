package javax.sound.midi;

/** Android shim. */
public interface MidiChannel {
    void controlChange(int controller, int value);
}
