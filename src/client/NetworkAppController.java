package client;

import client.network.Client;
import common.Request;
import common.Response;
import common.MusicBand;

import java.io.IOException;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Network-enabled application controller that communicates with remote server
 */
public class NetworkAppController {
    private final ElementBuilder elementBuilder;
    private final ConsoleView consoleView;
    private final Client networkClient;
    private final Set<String> activeScripts = new HashSet<>();
    private boolean isRunning = true;
    
    // Authentication state
    private String currentUsername = null;
    private String currentPassword = null;
    private boolean isAuthenticated = false;
    
    // Client-side command blacklist (commands that should not be sent to server)
    private final Set<String> clientOnlyCommands = Set.of("logout");
    private final Set<String> serverOnlyCommands = Set.of("save");

    private record ParsedCommand(String name, String[] args) {}

    public NetworkAppController(ElementBuilder elementBuilder, ConsoleView consoleView, Client networkClient) {
        this.elementBuilder = elementBuilder;
        this.consoleView = consoleView;
        this.networkClient = networkClient;
    }

    public void run(InputSource inputSource) {
        if (!inputSource.isInteractive()) {
            elementBuilder.setInputSource(inputSource);
        }

        // Try to connect to server
        try {
            networkClient.connect();
            consoleView.println("Connected to server successfully!");
        } catch (IOException e) {
            consoleView.println("Failed to connect to server: " + e.getMessage());
            consoleView.println("Please check if server is running and try again.");
            return;
        }
        
        // Authenticate user at startup if interactive
        if (inputSource.isInteractive()) {
            if (!authenticateUser()) {
                consoleView.println("Authentication failed. Exiting...");
                networkClient.disconnect();
                return;
            }
        }

        while (isRunning) {
            if (inputSource.isInteractive()) consoleView.prompt();

            Optional<String> optLine = inputSource.nextLine();
            if (optLine.isEmpty()) {
                if (!inputSource.isInteractive()) {
                    inputSource = StdInSource.INSTANCE;
                    continue;
                }
                break;
            }

            String line = optLine.get().trim();
            if (!line.isEmpty()) {
                processLine(line);
            }
        }
        
        // Disconnect when done
        networkClient.disconnect();
    }

    public void processLine(String line) {
        ParsedCommand parsedCommand = parse(line);
        String commandName = parsedCommand.name();
        
        if (clientOnlyCommands.contains(commandName)) {
            handleClientCommand(parsedCommand);
            return;
        }
        
        if ("exit".equals(commandName)) {
            stop();
            return;
        }
        
        if (serverOnlyCommands.contains(commandName)) {
            consoleView.println("Command '" + commandName + "' is not available on client side.");
            return;
        }
        
        // All commands require authentication
        if (!isAuthenticated) {
            consoleView.println("Authentication required. Please restart the client to authenticate.");
            return;
        }

        // Send command to server
        processServerCommand(parsedCommand);
    }

    private void handleClientCommand(ParsedCommand parsedCommand) {
        if ("logout".equals(parsedCommand.name())) {
            logout();
        } else {
            consoleView.println("Unknown client command: " + parsedCommand.name());
        }
    }

