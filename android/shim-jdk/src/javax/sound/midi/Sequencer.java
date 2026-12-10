package javax.sound.midi;

/** Android shim. */
public interface Sequencer extends MidiDevice {
    void setSequence(Sequence sequence) throws InvalidMidiDataException;

    void start();

    void stop();

    boolean isRunning();

    void setMicrosecondPosition(long microseconds);

    long getMicrosecondPosition();

    void setTempoFactor(float factor);

    Transmitter getTransmitter() throws MidiUnavailableException;

    boolean addMetaEventListener(MetaEventListener listener);

    void removeMetaEventListener(MetaEventListener listener);
}
