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

        // Get database credentials from user input or environment
        String dbUsername = System.getenv("DB_USER");
        String dbPassword = System.getenv("DB_PASSWORD");
        String dbHost = System.getenv("DB_HOST");
        String dbName = System.getenv("DB_NAME");
        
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
            // Initialize database connection
            DatabaseConnection dbConnection = new DatabaseConnection(dbUsername, dbPassword, dbHost, dbName);
            dbConnection.connect();
            logger.info("Database connection established successfully");
            
            // Initialize DAOs
            UserDAO userDAO = new UserDAO(dbConnection.getConnection());
            MusicBandDAO musicBandDAO = new MusicBandDAO(dbConnection.getConnection());
            
            // Initialize services
            AuthenticationService authService = new AuthenticationService(userDAO);
            CollectionManager collectionManager = new CollectionManager(musicBandDAO);
            CommandManager commandManager = new CommandManager();

            // Register commands with authentication support
            registerCommands(commandManager, collectionManager, authService);

            // Load existing data from database
            List<String> messages = collectionManager.initFromDatabase();
            logger.info("Collection loaded with {} items from database", collectionManager.getDeque().size());
            messages.forEach(msg -> logger.info("Collection init: {}", msg));

            // Initialize server with authentication
            Server server = new Server(port, commandManager, collectionManager, authService);
            
            // Add ExecuteScript command
            commandManager.register(new ExecuteScript(server.getRequestProcessor()));
            
            // Shutdown hook - no file saving needed, data is in database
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
        
        // All commands require authentication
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
        // Note: Save command removed since we use database instead of files
        // Note: Register and Login commands removed - handled only for initial authentication
    }
}