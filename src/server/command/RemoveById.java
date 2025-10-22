package server.command;

import server.CollectionManager;
import server.auth.AuthContext;
import common.Response;

public class RemoveById extends Command {
    private final CollectionManager collectionManager;
    public RemoveById(CollectionManager collectionManager) {
        super("remove_by_id", "Delete an element by id.", 1);
        this.collectionManager = collectionManager;
    }


    @Override
    public Response execute(String[] args) {
        String currentUser = AuthContext.getCurrentUser();
        if (currentUser == null) {
            return new Response(false, "Authentication required");
        }
        
        try {
            int id = Integer.parseInt(args[0]);
            
            if (collectionManager.removeById(id, currentUser)) {
                return new Response(true, "Element with ID " + id + " removed successfully.");
            } else {
                return new Response(false, "Element with ID " + id + " does not exist or you don't own it.");
            }
        }
        catch (NumberFormatException e) {
            return new Response(false, e.getMessage());
        }
    }

    @Override
    public String getDisplayedName() {
        return "remove_by_id id";
    }
}
