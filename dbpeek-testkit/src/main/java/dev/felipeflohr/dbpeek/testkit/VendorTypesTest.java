package dev.felipeflohr.dbpeek.testkit;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class VendorTypesTest extends DatabaseScenarioTest {

    protected abstract List<TypeCase> typeCases();

    @TestFactory
    Stream<DynamicTest> valuesComeBackAsTheDocumentedJavaTypes() {
        return typeCases().stream().map(typeCase -> DynamicTest.dynamicTest(typeCase.description(), () -> {
            Object value = firstValue(typeCase.sql());

            assertThat(value).isInstanceOf(typeCase.expected().getClass()).isEqualTo(typeCase.expected());
        }));
    }
}
