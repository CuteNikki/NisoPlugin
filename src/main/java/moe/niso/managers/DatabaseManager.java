package moe.niso.managers;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import moe.niso.NisoPlugin;
import org.bukkit.Bukkit;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public class DatabaseManager {
    /** How long to wait for the database at start before giving up. */
    private static final long WAIT_MS = 120_000;
    /** How long each try may take, and the pause between tries. */
    private static final long RETRY_MS = 3_000;

    private final NisoPlugin plugin = NisoPlugin.getInstance();
    private HikariDataSource dataSource;

    /**
     * Returns the HikariDataSource object.
     */
    public HikariDataSource getDataSource() {
        return dataSource;
    }

    /**
     * Sets up the connection pool to the PostgreSQL database.
     */
    public void setupDatabase() {
        try {
            // Load database settings from config.yml
            final String host = plugin.getConfig().getString("database.host");
            final String database = plugin.getConfig().getString("database.database");
            final String username = plugin.getConfig().getString("database.username");
            final String password = plugin.getConfig().getString("database.password");
            final int port = plugin.getConfig().getInt("database.port", 5432);
            final int poolSize = plugin.getConfig().getInt("database.pool-size", 3);
            final int minimumIdle = plugin.getConfig().getInt("database.minimum-idle", 1);

            HikariConfig config = new HikariConfig();
            config.setJdbcUrl("jdbc:postgresql://" + host + ":" + port + "/" + database);
            config.setUsername(username);
            config.setPassword(password);
            config.setMaximumPoolSize(poolSize);
            // The database server is shared, so connections that aren't needed are closed after a minute
            config.setMinimumIdle(Math.min(minimumIdle, poolSize));
            config.setIdleTimeout(60_000);
            config.setPoolName("NisoPlugin");
            // Shows up in pg_stat_activity, so the server can tell these connections apart
            config.addDataSourceProperty("ApplicationName", "NisoPlugin");

            // Don't fail while making the pool when the database isn't up yet: waitForDatabase() waits for it
            config.setInitializationFailTimeout(-1);
            config.setConnectionTimeout(RETRY_MS);

            // Initialize the connection pool
            dataSource = new HikariDataSource(config);

            if (waitForDatabase()) {
                plugin.getLogger().info(plugin.logPrefixDatabase + "PostgreSQL pool initialized successfully!");
            } else {
                plugin.getLogger().severe(plugin.logPrefixDatabase + "Disabling plugin...");
                Bukkit.getPluginManager().disablePlugin(plugin);
            }
        } catch (Exception e) {
            plugin.getLogger().severe(plugin.logPrefixDatabase + "Error initializing PostgreSQL pool: " + e.getMessage());
            plugin.getLogger().severe(plugin.logPrefixDatabase + "Disabling plugin...");
            Bukkit.getPluginManager().disablePlugin(plugin);
        }
    }

    /**
     * Gets a connection, trying again until WAIT_MS has passed. When the server and the database start together (after
     * a power cut, say), the database can still be starting when the plugin is enabled; giving up at once would leave
     * the plugin disabled until the next restart.
     *
     * @return whether the database answered in time
     */
    private boolean waitForDatabase() {
        final long deadline = System.currentTimeMillis() + WAIT_MS;
        while (true) {
            try (Connection ignored = dataSource.getConnection()) {
                return true;
            } catch (SQLException e) {
                if (System.currentTimeMillis() >= deadline) {
                    plugin.getLogger().severe(plugin.logPrefixDatabase + "Error establishing connection to PostgreSQL: " + e.getMessage());
                    return false;
                }
                plugin.getLogger().warning(plugin.logPrefixDatabase + "PostgreSQL isn't ready yet (" + e.getMessage() + "), trying again...");
            }
            try {
                Thread.sleep(RETRY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    /**
     * Closes the connection pool to the PostgreSQL database.
     */
    public void closeDatabase() {
        if (dataSource != null && !dataSource.isClosed()) {
            try {
                dataSource.close();
                plugin.getLogger().info(plugin.logPrefixDatabase + "PostgreSQL pool closed.");
            } catch (Exception e) {
                plugin.getLogger().warning(plugin.logPrefixDatabase + "Error closing PostgreSQL pool: " + e.getMessage());
            }
        }
    }

    /**
     * Creates the homes table in the database.
     */
    public void createHomesTable() {
        try (Connection connection = dataSource.getConnection()) {
            // Create the homes table if it doesn't exist
            final String homesTableSQL = "CREATE TABLE IF NOT EXISTS homes (" + "creator_uuid UUID NOT NULL, " + "home_name VARCHAR(255) NOT NULL, " + "world VARCHAR(255) NOT NULL, " + "x DOUBLE PRECISION NOT NULL, " + "y DOUBLE PRECISION NOT NULL, " + "z DOUBLE PRECISION NOT NULL, " + "pitch FLOAT NOT NULL, " + "yaw FLOAT NOT NULL, " + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " + "PRIMARY KEY (creator_uuid, home_name)" + ");";
            try (PreparedStatement ps = connection.prepareStatement(homesTableSQL)) {
                ps.executeUpdate();
                plugin.getLogger().info(plugin.logPrefixDatabase + "Homes table created (if it didn't exist).");
            }
        } catch (SQLException e) {
            plugin.getLogger().warning(plugin.logPrefixDatabase + "Error creating Homes table: " + e.getMessage());
        }
    }

    /**
     * Creates the warps table in the database.
     */
    public void createWarpsTable() {
        try (Connection connection = dataSource.getConnection()) {
            // Create the warps table if it doesn't exist
            final String warpsTableSQL = "CREATE TABLE IF NOT EXISTS warps (" + "warp_name VARCHAR(255) NOT NULL, " + "creator_uuid UUID NOT NULL, " + "world VARCHAR(255) NOT NULL, " + "x DOUBLE PRECISION NOT NULL, " + "y DOUBLE PRECISION NOT NULL, " + "z DOUBLE PRECISION NOT NULL, " + "pitch FLOAT NOT NULL, " + "yaw FLOAT NOT NULL, " + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " + "PRIMARY KEY (warp_name)" + ");";
            try (PreparedStatement ps = connection.prepareStatement(warpsTableSQL)) {
                ps.executeUpdate();
                plugin.getLogger().info(plugin.logPrefixDatabase + "Warps table created (if it didn't exist).");
            }
        } catch (SQLException e) {
            plugin.getLogger().warning(plugin.logPrefixDatabase + "Error creating Warps table: " + e.getMessage());
        }
    }

    /**
     * Creates the table of vanished players in the database.
     */
    public void createVanishedPlayersTable() {
        try (Connection connection = dataSource.getConnection()) {
            // Create the vanished players table if it doesn't exist
            final String vanishedPlayersTableSQL = "CREATE TABLE IF NOT EXISTS vanished_players (" + "player_uuid UUID NOT NULL, " + "vanished_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " + "PRIMARY KEY (player_uuid)" + ");";
            try (PreparedStatement ps = connection.prepareStatement(vanishedPlayersTableSQL)) {
                ps.executeUpdate();
                plugin.getLogger().info(plugin.logPrefixDatabase + "Vanished players table created (if it didn't exist).");
            }
        } catch (SQLException e) {
            plugin.getLogger().warning(plugin.logPrefixDatabase + "Error creating Vanished players table: " + e.getMessage());
        }
    }
}
