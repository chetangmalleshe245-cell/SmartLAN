import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;

public class Client {
    private String host;
    private int port = Server.PORT;
    private String sessionToken;
    public Client(String host) { this.host = host == null || host.trim().isEmpty() ? "127.0.0.1" : host.trim(); }
    private static void log(String action, String details) {
        System.out.println("[" + java.time.LocalDateTime.now().toString().replace('T',' ') + "][CLIENT][" + action + "] " + details);
    }

    private interface Request<T> { T run(DataInputStream in, DataOutputStream out) throws Exception; }
    private <T> T request(Request<T> action) throws Exception {
        // TCP DIAGRAM: CLIENT socket() + connect()
        System.out.println("[TCP CLIENT] socket() - Creating client socket");
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 5000);
            System.out.println("[TCP CLIENT] connect() - Connected to " + host + ":" + port);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            return action.run(in,out);
        }
    }
    public boolean register(String name,String email,String password) throws Exception {
        return request((in,out)->{
            // TCP DIAGRAM: CLIENT write()
            System.out.println("[TCP CLIENT] write() - Sending registration");
            out.writeUTF("REGISTER"); out.writeUTF(name); out.writeUTF(email); out.writeUTF(password); out.flush();
            // TCP DIAGRAM: CLIENT read()
            System.out.println("[TCP CLIENT] read() - Reading registration response");
            boolean ok=in.readBoolean(); String msg=in.readUTF();
            log("REGISTER RESULT", msg);
            if(!ok) throw new IOException(msg); return ok;
        });
    }
    public String login(String email,String password) throws Exception {
        return request((in,out)->{
            // TCP DIAGRAM: CLIENT write()
            System.out.println("[TCP CLIENT] write() - Sending login request");
            out.writeUTF("LOGIN"); out.writeUTF(email); out.writeUTF(password); out.flush();
            // TCP DIAGRAM: CLIENT read()
            System.out.println("[TCP CLIENT] read() - Reading login response");
            boolean ok=in.readBoolean(); String name=in.readUTF(); if(!ok) throw new IOException(name);
            sessionToken=in.readUTF(); log("LOGIN", "Logged in as " + email); return name;
        });
    }
    public boolean checkUser(String email) throws Exception {
        return request((in,out)->{ out.writeUTF("CHECK_USER"); out.writeUTF(sessionToken); out.writeUTF(email); out.flush(); boolean found=in.readBoolean(); log("USER LOOKUP", email + " exists=" + found); return found; });
    }
    public String sendFile(String sender,String recipient,Path file,String message) throws Exception {
        return request((in,out)->{
            long size=Files.size(file);
            out.writeUTF("SEND"); out.writeUTF(sessionToken); out.writeUTF(recipient); out.writeUTF(file.getFileName().toString());
            out.writeLong(size); out.writeUTF(message == null ? "" : message); out.flush();
            // TCP DIAGRAM: CLIENT write() - Stream binary file bytes to server.
            log("TCP SEND", "write() uploading file=" + file.getFileName() + " bytes=" + size + " recipient=" + recipient);
            try(InputStream fin=Files.newInputStream(file)) {
                byte[] b=new byte[8192]; int n; while((n=fin.read(b))!=-1) out.write(b,0,n);
            }
            out.flush();
            // TCP DIAGRAM: CLIENT read()
            System.out.println("[TCP CLIENT] read() - Reading transfer result");
            boolean ok=in.readBoolean(); String result=in.readUTF();
            if(!ok) throw new IOException(result);
            log("FILE SENT", file.getFileName() + " -> " + recipient + "; " + result); return result;
        });
    }
    public List<Transfer> list(String command,String email) throws Exception {
        return request((in,out)->{
            out.writeUTF(command); out.writeUTF(sessionToken); out.flush();
            // TCP DIAGRAM: CLIENT read()
            int count=in.readInt(); log("TCP RECEIVE", command + " response contains " + count + " file record(s)"); List<Transfer> list=new ArrayList<>();
            for(int i=0;i<count;i++) list.add(new Transfer(in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),
                    "",in.readLong(),in.readUTF(),in.readUTF(),in.readUTF()));
            return list;
        });
    }
    public void sendMessage(String recipient,String message) throws Exception {
        request((in,out)->{
            log("TCP SEND", "write() chat message to=" + recipient + " text=\"" + oneLine(message) + "\"");
            out.writeUTF("SEND_MESSAGE"); out.writeUTF(sessionToken); out.writeUTF(recipient); out.writeUTF(message); out.flush();
            System.out.println("[TCP CLIENT] read() - Reading chat acknowledgement");
            if(!in.readBoolean()) throw new IOException(in.readUTF());
            in.readUTF(); String sentAt=in.readUTF();
            log("MESSAGE SENT", "to=" + recipient + " at=" + sentAt + " text=\"" + oneLine(message) + "\""); return null;
        });
    }
    public List<ChatMessage> chatHistory(String other) throws Exception {
        return request((in,out)->{
            out.writeUTF("CHAT_HISTORY"); out.writeUTF(sessionToken); out.writeUTF(other); out.flush();
            int count=in.readInt(); List<ChatMessage> messages=new ArrayList<>();
            for(int i=0;i<count;i++) {
                ChatMessage m=new ChatMessage("",in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF());
                messages.add(m);
                log("MESSAGE RECEIVED", "from=" + m.getSender() + " to=" + m.getRecipient() + " at=" + m.getTimestamp() + " text=\"" + oneLine(m.getMessage()) + "\"");
            }
            log("CHAT REFRESH", "Conversation with " + other + "; messages=" + count);
            return messages;
        });
    }
    public void logout() throws Exception {
        if (sessionToken == null) return;
        request((in,out)->{ out.writeUTF("LOGOUT"); out.writeUTF(sessionToken); out.flush(); boolean ok=in.readBoolean(); log("LOGOUT", "Server logout acknowledgement=" + ok); return ok; });
        sessionToken=null;
    }
    public Path download(String email,Transfer t) throws Exception {
        return request((in,out)->{
            out.writeUTF("DOWNLOAD"); out.writeUTF(sessionToken); out.writeUTF(t.getId()); out.flush();
            // TCP DIAGRAM: CLIENT read() - Receive authorization and file bytes.
            log("TCP RECEIVE", "read() receiving downloaded file metadata and bytes");
            if(!in.readBoolean()) throw new IOException(in.readUTF());
            String name=in.readUTF(); long size=in.readLong();
            Path dir=Paths.get("downloads"); Files.createDirectories(dir);
            String safe=Paths.get(name).getFileName().toString().replaceAll("[^A-Za-z0-9._-]","_");
            Path target=dir.resolve(System.currentTimeMillis()+"_"+safe).normalize();
            try(OutputStream fout=Files.newOutputStream(target)) {
                byte[] b=new byte[8192]; long remaining=size;
                while(remaining>0) {
                    int n=in.read(b,0,(int)Math.min(b.length,remaining));
                    if(n<0) throw new EOFException("Download interrupted.");
                    fout.write(b,0,n); remaining-=n;
                }
            } catch(Exception e) { Files.deleteIfExists(target); throw e; }
            log("FILE RECEIVED", "Downloaded " + name + " (" + size + " bytes) to " + target.toAbsolutePath());
            return target;
        });
    }
    private static String oneLine(String value) {
        if(value==null) return "";
        String cleaned=value.replace('\n',' ').replace('\r',' ');
        return cleaned.length()>120 ? cleaned.substring(0,120)+"..." : cleaned;
    }
}
