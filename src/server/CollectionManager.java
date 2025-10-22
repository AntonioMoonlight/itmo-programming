package server;

import common.MusicBand;
import common.MusicGenre;
import server.database.MusicBandDAO;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

public class CollectionManager {
    private static final Logger logger = LogManager.getLogger(ServerMain.class);
    private final ArrayDeque<MusicBand> deque = new ArrayDeque<>();
    private final MusicBandDAO musicBandDAO;
    private LocalDateTime initDate;

    public CollectionManager(MusicBandDAO musicBandDAO) {
        this.musicBandDAO = musicBandDAO;
    }

    public void clear() {
        deque.clear();
    }

    public void clearUserObjects(String username) {
        if (username == null || username.trim().isEmpty()) {
            return;
        }
        
        int removedFromDB = musicBandDAO.removeAllByOwner(username);
        
        boolean removedFromMemory = deque.removeIf(band -> band.getOwnerUsername().equals(username));
        
        if (removedFromMemory) {
            sort();
        }
    }

    public void sort() {
        if (deque.isEmpty()) return;
        
        List<MusicBand> sortedList = deque.stream()
                .filter(Objects::nonNull)
                .sorted()
                .collect(Collectors.toList());
        
        deque.clear();
        deque.addAll(sortedList);
    }
    public List<String> init(Collection<MusicBand> bands) {
        initDate = LocalDateTime.now();
        List<String> messages = new ArrayList<>();
        if (bands == null) return messages;

        for (MusicBand band : bands) {
            String msg = "Id " + band.getId() + ": " + band.validate();
            messages.add(msg);
            if (band.validate().isValid()) {
                deque.addLast(band);
            }
        }
        sort();
        logger.info("Initialized collection with {} bands", deque.size());
        return messages;
    }

    /**
     * Initialize collection from database
     */
    public List<String> initFromDatabase() {
        Collection<MusicBand> bandsFromDB = musicBandDAO.loadAllMusicBands();
        return init(bandsFromDB);
    }
    public String add(MusicBand band) {
        if (band == null) {
            logger.warn("Attempted to add null MusicBand");
            return "Invalid band data provided";
        }
        
        var validation = band.validate();
        if (!validation.isValid()) {
            return "Invalid band data: " + validation.getMessage();
        }
        

        boolean saved = musicBandDAO.saveMusicBand(band);
        if (!saved) {
            logger.error("Failed to save MusicBand '{}' to database", band.getName());
            return "Failed to save to database - " + validation.getMessage();
        }
        
        deque.addLast(band);
        sort();
        logger.info("Added MusicBand '{}' with ID {} to collection", band.getName(), band.getId());
        
        return "Added MusicBand '" + band.getName() + "' with ID " + band.getId();
    }

    public boolean hasUniqueId(MusicBand band) {
        return deque.stream()
                .filter(b -> b != band)
                .noneMatch(b -> b.getId() == band.getId());
    }

    public boolean removeById(int id, String username) {
        if (id <= 0 || username == null || username.trim().isEmpty()) {
            logger.warn("Invalid parameters for removeById: id={}, username={}", id, username);
            return false;
        }
        
        // Check ownership before removal
        Optional<MusicBand> bandToRemove = deque.stream()
                .filter(band -> band.getId() == id && band.getOwnerUsername().equals(username))
                .findFirst();
        
        if (bandToRemove.isEmpty()) {
            logger.info("Attempted to remove non-existent or unauthorized MusicBand with ID {} by user '{}'", id, username);
            return false;
        }
        
        // Database operation first - more reliable source of truth
        boolean removedFromDB = musicBandDAO.removeMusicBand(id, username);
        if (!removedFromDB) {
            logger.error("Failed to remove MusicBand with ID {} from database for user '{}'", id, username);
            return false;
        }
        
        // Update memory collection only after successful database removal
        boolean removedFromMemory = deque.removeIf(band -> band.getId() == id);
        if (removedFromMemory) {
            sort();
            logger.info("Removed MusicBand with ID {} for user '{}'", id, username);
        } else {
            logger.warn("MusicBand with ID {} was removed from DB but not found in memory for user '{}'", id, username);
        }
        
        return true; // Database removal succeeded, which is the source of truth
    }

    // Overloaded method for backward compatibility (admin operations)
    public boolean removeById(int id) {
        boolean removed = deque.removeIf(band -> band.getId() == id);
        sort();
        return removed;
    }

