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
    private static final Logger logger = LogManager.getLogger(CollectionManager.class);
    private ArrayDeque<MusicBand> deque = new ArrayDeque<>();
    private final IdGenerator idGen = new IdGenerator(0);
    private final MusicBandDAO musicBandDAO;
    private LocalDateTime initDate;

    public CollectionManager(MusicBandDAO musicBandDAO) {
        this.musicBandDAO = musicBandDAO;
    }

    public void clear() {
        // Only clear objects owned by the user - this will be handled in the command layer
        deque.clear();
    }

    public void clearUserObjects(String username) {
        deque.removeIf(band -> band.getOwnerUsername().equals(username));
        
        int removed = musicBandDAO.removeAllByOwner(username);
        logger.info("Cleared {} objects for user '{}'", removed, username);
    }

    public void sort() {
        if (deque == null) return;
        deque = deque.stream()
                .filter(Objects::nonNull)
                .sorted()
                .collect(Collectors.toCollection(ArrayDeque::new));
    }
    public List<String> init(Collection<MusicBand> bands) {
        initDate = LocalDateTime.now();
        List<String> messages = new ArrayList<>();
        int idCounter = 0;
        if (bands == null) return messages;

        for (MusicBand band : bands) {
            idCounter = Math.max(idCounter, band.getId());
            String msg = "Id " + band.getId() + ": " + band.validate();
            messages.add(msg);
            if (band.validate().isValid()) {
                deque.addLast(band);
            }
        }
        idGen.setCounter(idCounter);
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
        boolean saved = musicBandDAO.saveMusicBand(band);
        if (!saved) {
            return "Failed to save to database";
        }
        
        String msg = "Id " + band.getId() + ": " + band.validate();
        if (band.validate().isValid()) {
            deque.addLast(band);
            sort();
            logger.info("Added MusicBand '{}' with ID {} to memory collection", band.getName(), band.getId());
        }
        return msg;
    }

    public boolean hasUniqueId(MusicBand band) {
        return deque.stream()
                .filter(b -> b != band)
                .noneMatch(b -> b.getId() == band.getId());
    }

    public boolean removeById(int id, String username) {
        // Check ownership before removal
        Optional<MusicBand> bandToRemove = deque.stream()
                .filter(band -> band.getId() == id && band.getOwnerUsername().equals(username))
                .findFirst();
        
        if (bandToRemove.isEmpty()) {
            return false; // Band doesn't exist or user doesn't own it
        }
        
        // Remove from database first
        boolean removedFromDB = musicBandDAO.removeMusicBand(id, username);
        if (!removedFromDB) {
            return false;
        }
        
        // Remove from memory
        boolean removedFromMemory = deque.removeIf(band -> band.getId() == id);
        if (removedFromMemory) {
            sort();
            logger.info("Removed MusicBand with ID {} for user '{}'", id, username);
        }
        return removedFromMemory;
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
        // Check if user owns the band
        Optional<MusicBand> existingBand = deque.stream()
                .filter(band -> band.getId() == id && band.getOwnerUsername().equals(username))
                .findFirst();
        
        if (existingBand.isEmpty()) {
            return false; // Band doesn't exist or user doesn't own it
        }
        
        // Create updated band with same ID and owner
        MusicBand updatedBand = new MusicBand(id, newBand.getName(), newBand.getCoordinates(),
                existingBand.get().getCreationDate(), newBand.getNumberOfParticipants(),
                newBand.getEstablishmentDate(), newBand.getGenre(), newBand.getLabel(), username);
        
        // Update in database first
        boolean updatedInDB = musicBandDAO.updateMusicBand(updatedBand);
        if (!updatedInDB) {
            return false;
        }
        
        // Update in memory
        deque.removeIf(band -> band.getId() == id);
        deque.addLast(updatedBand);
        sort();
        logger.info("Updated MusicBand with ID {} for user '{}'", id, username);
        return true;
    }

    // Overloaded method for backward compatibility
    public void update(int id, MusicBand newBand) {
        MusicBand copy = new MusicBand(newBand);
        idGen.assignId(id, copy);
        
        // Use Stream API to find and replace the band
        boolean found = deque.stream()
                .filter(band -> band.getId() == id)
                .findFirst()
                .map(band -> {
                    deque.remove(band);
                    add(copy);
                    return true;
                })
                .orElse(false);
        
        if (found) {
            sort();
        }
    }

    // Stream API methods for collection operations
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
        // Only remove bands owned by the user that are lower than reference
        long removedCount = deque.stream()
                .filter(band -> band.getOwnerUsername().equals(username))
                .filter(band -> band.compareTo(reference) < 0)
                .count();
        
        // Remove from memory
        deque.removeIf(band -> band.getOwnerUsername().equals(username) && band.compareTo(reference) < 0);
        
        // Note: Database removal would need to be handled differently with a more complex query
        // For now, we'll rely on the fact that add/remove operations handle DB sync
        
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

    public IdGenerator getIdGenerator() {
        return idGen;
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