package server;

import common.MusicBand;
import common.MusicGenre;
import server.database.MusicBandDAO;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

public class CollectionManager {
    private static final Logger logger = LogManager.getLogger(ServerMain.class);
    private final ArrayDeque<MusicBand> deque = new ArrayDeque<>();
    private final MusicBandDAO musicBandDAO;
    private LocalDateTime initDate;
    private final ReentrantLock collectionLock = new ReentrantLock();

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
        
        collectionLock.lock();
        try {
            boolean removedFromMemory = deque.removeIf(band -> band.getOwnerUsername().equals(username));
            
            if (removedFromMemory) {
                sort();
            }
        } finally {
            collectionLock.unlock();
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
        
        collectionLock.lock();
        try {
            deque.addLast(band);
            sort();
        } finally {
            collectionLock.unlock();
        }
        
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
        
        collectionLock.lock();
        try {
            Optional<MusicBand> bandToRemove = deque.stream()
                    .filter(band -> band.getId() == id && band.getOwnerUsername().equals(username))
                    .findFirst();
            
            if (bandToRemove.isEmpty()) {
                logger.info("Attempted to remove non-existent or unauthorized MusicBand with ID {} by user '{}'", id, username);
                return false;
            }
        } finally {
            collectionLock.unlock();
        }
        
        boolean removedFromDB = musicBandDAO.removeMusicBand(id, username);
        if (!removedFromDB) {
            logger.error("Failed to remove MusicBand with ID {} from database for user '{}'", id, username);
            return false;
        }
        
        collectionLock.lock();
        try {
            boolean removedFromMemory = deque.removeIf(band -> band.getId() == id);
            if (removedFromMemory) {
                sort();
                logger.info("Removed MusicBand with ID {} for user '{}'", id, username);
            } else {
                logger.warn("MusicBand with ID {} was removed from DB but not found in memory for user '{}'", id, username);
            }
        } finally {
            collectionLock.unlock();
        }
        
        return true;
    }

    public void remove(MusicBand band) {
        collectionLock.lock();
        try {
            deque.remove(band);
            sort();
        } finally {
            collectionLock.unlock();
        }
    }

    public boolean update(int id, MusicBand newBand, String username) {
        if (id <= 0 || newBand == null || username == null || username.trim().isEmpty()) {
            logger.warn("Invalid parameters for update: id={}, newBand={}, username={}", id, newBand, username);
            return false;
        }
        
        var validation = newBand.validate();
        if (!validation.isValid()) {
            logger.warn("Attempted to update with invalid MusicBand data: {}", validation.getMessage());
            return false;
        }
        
        collectionLock.lock();
        try {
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
        } finally {
            collectionLock.unlock();
        }
    }


    public long countByLabel(String labelName) {
        collectionLock.lock();
        try {
            return deque.stream()
                    .filter(band -> band.getLabel().getName().equals(labelName))
                    .count();
        } finally {
            collectionLock.unlock();
        }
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
        collectionLock.lock();
        try {
            long removedCount = deque.stream()
                    .filter(band -> band.getOwnerUsername().equals(username))
                    .filter(band -> band.compareTo(reference) < 0)
                    .count();
            
            deque.removeIf(band -> band.getOwnerUsername().equals(username) && band.compareTo(reference) < 0);
            
            sort();
            return removedCount;
        } finally {
            collectionLock.unlock();
        }
    }

    
    public ArrayDeque<MusicBand> getDeque() {
        collectionLock.lock();
        try {
            return new ArrayDeque<>(deque);
        } finally {
            collectionLock.unlock();
        }
    }

    public LocalDateTime getInitDate() {
        return initDate;
    }

    /**
     * Checks if a user owns a specific MusicBand
     */
    public boolean userOwns(int id, String username) {
        collectionLock.lock();
        try {
            return deque.stream()
                    .anyMatch(band -> band.getId() == id && band.getOwnerUsername().equals(username));
        } finally {
            collectionLock.unlock();
        }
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