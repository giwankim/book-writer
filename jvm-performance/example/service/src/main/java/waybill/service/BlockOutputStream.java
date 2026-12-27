package waybill.service;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

/** Hands on whatever is written to it in blocks of 64 KB. */
final class BlockOutputStream extends OutputStream {
    interface BlockSink {
        void accept(byte[] block) throws IOException;
    }

    private final BlockSink sink;
    private final byte[] block = new byte[64 * 1024];
    private int filled;

    BlockOutputStream(BlockSink sink) {
        this.sink = sink;
    }

    @Override
    public void write(int b) throws IOException {
        write(new byte[] {(byte) b}, 0, 1);
    }

    @Override
    public void write(byte[] bytes, int offset, int length)
            throws IOException {
        while (length > 0) {
            int part = Math.min(length, block.length - filled);
            System.arraycopy(bytes, offset, block, filled, part);
            filled += part;
            offset += part;
            length -= part;
            if (filled == block.length) {
                emit();
            }
        }
    }

    @Override
    public void close() throws IOException {
        if (filled > 0) {
            emit();
        }
    }

    private void emit() throws IOException {
        sink.accept(Arrays.copyOf(block, filled));
        filled = 0;
    }
}
