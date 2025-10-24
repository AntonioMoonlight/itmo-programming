package server;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import server.network.Server;
import server.command.*;
import server.database.DatabaseConnection;
import server.database.UserDAO;
import server.database.MusicBandDAO;
import server.auth.AuthenticationService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;

public class ServerMain {
    private static final Logger logger = LogManager.getLogger(ServerMain.class);
    private static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port number: " + args[0]);
                System.err.println("Usage: java ServerMain [port]");
                System.exit(1);
            }
        }

        String dbUsername = null;
        String dbPassword = null;
        String dbHost = null;
        String dbName = null;
        
        try {
            Path configPath = java.nio.file.Paths.get("dbconfig");
            if (Files.exists(configPath)) {
                List<String> lines = java.nio.file.Files.readAllLines(configPath);
                if (lines.size() >= 4) {
                    dbUsername = lines.get(0).trim();
                    dbPassword = lines.get(1).trim();
                    dbHost = lines.get(2).trim();
                    dbName = lines.get(3).trim();
                    logger.info("Database configuration loaded from dbconfig file");
                } else {
                    logger.warn("dbconfig file exists but doesn't have 4 lines");
                }
            } else {
                logger.info("No dbconfig file found, will prompt for database credentials");
            }
        } catch (IOException e) {
            logger.warn("Failed to read dbconfig file: {}", e.getMessage());
        }
        
        if (dbUsername == null) dbUsername = System.getenv("DB_USER");
        if (dbPassword == null) dbPassword = System.getenv("DB_PASSWORD");
        if (dbHost == null) dbHost = System.getenv("DB_HOST");
        if (dbName == null) dbName = System.getenv("DB_NAME");
        
        if (dbUsername == null || dbPassword == null || dbHost == null || dbName == null) {
            try (Scanner scanner = new Scanner(System.in)) {
                if (dbUsername == null) {
                    System.out.print("Enter database username: ");
                    dbUsername = scanner.nextLine();
                }
                if (dbPassword == null) {
                    System.out.print("Enter database password: ");
                    dbPassword = scanner.nextLine();
                }
                if (dbHost == null) {
                    System.out.print("Enter database host (default: localhost): ");
                    dbHost = scanner.nextLine();
                    if (dbHost.trim().isEmpty()) {
                        dbHost = "localhost";
                    }
                }
                if (dbName == null) {
                    System.out.print("Enter database name (default: postgres): ");
                    dbName = scanner.nextLine();
                    if (dbName.trim().isEmpty()) {
                        dbName = "postgres";
                    }
                }
            }
        }

        try {
            logger.info("Connecting to database at {}:{}/{}", dbHost, 5432, dbName);
            final DatabaseConnection dbConnection = new DatabaseConnection(dbUsername, dbPassword, dbHost, dbName);
            dbConnection.connect();
            
            if (!dbConnection.isConnected()) {
                throw new SQLException("Database connection verification failed");
            }
            logger.info("Database connection established and verified successfully");
            
            UserDAO userDAO = new UserDAO(dbConnection.getConnection());
            MusicBandDAO musicBandDAO = new MusicBandDAO(dbConnection.getConnection());
            
            AuthenticationService authService = new AuthenticationService(userDAO);
            CollectionManager collectionManager = new CollectionManager(musicBandDAO);
            CommandManager commandManager = new CommandManager();

            registerCommands(commandManager, collectionManager, authService);

            try {
                List<String> messages = collectionManager.initFromDatabase();
                logger.info("Collection loaded with {} items from database", collectionManager.getDeque().size());
                messages.forEach(msg -> logger.debug("Collection init: {}", msg));
                
                if (collectionManager.getDeque().isEmpty()) {
                    logger.info("Collection is empty - ready for new data");
                }
            } catch (Exception e) {
                logger.error("Failed to load collection from database", e);
                throw new RuntimeException("Database initialization failed", e);
            }

            Server server = new Server(port, commandManager, collectionManager, authService);
            
            commandManager.register(new ExecuteScript(server.getRequestProcessor()));
            
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                logger.info("Shutting down server...");
                server.stop();
                dbConnection.close();
                logger.info("Database connection closed");
            }));

            logger.info("Starting server on port {}", port);
            server.start();
            
        } catch (SQLException e) {
            logger.error("Database connection failed", e);
            System.err.println("Database connection failed: " + e.getMessage());
            System.exit(1);
        } catch (IOException e) {
            logger.error("Failed to start server", e);
            System.err.println("Failed to start server: " + e.getMessage());
            System.exit(1);
        } catch (Exception e) {
            logger.error("Unexpected error", e);
            System.err.println("Unexpected error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void registerCommands(CommandManager commandManager, CollectionManager collectionManager,
                                       AuthenticationService authService) {
        
        // Authentication commands
        commandManager.register(new Login(authService));
        commandManager.register(new Register(authService));
        
        // Regular commands
        commandManager.register(new Help(commandManager));
        commandManager.register(new History(commandManager));
        commandManager.register(new Show(collectionManager));
        commandManager.register(new Add(collectionManager));
        commandManager.register(new RemoveById(collectionManager));
        commandManager.register(new UpdateById(collectionManager));
        commandManager.register(new Clear(collectionManager));
        commandManager.register(new Head(collectionManager));
        commandManager.register(new RemoveLower(collectionManager));
        commandManager.register(new SumOfNumberOfParticipants(collectionManager));
        commandManager.register(new CountByLabel(collectionManager));
        commandManager.register(new FilterLessThanGenre(collectionManager));
        commandManager.register(new Info(collectionManager));
    }
}