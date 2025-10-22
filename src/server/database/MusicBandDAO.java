package server.database;

import common.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;

/**
 * Data Access Object for MusicBand operations in the database
 */
public class MusicBandDAO {
    private static final Logger logger = LogManager.getLogger(MusicBandDAO.class);
    private final Connection connection;

    public MusicBandDAO(Connection connection) {
        this.connection = connection;
    }

    /**
     * Saves a new MusicBand to the database
     */
    public boolean saveMusicBand(MusicBand band) {
        if (band == null || band.getName() == null || band.getCoordinates() == null || 
            band.getOwnerUsername() == null || band.getGenre() == null || band.getLabel() == null) {
            logger.warn("Invalid MusicBand data provided for saving");
            return false;
        }
        
        String sql = """
            INSERT INTO music_bands (name, coordinates_x, coordinates_y, creation_date,
                                   number_of_participants, establishment_date, genre, label_name, label_bands, owner_username)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (PreparedStatement stmt = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, band.getName());
            stmt.setDouble(2, band.getCoordinates().getX());
            stmt.setInt(3, band.getCoordinates().getY());
            stmt.setTimestamp(4, Timestamp.valueOf(band.getCreationDate()));
            stmt.setInt(5, band.getNumberOfParticipants());
            
            if (band.getEstablishmentDate() != null) {
                stmt.setDate(6, new java.sql.Date(band.getEstablishmentDate().getTime()));
            } else {
                stmt.setNull(6, Types.DATE);
            }
            
            stmt.setString(7, band.getGenre().toString());
            stmt.setString(8, band.getLabel().getName());
            
            if (band.getLabel().getBands() != null) {
                stmt.setInt(9, band.getLabel().getBands());
            } else {
                stmt.setNull(9, Types.INTEGER);
            }
            
            stmt.setString(10, band.getOwnerUsername());

            int rowsAffected = stmt.executeUpdate();
            if (rowsAffected > 0) {
                try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
                    if (generatedKeys.next()) {
                        band.setId(generatedKeys.getInt(1));
                        logger.info("MusicBand '{}' saved with ID {}", band.getName(), band.getId());
                        return true;
                    }
                }
            }
        } catch (SQLException e) {
            logger.error("Error saving MusicBand '{}'", band.getName(), e);
        }
        return false;
    }

    /**
     * Updates an existing MusicBand in the database
     */
    public boolean updateMusicBand(MusicBand band) {
        if (band == null || band.getId() <= 0 || band.getName() == null || band.getCoordinates() == null || 
            band.getOwnerUsername() == null || band.getGenre() == null || band.getLabel() == null) {
            logger.warn("Invalid MusicBand data provided for updating");
            return false;
        }
        
        String sql = """
            UPDATE music_bands SET name = ?, coordinates_x = ?, coordinates_y = ?, 
                                 number_of_participants = ?, establishment_date = ?, genre = ?, label_name = ?, label_bands = ?
            WHERE id = ? AND owner_username = ?
        """;

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, band.getName());
            stmt.setDouble(2, band.getCoordinates().getX());
            stmt.setInt(3, band.getCoordinates().getY());
            stmt.setInt(4, band.getNumberOfParticipants());
            
            if (band.getEstablishmentDate() != null) {
                stmt.setDate(5, new java.sql.Date(band.getEstablishmentDate().getTime()));
            } else {
                stmt.setNull(5, Types.DATE);
            }
            
            stmt.setString(6, band.getGenre().toString());
            stmt.setString(7, band.getLabel().getName());
            
            if (band.getLabel().getBands() != null) {
                stmt.setInt(8, band.getLabel().getBands());
            } else {
                stmt.setNull(8, Types.INTEGER);
            }
            
            stmt.setInt(9, band.getId());
            stmt.setString(10, band.getOwnerUsername());

            int rowsAffected = stmt.executeUpdate();
            if (rowsAffected > 0) {
                logger.info("MusicBand with ID {} updated successfully", band.getId());
                return true;
            } else {
                logger.warn("No MusicBand updated - either ID {} doesn't exist or user '{}' doesn't own it", 
                           band.getId(), band.getOwnerUsername());
            }
        } catch (SQLException e) {
            logger.error("Error updating MusicBand with ID {}", band.getId(), e);
        }
        return false;
    }

    /**
     * Removes a MusicBand from the database
     */
    public boolean removeMusicBand(int id, String ownerUsername) {
        if (id <= 0 || ownerUsername == null || ownerUsername.trim().isEmpty()) {
            logger.warn("Invalid parameters for removing MusicBand: id={}, owner={}", id, ownerUsername);
            return false;
        }
        
        String sql = "DELETE FROM music_bands WHERE id = ? AND owner_username = ?";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setInt(1, id);
            stmt.setString(2, ownerUsername);

            int rowsAffected = stmt.executeUpdate();
            if (rowsAffected > 0) {
                logger.info("MusicBand with ID {} removed successfully", id);
                return true;
            } else {
                logger.warn("No MusicBand removed - either ID {} doesn't exist or user '{}' doesn't own it", 
                           id, ownerUsername);
            }
        } catch (SQLException e) {
            logger.error("Error removing MusicBand with ID {}", id, e);
        }
        return false;
    }

    /**
     * Loads all MusicBands from the database
     */
    public Collection<MusicBand> loadAllMusicBands() {
        Collection<MusicBand> bands = new ArrayList<>();
        String sql = "SELECT * FROM music_bands ORDER BY id";

        try (PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                MusicBand band = createMusicBandFromResultSet(rs);
                if (band != null) {
                    bands.add(band);
                }
            }
            logger.info("Loaded {} MusicBands from database", bands.size());
        } catch (SQLException e) {
            logger.error("Error loading MusicBands from database", e);
        }
        return bands;
    }

    /**
     * Removes all MusicBands owned by a specific user
     */
    public int removeAllByOwner(String ownerUsername) {
        String sql = "DELETE FROM music_bands WHERE owner_username = ?";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, ownerUsername);
            int rowsAffected = stmt.executeUpdate();
            logger.info("Removed {} MusicBands owned by user '{}'", rowsAffected, ownerUsername);
            return rowsAffected;
        } catch (SQLException e) {
            logger.error("Error removing MusicBands owned by user '{}'", ownerUsername, e);
        }
        return 0;
    }

    /**
     * Creates a MusicBand object from ResultSet
     */
    private MusicBand createMusicBandFromResultSet(ResultSet rs) throws SQLException {
        try {
            int id = rs.getInt("id");
            String name = rs.getString("name");
            double x = rs.getDouble("coordinates_x");
            int y = rs.getInt("coordinates_y");
            Coordinates coordinates = new Coordinates(x, y);
            LocalDateTime creationDate = rs.getTimestamp("creation_date").toLocalDateTime();
            int numberOfParticipants = rs.getInt("number_of_participants");
            
            Date establishmentDate = null;
            java.sql.Date sqlDate = rs.getDate("establishment_date");
            if (sqlDate != null) {
                establishmentDate = new Date(sqlDate.getTime());
            }
            
            MusicGenre genre = MusicGenre.valueOf(rs.getString("genre"));
            String labelName = rs.getString("label_name");
            Integer labelBands = rs.getObject("label_bands", Integer.class);
            Label label = new Label(labelName, labelBands);
            String ownerUsername = rs.getString("owner_username");

            return new MusicBand(id, name, coordinates, creationDate, numberOfParticipants,
                                establishmentDate, genre, label, ownerUsername);
        } catch (Exception e) {
            logger.error("Error creating MusicBand from ResultSet", e);
            return null;
        }
    }

    /**
     * Gets the next available ID (for ID generation)
     */
    public int getNextId() {
        String sql = "SELECT nextval('music_bands_id_seq')";
        
        try (PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            logger.error("Error getting next ID", e);
        }
        return 1;
    }


}