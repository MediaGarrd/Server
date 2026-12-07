package wellatleastitried.mediagarrdServer.utilities.database;

import java.util.ArrayList;
import java.util.List;

public class DatabaseQueries {

    public static final String CREATE_TABLES = """
    CREATE TABLE IF NOT EXISTS backups (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        archive_id TEXT NOT NULL UNIQUE,
        start_time DATETIME NOT NULL,
        end_time DATETIME,
        status TEXT NOT NULL CHECK (status IN ('completed', 'failed', 'partial')),
        checksum TEXT,
        file_path TEXT,
        file_size INTEGER NOT NULL,
        file_created_time DATETIME,
        error_message TEXT
    );

    CREATE TABLE IF NOT EXISTS backup_services (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        backup_id INTEGER NOT NULL,
        service_name TEXT NOT NULL,
        status TEXT NOT NULL CHECK (status IN ('completed', 'failed', 'partial')),
        start_time DATETIME,
        end_time DATETIME,
        error_message TEXT,
        FOREIGN KEY (backup_id) REFERENCES backups(id) ON DELETE CASCADE,
        UNIQUE (backup_id, service_name)
    );

    CREATE TABLE IF NOT EXISTS services (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL UNIQUE COLLATE NOCASE,
        paths TEXT NOT NULL,
        excludes TEXT NOT NULL DEFAULT '[]'
    );

    CREATE TABLE IF NOT EXISTS settings (
        key TEXT PRIMARY KEY,
        value TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS paired_clients (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL,
        token_hash TEXT NOT NULL UNIQUE,
        created_at TEXT NOT NULL,
        last_used_at TEXT
    );

    CREATE INDEX IF NOT EXISTS idx_backups_start_time ON backups(start_time);
    CREATE INDEX IF NOT EXISTS idx_backup_services_service_name ON backup_services(service_name);
    """;

    public static final String ADD_BACKUP_RECORD = """
    INSERT INTO backups (
        archive_id,
        start_time,
        end_time,
        status,
        checksum,
        file_path,
        file_size,
        file_created_time,
        error_message
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);
    """;

    public static final String ADD_BACKUP_SERVICE_RECORD = """
    INSERT INTO backup_services (
        backup_id,
        service_name,
        status,
        start_time,
        end_time,
        error_message
    ) VALUES (?, ?, ?, ?, ?, ?);
    """;

    public static final String FETCH_LATEST_RECORD = """
    SELECT id, archive_id, start_time, end_time, status, file_path, error_message FROM backups
    ORDER BY start_time DESC
    LIMIT 1;
    """;

    public static final String FETCH_LAST_SUCCESSFUL_START = """
    SELECT start_time FROM backups
    WHERE status IN ('completed', 'partial')
    ORDER BY start_time DESC
    LIMIT 1;
    """;

    public static final String FETCH_RECORD_BY_ID = """
    SELECT id, archive_id, start_time, end_time, status, file_path, error_message FROM backups
    WHERE archive_id = ?;
    """;

    public static final String FETCH_SERVICES_FROM_RECORD = """
    SELECT service_name, status, start_time, end_time, error_message FROM backup_services
    WHERE backup_id = ?;
    """;

    public static final String DELETE_BACKUP_RECORD_BY_ID = """
    DELETE FROM backups
    WHERE archive_id = ?;
    """;

    public static final String FETCH_ALL_SERVICES = """
    SELECT name, paths, excludes FROM services
    ORDER BY name COLLATE NOCASE;
    """;

    public static final String FETCH_SERVICE_BY_NAME = """
    SELECT name, paths, excludes FROM services
    WHERE name = ?;
    """;

    public static final String ADD_SERVICE = """
    INSERT INTO services (name, paths, excludes) VALUES (?, ?, ?);
    """;

    public static final String UPDATE_SERVICE = """
    UPDATE services SET name = ?, paths = ?, excludes = ?
    WHERE name = ?;
    """;

    public static final String DELETE_SERVICE = """
    DELETE FROM services
    WHERE name = ?;
    """;

    public static final String FETCH_SETTING = """
    SELECT value FROM settings
    WHERE key = ?;
    """;

    public static final String UPSERT_SETTING = """
    INSERT INTO settings (key, value) VALUES (?, ?)
    ON CONFLICT(key) DO UPDATE SET value = excluded.value;
    """;

    public static final String ADD_PAIRED_CLIENT = """
    INSERT INTO paired_clients (id, name, token_hash, created_at) VALUES (?, ?, ?, ?);
    """;

    public static final String FETCH_PAIRED_CLIENTS = """
    SELECT id, name, created_at, last_used_at FROM paired_clients
    ORDER BY created_at, id;
    """;

    public static final String FETCH_PAIRED_CLIENT_BY_HASH = """
    SELECT id, name, created_at, last_used_at FROM paired_clients
    WHERE token_hash = ?;
    """;

    public static final String DELETE_PAIRED_CLIENT = """
    DELETE FROM paired_clients
    WHERE id = ?;
    """;

    public static final String TOUCH_PAIRED_CLIENT = """
    UPDATE paired_clients SET last_used_at = ?
    WHERE id = ?;
    """;

    public static final String COUNT_PAIRED_CLIENTS = """
    SELECT COUNT(*) FROM paired_clients;
    """;

    public record Migration(int version, String sql, String appliedCheck) {

        public Migration(int version, String sql) {
            this(version, sql, null);
        }
    }

    public static final List<Migration> MIGRATIONS;
    static {
        MIGRATIONS = new ArrayList<Migration>();
        // Migration versions will start at 2, as the initial tables will be schema v1
        MIGRATIONS.add(new Migration(2, "DELETE FROM backup_services WHERE backup_id NOT IN (SELECT id FROM backups)"));
        MIGRATIONS.add(new Migration(3,
            "ALTER TABLE services ADD COLUMN excludes TEXT NOT NULL DEFAULT '[]'",
            "SELECT 1 FROM pragma_table_info('services') WHERE name = 'excludes'"));
    }
}