    private void processServerCommand(ParsedCommand parsedCommand) {
        try {
            Request request;
            
            // Special handling for execute_script - send file content
            if ("execute_script".equals(parsedCommand.name())) {
                if (parsedCommand.args().length != 1) {
                    consoleView.println("Usage: execute_script <filename>");
                    return;
                }
                
                String fileName = parsedCommand.args()[0];
                
                // Check for recursion
                if (isScriptActive(fileName)) {
                    consoleView.println("Script recursion detected: " + fileName);
                    return;
                }
                
                try {
                    addActiveScript(fileName);
                    
                    String scriptContent = readScriptWithNested(fileName);
                    
                    request = new Request(parsedCommand.name(), parsedCommand.args(), scriptContent, currentUsername, currentPassword);
                    
                } catch (Exception e) {
                    consoleView.println("Error reading script file: " + e.getMessage());
                    return;
                } finally {
                    removeActiveScript(fileName);
                }
                
            } else if (needsObjectData(parsedCommand.name())) {
                // For update_by_id, check permissions first before asking for input
                if ("update_by_id".equals(parsedCommand.name())) {
                    // Send a permission check request first (without MusicBand data)
                    Request permissionCheckRequest = new Request(parsedCommand.name(), parsedCommand.args(), currentUsername, currentPassword);
                    Response permissionResponse = networkClient.sendRequestWithRetry(permissionCheckRequest, 3, 1000);
                    
                    if (!permissionResponse.isSuccess()) {
                        // Permission denied, don't ask for input
                        handleResponse(permissionResponse, parsedCommand.name());
                        return;
                    }
                    
                    // Check if this was just a permission check (server returns PERMISSION_GRANTED)
                    if ("PERMISSION_GRANTED".equals(permissionResponse.getMessage())) {
                        // Permission granted, continue with normal flow - ask for input
                        MusicBand musicBand = elementBuilder.buildMusicBand();
                        request = new Request(parsedCommand.name(), parsedCommand.args(), musicBand, currentUsername, currentPassword);
                    } else {
                        // Some other success response, just handle it
                        handleResponse(permissionResponse, parsedCommand.name());
                        return;
                    }
                } else {
                    // For other commands that need object data (add, remove_lower)
                    MusicBand musicBand = elementBuilder.buildMusicBand();
                    request = new Request(parsedCommand.name(), parsedCommand.args(), musicBand, currentUsername, currentPassword);
                }
            } else {
                // All requests include authentication credentials
                request = new Request(parsedCommand.name(), parsedCommand.args(), currentUsername, currentPassword);
            }
            
            Response response = networkClient.sendRequestWithRetry(request, 3, 1000);
            handleResponse(response, parsedCommand.name());
            
        } catch (ElementBuilder.NoMoreInputException e) {
            consoleView.println("Input not available.");
        } catch (IOException e) {
            consoleView.println("Communication error: " + e.getMessage());
            consoleView.println("Server might be temporarily unavailable.");
        } catch (Exception e) {
            consoleView.println("Error: " + e.getMessage());
        }
    }

    private boolean needsObjectData(String commandName) {
        return "add".equals(commandName) || 
               "update_by_id".equals(commandName) || 
               "remove_lower".equals(commandName);
    }

    private ParsedCommand parse(String line) {
        String[] parts = line.trim().split("\\s+", 2);
        String name = parts[0];
        String[] args = (parts.length > 1) ? parts[1].split("\\s+") : new String[0];
        return new ParsedCommand(name, args);
    }

    private void handleResponse(Response response, String commandName) {
        if (!response.isSuccess()) {
            consoleView.println("Failure: " + response.getMessage());
        } else {
            if (!"Success.".equals(response.getMessage())) {
                consoleView.println(response.getMessage());
            }
            
            // Display collection data if present
            if (response.getData() != null && !response.getData().isEmpty()) {
                displayCollection(response.getData());
            }
        }
    }

    private void displayCollection(java.util.Collection<MusicBand> collection) {
        if (collection.isEmpty()) {
            consoleView.println("Collection is empty.");
            return;
        }
        
        // Display header
        consoleView.println(String.format(
                "| %-4s | %-20s | %-15s | %-20s | %-5s | %-12s | %-10s | %-20s |",
                "ID", "Name", "Coordinates", "Creation Date", "Parts", "Est. Date", "Genre", "Label"
        ));
        consoleView.println("|" + "-".repeat(6) + "|" + "-".repeat(22) + "|" + "-".repeat(17) + "|" + 
                          "-".repeat(22) + "|" + "-".repeat(7) + "|" + "-".repeat(14) + "|" + 
                          "-".repeat(12) + "|" + "-".repeat(22) + "|");
        
        // Display each music band
        for (MusicBand band : collection) {
            consoleView.println(band.toString());
        }
    }

