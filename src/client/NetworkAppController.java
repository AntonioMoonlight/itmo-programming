package client;

import client.network.Client;
import common.Request;
import common.Response;
import common.MusicBand;

import java.io.IOException;
import java.util.Collection;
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
    private final AuthenticationManager authManager;
    private final Set<String> activeScripts = new HashSet<>();
    private boolean isRunning = true;
    
    private final Set<String> clientOnlyCommands = Set.of("logout");
    private final Set<String> serverOnlyCommands = Set.of("save");

    private record ParsedCommand(String name, String[] args) {}

    public NetworkAppController(ElementBuilder elementBuilder, ConsoleView consoleView, Client networkClient) {
        this.elementBuilder = elementBuilder;
        this.consoleView = consoleView;
        this.networkClient = networkClient;
        this.authManager = new AuthenticationManager(networkClient, consoleView);
    }

    public void run(InputSource inputSource) {
        if (!inputSource.isInteractive()) {
            elementBuilder.setInputSource(inputSource);
        }

        try {
            networkClient.connect();
            consoleView.println("Connected to server successfully!");
        } catch (IOException e) {
            consoleView.println("Failed to connect to server: " + e.getMessage());
            consoleView.println("Please check if server is running and try again.");
            return;
        }
        
        while (isRunning) {
            if (!authManager.isAuthenticated()) {
                if (inputSource.isInteractive()) {
                    if (!authManager.authenticate()) {
                        consoleView.println("Authentication failed. Exiting...");
                        break;
                    }
                    consoleView.println("\nAuthentication successful! You can now use commands.");
                    consoleView.println("Type 'help' to see available commands or 'logout' to switch users.");
                } else {
                    consoleView.println("Authentication required for non-interactive mode.");
                    break;
                }
            }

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
        
        if (!authManager.isAuthenticated()) {
            consoleView.println("Authentication required. Please restart the client to authenticate.");
            return;
        }
        
        if (authManager.isAuthCommand(commandName)) {
            consoleView.println("You are already logged in. Use 'logout' to switch users.");
            return;
        }
        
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
            
            if ("execute_script".equals(parsedCommand.name())) {
                if (parsedCommand.args().length != 1) {
                    consoleView.println("Usage: execute_script <filename>");
                    return;
                }
                
                String fileName = parsedCommand.args()[0];
                
                if (isScriptActive(fileName)) {
                    consoleView.println("Script recursion detected: " + fileName);
                    return;
                }
                
                try {
                    addActiveScript(fileName);
                    
                    String scriptContent = readScriptWithNested(fileName);
                    
                    request = new Request(parsedCommand.name(), parsedCommand.args(), scriptContent, authManager.getCurrentUsername(), authManager.getCurrentPassword());
                    
                } catch (Exception e) {
                    consoleView.println("Error reading script file: " + e.getMessage());
                    return;
                } finally {
                    removeActiveScript(fileName);
                }
                
            } else if (needsObjectData(parsedCommand.name())) {
                if ("update_by_id".equals(parsedCommand.name())) {
                    Request permissionCheckRequest = new Request(parsedCommand.name(), parsedCommand.args(), authManager.getCurrentUsername(), authManager.getCurrentPassword());
                    Response permissionResponse = networkClient.sendRequestWithRetry(permissionCheckRequest, 3, 1000);
                    
                    if (!permissionResponse.isSuccess()) {
                        handleResponse(permissionResponse, parsedCommand.name());
                        return;
                    }
                    
                    if ("PERMISSION_GRANTED".equals(permissionResponse.getMessage())) {
                        MusicBand musicBand = elementBuilder.buildMusicBand();
                        request = new Request(parsedCommand.name(), parsedCommand.args(), musicBand, authManager.getCurrentUsername(), authManager.getCurrentPassword());
                    } else {
                        handleResponse(permissionResponse, parsedCommand.name());
                        return;
                    }
                } else {
                    MusicBand musicBand = elementBuilder.buildMusicBand();
                    request = new Request(parsedCommand.name(), parsedCommand.args(), musicBand, authManager.getCurrentUsername(), authManager.getCurrentPassword());
                }
            } else {
                request = new Request(parsedCommand.name(), parsedCommand.args(), authManager.getCurrentUsername(), authManager.getCurrentPassword());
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
            
            if (response.getData() != null && !response.getData().isEmpty()) {
                displayCollection(response.getData());
            }
        }
    }

    private void displayCollection(Collection<MusicBand> collection) {
        if (collection.isEmpty()) {
            consoleView.println("Collection is empty.");
            return;
        }
        
        consoleView.println(String.format(
                "| %-4s | %-20s | %-15s | %-20s | %-5s | %-12s | %-10s | %-20s |",
                "ID", "Name", "Coordinates", "Creation Date", "Parts", "Est. Date", "Genre", "Label"
        ));
        consoleView.println("|" + "-".repeat(6) + "|" + "-".repeat(22) + "|" + "-".repeat(17) + "|" + 
                          "-".repeat(22) + "|" + "-".repeat(7) + "|" + "-".repeat(14) + "|" + 
                          "-".repeat(12) + "|" + "-".repeat(22) + "|");
        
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
                
                String[] parts = line.split("\\s+", 2);
                if ("execute_script".equals(parts[0]) && parts.length == 2) {
                    String nestedFileName = parts[1];
                    
                    String nestedContent = readScriptWithNested(nestedFileName);
                    result.append(nestedContent);
                    
                } else {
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
     * Logs out the current user
     */
    private void logout() {
        if (authManager.isAuthenticated()) {
            authManager.logout();
            consoleView.println("You have been logged out successfully.");
        } else {
            consoleView.println("You are not currently logged in.");
        }
    }
}