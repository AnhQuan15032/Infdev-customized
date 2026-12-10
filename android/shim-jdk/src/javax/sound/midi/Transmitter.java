package javax.sound.midi;

/** Android shim. */
public interface Transmitter {
    void setReceiver(Receiver receiver);

    Receiver getReceiver();

    void close();
}
