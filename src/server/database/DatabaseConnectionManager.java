package server.database;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Database manager responsible for schema initialization and database setup
 * Separates schema management from connection management
 */
public class DatabaseConnectionManager {
    private static final Logger logger = LogManager.getLogger(DatabaseConnectionManager.class);

    /**
     * Initializes database schema and creates tables if they don't exist
     */
    public static void initializeSchema(Connection connection) throws SQLException {
        logger.info("Initializing database schema...");
        
        try (Statement stmt = connection.createStatement()) {
            // Create users table
            stmt.executeUpdate("""
                CREATE TABLE IF NOT EXISTS users (
                    username VARCHAR(255) PRIMARY KEY,
                    password_hash VARCHAR(64) NOT NULL
                )
            """);

            stmt.executeUpdate("""
                CREATE TABLE IF NOT EXISTS music_bands (
                    id SERIAL PRIMARY KEY,
                    name VARCHAR(255) NOT NULL,
                    coordinates_x DOUBLE PRECISION NOT NULL,
                    coordinates_y INTEGER NOT NULL,
                    creation_date TIMESTAMP NOT NULL,
                    number_of_participants INTEGER NOT NULL CHECK (number_of_participants > 0),
                    establishment_date DATE,
                    genre VARCHAR(50) NOT NULL,
                    label_name VARCHAR(255) NOT NULL,
                    label_bands INTEGER,
                    owner_username VARCHAR(255) NOT NULL,
                    FOREIGN KEY (owner_username) REFERENCES users(username)
                )
            """);

            // Add label_bands column if it doesn't exist (migration for existing databases)
            stmt.executeUpdate("""
                ALTER TABLE music_bands 
                ADD COLUMN IF NOT EXISTS label_bands INTEGER
            """);

            logger.info("Database schema initialized successfully");
        }
    }

    /**
     * Tests database connection validity
     */
    public static boolean testConnection(Connection connection) {
        try {
            return connection != null && !connection.isClosed() && connection.isValid(5);
        } catch (SQLException e) {
            logger.warn("Connection validation failed", e);
            return false;
        }
    }

    /**
     * Creates a new database connection with proper configuration
     */
    public static Connection createConnection(String host, String database, String username, String password) 
            throws SQLException {
        try {
            Class.forName("org.postgresql.Driver");
            String jdbcUrl = "jdbc:postgresql://" + host + ":5432/" + database;
            Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
            connection.setAutoCommit(true);
            logger.info("Database connection created successfully to {}", jdbcUrl);
            return connection;
        } catch (ClassNotFoundException e) {
            throw new SQLException("PostgreSQL driver not found", e);
        }
    }

    /**
     * Safely closes database connection
     */
    public static void closeConnection(Connection connection) {
        if (connection != null) {
            try {
                if (!connection.isClosed()) {
                    connection.close();
                    logger.debug("Database connection closed");
                }
            } catch (SQLException e) {
                logger.error("Error closing database connection", e);
            }
        }
    }
}