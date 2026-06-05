import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class RailwayServer {
    private static final int PORT = 3000;
    private static final List<HttpExchange> clients = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);

        // Handler for home page
        server.createContext("/", new FileHandler("index.html"));
        server.createContext("/admin", new FileHandler("admin.html"));
        server.createContext("/client", new FileHandler("client.html"));
        server.createContext("/style.css", new FileHandler("style.css"));

        // Servlet-like Message Broadcast Endpoint
        server.createContext("/api/broadcast", new BroadcastHandler());

        // Real-time Event Stream (SSE)
        server.createContext("/api/events", new EventHandler());

        server.setExecutor(null); // creates a default executor
        System.out.println("-------------------------------------------");
        System.out.println("  RAILWAY MESSAGING SYSTEM STARTED");
        System.out.println("  Control Portal: http://localhost:" + PORT + "/admin");
        System.out.println("  Station Display: http://localhost:" + PORT + "/client");
        System.out.println("-------------------------------------------");
        server.start();
    }

    static class FileHandler implements HttpHandler {
        private final String fileName;
        public FileHandler(String fileName) { this.fileName = fileName; }

        @Override
        public void handle(HttpExchange t) throws IOException {
            File file = new File(fileName);
            if (!file.exists()) {
                String error = "404 Not Found";
                t.sendResponseHeaders(404, error.length());
                OutputStream os = t.getResponseBody();
                os.write(error.getBytes());
                os.close();
                return;
            }

            byte[] response = Files.readAllBytes(file.toPath());
            String contentType = "text/html";
            if (fileName.endsWith(".css")) contentType = "text/css";
            
            t.getResponseHeaders().set("Content-Type", contentType);
            t.sendResponseHeaders(200, response.length);
            OutputStream os = t.getResponseBody();
            os.write(response);
            os.close();
        }
    }

    static class BroadcastHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange t) throws IOException {
            if (!"POST".equalsIgnoreCase(t.getRequestMethod())) {
                t.sendResponseHeaders(405, -1);
                return;
            }

            InputStreamReader isr = new InputStreamReader(t.getRequestBody(), StandardCharsets.UTF_8);
            BufferedReader br = new BufferedReader(isr);
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            
            String payload = sb.toString();
            System.out.println("Broadcasting: " + payload);

            // Send payload to all connected SSE clients
            broadcastToClients(payload);

            String response = "Message Broadcasted Successfully";
            t.sendResponseHeaders(200, response.length());
            OutputStream os = t.getResponseBody();
            os.write(response.getBytes());
            os.close();
        }
    }

    static class EventHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange t) throws IOException {
            t.getResponseHeaders().set("Content-Type", "text/event-stream");
            t.getResponseHeaders().set("Cache-Control", "no-cache");
            t.getResponseHeaders().set("Connection", "keep-alive");
            t.sendResponseHeaders(200, 0);

            clients.add(t);
            System.out.println("New client connected. Total clients: " + clients.size());

            // Handle client disconnection (simple heartbeat or wait)
            // Note: In a production server, we'd handle thread management better.
        }
    }

    private static void broadcastToClients(String message) {
        List<HttpExchange> staleClients = new ArrayList<>();
        for (HttpExchange client : clients) {
            try {
                OutputStream os = client.getResponseBody();
                os.write(("data: " + message + "\n\n").getBytes());
                os.flush();
            } catch (IOException e) {
                staleClients.add(client);
            }
        }
        clients.removeAll(staleClients);
    }
}

