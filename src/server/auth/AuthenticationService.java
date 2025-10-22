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
            logger.warn("Registration failed: username is empty");
            return false;
        }
        
        if (password == null || password.trim().isEmpty()) {
            logger.warn("Registration failed: password is empty");
            return false;
        }

        if (userDAO.userExists(username)) {
            logger.warn("Registration failed: user '{}' already exists", username);
            return false;
        }

        String passwordHash = hashPassword(password);
        if (passwordHash == null) {
            logger.error("Registration failed: could not hash password for user '{}'", username);
            return false;
        }

        return userDAO.registerUser(username, passwordHash);
    }

    /**
     * Authenticates a user with provided credentials
     */
    public boolean authenticateUser(String username, String password) {
        if (username == null || password == null) {
            logger.warn("Authentication failed: username or password is null");
            return false;
        }

        String passwordHash = hashPassword(password);
        if (passwordHash == null) {
            logger.error("Authentication failed: could not hash password for user '{}'", username);
            return false;
        }

        return userDAO.validateUser(username, passwordHash);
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
     * Checks if a user exists
     */
    public boolean userExists(String username) {
        return userDAO.userExists(username);
    }
}