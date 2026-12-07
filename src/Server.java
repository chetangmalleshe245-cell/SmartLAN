import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;

public class Server {
    public static final int PORT = 9090;
    private final AuthManager auth;
    private final FileManager files;
    private final ChatManager chats;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final java.util.concurrent.ConcurrentMap<String, String> sessions = new java.util.concurrent.ConcurrentHashMap<>();

    public Server() throws Exception {
        Path storage = Paths.get("storage");
        auth = new AuthManager(storage);
        files = new FileManager(storage, auth);
        chats = new ChatManager(storage, auth);
    }

    public void start() throws IOException {
        // TCP DIAGRAM: SERVER socket() + bind() + listen()
        // ServerSocket performs socket creation, binding and listening internally.
        try (ServerSocket serverSocket = new ServerSocket(PORT, 50, InetAddress.getByName("0.0.0.0"))) {
            System.out.println("[TCP SERVER] socket() - Server socket created");
            System.out.println("[TCP SERVER] bind() - Port " + PORT + " assigned on all interfaces");
            System.out.println("[TCP SERVER] listen() - Waiting for connections");
            while (true) {
                // TCP DIAGRAM: SERVER accept()
                Socket client = serverSocket.accept();
                System.out.println("[TCP SERVER] accept() - Client connected: " + client.getRemoteSocketAddress());
                pool.submit(() -> handle(client));
            }
        } finally { pool.shutdown(); }
    }

    private static synchronized void log(String level, String message) {
        System.out.println("[" + java.time.LocalDateTime.now().toString().replace('T',' ') + "][SERVER][" + level + "] " + message);
    }

