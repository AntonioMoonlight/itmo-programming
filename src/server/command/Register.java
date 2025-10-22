package server.command;

import common.Response;
import server.auth.AuthenticationService;
import client.ElementBuilder;

/**
 * Command for user registration
 */
public class Register extends Command {
    private final AuthenticationService authService;

    public Register(AuthenticationService authService) {
        super("register", "register <username> <password> - register a new user", 2);
        this.authService = authService;
    }

    @Override
    public Response execute(String[] args) throws ElementBuilder.NoMoreInputException {
        String username = args[0].trim();
        String password = args[1].trim();

        if (username.isEmpty()) {
            return new Response(false, "Username cannot be empty");
        }

        if (password.isEmpty()) {
            return new Response(false, "Password cannot be empty");
        }

        if (authService.userExists(username)) {
            return new Response(false, "User '" + username + "' already exists");
        }

        boolean success = authService.registerUser(username, password);
        if (success) {
            return new Response(true, "User '" + username + "' registered successfully");
        } else {
            return new Response(false, "Failed to register user '" + username + "'");
        }
    }
}