package javax.sound.midi;

/** Android shim. */
public class MetaMessage extends MidiMessage {
    public int getType() {
        return 0;
    }

    public int getLength() {
        return 0;
    }
}
