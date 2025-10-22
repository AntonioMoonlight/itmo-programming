package server.network;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import server.CommandManager;
import server.command.Command;
import server.command.ExecuteScript;
import server.auth.AuthenticationService;
import server.auth.AuthContext;
import common.Request;
import common.Response;
import common.MusicBand;
import client.ElementBuilder;

/**
 * Processes incoming requests and converts them to responses
 */
public class RequestProcessor {
    private static final Logger logger = LogManager.getLogger(RequestProcessor.class);
    
    private final CommandManager commandManager;
    private final AuthenticationService authService;

    public RequestProcessor(CommandManager commandManager, AuthenticationService authService) {
        this.commandManager = commandManager;
        this.authService = authService;
    }

    public Response processRequest(Request request) {
        logger.debug("Processing request: {}", request.getCommandName());
        
        try {
            // Handle authentication commands specially
            if ("register".equals(request.getCommandName()) || "login".equals(request.getCommandName())) {
                return handleAuthenticationCommand(request);
            }
            
            // All other commands require authentication
            String username = request.getUsername();
            String password = request.getPassword();
            
            if (username == null || password == null) {
                return new Response(false, "Authentication required. Please provide username and password.");
            }
            
            if (!authService.authenticateUser(username, password)) {
                return new Response(false, "Authentication failed. Invalid username or password.");
            }
            
            // Set the authenticated user in thread-local context
            AuthContext.setCurrentUser(username);
            logger.debug("User '{}' authenticated successfully", username);
            
            Command command = commandManager.getRegistry().get(request.getCommandName());
            
            if (command == null) {
                return new Response(false, "Unknown command: " + request.getCommandName());
            }

            Response response;
            if (needsMusicBandData(request.getCommandName()) && request.getData() instanceof MusicBand) {
                MusicBand musicBand = (MusicBand) request.getData();
                
                // Set owner for the music band if it's an add operation
                if ("add".equals(request.getCommandName()) && request.getUsername() != null) {
                    musicBand = new MusicBand(musicBand.getId(), musicBand.getName(), 
                                            musicBand.getCoordinates(), musicBand.getCreationDate(),
                                            musicBand.getNumberOfParticipants(), musicBand.getEstablishmentDate(),
                                            musicBand.getGenre(), musicBand.getLabel(), request.getUsername());
                }

                response = command.validateAndExecute(request.getArguments(), musicBand);
            } else if ("execute_script".equals(request.getCommandName()) && request.getData() instanceof String) {

                ExecuteScript executeScript = (ExecuteScript) command;
                response = executeScript.executeScript(request.getArguments(), (String) request.getData());
            } else {

                response = command.validateAndExecute(request.getArguments());
            }
            
            if (response.isSuccess()) {
                commandManager.getHistory().addFirst(command.getName());
            }

            logger.debug("Request processed successfully: {}", request.getCommandName());
            return response;
            
        } catch (ElementBuilder.NoMoreInputException e) {
            logger.warn("Input not available for command: {}", request.getCommandName());
            return new Response(false, "Input not available for this command on server side");
        } catch (Exception e) {
            logger.error("Error processing request: {}", request.getCommandName(), e);
            return new Response(false, "Server error: " + e.getMessage());
        } finally {
            // Always clear the auth context after processing
            AuthContext.clear();
        }
    }

    private boolean needsMusicBandData(String commandName) {
        return "add".equals(commandName) || 
               "update_by_id".equals(commandName) || 
               "remove_lower".equals(commandName);
    }

    /**
     * Handle authentication commands (register/login)
     */
    private Response handleAuthenticationCommand(Request request) {
        try {
            String commandName = request.getCommandName();
            String[] args = request.getArguments();
            
            if (args.length != 2) {
                return new Response(false, "Usage: " + commandName + " <username> <password>");
            }
            
            String username = args[0];
            String password = args[1];
            
            if ("register".equals(commandName)) {
                boolean success = authService.registerUser(username, password);
                if (success) {
                    return new Response(true, "User '" + username + "' registered successfully");
                } else {
                    return new Response(false, "Registration failed. User may already exist.");
                }
            } else if ("login".equals(commandName)) {
                boolean success = authService.authenticateUser(username, password);
                if (success) {
                    return new Response(true, "User '" + username + "' authenticated successfully");
                } else {
                    return new Response(false, "Authentication failed. Invalid username or password.");
                }
            }
            
            return new Response(false, "Unknown authentication command: " + commandName);
            
        } catch (Exception e) {
            return new Response(false, "Authentication error: " + e.getMessage());
        }
    }
}