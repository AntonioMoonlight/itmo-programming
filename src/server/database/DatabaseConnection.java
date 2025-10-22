package server.database;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Manages database connection for PostgreSQL
 */
public class DatabaseConnection {
    private static final Logger logger = LogManager.getLogger(DatabaseConnection.class);
    
    private final String dbUrl;
    private final String username;
    private final String password;
    private Connection connection;

    public DatabaseConnection(String username, String password) {
        this(username, password, "localhost", "postgres");
    }

    public DatabaseConnection(String username, String password, String host, String database) {
        this.username = username;
        this.password = password;
        this.dbUrl = "jdbc:postgresql://" + host + ":5432/" + database;
    }

    /**
     * Establishes connection to the database and initializes schema
     */
    public void connect() throws SQLException {
        connection = DatabaseConnectionManager.createConnection(
            extractHost(dbUrl), extractDatabase(dbUrl), username, password);
        logger.info("Connected to PostgreSQL database successfully at {}", dbUrl);
        
        // Initialize database schema
        DatabaseConnectionManager.initializeSchema(connection);
    }
    
    /**
     * Extracts host from JDBC URL
     */
    private String extractHost(String jdbcUrl) {
        // Extract host from jdbc:postgresql://host:port/database
        String[] parts = jdbcUrl.split("//")[1].split(":");
        return parts[0];
    }
    
    /**
     * Extracts database name from JDBC URL
     */
    private String extractDatabase(String jdbcUrl) {
        // Extract database from jdbc:postgresql://host:port/database
        return jdbcUrl.substring(jdbcUrl.lastIndexOf("/") + 1);
    }

    /**
     * Returns the database connection
     */
    public Connection getConnection() {
        return connection;
    }

    /**
     * Closes the database connection
     */
    public void close() {
        DatabaseConnectionManager.closeConnection(connection);
        connection = null;
    }

    /**
     * Checks if connection is valid
     */
    public boolean isConnected() {
        return DatabaseConnectionManager.testConnection(connection);
    }
}