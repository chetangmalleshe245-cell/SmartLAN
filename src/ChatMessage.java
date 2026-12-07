public class ChatMessage {
    private final String id, sender, recipient, message, timestamp;
    public ChatMessage(String id, String sender, String recipient, String message, String timestamp) {
        this.id=id; this.sender=sender; this.recipient=recipient; this.message=message; this.timestamp=timestamp;
    }
    public String getId(){ return id; }
    public String getSender(){ return sender; }
    public String getRecipient(){ return recipient; }
    public String getMessage(){ return message; }
    public String getTimestamp(){ return timestamp; }
}
