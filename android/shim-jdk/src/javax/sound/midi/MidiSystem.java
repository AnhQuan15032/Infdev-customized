package javax.sound.midi;

import java.net.URL;

/** Android shim: no MIDI hardware; sequencer/synth are silent no-ops. */
public final class MidiSystem {
    private MidiSystem() {
    }

    public static MidiDevice.Info[] getMidiDeviceInfo() {
        return new MidiDevice.Info[0];
    }

    public static MidiDevice getMidiDevice(MidiDevice.Info info)
            throws MidiUnavailableException {
        throw new MidiUnavailableException("no midi devices");
    }

    public static Receiver getReceiver() throws MidiUnavailableException {
        throw new MidiUnavailableException("no midi devices");
    }

    public static Sequence getSequence(URL url)
            throws InvalidMidiDataException, java.io.IOException {
        throw new InvalidMidiDataException("midi not supported");
    }

    public static Sequencer getSequencer() throws MidiUnavailableException {
        return new NoopSequencer();
    }

    public static Synthesizer getSynthesizer() throws MidiUnavailableException {
        return new NoopSynthesizer();
    }

    static final class NoopReceiver implements Receiver {
        public void send(MidiMessage message, long timeStamp) {
        }

        public void close() {
        }
    }

    static final class NoopTransmitter implements Transmitter {
        private Receiver receiver;

        public void setReceiver(Receiver receiver) {
            this.receiver = receiver;
        }

        public Receiver getReceiver() {
            return receiver;
        }

        public void close() {
        }
    }

    static final class NoopMidiChannel implements MidiChannel {
        public void controlChange(int controller, int value) {
        }
    }

    static final class NoopSequencer implements Sequencer {
        private boolean running;

        public MidiDevice.Info[] getMidiDeviceInfo() {
            return new MidiDevice.Info[0];
        }

        public MidiDevice.Info getInfo() {
            return null;
        }

        public boolean isOpen() {
            return true;
        }

        public void open() {
        }

        public void close() {
        }

        public Receiver getReceiver() {
            return new NoopReceiver();
        }

        public Transmitter getTransmitter() {
            return new NoopTransmitter();
        }

        public void setSequence(Sequence sequence) {
        }

        public void start() {
            running = true;
        }

        public void stop() {
            running = false;
        }

        public boolean isRunning() {
            return running;
        }

        public void setMicrosecondPosition(long microseconds) {
        }

        public long getMicrosecondPosition() {
            return 0;
        }

        public void setTempoFactor(float factor) {
        }

        public boolean addMetaEventListener(MetaEventListener listener) {
            return false;
        }

        public void removeMetaEventListener(MetaEventListener listener) {
        }
    }

    static final class NoopSynthesizer implements Synthesizer {
        private final MidiChannel[] channels = new MidiChannel[16];

        NoopSynthesizer() {
            for (int i = 0; i < channels.length; i++) {
                channels[i] = new NoopMidiChannel();
            }
        }

        public MidiDevice.Info[] getMidiDeviceInfo() {
            return new MidiDevice.Info[0];
        }

        public MidiDevice.Info getInfo() {
            return null;
        }

        public boolean isOpen() {
            return true;
        }

        public void open() {
        }

        public void close() {
        }

        public Receiver getReceiver() {
            return new NoopReceiver();
        }

        public Transmitter getTransmitter() {
            return new NoopTransmitter();
        }

        public MidiChannel[] getChannels() {
            return channels;
        }

        public Soundbank getDefaultSoundbank() {
            return null;
        }

        public boolean loadAllInstruments(Soundbank soundbank) {
            return false;
        }

        public void unloadAllInstruments(Soundbank soundbank) {
        }
    }
}
