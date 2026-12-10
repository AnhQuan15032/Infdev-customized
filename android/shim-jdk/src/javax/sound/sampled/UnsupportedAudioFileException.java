package javax.sound.sampled;

import java.io.IOException;

/** Android shim. */
public class UnsupportedAudioFileException extends IOException {
    public UnsupportedAudioFileException() {
        super();
    }

    public UnsupportedAudioFileException(String message) {
        super(message);
    }
}
