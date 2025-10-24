package client;

import client.network.Client;
import common.Request;
import common.Response;

import java.io.IOException;
import java.util.Optional;

/**
 * Manages user authentication for the client application
 * Handles login, registration, and authentication state
 */
public class AuthenticationManager {
    private final Client networkClient;
    private final ConsoleView consoleView;
    
    private String currentUsername = null;
    private String currentPassword = null;
    private boolean isAuthenticated = false;

    public AuthenticationManager(Client networkClient, ConsoleView consoleView) {
        this.networkClient = networkClient;
        this.consoleView = consoleView;
    }

    /**
     * Start authentication process - prompts user for login/register commands
     * @return true if authentication successful, false if user wants to exit
     */
    public boolean authenticate() {
        consoleView.println("\n=== Authentication Required ===");
        consoleView.println("Please login or register to continue.");
        consoleView.println("Commands: login <username> <password> | register <username> <password>");
        
        while (!isAuthenticated) {
            consoleView.print("\nAuth> ");
            
            Optional<String> input = StdInSource.INSTANCE.nextLine();
            if (input.isEmpty()) continue;
            
            String commandLine = input.get().trim();
            if (commandLine.isEmpty()) continue;
            
            ParsedAuthCommand parsed = parseAuthCommand(commandLine);
            String commandName = parsed.name();
            String[] args = parsed.args();
            
            if ("login".equals(commandName)) {
                if (args.length != 2) {
                    consoleView.println("Usage: login <username> <password>");
                    continue;
                }
                if (performAuthentication("login", args[0], args[1])) {
                    return true;
                }
            } else if ("register".equals(commandName)) {
                if (args.length != 2) {
                    consoleView.println("Usage: register <username> <password>");
                    continue;
                }
                if (performAuthentication("register", args[0], args[1])) {
                    return true;
                }
            } else if ("exit".equals(commandName) || "quit".equals(commandName)) {
                return false;
            } else {
                consoleView.println("Only 'login' and 'register' commands are available during authentication.");
                consoleView.println("Commands: login <username> <password> | register <username> <password>");
            }
        }
        return isAuthenticated;
    }

    /**
     * Logout current user and return to authentication state
     */
    public void logout() {
        currentUsername = null;
        currentPassword = null;
        isAuthenticated = false;
        consoleView.println("Logged out successfully. Use login or register commands to authenticate again.");
    }

    /**
     * Check if a command is an authentication command (login/register)
     */
    public boolean isAuthCommand(String command) {
        return "login".equals(command) || "register".equals(command);
    }

    /**
     * Perform authentication with server
     */
    private boolean performAuthentication(String action, String username, String password) {
        try {
            String[] args = {username, password};
            Request request = new Request(action, args, username, password);
            Response response = networkClient.sendRequestWithRetry(request, 3, 1000);
            
            if (response.isSuccess()) {
                currentUsername = username;
                currentPassword = password;
                isAuthenticated = true;
                
                if ("register".equals(action)) {
                    consoleView.println("Registration successful! User '" + username + "' created and authenticated.");
                } else {
                    consoleView.println("Login successful! Welcome back, " + username + ".");
                }
                
                return true;
            } else {
                if ("login".equals(action)) {
                    consoleView.println("Login failed: " + response.getMessage());
                    consoleView.println("Please check your username and password, or register a new account.");
                } else {
                    consoleView.println("Registration failed: " + response.getMessage());
                }
                return false;
            }
            
        } catch (IOException e) {
            consoleView.println("Network error during authentication: " + e.getMessage());
            return false;
        }
    }

    /**
     * Parse authentication command input
     */
    private ParsedAuthCommand parseAuthCommand(String line) {
        if (line == null || line.trim().isEmpty()) {
            return new ParsedAuthCommand("", new String[0]);
        }
        
        String[] parts = line.trim().split("\\s+");
        String commandName = parts[0].toLowerCase();
        String[] args = new String[parts.length - 1];
        System.arraycopy(parts, 1, args, 0, args.length);
        
        return new ParsedAuthCommand(commandName, args);
    }

    /**
     * Get current username (null if not authenticated)
     */
    public String getCurrentUsername() {
        return currentUsername;
    }

    /**
     * Get current password (null if not authenticated)
     */
    public String getCurrentPassword() {
        return currentPassword;
    }

    /**
     * Check if user is currently authenticated
     */
    public boolean isAuthenticated() {
        return isAuthenticated;
    }

    /**
     * Record for parsed authentication commands
     */
    private record ParsedAuthCommand(String name, String[] args) {}
}