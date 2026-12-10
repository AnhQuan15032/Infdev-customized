package java.awt.image;

/** Android shim. */
public class WritableRaster {
    private final DataBuffer dataBuffer;

    public WritableRaster(DataBuffer dataBuffer) {
        this.dataBuffer = dataBuffer;
    }

    public DataBuffer getDataBuffer() {
        return dataBuffer;
    }

    public int[] getData() {
        if (dataBuffer instanceof DataBufferInt) {
            return ((DataBufferInt) dataBuffer).getData();
        }
        return null;
    }
}
