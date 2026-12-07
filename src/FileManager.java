import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class FileManager {
    private final Path storage, received, transfersFile;
    private final AuthManager auth;

    public FileManager(Path storageDir, AuthManager auth) throws IOException {
        storage = storageDir; received = storage.resolve("received_files");
        Files.createDirectories(received);
        transfersFile = storage.resolve("transfers.txt");
        if (!Files.exists(transfersFile)) Files.createFile(transfersFile);
        this.auth = auth;
    }

    public synchronized Transfer saveTransfer(String sender, String recipient, String originalName,
            long size, String message, InputStream input) throws IOException {
        if (auth.findByEmail(recipient) == null) throw new IOException("Recipient is not registered.");
        String safeName = Paths.get(originalName).getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
        String id = UUID.randomUUID().toString();
        String stored = id + "_" + safeName;
        Path destination = received.resolve(stored).normalize();
        if (!destination.startsWith(received)) throw new IOException("Invalid filename.");
        try (OutputStream out = Files.newOutputStream(destination)) {
            byte[] buffer = new byte[8192]; int n; long total = 0;
            // Read exactly the declared file length; the TCP connection stays open for the response.
            while (total < size) {
                n = input.read(buffer, 0, (int)Math.min(buffer.length, size - total));
                if (n < 0) throw new IOException("File transfer ended unexpectedly.");
                out.write(buffer, 0, n);
                total += n;
            }
        } catch (IOException e) { Files.deleteIfExists(destination); throw e; }
        Transfer t = new Transfer(id, sender, recipient, safeName, stored, size, message,
                Transfer.now(), "Pending");
        append(t);
        return t;
    }

    private void append(Transfer t) throws IOException {
        String line = String.join("|", t.getId(), enc(t.getSenderEmail()), enc(t.getRecipientEmail()),
                enc(t.getFileName()), t.getStoredName(), Long.toString(t.getSize()),
                enc(t.getMessage()), enc(t.getTimestamp()), enc(t.getStatus()));
        Files.writeString(transfersFile, line + System.lineSeparator(), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    public synchronized List<Transfer> inbox(String email) throws IOException {
        List<Transfer> result = new ArrayList<>();
        for (Transfer t : all()) if (t.getRecipientEmail().equalsIgnoreCase(email)) result.add(t);
        result.sort(Comparator.comparing(Transfer::getTimestamp).reversed());
        return result;
    }
    public synchronized List<Transfer> sent(String email) throws IOException {
        List<Transfer> result = new ArrayList<>();
        for (Transfer t : all()) if (t.getSenderEmail().equalsIgnoreCase(email)) result.add(t);
        result.sort(Comparator.comparing(Transfer::getTimestamp).reversed());
        return result;
    }
    public synchronized Transfer authorizedTransfer(String id, String recipient) throws IOException {
        for (Transfer t : all())
            if (t.getId().equals(id) && t.getRecipientEmail().equalsIgnoreCase(recipient)) return t;
        return null;
    }
    public synchronized InputStream openFile(Transfer t) throws IOException {
        Path p = received.resolve(t.getStoredName()).normalize();
        if (!p.startsWith(received) || !Files.isRegularFile(p)) throw new IOException("Stored file not found.");
        return Files.newInputStream(p);
    }
    public synchronized void markDownloaded(String id) throws IOException {
        List<Transfer> items = all();
        Files.writeString(transfersFile, "", StandardCharsets.UTF_8);
        for (Transfer t : items) {
            if (t.getId().equals(id)) t.setStatus("Downloaded");
            append(t);
        }
    }
    public synchronized boolean recipientExists(String email) throws IOException { return auth.findByEmail(email) != null; }

    private List<Transfer> all() throws IOException {
        List<Transfer> result = new ArrayList<>();
        for (String line : Files.readAllLines(transfersFile, StandardCharsets.UTF_8)) {
            String[] p = line.split("\\|", -1);
            if (p.length != 9) continue;
            try {
                result.add(new Transfer(p[0], dec(p[1]), dec(p[2]), dec(p[3]), p[4],
                        Long.parseLong(p[5]), dec(p[6]), dec(p[7]), dec(p[8])));
            } catch (RuntimeException ignored) { }
        }
        return result;
    }
    private static String enc(String s) { return Base64.getEncoder().encodeToString((s == null ? "" : s).getBytes(StandardCharsets.UTF_8)); }
    private static String dec(String s) { return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8); }
}
