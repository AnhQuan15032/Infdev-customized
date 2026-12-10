package javax.sound.sampled;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Android shim: only WAV decoding is needed (jorbis has its own decoder).
 * Parses a RIFF/WAVE header and returns a stream over the raw PCM data.
 */
public final class AudioSystem {
    private AudioSystem() {
    }

    public static AudioInputStream getAudioInputStream(InputStream stream)
            throws UnsupportedAudioFileException, IOException {
        // read the whole stream (sound files are small)
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = stream.read(buf)) > 0) {
            bos.write(buf, 0, n);
        }
        byte[] data = bos.toByteArray();
        if (data.length < 44 || data[0] != 'R' || data[1] != 'I' || data[2] != 'F'
                || data[3] != 'F' || data[8] != 'W' || data[9] != 'A' || data[10] != 'V'
                || data[11] != 'E') {
            throw new UnsupportedAudioFileException("not a WAVE file");
        }
        int pos = 12;
        int channels = 1;
        int rate = 44100;
        int bits = 16;
        byte[] pcm = null;
        while (pos + 8 <= data.length) {
            int id = (data[pos] & 0xff) | ((data[pos + 1] & 0xff) << 8)
                    | ((data[pos + 2] & 0xff) << 16) | ((data[pos + 3] & 0xff) << 24);
            int size = (data[pos + 4] & 0xff) | ((data[pos + 5] & 0xff) << 8)
                    | ((data[pos + 6] & 0xff) << 16) | ((data[pos + 7] & 0xff) << 24);
            int body = pos + 8;
            if (body + size > data.length) {
                size = data.length - body;
            }
            // 'fmt ' = 0x20746d66, 'data' = 0x61746164
            if (id == 0x20746d66 && size >= 16) {
                channels = (data[body + 2] & 0xff) | ((data[body + 3] & 0xff) << 8);
                rate = (data[body + 4] & 0xff) | ((data[body + 5] & 0xff) << 8)
                        | ((data[body + 6] & 0xff) << 16) | ((data[body + 7] & 0xff) << 24);
                bits = (data[body + 14] & 0xff) | ((data[body + 15] & 0xff) << 8);
            } else if (id == 0x61746164) {
                pcm = new byte[size];
                System.arraycopy(data, body, pcm, 0, size);
            }
            pos = body + size + (size & 1);
        }
        if (pcm == null) {
            throw new UnsupportedAudioFileException("no data chunk");
        }
        AudioFormat format = new AudioFormat(rate, bits, channels, bits > 8, false);
        long frames = channels > 0 && bits > 0
                ? pcm.length / (channels * ((bits + 7) / 8)) : -1;
        return new AudioInputStream(new ByteArrayInputStream(pcm), format, frames);
    }
}
