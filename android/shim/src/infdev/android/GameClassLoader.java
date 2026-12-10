package infdev.android;

import dalvik.system.DexClassLoader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URL;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Class loader for the game: classes come from the dex'd game jar, while
 * resources (textures, sounds, saves metadata) are served from the original
 * jar file so Class.getResource("/terrain.png") etc. keep working.
 */
public class GameClassLoader extends DexClassLoader {
    private final ZipFile gameZip;

    public GameClassLoader(String dexPath, String optimizedDirectory,
                           String libraryPath, ClassLoader parent, File gameJar)
            throws Exception {
        super(dexPath, optimizedDirectory, libraryPath, parent);
        this.gameZip = new ZipFile(gameJar);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        return super.findClass(name);
    }

    @Override
    public URL findResource(String name) {
        if (name == null) {
            return null;
        }
        final String entry = name.startsWith("/") ? name.substring(1) : name;
        ZipEntry e = gameZip.getEntry(entry);
        if (e == null) {
            return null;
        }
        try {
            return new URL("game", null, -1, "/" + entry, new java.net.URLStreamHandler() {
                @Override
                protected java.net.URLConnection openConnection(URL u) {
                    return new java.net.URLConnection(u) {
                        @Override
                        public void connect() {
                        }

                        @Override
                        public InputStream getInputStream() {
                            try {
                                ZipEntry ze = gameZip.getEntry(entry);
                                return ze == null ? null
                                        : gameZip.getInputStream(ze);
                            } catch (Exception inner) {
                                return null;
                            }
                        }
                    };
                }
            });
        } catch (Exception urlErr) {
            return null;
        }
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        if (name == null) {
            return null;
        }
        String entry = name.startsWith("/") ? name.substring(1) : name;
        try {
            ZipEntry ze = gameZip.getEntry(entry);
            if (ze == null) {
                // fall back to parent (APK assets, framework)
                return super.getResourceAsStream(name);
            }
            return gameZip.getInputStream(ze);
        } catch (Exception e) {
            return null;
        }
    }

}
