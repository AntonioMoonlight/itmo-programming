package server.network;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import server.CommandManager;
import server.CollectionManager;
import server.auth.AuthenticationService;
import common.Request;
import common.Response;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Handles client connections and processes requests in a multi-thread
 */
public class Server {
    private static final Logger logger = LogManager.getLogger(Server.class);
    
    private static final int BUFFER_SIZE = 8192;
    private static final int THREADPOOL_SIZE = 10;
    private static final int SELECTOR_TIMEOUT_MS = 1000;
    private static final int ERROR_RETRY_DELAY_MS = 100;
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 5;
    
    private final int port;
    private final RequestProcessor requestProcessor;
    
    private ServerSocketChannel serverChannel;
    private Selector selector;
    private volatile boolean running = false;
    private ExecutorService readThreadPool;

    private final Map<SocketChannel, ClientHandler> clients = new HashMap<>();

    public Server(int port, CommandManager commandManager, CollectionManager collectionManager, AuthenticationService authService) {
        this.port = port;
        this.requestProcessor = new RequestProcessor(commandManager, authService);
    }

    public Server(int port, CommandManager commandManager, CollectionManager collectionManager) {
        this.port = port;
        this.requestProcessor = new RequestProcessor(commandManager, null);
    }

    public void start() throws IOException {
        logger.info("Starting server on port {}", port);
        
        readThreadPool = Executors.newFixedThreadPool(THREADPOOL_SIZE);
        
        selector = Selector.open();
        serverChannel = ServerSocketChannel.open();
        serverChannel.configureBlocking(false);
        serverChannel.bind(new InetSocketAddress(port));
        serverChannel.register(selector, SelectionKey.OP_ACCEPT);
        
        running = true;
        logger.info("Server started successfully on port {}", port);
        
        run();
    }

