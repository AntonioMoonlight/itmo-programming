package server.auth;

/**
 * Thread-local context to store current authenticated user information
 */
public class AuthContext {
    private static final ThreadLocal<String> currentUser = new ThreadLocal<>();

    public static void setCurrentUser(String username) {
        currentUser.set(username);
    }

    public static String getCurrentUser() {
        return currentUser.get();
    }

    public static void clear() {
        currentUser.remove();
    }

    public static boolean hasAuthenticatedUser() {
        return currentUser.get() != null;
    }
}