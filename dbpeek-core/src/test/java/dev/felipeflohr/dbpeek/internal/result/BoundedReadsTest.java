package dev.felipeflohr.dbpeek.internal.result;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BoundedReadsTest {

    private static final int CHUNK_SIZE = 8_192;

    @Test
    void readsCharactersUpToTheLength() throws SQLException {
        assertThat(BoundedReads.characters(new StringReader("abcdef"), 4)).isEqualTo("abcd");
    }

    @Test
    void readsShortCharacterStreamsWhole() throws SQLException {
        assertThat(BoundedReads.characters(new StringReader("ab"), 4)).isEqualTo("ab");
    }

    @Test
    void readsCharactersAcrossManyChunks() throws SQLException {
        String text = "x".repeat(CHUNK_SIZE * 3);

        assertThat(BoundedReads.characters(new OneCharacterAtATime(text), CHUNK_SIZE * 2 + 1)).hasSize(CHUNK_SIZE * 2 + 1);
    }

    @Test
    void nullCharacterStreamIsNull() throws SQLException {
        assertThat(BoundedReads.characters(null, 4)).isNull();
    }

    @Test
    void characterReadFailureBecomesSqlException() {
        Reader broken = new Reader() {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                throw new IOException("network gone");
            }

            @Override
            public void close() {
            }
        };

        assertThatThrownBy(() -> BoundedReads.characters(broken, 4))
                .isInstanceOf(SQLException.class)
                .hasRootCauseMessage("network gone");
    }

    @Test
    void closesTheCharacterStream() throws SQLException {
        ClosingReader reader = new ClosingReader("abcdef");

        BoundedReads.characters(reader, 2);

        assertThat(reader.closed).isTrue();
    }

    @Test
    void readsBytesUpToTheLength() throws SQLException {
        assertThat(BoundedReads.bytes(new ByteArrayInputStream(new byte[]{1, 2, 3, 4}), 3)).isEqualTo(new byte[]{1, 2, 3});
    }

    @Test
    void nullBinaryStreamIsNull() throws SQLException {
        assertThat(BoundedReads.bytes(null, 4)).isNull();
    }

    @Test
    void binaryReadFailureBecomesSqlException() {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("network gone");
            }
        };

        assertThatThrownBy(() -> BoundedReads.bytes(broken, 4))
                .isInstanceOf(SQLException.class)
                .hasRootCauseMessage("network gone");
    }

    private static final class OneCharacterAtATime extends StringReader {

        private OneCharacterAtATime(String text) {
            super(text);
        }

        @Override
        public int read(char[] buffer, int offset, int length) throws IOException {
            return super.read(buffer, offset, Math.min(length, 1));
        }
    }

    private static final class ClosingReader extends StringReader {

        private boolean closed;

        private ClosingReader(String text) {
            super(text);
        }

        @Override
        public void close() {
            closed = true;
            super.close();
        }
    }
}
