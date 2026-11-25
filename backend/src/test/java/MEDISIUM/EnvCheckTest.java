package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class EnvCheckTest {

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Value("${MEDISIUM_TEST_DB_URL}")
    private String requiredTestUrl;

    @Test
    void integrationTestsUseTheDedicatedDatabase() {
        assertEquals(requiredTestUrl, datasourceUrl,
                "The test datasource must be the explicitly configured isolated target");
        assertTrue(datasourceUrl.matches("jdbc:postgresql://127\\.0\\.0\\.1:(?!5432/)[0-9]+/medisium_test"),
                "Integration tests must target the isolated local medisium_test database, never the demo database");
    }
}
