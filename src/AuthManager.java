import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;

public class AuthManager {
    private final Path usersFile;
    private final SecureRandom random = new SecureRandom();

    public AuthManager(Path storageDir) throws IOException {
        Files.createDirectories(storageDir);
        usersFile = storageDir.resolve("users.txt");
        if (!Files.exists(usersFile)) Files.createFile(usersFile);
    }

    public synchronized boolean register(String name, String email, char[] password) throws Exception {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (name == null || name.trim().isEmpty() || !normalized.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
                || password == null || password.length < 6) return false;
        if (findByEmail(normalized) != null) return false;
        byte[] salt = new byte[16]; random.nextBytes(salt);
        byte[] hash = hash(password, salt);
        String line = enc(name.trim()) + "|" + normalized + "|" +
                Base64.getEncoder().encodeToString(salt) + "|" + Base64.getEncoder().encodeToString(hash);
        Files.writeString(usersFile, line + System.lineSeparator(), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
        return true;
    }

    public synchronized User authenticate(String email, char[] password) throws Exception {
        User user = findByEmail(email.trim().toLowerCase(Locale.ROOT));
        if (user == null) return null;
        byte[] actual = hash(password, user.salt);
        return MessageDigest.isEqual(actual, user.hash) ? user : null;
    }

    public synchronized User findByEmail(String email) throws IOException {
        for (String line : Files.readAllLines(usersFile, StandardCharsets.UTF_8)) {
            String[] p = line.split("\\|", -1);
            if (p.length == 4 && p[1].equalsIgnoreCase(email)) {
                return new User(dec(p[0]), p[1], Base64.getDecoder().decode(p[2]), Base64.getDecoder().decode(p[3]));
            }
        }
        return null;
    }

    private byte[] hash(char[] password, byte[] salt) throws Exception {
        // PBKDF2WithHmacSHA256 is provided by the Java standard library.
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(password, salt, 120000, 256);
        try {
            return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } finally { spec.clearPassword(); }
    }
    private static String enc(String s) { return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)); }
    private static String dec(String s) { return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8); }

    public static class User {
        public final String name, email; final byte[] salt, hash;
        User(String n, String e, byte[] s, byte[] h) { name=n; email=e; salt=s; hash=h; }
    }
}
