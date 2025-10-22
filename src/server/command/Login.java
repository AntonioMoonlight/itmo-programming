package server.command;

import common.Response;
import server.auth.AuthenticationService;
import client.ElementBuilder;

/**
 * Command for user login/authentication
 */
public class Login extends Command {
    private final AuthenticationService authService;

    public Login(AuthenticationService authService) {
        super("login", "login <username> <password> - authenticate user", 2);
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

        boolean success = authService.authenticateUser(username, password);
        if (success) {
            return new Response(true, "User '" + username + "' authenticated successfully");
        } else {
            return new Response(false, "Authentication failed for user '" + username + "'");
        }
    }
}