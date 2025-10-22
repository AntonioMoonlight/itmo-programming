package server.command;

import server.CollectionManager;
import server.auth.AuthContext;
import common.Response;

public class Clear extends Command {
    private final CollectionManager collectionManager;

    public Clear(CollectionManager collectionManager) {
        super("clear", "Removes all elements from the collection.", 0);
        this.collectionManager = collectionManager;
    }

    @Override
    public Response execute(String[] args) {
        String currentUser = AuthContext.getCurrentUser();
        if (currentUser == null) {
            return new Response(false, "Authentication required");
        }
        
        collectionManager.clearUserObjects(currentUser);
        return new Response(true, "Your objects cleared from collection.");
    }
}
