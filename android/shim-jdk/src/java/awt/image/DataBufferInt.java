package java.awt.image;

/** Android shim. */
public class DataBufferInt extends DataBuffer {
    private final int[] data;

    public DataBufferInt(int[] data) {
        this.data = data;
    }

    public DataBufferInt(int size) {
        this.data = new int[size];
    }

    public int[] getData() {
        return data;
    }

    public int[] getData(int bank) {
        return data;
    }

    public int getElem(int i) {
        return data[i];
    }

    public void setElem(int i, int v) {
        data[i] = v;
    }
}
