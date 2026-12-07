package me.magnum.melonds.common.romprocessors;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.zip.CRC32;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

final class NativeSevenZDecoder implements SevenZFile.PayloadLzma2Fallback {
    static final long MIB = 1L << 20;
    static final long SYSTEM_RESERVE = 1280 * MIB;
    static final long STORAGE_RESERVE = 512 * MIB;
    private static final int BUFFER = 64 << 10;
    private static final int FIELD = 17;
    private static final long MASK = (1 << FIELD) - 1;
    private static final Semaphore SLOT = new Semaphore(1);

    private final LongSupplier availableRam;
    private final LongSupplier freeDisk;
    private final long totalRam;
    private final long cap;
    private final BooleanSupplier cancelled;
    private final boolean reportErrors;

    NativeSevenZDecoder(LongSupplier availableRam, LongSupplier freeDisk, long totalRam, long cap, BooleanSupplier cancelled, boolean reportErrors) {
        this.availableRam = availableRam;
        this.freeDisk = freeDisk;
        this.totalRam = totalRam;
        this.cap = cap;
        this.cancelled = cancelled;
        this.reportErrors = reportErrors;
    }

    static void load() { System.loadLibrary("sevenzlzma2"); }

    private static native long estimate(int dictionary);
    private static native long allocate(int dictionary, long budget);
    private static native long used(long handle);
    private static native long step(long handle, byte[] input, int off, int count,
            byte[] output, int outOff, int outCount, boolean finish);
    private static native void release(long handle);

    @Override public InputStream open(InputStream source, long packed, long packedCrc, long unpacked, int dictionary,
            SevenZArchiveEntry entry) throws IOException {
        if (!entry.getName().matches("(?i)[^/\\\\]+\\.(nds|dsi|ids)") || unpacked <= 0 || unpacked > 512 * MIB
                || packed <= 0 || packed > unpacked + 8 * MIB || dictionary <= 0 || dictionary > 256 * MIB) {
            return null;
        }
        try {
            while (true) {
                if (cancelled.getAsBoolean()) throw new InterruptedIOException("Cancelled before opening");
                if (SLOT.tryAcquire(50, TimeUnit.MILLISECONDS)) break;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted before opening 7z");
        }
        boolean transferred = false;
        try {
            if (cancelled.getAsBoolean()) throw new InterruptedIOException("Cancelled before allocating a decoder");
            final long budget = memoryBudget(cap, totalRam, availableRam.getAsLong());
            final long required = estimate(dictionary);
            if (required <= 0 || budget < required) {
                throw new ArchiveResourceException(ArchiveResourceException.Kind.MEMORY, null);
            }
            if (!hasStorage(unpacked, freeDisk.getAsLong())) {
                throw new ArchiveResourceException(ArchiveResourceException.Kind.STORAGE, null);
            }
            Stream stream = new Stream(source, packed, packedCrc, unpacked);
            stream.handle = allocate(dictionary, budget);
            if (stream.handle == 0) {
                throw new ArchiveResourceException(ArchiveResourceException.Kind.MEMORY, null);
            }
            if (reportErrors) {
                android.util.Log.d("SevenZRomProcessor", "native decoder bytes=" + unpacked + " allocator="
                        + used(stream.handle) + " budget=" + budget);
            }
            transferred = true;
            return stream;
        } finally {
            if (!transferred) SLOT.release();
        }
    }

    static long memoryBudget(long cap, long totalRam, long availableRam) {
        return Math.min(Math.min(Math.min(320 * MIB, cap), totalRam / 10), Math.max(0, availableRam - SYSTEM_RESERVE));
    }

    static boolean hasStorage(long size, long availableBytes) {
        return size > 0 && availableBytes >= STORAGE_RESERVE && size <= availableBytes - STORAGE_RESERVE;
    }

    private final class Stream extends InputStream {
        private final InputStream packed;
        private final long expectedPackedCrc;
        private final CRC32 packedCrc = new CRC32();
        private final byte[] input = new byte[BUFFER];
        private final byte[] single = new byte[1];
        private long packedRemaining;
        private long outputRemaining;
        private int cursor;
        private int limit;
        private boolean end;
        private long handle;

        Stream(InputStream packed, long packedRemaining, long expectedPackedCrc, long outputRemaining) {
            this.packed = packed;
            this.packedRemaining = packedRemaining;
            this.expectedPackedCrc = expectedPackedCrc;
            this.outputRemaining = outputRemaining;
        }

        private int pump(byte[] output, int offset, int maximum) throws IOException {
            while (true) {
                if (cancelled.getAsBoolean()) throw new InterruptedIOException("Cancelled during extraction");
                if (cursor == limit && packedRemaining > 0) {
                    limit = packed.read(input, 0, (int)Math.min(input.length, packedRemaining));
                    if (limit <= 0) throw new IOException("Incomplete packed stream");
                    if (expectedPackedCrc >= 0) packedCrc.update(input, 0, limit);
                    cursor = 0;
                    packedRemaining -= limit;
                }
                long result = step(handle, input, cursor, limit - cursor, output, offset, maximum, packedRemaining == 0);
                int status = (int)(result >>> (2 * FIELD));
                int consumed = (int)((result >>> FIELD) & MASK);
                int produced = (int)(result & MASK);
                cursor += consumed;
                if (status == 1) {
                    end = true;
                    if (packedRemaining != 0 || cursor != limit
                            || (expectedPackedCrc >= 0 && packedCrc.getValue() != expectedPackedCrc)) {
                        throw new IOException("Packed length or CRC differs");
                    }
                    return produced;
                }
                if (status != 0 || (consumed == 0 && produced == 0)) throw new IOException("LZMA2 failed: " + status);
                if (produced != 0) return produced;
            }
        }

        @Override public synchronized int read() throws IOException {
            return read(single, 0, 1) == -1 ? -1 : single[0] & 255;
        }

        @Override public synchronized int read(byte[] output, int offset, int length) throws IOException {
            if (offset < 0 || length < 0 || offset > output.length - length) throw new IndexOutOfBoundsException();
            if (length == 0) return 0;
            if (end) return -1;
            if (handle == 0) throw new IOException("LZMA2 stream closed");
            try {
                int bytes = pump(output, offset, (int)Math.min(Math.min(BUFFER, length), outputRemaining));
                outputRemaining -= bytes;
                if (end && outputRemaining != 0) throw new IOException("Unpacked length differs");
                if (outputRemaining == 0) {
                    if (!end && (pump(single, 0, 1) != 0 || !end)) throw new IOException("Unpacked length exceeds entry");
                    close();
                }
                return bytes;
            } catch (IOException | RuntimeException failure) {
                try {
                    close();
                } catch (IOException closeFailure) {
                    failure.addSuppressed(closeFailure);
                }
                throw failure;
            }
        }

        @Override public synchronized void close() throws IOException {
            if (handle != 0) {
                long address = handle;
                handle = 0;
                release(address);
                SLOT.release();
                packed.close();
            }
        }
    }
}