    /**
     * Recursively reads a script file and resolves all nested execute_script commands
     * by replacing them with the content of the referenced script files
     */
    private String readScriptWithNested(String fileName) throws Exception {
        if (isScriptActive(fileName)) {
            throw new Exception("Script recursion detected: " + fileName);
        }
        
        addActiveScript(fileName);
        try {
            FileInputSource fileSource = new FileInputSource(fileName);
            StringBuilder result = new StringBuilder();
            
            while (true) {
                var optLine = fileSource.nextLine();
                if (optLine.isEmpty()) break;
                
                String line = optLine.get().trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    result.append(line).append("\n");
                    continue;
                }
                
                // Check if this line is an execute_script command
                String[] parts = line.split("\\s+", 2);
                if ("execute_script".equals(parts[0]) && parts.length == 2) {
                    String nestedFileName = parts[1];
                    
                    // Add comment to show where nested script starts
                    result.append("# BEGIN NESTED SCRIPT: ").append(nestedFileName).append("\n");
                    
                    // Recursively read the nested script
                    String nestedContent = readScriptWithNested(nestedFileName);
                    result.append(nestedContent);
                    
                    // Add comment to show where nested script ends  
                    result.append("# END NESTED SCRIPT: ").append(nestedFileName).append("\n");
                } else {
                    // Regular command, just add it
                    result.append(line).append("\n");
                }
            }
            
            return result.toString();
            
        } finally {
            removeActiveScript(fileName);
        }
    }

    public void stop() {
        isRunning = false;
    }

    public boolean isScriptActive(String fileName) {
        return activeScripts.contains(fileName);
    }

    public void addActiveScript(String fileName) {
        activeScripts.add(fileName);
    }

    public void removeActiveScript(String fileName) {
        activeScripts.remove(fileName);
    }

    /**
     * Handles user authentication at startup
     * @return true if authentication successful, false otherwise
     */
    private boolean authenticateUser() {
        consoleView.println("\n=== Authentication Required ===");
        consoleView.println("All commands require authentication.");
        
        while (!isAuthenticated) {
            consoleView.println("\nChoose an option:");
            consoleView.println("1. Login with existing account");
            consoleView.println("2. Register new account");
            consoleView.println("3. Exit");
            consoleView.print("Enter choice (1-3): ");
            
            Optional<String> choice = StdInSource.INSTANCE.nextLine();
            if (choice.isEmpty()) continue;
            
            switch (choice.get().trim()) {
                case "1":
                    if (performLogin()) {
                        return true;
                    }
                    break;
                case "2":
                    if (performRegister()) {
                        return true;
                    }
                    break;
                case "3":
                    return false;
                default:
                    consoleView.println("Invalid choice. Please enter 1, 2, or 3.");
            }
        }
        return isAuthenticated;
    }
    
    /**
     * Perform user login
     */
    private boolean performLogin() {
        consoleView.print("Username: ");
        Optional<String> username = StdInSource.INSTANCE.nextLine();
        if (username.isEmpty()) return false;
        
        consoleView.print("Password: ");
        Optional<String> password = StdInSource.INSTANCE.nextLine();
        if (password.isEmpty()) return false;
        
        return authenticateWithServer("login", username.get().trim(), password.get().trim());
    }
    
    /**
     * Perform user registration
     */
    private boolean performRegister() {
        consoleView.print("Choose username: ");
        Optional<String> username = StdInSource.INSTANCE.nextLine();
        if (username.isEmpty()) return false;
        
        consoleView.print("Choose password: ");
        Optional<String> password = StdInSource.INSTANCE.nextLine();
        if (password.isEmpty()) return false;
        
        return authenticateWithServer("register", username.get().trim(), password.get().trim());
    }
    
    /**
     * Authenticate with server by attempting a simple command with credentials
     * Server will auto-register if needed
     */
    private boolean authenticateWithServer(String action, String username, String password) {
        try {
            // Use a simple command like "help" to test authentication
            // Server will auto-register the user if authentication fails
            Request request = new Request("help", new String[]{}, username, password);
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
                consoleView.println("Authentication failed: " + response.getMessage());
                return false;
            }
        } catch (IOException e) {
            consoleView.println("Communication error during authentication: " + e.getMessage());
            return false;
        }
    }

    /**
     * Logs out the current user
     */
    private void logout() {
        if (isAuthenticated) {
            currentUsername = null;
            currentPassword = null;
            isAuthenticated = false;
            consoleView.println("You have been logged out successfully.");
            consoleView.println("Use 'login <username> <password>' to login again.");
        } else {
            consoleView.println("You are not currently logged in.");
        }
    }
}