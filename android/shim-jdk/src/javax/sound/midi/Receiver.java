package javax.sound.midi;

/** Android shim. */
public interface Receiver {
    void send(MidiMessage message, long timeStamp);

    void close();
}
