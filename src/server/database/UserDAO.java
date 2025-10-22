package server.database;

import common.User;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Data Access Object for User operations in the database
 */
public class UserDAO {
    private static final Logger logger = LogManager.getLogger(UserDAO.class);
    private final Connection connection;

    public UserDAO(Connection connection) {
        this.connection = connection;
    }

    /**
     * Registers a new user in the database
     */
    public boolean registerUser(String username, String passwordHash) {
        String sql = "INSERT INTO users (username, password_hash) VALUES (?, ?)";
        
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, username);
            stmt.setString(2, passwordHash);
            
            int rowsAffected = stmt.executeUpdate();
            if (rowsAffected > 0) {
                logger.info("User '{}' registered successfully", username);
                return true;
            }
        } catch (SQLException e) {
            if (e.getSQLState().equals("23505")) { // Unique constraint violation
                logger.warn("User '{}' already exists", username);
            } else {
                logger.error("Error registering user '{}'", username, e);
            }
        }
        return false;
    }

    /**
     * Validates user credentials
     */
    public boolean validateUser(String username, String passwordHash) {
        String sql = "SELECT username FROM users WHERE username = ? AND password_hash = ?";
        
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, username);
            stmt.setString(2, passwordHash);
            
            try (ResultSet rs = stmt.executeQuery()) {
                boolean isValid = rs.next();
                if (isValid) {
                    logger.info("User '{}' authenticated successfully", username);
                } else {
                    logger.warn("Authentication failed for user '{}'", username);
                }
                return isValid;
            }
        } catch (SQLException e) {
            logger.error("Error validating user '{}'", username, e);
        }
        return false;
    }

    /**
     * Checks if a user exists in the database
     */
    public boolean userExists(String username) {
        String sql = "SELECT username FROM users WHERE username = ?";
        
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, username);
            
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            logger.error("Error checking if user '{}' exists", username, e);
        }
        return false;
    }

    /**
     * Gets user by username
     */
    public User getUser(String username) {
        String sql = "SELECT username, password_hash FROM users WHERE username = ?";
        
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, username);
            
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return new User(rs.getString("username"), rs.getString("password_hash"));
                }
            }
        } catch (SQLException e) {
            logger.error("Error getting user '{}'", username, e);
        }
        return null;
    }
}