    private void run() {
        while (running) {
            try {
                int readyChannels = selector.select(SELECTOR_TIMEOUT_MS);
                
                if (readyChannels == 0) {
                    continue;
                }

                Set<SelectionKey> selectedKeys = selector.selectedKeys();
                Iterator<SelectionKey> keyIterator = selectedKeys.iterator();

                while (keyIterator.hasNext()) {
                    SelectionKey key = keyIterator.next();
                    keyIterator.remove();

                    if (!key.isValid()) {
                        continue;
                    }

                    if (key.isAcceptable()) {
                        handleAccept(key);
                    } else if (key.isReadable()) {
                        handleRead(key);
                    } else if (key.isWritable()) {
                        handleWrite(key);
                    }
                }
            } catch (IOException e) {
                logger.error("Error in server main loop", e);
                if (running) {
                    try {
                        Thread.sleep(ERROR_RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
    }

    private void handleAccept(SelectionKey key) throws IOException {
        ServerSocketChannel serverChannel = (ServerSocketChannel) key.channel();
        SocketChannel clientChannel = serverChannel.accept();
        
        if (clientChannel != null) {
            logger.info("New client connected: {}", getClientAddress(clientChannel));
            
            clientChannel.configureBlocking(false);
            SelectionKey clientKey = clientChannel.register(selector, SelectionKey.OP_READ);
            
            ClientHandler clientHandler = new ClientHandler(clientChannel);
            clients.put(clientChannel, clientHandler);
            clientKey.attach(clientHandler);
        }
    }

    private void handleRead(SelectionKey key) {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        ClientHandler clientHandler = (ClientHandler) key.attachment();
        
        readThreadPool.submit(() -> {
            try {
                Request request = clientHandler.readRequest();
                if (request != null && !clientHandler.processingRequest) {
                    clientHandler.processingRequest = true;
                    
                    String clientAddress = getClientAddress(clientChannel);
                    logger.info("Received request: {} from {}", request.getCommandName(), clientAddress);
                    
                    Thread processThread = createRequestProcessingThread(request, clientHandler, key);
                    processThread.start();
                }
            } catch (IOException e) {
                logger.warn("Error reading from client {}: {}", clientChannel, e.getMessage());
                closeClient(clientChannel, key);
            } catch (ClassNotFoundException e) {
                logger.error("Error deserializing request from client {}", clientChannel, e);

                Response errorResponse = new Response(false, "Invalid request format");
                clientHandler.queueResponse(errorResponse);
                synchronized (key) {
                    if (clientHandler.writePending && key.isValid()) {
                        key.interestOps(SelectionKey.OP_WRITE);
                        selector.wakeup();
                    }
                }
            }
        });
    }

    private void handleWrite(SelectionKey key) {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        ClientHandler clientHandler = (ClientHandler) key.attachment();
        
        if (!clientHandler.canStartWriting()) {
            return;
        }
        
        Thread writeThread = createResponseSendingThread(clientHandler, clientChannel, key);
        writeThread.start();
    }

    /**
     * Safely gets client address for logging purposes
     */
    private String getClientAddress(SocketChannel clientChannel) {
        try {
            return clientChannel.getRemoteAddress().toString();
        } catch (IOException e) {
            return "unknown";
        }
    }

    private void closeClient(SocketChannel clientChannel, SelectionKey key) {
        try {
            String remoteAddress = "unknown";
            try {
                remoteAddress = clientChannel.getRemoteAddress().toString();
            } catch (IOException e) {
            }
            
            logger.info("Closing connection to client: {}", remoteAddress);
            
            clients.remove(clientChannel);
            key.cancel();
            
            if (clientChannel.isOpen()) {
                clientChannel.close();
            }
        } catch (IOException e) {
            logger.error("Error closing client connection", e);
        }
    }

    public void stop() {
        logger.info("Stopping server...");
        running = false;
        
        try {
            if (readThreadPool != null) {
                readThreadPool.shutdown();
                try {
                    if (!readThreadPool.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS,TimeUnit.SECONDS)) {
                        logger.warn("Thread pool did not terminate gracefully, forcing shutdown");
                        readThreadPool.shutdownNow();
                    }
                } catch (InterruptedException e) {
                    logger.warn("Interrupted while waiting for thread pool shutdown");
                    readThreadPool.shutdownNow();
                    Thread.currentThread().interrupt();
                }
            }

            for (SocketChannel client : new ArrayList<>(clients.keySet())) {
                client.close();
            }
            clients.clear();
            
            if (serverChannel != null) {
                serverChannel.close();
            }
            if (selector != null) {
                selector.close();
            }
            logger.info("Server stopped");
        } catch (IOException e) {
            logger.error("Error stopping server", e);
        }
    }

    /**
     * Handles individual client connection state
     */
    private static class ClientHandler {
        private final SocketChannel channel;
        private final ByteBuffer readBuffer = ByteBuffer.allocate(BUFFER_SIZE);
        private final ByteBuffer writeBuffer = ByteBuffer.allocate(BUFFER_SIZE);
        private byte[] pendingData = null;
        private int expectedLength = -1;
        private Response queuedResponse = null;
        private volatile boolean processingRequest = false;
        private volatile boolean writePending = false;
        private volatile boolean isWriting = false;

        public ClientHandler(SocketChannel channel) {
            this.channel = channel;
        }

        public Request readRequest() throws IOException, ClassNotFoundException {
            int bytesRead = channel.read(readBuffer);
            if (bytesRead == -1) {
                throw new IOException("Client disconnected");
            }
            
            if (bytesRead == 0) {
                return null;
            }

            readBuffer.flip();
            
            if (expectedLength == -1 && readBuffer.remaining() >= 4) {
                expectedLength = readBuffer.getInt();
                pendingData = new byte[expectedLength];
            }
            
            if (expectedLength > 0 && pendingData != null) {
                int remaining = Math.min(readBuffer.remaining(), expectedLength - (pendingData.length - expectedLength));
                readBuffer.get(pendingData, pendingData.length - expectedLength, remaining);
                expectedLength -= remaining;
                
                if (expectedLength == 0) {
                    try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(pendingData))) {
                        Request request = (Request) ois.readObject();
                        
                        expectedLength = -1;
                        pendingData = null;
                        readBuffer.clear();
                        
                        return request;
                    }
                }
            }
            
            readBuffer.compact();
            return null;
        }

        public synchronized void queueResponse(Response response) {
            if (this.queuedResponse == null && !writePending) {
                this.queuedResponse = response;
                writePending = true;
            }
        }
        
        /**
         * Atomically check if we can start writing and mark as writing in progress
         */
        public synchronized boolean canStartWriting() {
            if (writePending && queuedResponse != null && !isWriting) {
                isWriting = true; // Mark as writing to prevent multiple threads
                return true;
            }
            return false;
        }
        
        public synchronized boolean writeResponse() throws IOException {
            if (queuedResponse == null) {
                return true;
            }

            if (writeBuffer.position() == 0) {
                try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
                     ObjectOutputStream oos = new ObjectOutputStream(baos)) {
                    
                    oos.writeObject(queuedResponse);
                    oos.flush();
                    
                    byte[] data = baos.toByteArray();
                    writeBuffer.putInt(data.length); // prefix
                    writeBuffer.put(data);
                    writeBuffer.flip();
                } catch (IOException e) {
                    throw new IOException("Error serializing response", e);
                }
            }

            channel.write(writeBuffer);
            
            if (!writeBuffer.hasRemaining()) {
                writeBuffer.clear();
                queuedResponse = null;
                writePending = false;
                isWriting = false; // Reset writing flag
                return true;
            }
            
            return false;
        }
    }

    /**
     * Creates a request processing thread with proper naming and daemon status
     */
    private Thread createRequestProcessingThread(Request request, ClientHandler clientHandler, SelectionKey key) {
        Thread thread = new Thread(() -> {
            try {
                Response response = requestProcessor.processRequest(request);
                clientHandler.queueResponse(response);
                
                synchronized (key) {
                    if (clientHandler.writePending && key.isValid()) {
                        key.interestOps(SelectionKey.OP_WRITE);
                        selector.wakeup();
                    }
                }
            } finally {
                clientHandler.processingRequest = false;
            }
        });
        
        thread.setDaemon(true);
        return thread;
    }
    
    /**
     * Creates a response sending thread with proper naming and daemon status
     */
    private Thread createResponseSendingThread(ClientHandler clientHandler, SocketChannel clientChannel, SelectionKey key) {
        Thread thread = new Thread(() -> {
            try {
                boolean writeComplete = clientHandler.writeResponse();
                if (writeComplete) {
                    String remoteAddress = getClientAddress(clientChannel);
                    logger.info("Response sent to {}", remoteAddress);
                    
                    synchronized (key) {
                        if (key.isValid()) {
                            key.interestOps(SelectionKey.OP_READ);
                            selector.wakeup();
                        }
                    }
                }
            } catch (IOException e) {
                logger.warn("Error writing to client {}: {}", getClientAddress(clientChannel), e.getMessage());
                closeClient(clientChannel, key);
            } finally {
                // Ensure isWriting flag is reset even if there's an exception
                synchronized (clientHandler) {
                    clientHandler.isWriting = false;
                }
            }
        });
        
        thread.setDaemon(true);
        return thread;
    }

    public RequestProcessor getRequestProcessor() {
        return requestProcessor;
    }
}