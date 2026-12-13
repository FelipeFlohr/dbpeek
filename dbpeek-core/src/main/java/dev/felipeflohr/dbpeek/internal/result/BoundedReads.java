package dev.felipeflohr.dbpeek.internal.result;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.SQLException;
import java.sql.SQLXML;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BoundedReads {

    private static final int CHUNK_SIZE = 8_192;

    static @Nullable String characters(@Nullable Reader reader, int length) throws SQLException {
        if (reader == null) {
            return null;
        }
        try (reader) {
            return readCharacters(reader, length);
        } catch (IOException e) {
            throw new SQLException("could not read character value", e);
        }
    }

    static byte @Nullable [] bytes(@Nullable InputStream stream, int length) throws SQLException {
        if (stream == null) {
            return null;
        }
        try (stream) {
            return stream.readNBytes(length);
        } catch (IOException e) {
            throw new SQLException("could not read binary value", e);
        }
    }

    static String clob(Clob clob, int length) throws SQLException {
        try (Release ignored = clob::free) {
            return clob.getSubString(1, boundedLength(clob.length(), length));
        }
    }

    static byte[] blob(Blob blob, int length) throws SQLException {
        try (Release ignored = blob::free) {
            return blob.getBytes(1, boundedLength(blob.length(), length));
        }
    }

    static @Nullable String xml(SQLXML xml, int length) throws SQLException {
        try (Release ignored = xml::free) {
            return characters(xml.getCharacterStream(), length);
        }
    }

    private static String readCharacters(Reader reader, int length) throws IOException {
        StringBuilder text = new StringBuilder(Math.min(length, CHUNK_SIZE));
        char[] chunk = new char[Math.min(length, CHUNK_SIZE)];
        while (text.length() < length) {
            int read = reader.read(chunk, 0, Math.min(chunk.length, length - text.length()));
            if (read == -1) {
                break;
            }
            text.append(chunk, 0, read);
        }
        return text.toString();
    }

    private static int boundedLength(long available, int length) {
        return (int) Math.min(available, length);
    }

    @FunctionalInterface
    private interface Release extends AutoCloseable {

        @Override
        void close() throws SQLException;
    }
}
