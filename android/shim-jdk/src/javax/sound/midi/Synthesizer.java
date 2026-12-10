package javax.sound.midi;

/** Android shim. */
public interface Synthesizer extends MidiDevice {
    MidiChannel[] getChannels();

    Soundbank getDefaultSoundbank();

    boolean loadAllInstruments(Soundbank soundbank);

    void unloadAllInstruments(Soundbank soundbank);
}
