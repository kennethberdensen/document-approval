package com.example.docapproval;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** MySQL only: the application's database user cannot rewrite history. */
@EnabledIfEnvironmentVariable(named = "TEST_APP_DB_USER", matches = ".+")
class DatabaseGrantsTest {

    @Test
    void auditTrailAndPrintHistoryAreAppendOnly() throws SQLException {
        try (Connection connection = DriverManager.getConnection(System.getenv("TEST_DB_URL"),
                System.getenv("TEST_APP_DB_USER"), System.getenv("TEST_APP_DB_PASSWORD"));
             Statement statement = connection.createStatement()) {
            statement.executeQuery("SELECT COUNT(*) FROM audit_event").close();
            for (String sql : new String[] {"UPDATE audit_event SET detail = 'x'", "DELETE FROM audit_event",
                    "UPDATE print_job SET copy_no = 1", "DELETE FROM print_job"}) {
                assertThatThrownBy(() -> statement.executeUpdate(sql)).hasMessageContaining("command denied");
            }
        }
    }
}
