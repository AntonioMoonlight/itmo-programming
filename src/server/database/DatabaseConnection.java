package server.database;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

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
     * Establishes connection to the database
     */
    public void connect() throws SQLException {
        try {
            Class.forName("org.postgresql.Driver");
            connection = DriverManager.getConnection(dbUrl, username, password);
            logger.info("Connected to PostgreSQL database successfully at {}", dbUrl);
            initializeTables();
        } catch (ClassNotFoundException e) {
            throw new SQLException("PostgreSQL driver not found", e);
        }
    }

    /**
     * Creates necessary tables if they don't exist
     */
    private void initializeTables() throws SQLException {
        try (Statement stmt = connection.createStatement()) {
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
                    coordinates_x INTEGER NOT NULL,
                    coordinates_y DOUBLE PRECISION NOT NULL,
                    creation_date TIMESTAMP NOT NULL,
                    number_of_participants INTEGER NOT NULL CHECK (number_of_participants > 0),
                    establishment_date DATE,
                    genre VARCHAR(50) NOT NULL,
                    label_name VARCHAR(255) NOT NULL,
                    owner_username VARCHAR(255) NOT NULL,
                    FOREIGN KEY (owner_username) REFERENCES users(username)
                )
            """);

            logger.info("Database tables initialized successfully");
        }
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
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                logger.info("Database connection closed");
            }
        } catch (SQLException e) {
            logger.error("Error closing database connection", e);
        }
    }

    /**
     * Checks if connection is valid
     */
    public boolean isConnected() {
        try {
            return connection != null && !connection.isClosed() && connection.isValid(5);
        } catch (SQLException e) {
            return false;
        }
    }
}