package javax.sound.midi;

/** Android shim. */
public class ShortMessage extends MidiMessage {
    public ShortMessage() {
    }

    public void setMessage(int command, int channel, int data1, int data2)
            throws InvalidMidiDataException {
    }

    public int getCommand() {
        return 0;
    }

    public int getChannel() {
        return 0;
    }

    public int getData1() {
        return 0;
    }

    public int getData2() {
        return 0;
    }

    public int getLength() {
        return 0;
    }
}
