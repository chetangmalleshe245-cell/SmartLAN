import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

public class ChatManager {
    private final Path messagesFile;
    private final AuthManager auth;
    public ChatManager(Path storage, AuthManager auth) throws IOException {
        this.messagesFile=storage.resolve("messages.txt");
        if(!Files.exists(messagesFile)) Files.createFile(messagesFile);
        this.auth=auth;
    }
    public synchronized ChatMessage send(String sender, String recipient, String message) throws IOException {
        if(auth.findByEmail(recipient)==null) throw new IOException("Recipient not found.");
        if(message==null || message.trim().isEmpty()) throw new IOException("Message cannot be empty.");
        if(message.length()>4000) throw new IOException("Message is too long (maximum 4000 characters).");
        ChatMessage m=new ChatMessage(UUID.randomUUID().toString(),sender,recipient,message,Transfer.now());
        String line=String.join("|",m.getId(),enc(sender),enc(recipient),enc(message),enc(m.getTimestamp()));
        Files.writeString(messagesFile,line+System.lineSeparator(),StandardCharsets.UTF_8,StandardOpenOption.APPEND);
        return m;
    }
    public synchronized List<ChatMessage> history(String user, String other) throws IOException {
        List<ChatMessage> result=new ArrayList<>();
        for(String line:Files.readAllLines(messagesFile,StandardCharsets.UTF_8)){
            String[] p=line.split("\\|",-1);
            if(p.length!=5) continue;
            try {
                String from=dec(p[1]), to=dec(p[2]);
                if((from.equalsIgnoreCase(user)&&to.equalsIgnoreCase(other)) ||
                   (from.equalsIgnoreCase(other)&&to.equalsIgnoreCase(user)))
                    result.add(new ChatMessage(p[0],from,to,dec(p[3]),dec(p[4])));
            } catch(IllegalArgumentException ignored) {}
        }
        result.sort(Comparator.comparing(ChatMessage::getTimestamp));
        return result;
    }
    private static String enc(String s){return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
    private static String dec(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
}
