package server.auth;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import server.database.UserDAO;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Service for user authentication and password hashing
 */
public class AuthenticationService {
    private static final Logger logger = LogManager.getLogger(AuthenticationService.class);
    private final UserDAO userDAO;

    public AuthenticationService(UserDAO userDAO) {
        this.userDAO = userDAO;
    }

    /**
     * Registers a new user with hashed password
     */
    public boolean registerUser(String username, String password) {
        if (username == null || username.trim().isEmpty()) {
            logger.warn("Registration failed: username is null or empty");
            return false;
        }
        
        if (password == null || password.trim().isEmpty()) {
            logger.warn("Registration failed: password is null or empty");
            return false;
        }
        
        String normalizedUsername = username.trim();

        try {
            if (userDAO.userExists(normalizedUsername)) {
                logger.warn("Registration failed: user '{}' already exists", normalizedUsername);
                return false;
            }
        } catch (Exception e) {
            logger.error("Registration failed: error checking user existence for '{}'", normalizedUsername, e);
            return false;
        }

        String passwordHash = hashPassword(password);
        if (passwordHash == null) {
            logger.error("Registration failed: could not hash password for user '{}'", normalizedUsername);
            return false;
        }

        try {
            boolean result = userDAO.registerUser(normalizedUsername, passwordHash);
            if (result) {
                logger.info("User '{}' registered successfully", normalizedUsername);
            } else {
                logger.warn("Registration failed for user '{}' - DAO returned false", normalizedUsername);
            }
            return result;
        } catch (Exception e) {
            logger.error("Registration failed for user '{}' due to database error", normalizedUsername, e);
            return false;
        }
    }

    /**
     * Authenticates a user with provided credentials
     */
    public boolean authenticateUser(String username, String password) {
        if (username == null || password == null) {
            logger.warn("Authentication failed: username or password is null");
            return false;
        }
        
        String normalizedUsername = username.trim();
        if (normalizedUsername.isEmpty()) {
            logger.warn("Authentication failed: username is empty after trimming");
            return false;
        }

        String passwordHash = hashPassword(password);
        if (passwordHash == null) {
            logger.error("Authentication failed: could not hash password for user '{}'", normalizedUsername);
            return false;
        }

        try {
            boolean result = userDAO.validateUser(normalizedUsername, passwordHash);
            if (!result) {
                logger.info("Authentication failed for user '{}' - invalid credentials", normalizedUsername);
            }
            return result;
        } catch (Exception e) {
            logger.error("Authentication failed for user '{}' due to database error", normalizedUsername, e);
            return false;
        }
    }

    /**
     * Hashes a password using SHA-256
     */
    public String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            logger.error("SHA-256 algorithm not available", e);
            return null;
        }
    }

    /**
     * Checks if a user exists with proper error handling
     */
    public boolean userExists(String username) {
        if (username == null || username.trim().isEmpty()) {
            logger.warn("userExists check failed: username is null or empty");
            return false;
        }
        
        try {
            return userDAO.userExists(username.trim());
        } catch (Exception e) {
            logger.error("Error checking if user '{}' exists", username, e);
            return false;
        }
    }
}