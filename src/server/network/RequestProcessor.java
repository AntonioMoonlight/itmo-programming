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
            String commandName = request.getCommandName();
            String username = request.getUsername();
            String password = request.getPassword();
            
            // All requests must have authentication credentials
            if (username == null || password == null) {
                return new Response(false, "Authentication required. Please provide username and password.");
            }
            
            // Try to authenticate the user
            boolean isAuthenticated = authService.authenticateUser(username, password);
            
            // If authentication fails, try to register the user automatically
            if (!isAuthenticated) {
                logger.debug("Authentication failed for user '{}', attempting auto-registration", username);
                boolean registered = authService.registerUser(username, password);
                
                if (registered) {
                    logger.info("User '{}' auto-registered successfully", username);
                    // After successful registration, authenticate
                    isAuthenticated = authService.authenticateUser(username, password);
                } else {
                    logger.warn("Auto-registration failed for user '{}' - user may already exist with different password", username);
                    return new Response(false, "Authentication failed. Invalid username or password.");
                }
            }
            
            // Final authentication check
            if (!isAuthenticated) {
                return new Response(false, "Authentication failed after registration attempt.");
            }
            
            // Set authenticated user context
            AuthContext.setCurrentUser(username);
            logger.debug("User '{}' authenticated successfully", username);
            
            // Process the actual command
            Command command = commandManager.getRegistry().get(commandName);
            
            if (command == null) {
                return new Response(false, "Unknown command: " + commandName);
            }

            Response response;
            if (needsMusicBandData(request.getCommandName()) && request.getData() instanceof MusicBand) {
                MusicBand musicBand = (MusicBand) request.getData();
                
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
            AuthContext.clear();
        }
    }

    private boolean needsMusicBandData(String commandName) {
        return "add".equals(commandName) || 
               "update_by_id".equals(commandName) || 
               "remove_lower".equals(commandName);
    }


}