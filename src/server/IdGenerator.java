package server;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import common.MusicBand;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe ID generator for MusicBand objects
 * Uses atomic operations for concurrent access
 */
public class IdGenerator {
    private static final Logger logger = LogManager.getLogger(IdGenerator.class);
    
    private final AtomicInteger counter;

    /**
     * Creates a new ID generator starting from the specified value
     */
    public IdGenerator(int startValue) {
        if (startValue < 0) {
            logger.warn("Negative start value {} provided, using 0 instead", startValue);
            startValue = 0;
        }
        this.counter = new AtomicInteger(startValue);
        logger.info("ID generator initialized with start value: {}", startValue);
    }

    /**
     * Assigns a specific ID to a MusicBand with validation
     */
    public void assignId(int id, MusicBand band) {
        if (band == null) {
            logger.warn("Cannot assign ID {} to null MusicBand", id);
            return;
        }
        
        if (id <= 0) {
            logger.warn("Invalid ID {} provided for MusicBand assignment", id);
            return;
        }
        
        band.setId(id);
        logger.debug("Assigned ID {} to MusicBand '{}'", id, band.getName());
    }

    /**
     * Generates the next unique ID atomically
     */
    public int next() {
        int nextId = counter.incrementAndGet();
        logger.debug("Generated new ID: {}", nextId);
        return nextId;
    }

    /**
     * Sets the counter to a new value (used during initialization)
     */
    public void setCounter(int newValue) {
        if (newValue < 0) {
            logger.warn("Attempted to set negative counter value {}, ignoring", newValue);
            return;
        }
        
        int oldValue = counter.get();
        counter.set(newValue);
        logger.info("Counter updated from {} to {}", oldValue, newValue);
    }

    /**
     * Gets the current counter value without incrementing
     */
    public int getCurrentValue() {
        return counter.get();
    }

    /**
     * Ensures the counter is at least the specified minimum value
     */
    public void ensureMinimum(int minimum) {
        if (minimum <= 0) {
            return;
        }
        
        int current;
        do {
            current = counter.get();
            if (current >= minimum) {
                break;
            }
        } while (!counter.compareAndSet(current, minimum));
        
        if (counter.get() != current) {
            logger.info("Counter updated to minimum value: {}", minimum);
        }
    }

    /**
     * Assigns the next generated ID to a MusicBand
     */
    public int assignNext(MusicBand band) {
        if (band == null) {
            logger.warn("Cannot assign next ID to null MusicBand");
            return -1;
        }
        
        int nextId = next();
        assignId(nextId, band);
        return nextId;
    }
}
