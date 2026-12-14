package example.hello.draft;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public final class DraftOrderTestData {

    private static final String SCRIPT = "/db/testdata/draft_order.sql";

    private DraftOrderTestData() {
    }

    public static void load(DataSource dataSource) throws IOException, SQLException {
        String script;
        try (InputStream in = DraftOrderTestData.class.getResourceAsStream(SCRIPT)) {
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            for (String sql : script.split(";\\s*\\R")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
    }
}
