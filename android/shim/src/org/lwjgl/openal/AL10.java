package org.lwjgl.openal;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Android shim: a small OpenAL-1.1-subset mixer.
 *
 * Buffers hold raw PCM (formats 0x1100..0x1103), sources queue them, and a
 * daemon mixer thread mixes all playing sources into a streaming AudioTrack.
 * Sample rate is assumed to be 44100 Hz stereo (paulscode's default); pitch
 * and 3D positioning are intentionally ignored.
 */
public final class AL10 {
    public static final int AL_NO_ERROR = 0;
    public static final int AL_SOURCE_STATE = 0x1010;
    public static final int AL_FALSE = 0;
    public static final int AL_TRUE = 1;
    public static final int AL_PITCH = 0x1003;
    public static final int AL_POSITION = 0x1004;
    public static final int AL_VELOCITY = 0x1006;
    public static final int AL_LOOPING = 0x1007;
    public static final int AL_BUFFER = 0x1009;
    public static final int AL_GAIN = 0x100A;
    public static final int AL_FREQUENCY = 0x2001;
    public static final int AL_INITIAL = 0x1011;
    public static final int AL_PLAYING = 0x1012;
    public static final int AL_PAUSED = 0x1013;
    public static final int AL_STOPPED = 0x1014;
    public static final int AL_BUFFERS_QUEUED = 0x1015;
    public static final int AL_BUFFERS_PROCESSED = 0x1016;
    public static final int AL_FORMAT_MONO8 = 0x1100;
    public static final int AL_FORMAT_MONO16 = 0x1101;
    public static final int AL_FORMAT_STEREO8 = 0x1102;
    public static final int AL_FORMAT_STEREO16 = 0x1103;

    private static final int RATE = 44100;

    static final class Buf {
        byte[] data;
        int format;
    }

    static final class Src {
        final ArrayList<Integer> waiting = new ArrayList<Integer>();
        final ArrayList<Integer> played = new ArrayList<Integer>();
        int state = AL_INITIAL;
        boolean looping = false;
        float gain = 1.0f;
        int offsetBytes = 0;
        final HashMap<Integer, Float> floats = new HashMap<Integer, Float>();
    }

    private static final HashMap<Integer, Buf> BUFFERS = new HashMap<Integer, Buf>();
    private static final HashMap<Integer, Src> SOURCES = new HashMap<Integer, Src>();
    private static int nextBuffer = 1;
    private static int nextSource = 1;
    private static float masterGain = 1.0f;
    private static volatile boolean running = false;
    private static Thread mixer;

    private AL10() {
    }

    static void reset() {
        running = false;
        synchronized (SOURCES) {
            SOURCES.clear();
            BUFFERS.clear();
        }
    }

    private static int channels(int format) {
        return format == AL_FORMAT_STEREO8 || format == AL_FORMAT_STEREO16 ? 2 : 1;
    }

    private static int bytesPerSample(int format) {
        return format == AL_FORMAT_MONO16 || format == AL_FORMAT_STEREO16 ? 2 : 1;
    }

    // ---- buffers / sources ----
    public static void alGenBuffers(IntBuffer ids) {
        synchronized (SOURCES) {
            while (ids != null && ids.remaining() > 0) {
                int id = nextBuffer++;
                BUFFERS.put(Integer.valueOf(id), new Buf());
                ids.put(id);
            }
        }
    }

    public static void alDeleteBuffers(IntBuffer ids) {
        if (ids == null) {
            return;
        }
        IntBuffer dup = ids.duplicate();
        synchronized (SOURCES) {
            while (dup.remaining() > 0) {
                BUFFERS.remove(Integer.valueOf(dup.get()));
            }
        }
    }

    public static void alBufferData(int buffer, int format, ByteBuffer data, int size) {
        synchronized (SOURCES) {
            Buf b = BUFFERS.get(Integer.valueOf(buffer));
            if (b == null || data == null) {
                return;
            }
            ByteBuffer dup = data.duplicate();
            int n = Math.min(size, dup.remaining());
            if (n < 0) {
                n = dup.remaining();
            }
            byte[] copy = new byte[n];
            dup.get(copy);
            b.data = copy;
            b.format = format;
        }
    }

    public static void alGenSources(IntBuffer ids) {
        synchronized (SOURCES) {
            while (ids != null && ids.remaining() > 0) {
                int id = nextSource++;
                SOURCES.put(Integer.valueOf(id), new Src());
                ids.put(id);
            }
        }
    }

    public static void alDeleteSources(IntBuffer ids) {
        if (ids == null) {
            return;
        }
        IntBuffer dup = ids.duplicate();
        synchronized (SOURCES) {
            while (dup.remaining() > 0) {
                SOURCES.remove(Integer.valueOf(dup.get()));
            }
        }
    }

    public static void alSourceQueueBuffers(int source, IntBuffer buffers) {
        if (buffers == null) {
            return;
        }
        IntBuffer dup = buffers.duplicate();
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s == null) {
                return;
            }
            while (dup.remaining() > 0) {
                s.waiting.add(Integer.valueOf(dup.get()));
            }
            if (s.state == AL_STOPPED && !s.waiting.isEmpty()) {
                s.state = AL_INITIAL;
            }
        }
    }

    public static void alSourceUnqueueBuffers(int source, IntBuffer buffers) {
        if (buffers == null) {
            return;
        }
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s == null) {
                return;
            }
            while (buffers.remaining() > 0 && !s.played.isEmpty()) {
                buffers.put(s.played.remove(0).intValue());
            }
        }
    }

    public static void alSourcePlay(int source) {
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s == null) {
                return;
            }
            if (s.state != AL_PLAYING) {
                s.state = AL_PLAYING;
                s.offsetBytes = 0;
                ensureMixer();
            }
        }
    }

    public static void alSourceStop(int source) {
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s != null) {
                s.state = AL_STOPPED;
            }
        }
    }

    public static void alSourceStop(IntBuffer sources) {
        if (sources == null) {
            return;
        }
        IntBuffer dup = sources.duplicate();
        while (dup.remaining() > 0) {
            alSourceStop(dup.get());
        }
    }

    public static void alSourcePause(int source) {
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s != null && s.state == AL_PLAYING) {
                s.state = AL_PAUSED;
            }
        }
    }

    public static void alSourceRewind(int source) {
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s != null) {
                s.state = AL_INITIAL;
                s.offsetBytes = 0;
            }
        }
    }

    public static void alSourcei(int source, int pname, int value) {
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s == null) {
                return;
            }
            if (pname == AL_LOOPING) {
                s.looping = value != 0;
            } else if (pname == AL_BUFFER) {
                s.waiting.clear();
                s.played.clear();
                if (value != 0) {
                    s.waiting.add(Integer.valueOf(value));
                }
                s.offsetBytes = 0;
                s.state = AL_INITIAL;
            }
        }
    }

    public static void alSourcef(int source, int pname, float value) {
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s == null) {
                return;
            }
            if (pname == AL_GAIN) {
                s.gain = value;
            } else {
                s.floats.put(Integer.valueOf(pname), Float.valueOf(value));
            }
        }
    }

    public static void alSource(int source, int pname, FloatBuffer value) {
        if (value == null || value.remaining() < 3) {
            return;
        }
        FloatBuffer dup = value.duplicate();
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s == null) {
                return;
            }
            float x = dup.get();
            float y = dup.get();
            float z = dup.get();
            s.floats.put(Integer.valueOf(pname), Float.valueOf(x));
        }
    }

    public static int alGetSourcei(int source, int pname) {
        synchronized (SOURCES) {
            Src s = SOURCES.get(Integer.valueOf(source));
            if (s == null) {
                return 0;
            }
            if (pname == AL_SOURCE_STATE) {
                return s.state;
            }
            if (pname == AL_BUFFERS_QUEUED) {
                return s.waiting.size() + s.played.size();
            }
            if (pname == AL_BUFFERS_PROCESSED) {
                return s.played.size();
            }
            return 0;
        }
    }

    public static void alListener(int pname, FloatBuffer value) {
        // listener position/orientation ignored
    }

    public static void alListenerf(int pname, float value) {
        if (pname == AL_GAIN) {
            masterGain = value;
        }
    }

    public static void alListener3f(int pname, float x, float y, float z) {
    }

    public static int alGetError() {
        return AL_NO_ERROR;
    }

    // ---- mixer ----
    private static void ensureMixer() {
        if (running) {
            return;
        }
        running = true;
        mixer = new Thread(new Runnable() {
            public void run() {
                runMixer();
            }
        }, "OpenAL-shim-mixer");
        mixer.setDaemon(true);
        mixer.setPriority(Thread.MAX_PRIORITY - 1);
        mixer.start();
    }

    private static void runMixer() {
        AudioTrack track;
        try {
            int minBuf = AudioTrack.getMinBufferSize(RATE,
                    AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) {
                minBuf = 8192;
            }
            track = new AudioTrack(AudioManager.STREAM_MUSIC, RATE,
                    AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuf, 8192), AudioTrack.MODE_STREAM);
            track.play();
        } catch (Throwable t) {
            running = false;
            return;
        }
        short[] mix = new short[2048 * 2];
        byte[] tmp = new byte[8192];
        try {
            while (running) {
                int frames = mix.length / 2;
                java.util.Arrays.fill(mix, (short) 0);
                boolean any = false;
                synchronized (SOURCES) {
                    for (Src s : SOURCES.values()) {
                        if (s.state != AL_PLAYING) {
                            continue;
                        }
                        any = true;
                        mixSource(s, mix, frames, tmp);
                    }
                }
                byte[] out = new byte[mix.length * 2];
                for (int i = 0; i < mix.length; i++) {
                    out[i * 2] = (byte) (mix[i] & 0xff);
                    out[i * 2 + 1] = (byte) ((mix[i] >> 8) & 0xff);
                }
                int off = 0;
                while (off < out.length) {
                    int n = track.write(out, off, out.length - off);
                    if (n <= 0) {
                        break;
                    }
                    off += n;
                }
                if (!any) {
                    // idle: keep the track primed but cheap
                    try {
                        Thread.sleep(20L);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        } finally {
            try {
                track.stop();
                track.release();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Mix up to `frames` output frames from one source (caller holds lock). */
    private static void mixSource(Src s, short[] mix, int frames, byte[] tmp) {
        float gain = s.gain * masterGain;
        int out = 0;
        while (out < frames && s.state == AL_PLAYING) {
            if (s.waiting.isEmpty()) {
                if (s.played.isEmpty()) {
                    s.state = AL_STOPPED;
                    s.offsetBytes = 0;
                    return;
                }
                // waiting empty but played buffers exist: one-shot sources stop
                s.state = AL_STOPPED;
                s.offsetBytes = 0;
                return;
            }
            int bufId = s.waiting.get(0).intValue();
            Buf b = BUFFERS.get(Integer.valueOf(bufId));
            if (b == null || b.data == null || b.data.length == 0) {
                s.waiting.remove(0);
                continue;
            }
            int ch = channels(b.format);
            int bps = bytesPerSample(b.format);
            int frameBytes = ch * bps;
            int totalFrames = b.data.length / frameBytes;
            if (totalFrames <= 0) {
                s.waiting.remove(0);
                continue;
            }
            int srcFrame = s.offsetBytes / frameBytes;
            while (out < frames && srcFrame < totalFrames) {
                for (int c = 0; c < 2; c++) {
                    int sc = ch == 1 ? 0 : c;
                    int idx = (srcFrame * ch + sc) * bps;
                    int sample;
                    if (bps == 2) {
                        sample = ((b.data[idx + 1] & 0xff) << 8) | (b.data[idx] & 0xff);
                    } else {
                        sample = ((b.data[idx] & 0xff) - 128) << 8;
                    }
                    sample = (int) (sample * gain);
                    if (sample > 32767) {
                        sample = 32767;
                    } else if (sample < -32768) {
                        sample = -32768;
                    }
                    int o = (out * 2 + c);
                    int v = mix[o] + sample;
                    if (v > 32767) {
                        v = 32767;
                    } else if (v < -32768) {
                        v = -32768;
                    }
                    mix[o] = (short) v;
                }
                out++;
                srcFrame++;
            }
            if (srcFrame >= totalFrames) {
                s.waiting.remove(0);
                s.played.add(Integer.valueOf(bufId));
                s.offsetBytes = 0;
                if (s.waiting.isEmpty() && !s.looping) {
                    // keep state PLAYING only if more buffers arrive later;
                    // paulscode polls AL_BUFFERS_PROCESSED and refills
                    if (s.played.isEmpty()) {
                        s.state = AL_STOPPED;
                    }
                }
            } else {
                s.offsetBytes = srcFrame * frameBytes;
            }
        }
    }
}