    private void handle(Socket socket) {
        try (Socket s = socket;
             DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()))) {
            // TCP DIAGRAM: SERVER read()
            String command = in.readUTF();
            log("TCP RECEIVE", "read() request=" + command + " from=" + s.getRemoteSocketAddress());
            switch (command) {
                case "REGISTER": {
                    String name=in.readUTF(), email=in.readUTF(), pass=in.readUTF();
                    boolean ok = auth.register(name,email,pass.toCharArray());
                    log("AUTH", "Registration " + (ok ? "successful" : "failed") + " for " + email);
                    // TCP DIAGRAM: SERVER write()
                    out.writeBoolean(ok); out.writeUTF(ok ? "Registration successful." : "Registration failed. Check fields or email already exists.");
                    break;
                }
                case "LOGIN": {
                    String email=in.readUTF(), pass=in.readUTF();
                    AuthManager.User u=auth.authenticate(email,pass.toCharArray());
                    out.writeBoolean(u!=null);
                    out.writeUTF(u==null ? "Invalid email or password." : u.name);
                    log("AUTH", (u==null ? "Login failed" : "Login successful") + " for " + email);
                    if (u != null) {
                        String token = java.util.UUID.randomUUID().toString();
                        sessions.put(token, u.email);
                        out.writeUTF(token);
                    }
                    break;
                }
                case "CHECK_USER": {
                    String token=in.readUTF(), email=in.readUTF();
                    boolean exists=sessions.containsKey(token) && files.recipientExists(email);
                    log("USER LOOKUP", "requested=" + email + " result=" + exists);
                    out.writeBoolean(exists);
                    break;
                }
                case "LOGOUT": {
                    String token=in.readUTF();
                    String loggedOut=sessions.remove(token);
                    log("AUTH", "Logout " + (loggedOut==null ? "for expired session" : "for " + loggedOut));
                    out.writeBoolean(true);
                    break;
                }
                case "SEND_MESSAGE": {
                    String token=in.readUTF(), recipient=in.readUTF(), message=in.readUTF();
                    String sender=sessions.get(token);
                    if(sender==null) { out.writeBoolean(false); out.writeUTF("Please log in again."); break; }
                    try {
                        ChatMessage sent=chats.send(sender,recipient,message);
                        log("MESSAGE SENT", "from=" + sender + " to=" + recipient + " message=\"" + oneLine(message) + "\"");
                        log("MESSAGE STORED", "id=" + sent.getId() + " recipient=" + recipient);
                        out.writeBoolean(true); out.writeUTF(sent.getId()); out.writeUTF(sent.getTimestamp());
                    } catch(IOException ex) { out.writeBoolean(false); out.writeUTF(ex.getMessage()); }
                    break;
                }
                case "CHAT_HISTORY": {
                    String token=in.readUTF(), other=in.readUTF();
                    String user=sessions.get(token);
                    if(user==null) { out.writeInt(0); break; }
                    List<ChatMessage> messages=chats.history(user,other);
                    long incoming=messages.stream().filter(m -> m.getRecipient().equalsIgnoreCase(user)).count();
                    log("CHAT HISTORY", user + " opened conversation with " + other + "; messagesReturned=" + messages.size());
                    log("MESSAGE RECEIVED/READ", user + " viewed " + incoming + " incoming message(s) from " + other);
                    out.writeInt(messages.size());
                    for(ChatMessage m:messages) {
                        out.writeUTF(m.getSender()); out.writeUTF(m.getRecipient());
                        out.writeUTF(m.getMessage()); out.writeUTF(m.getTimestamp());
                    }
                    break;
                }
                case "SEND": {
                    String token=in.readUTF(), recipient=in.readUTF(), name=in.readUTF();
                    String sender=sessions.get(token);
                    long size=in.readLong(); String message=in.readUTF();
                    if (sender==null || auth.findByEmail(recipient)==null || size < 0 || size > 1073741824L) {
                        out.writeBoolean(false); out.writeUTF("Invalid sender, recipient or file size."); break;
                    }
                    out.flush();
                    System.out.println("[TCP SERVER] read() - Receiving file data");
                    Transfer t=files.saveTransfer(sender,recipient,name,size,message,in);
                    log("FILE RECEIVED", "from=" + sender + " to=" + recipient + " name=" + name + " bytes=" + size + " caption=\"" + oneLine(message) + "\"");
                    out.writeBoolean(true); out.writeUTF("File sent successfully. Transfer ID: " + t.getId());
                    break;
                }
                case "INBOX":
                case "SENT": {
                    String token=in.readUTF();
                    String email=sessions.get(token);
                    log("AUTH", command + " requested by " + email);
                    if (email==null) { out.writeInt(0); break; }
                    List<Transfer> list = command.equals("INBOX") ? files.inbox(email) : files.sent(email);
                    log("REFRESH", command + " for " + email + "; records=" + list.size());
                    out.writeInt(list.size());
                    for (Transfer t:list) writeTransfer(out,t);
                    break;
                }
                case "DOWNLOAD": {
                    String token=in.readUTF(), id=in.readUTF();
                    String email=sessions.get(token);
                    Transfer t=email==null ? null : files.authorizedTransfer(id,email);
                    if (t==null) { out.writeBoolean(false); out.writeUTF("Not authorized."); break; }
                    Path path=Paths.get("storage","received_files",t.getStoredName());
                    out.writeBoolean(true); out.writeUTF(t.getFileName()); out.writeLong(t.getSize()); out.flush();
                    try (InputStream fin=files.openFile(t)) {
                        byte[] b=new byte[8192]; int n;
                        while((n=fin.read(b))!=-1) out.write(b,0,n);
                    }
                    out.flush(); files.markDownloaded(id);
                    log("FILE SENT TO CLIENT", "recipient=" + email + " file=" + t.getFileName() + " bytes=" + t.getSize() + " status=Downloaded");
                    return;
                }
                default: out.writeBoolean(false); out.writeUTF("Unknown request.");
            }
            // TCP DIAGRAM: SERVER write()
            out.flush();
            System.out.println("[TCP SERVER] write() - Response sent");
        } catch (Exception e) {
            log("ERROR", "Client " + socket.getRemoteSocketAddress() + " operation failed: " + e.getMessage());
        }
    }
    private static String oneLine(String value) {
        if (value == null) return "";
        String cleaned=value.replace('\n',' ').replace('\r',' ');
        return cleaned.length()>120 ? cleaned.substring(0,120)+"..." : cleaned;
    }
    private void writeTransfer(DataOutputStream out, Transfer t) throws IOException {
        out.writeUTF(t.getId()); out.writeUTF(t.getSenderEmail()); out.writeUTF(t.getRecipientEmail());
        out.writeUTF(t.getFileName()); out.writeLong(t.getSize()); out.writeUTF(t.getMessage());
        out.writeUTF(t.getTimestamp()); out.writeUTF(t.getStatus());
    }
    public static void main(String[] args) {
        try { System.out.println("===================================================="); System.out.println(" SmartLAN TCP SERVER - LIVE ACTIVITY CONSOLE"); System.out.println(" Listening on port " + PORT); System.out.println("===================================================="); new Server().start(); }
        catch (Exception e) { System.err.println("Server error: " + e.getMessage()); e.printStackTrace(); }
    }
}
