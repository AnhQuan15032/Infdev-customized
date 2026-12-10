package javax.sound.midi;

/** Android shim. */
public abstract class MidiMessage {
    protected byte[] data = new byte[0];

    public abstract int getLength();

    public byte[] getMessage() {
        return data;
    }

    public int getStatus() {
        return data.length > 0 ? (data[0] & 0xff) : 0;
    }
}
