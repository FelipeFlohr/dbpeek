package dev.felipeflohr.dbpeek.oracle;

import dev.felipeflohr.dbpeek.api.Dialect;
import dev.felipeflohr.dbpeek.testkit.DatabaseFixture;
import dev.felipeflohr.dbpeek.testkit.DialectContractTest;

import java.util.List;

abstract class OracleDialectContractTest extends DialectContractTest {

    protected abstract OracleServer server();

    @Override
    protected Dialect dialect() {
        return OracleDialect.INSTANCE;
    }

    @Override
    protected DatabaseFixture fixture() {
        return server().fixture();
    }

    @Override
    protected List<String> vendorWriteAttempts() {
        return List.of(
                "SELECT " + OracleFixture.SEQUENCE + ".NEXTVAL FROM dual",
                "SELECT * FROM dbpeek_people FOR UPDATE NOWAIT",
                "CALL dbms_output.enable()"
        );
    }

    @Override
    protected List<String> forbiddenFunctionCalls() {
        return List.of(
                "SELECT utl_http.request('http://x') FROM dual",
                "SELECT \"UTL_HTTP\".\"REQUEST\"('http://x') FROM dual",
                "SELECT sys.dbms_lock.request(1) FROM dual",
                "SELECT dbms_xmlgen.getxml('delete from dbpeek_people') FROM dual",
                "SELECT httpuritype('http://x').getclob() FROM dual"
        );
    }

    @Override
    protected List<String> stateProbes() {
        return List.of("SELECT last_number FROM user_sequences WHERE sequence_name = '"
                + OracleFixture.SEQUENCE.toUpperCase() + "'");
    }
}
