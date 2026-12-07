import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Transfer {
    private final String id, senderEmail, recipientEmail, fileName, storedName, message, timestamp;
    private final long size;
    private String status;

    public Transfer(String id, String senderEmail, String recipientEmail, String fileName,
                    String storedName, long size, String message, String timestamp, String status) {
        this.id = id; this.senderEmail = senderEmail; this.recipientEmail = recipientEmail;
        this.fileName = fileName; this.storedName = storedName; this.size = size;
        this.message = message; this.timestamp = timestamp; this.status = status;
    }
    public String getId() { return id; }
    public String getSenderEmail() { return senderEmail; }
    public String getRecipientEmail() { return recipientEmail; }
    public String getFileName() { return fileName; }
    public String getStoredName() { return storedName; }
    public long getSize() { return size; }
    public String getMessage() { return message; }
    public String getTimestamp() { return timestamp; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public static String now() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
}
