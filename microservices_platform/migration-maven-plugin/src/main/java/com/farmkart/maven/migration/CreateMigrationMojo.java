package com.farmkart.maven.migration;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Creates an epoch-versioned Flyway migration file in the correct
 * engine/context directory.
 *
 * <pre>
 *   mvn migration:create -Ddatabase=mysql -Dcontext=farmer
 *     → .../db/migration/mysql/farmer/V1797949200.sql
 *   mvn migration:create -Ddatabase=postgresql -Dcontext=framework -Dname=add_view_flags
 *     → .../db/migration/postgresql/framework/V1797949200__add_view_flags.sql
 * </pre>
 *
 * <p>The version is the current Unix time in seconds (UTC). If a file with
 * that version already exists in the context directory, the version is bumped
 * forward one second at a time until it is free — a version is never reused
 * within a context's migration history. The {@code name} part is optional in
 * both engines, matching the platform's naming convention
 * ({@code V<epoch>[__<name>].sql}).</p>
 *
 * <p>The mojo refuses an engine/context mismatch (e.g. {@code -Ddatabase=postgresql
 * -Dcontext=farmer}): a context's SQL belongs to exactly one engine and must
 * never run against the other.</p>
 */
@Mojo(name = "create", aggregator = true, requiresProject = true)
public class CreateMigrationMojo extends AbstractMojo {

    /** Context name → migration directory relative to the reactor root. */
    private static final Map<String, String> CONTEXT_DIRS = Map.ofEntries(
            Map.entry("core", "db-migration/src/main/resources/db/migration/mysql/farmkart_main/core"),
            Map.entry("farmer", "db-migration/src/main/resources/db/migration/mysql/farmkart_main/farmer"),
            Map.entry("buyer", "db-migration/src/main/resources/db/migration/mysql/farmkart_main/buyer"),
            Map.entry("logistics", "db-migration/src/main/resources/db/migration/mysql/farmkart_main/logistics"),
            Map.entry("warehouse", "db-migration/src/main/resources/db/migration/mysql/farmkart_warehouse/warehouse"),
            Map.entry("market_price",
                    "db-migration/src/main/resources/db/migration/mysql/farmkart_main/market_price"),
            Map.entry("admin", "db-migration/src/main/resources/db/migration/mysql/farmkart_main/admin"),
            Map.entry("product_catalog",
                    "db-migration/src/main/resources/db/migration/mysql/farmkart_main/product_catalog"),
            Map.entry("reporting", "db-migration/src/main/resources/db/migration/mysql/farmkart_main/reporting"),
            Map.entry("ai_advisory",
                    "db-migration/src/main/resources/db/migration/mysql/farmkart_main/ai_advisory"),
            Map.entry("notification",
                    "db-migration/src/main/resources/db/migration/mysql/farmkart_main/notification"),
            Map.entry("agent", "db-migration/src/main/resources/db/migration/mysql/farmkart_agent/agent"),
            Map.entry("framework",
                    "db-migration/src/main/resources/db/migration/postgresql/farmkart_framework/framework"),
            Map.entry("warehouse_app",
                    "db-migration/src/main/resources/db/migration/postgresql/farmkart_warehouse_app/warehouse_app"));

    /** Target engine: {@code mysql} or {@code postgresql}. */
    @Parameter(property = "database", required = true)
    private String database;

    /** Migration context (owns one Flyway history), e.g. {@code farmer}, {@code framework}. */
    @Parameter(property = "context", required = true)
    private String context;

    /** Optional snake_case migration name; omitted → nameless {@code V<epoch>.sql}. */
    @Parameter(property = "name")
    private String name;

    @Parameter(defaultValue = "${session}", readonly = true, required = true)
    private MavenSession session;

    @Override
    public void execute() throws MojoExecutionException {
        String engine = database.toLowerCase(Locale.ROOT);
        if (!engine.equals("mysql") && !engine.equals("postgresql")) {
            throw new MojoExecutionException(
                    "Unknown database '" + database + "'. Use -Ddatabase=mysql or -Ddatabase=postgresql.");
        }
        String relativeDir = CONTEXT_DIRS.get(context);
        if (relativeDir == null) {
            throw new MojoExecutionException("Unknown context '" + context + "'. Known contexts: "
                    + String.join(", ", CONTEXT_DIRS.keySet().stream().sorted().toList()));
        }
        if (!relativeDir.contains("/db/migration/" + engine + "/")) {
            String actualEngine = relativeDir.contains("/db/migration/mysql/") ? "mysql" : "postgresql";
            throw new MojoExecutionException("Context '" + context + "' is a " + actualEngine
                    + " context; its SQL must never run against " + engine + ".");
        }

        Path root = session.getTopLevelProject().getBasedir().toPath();
        Path dir = root.resolve(relativeDir);

        try {
            Files.createDirectories(dir);
            long epoch = nextFreeVersion(dir, Instant.now().getEpochSecond());
            String fileName = (name == null || name.isBlank())
                    ? "V" + epoch + ".sql"
                    : "V" + epoch + "__" + sanitize(name) + ".sql";
            Path file = dir.resolve(fileName);
            Files.writeString(file, header(engine), StandardCharsets.UTF_8);
            getLog().info("Created " + root.relativize(file));
        } catch (IOException ex) {
            throw new MojoExecutionException("Could not create migration in " + dir, ex);
        }
    }

    /** First epoch at or after {@code candidate} that no existing file in the directory uses. */
    private static long nextFreeVersion(Path dir, long candidate) throws IOException {
        while (versionTaken(dir, candidate)) {
            candidate++;
        }
        return candidate;
    }

    private static boolean versionTaken(Path dir, long version) throws IOException {
        String bare = "V" + version + ".sql";
        String named = "V" + version + "__";
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString())
                    .anyMatch(f -> f.equals(bare) || f.startsWith(named));
        } catch (UncheckedIOException ex) {
            throw ex.getCause();
        }
    }

    private static String sanitize(String rawName) {
        return rawName.trim().replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }

    private static String header(String engine) {
        return "-- Flyway migration (" + engine + "). Version = Unix seconds (UTC).\n"
                + "-- Forward-only: never edit an applied migration; use expand-and-contract\n"
                + "-- for breaking changes (docs/database/MIGRATION_GUIDELINES.md).\n\n";
    }
}
