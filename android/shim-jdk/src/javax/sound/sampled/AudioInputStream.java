package javax.sound.sampled;

import java.io.IOException;
import java.io.InputStream;

/** Android shim: audio input stream wrapping an already-decoded PCM payload. */
public class AudioInputStream extends InputStream {
    private final InputStream stream;
    private final AudioFormat format;
    private final long frameLength;

    public AudioInputStream(InputStream stream, AudioFormat format, long frameLength) {
        this.stream = stream;
        this.format = format;
        this.frameLength = frameLength;
    }

    public AudioFormat getFormat() {
        return format;
    }

    public long getFrameLength() {
        return frameLength;
    }

    @Override
    public int read() throws IOException {
        return stream.read();
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        return stream.read(b, off, len);
    }

    @Override
    public void close() throws IOException {
        stream.close();
    }
}