    public void remove(MusicBand band) {
        deque.remove(band);
        sort();
    }

    public boolean update(int id, MusicBand newBand, String username) {
        if (id <= 0 || newBand == null || username == null || username.trim().isEmpty()) {
            logger.warn("Invalid parameters for update: id={}, newBand={}, username={}", id, newBand, username);
            return false;
        }
        
        // Validate new band data
        var validation = newBand.validate();
        if (!validation.isValid()) {
            logger.warn("Attempted to update with invalid MusicBand data: {}", validation.getMessage());
            return false;
        }
        
        Optional<MusicBand> existingBand = deque.stream()
                .filter(band -> band.getId() == id && band.getOwnerUsername().equals(username))
                .findFirst();
        
        if (existingBand.isEmpty()) {
            logger.info("Attempted to update non-existent or unauthorized MusicBand with ID {} by user '{}'", id, username);
            return false;
        }
        
        MusicBand updatedBand = new MusicBand(id, newBand.getName(), newBand.getCoordinates(),
                existingBand.get().getCreationDate(), newBand.getNumberOfParticipants(),
                newBand.getEstablishmentDate(), newBand.getGenre(), newBand.getLabel(), username);
        
        boolean updatedInDB = musicBandDAO.updateMusicBand(updatedBand);
        if (!updatedInDB) {
            logger.error("Failed to update MusicBand with ID {} in database for user '{}'", id, username);
            return false;
        }
        
        deque.removeIf(band -> band.getId() == id);
        deque.addLast(updatedBand);
        sort();
        logger.info("Updated MusicBand with ID {} for user '{}'", id, username);
        return true;
    }

    // Overloaded method for backward compatibility
    public void update(int id, MusicBand newBand) {
        MusicBand copy = new MusicBand(id, newBand.getName(), newBand.getCoordinates(),
                LocalDateTime.now(), newBand.getNumberOfParticipants(),
                newBand.getEstablishmentDate(), newBand.getGenre(), newBand.getLabel(), 
                newBand.getOwnerUsername());
        
        boolean found = deque.stream()
                .filter(band -> band.getId() == id)
                .findFirst()
                .map(band -> {
                    deque.remove(band);
                    deque.addLast(copy);
                    return true;
                })
                .orElse(false);
        
        if (found) {
            sort();
        }
    }

    public long countByLabel(String labelName) {
        return deque.stream()
                .filter(band -> band.getLabel().getName().equals(labelName))
                .count();
    }

    public int sumOfNumberOfParticipants() {
        return deque.stream()
                .mapToInt(MusicBand::getNumberOfParticipants)
                .sum();
    }

    public List<MusicBand> filterLessThanGenre(MusicGenre genre) {
        return deque.stream()
                .filter(band -> band.getGenre().ordinal() < genre.ordinal())
                .sorted()
                .collect(Collectors.toList());
    }

    public Optional<MusicBand> getFirst() {
        return deque.stream().findFirst();
    }

    public Optional<MusicBand> findById(int id) {
        return deque.stream()
                .filter(band -> band.getId() == id)
                .findFirst();
    }

    public long removeLower(MusicBand reference, String username) {
        long removedCount = deque.stream()
                .filter(band -> band.getOwnerUsername().equals(username))
                .filter(band -> band.compareTo(reference) < 0)
                .count();
        
        deque.removeIf(band -> band.getOwnerUsername().equals(username) && band.compareTo(reference) < 0);
        
        sort();
        return removedCount;
    }

    // Overloaded method for backward compatibility
    public long removeLower(MusicBand reference) {
        long removedCount = deque.stream()
                .filter(band -> band.compareTo(reference) < 0)
                .count();
        
        deque.removeIf(band -> band.compareTo(reference) < 0);
        sort();
        return removedCount;
    }

    public ArrayDeque<MusicBand> getDeque() {
        return deque;
    }

    public LocalDateTime getInitDate() {
        return initDate;
    }

    /**
     * Checks if a user owns a specific MusicBand
     */
    public boolean userOwns(int id, String username) {
        return deque.stream()
                .anyMatch(band -> band.getId() == id && band.getOwnerUsername().equals(username));
    }

    /**
     * Gets all bands owned by a specific user
     */
    public List<MusicBand> getUserBands(String username) {
        return deque.stream()
                .filter(band -> band.getOwnerUsername().equals(username))
                .sorted()
                .collect(Collectors.toList());
    }
}