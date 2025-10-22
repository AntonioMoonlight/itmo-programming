package server.command;

import server.CollectionManager;
import server.auth.AuthContext;
import common.Response;
import common.MusicBand;

public class UpdateById extends Command {
    private final CollectionManager collectionManager;

    public UpdateById(CollectionManager collectionManager) {
        super("update_by_id", "Updates the element with given ID from user input", 1);
        this.collectionManager = collectionManager;
    }

    @Override
    public Response execute(String[] args) {
        // When called without MusicBand data, check permissions only
        String currentUser = AuthContext.getCurrentUser();
        if (currentUser == null) {
            return new Response(false, "Authentication required");
        }
        
        try {
            int id = Integer.parseInt(args[0]);
            
            // Check if element with given ID exists and user owns it
            if (!collectionManager.userOwns(id, currentUser)) {
                return new Response(false, "Element with ID " + id + " does not exist or you don't own it.");
            }
            
            // Permission granted - indicate that client should proceed with input collection
            return new Response(true, "PERMISSION_GRANTED");
            
        } catch (NumberFormatException e) {
            return new Response(false, "Invalid ID format");
        }
    }
    
    @Override
    public Response execute(String[] args, MusicBand musicBand) {
        if (musicBand == null) {
            return new Response(false, "UpdateById command requires MusicBand data");
        }
        
        String currentUser = AuthContext.getCurrentUser();
        if (currentUser == null) {
            return new Response(false, "Authentication required");
        }
        
        try {
            int id = Integer.parseInt(args[0]);
            
            // Check if element with given ID exists and user owns it
            if (!collectionManager.userOwns(id, currentUser)) {
                return new Response(false, "Element with ID " + id + " does not exist or you don't own it.");
            }
            
            boolean updated = collectionManager.update(id, musicBand, currentUser);
            if (updated) {
                return new Response(true, "Element with ID " + id + " updated successfully.");
            } else {
                return new Response(false, "Failed to update element with ID " + id);
            }
            
        } catch (NumberFormatException e) {
            return new Response(false, "Invalid ID format");
        }
    }

    @Override
    public String getDisplayedName() {
        return "update_by_id id";
    }
}
