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
 *   mvn migration:create -Ddatabase=mysql -Dcontext=main
 *     → db-migration/.../db/migration/mysql/V1797949200.sql
 *   mvn migration:create -Ddatabase=postgresql -Dcontext=business -Dname=add_view_flags
 *     → db-migration/.../db/migration/postgresql/V1797949200__add_view_flags.sql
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

    /** A context's engine and its migration directory relative to the reactor root. */
    private record ContextDir(String engine, String dir) { }

    /** Context name → engine + migration directory. */
    private static final Map<String, ContextDir> CONTEXT_DIRS = Map.ofEntries(
            // MySQL keeps configuration, application and login data (flat central folder).
            Map.entry("main", new ContextDir("mysql", "db-migration/src/main/resources/db/migration/mysql")),
            Map.entry("core", new ContextDir("mysql", "db-migration/src/main/resources/db/migration/mysql")),
            Map.entry("admin", new ContextDir("mysql", "db-migration/src/main/resources/db/migration/mysql")),
            // Business read/write data lives in the shared Postgres database (farmkart_app);
            // the old domain context names are aliases for the same flat folder.
            Map.entry("business", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("farmer", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("buyer", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("logistics", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("warehouse", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("market_price", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("product_catalog", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("reporting", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            Map.entry("ai_advisory", new ContextDir("postgresql", "db-migration/src/main/resources/db/migration/postgresql")),
            // Services with their own keyspace keep migrations in their own module.
            Map.entry("notification", new ContextDir("mysql", "notification/src/main/resources/db/migration/mysql")),
            Map.entry("agent", new ContextDir("mysql", "agent/src/main/resources/db/migration/mysql")),
            Map.entry("framework", new ContextDir("postgresql", "framework/src/main/resources/db/migration/farmkart_framework")),
            Map.entry("warehouse_app", new ContextDir("postgresql", "warehouse/src/main/resources/db/migration/farmkart_warehouse_app")));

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
        ContextDir contextDir = CONTEXT_DIRS.get(context);
        if (contextDir == null) {
            throw new MojoExecutionException("Unknown context '" + context + "'. Known contexts: "
                    + String.join(", ", CONTEXT_DIRS.keySet().stream().sorted().toList()));
        }
        if (!contextDir.engine().equals(engine)) {
            throw new MojoExecutionException("Context '" + context + "' is a " + contextDir.engine()
                    + " context; its SQL must never run against " + engine + ".");
        }
        String relativeDir = contextDir.dir();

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
