package javax.sound.midi;

/** Android shim. */
public interface MidiDevice {
    MidiDevice.Info[] getMidiDeviceInfo();

    MidiDevice.Info getInfo();

    boolean isOpen();

    void open() throws MidiUnavailableException;

    void close();

    Receiver getReceiver() throws MidiUnavailableException;

    Transmitter getTransmitter() throws MidiUnavailableException;

    abstract class Info {
        private final String name;

        protected Info(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        public String getDescription() {
            return name;
        }

        public String getVendor() {
            return "";
        }

        public String getVersion() {
            return "";
        }
    }
}
