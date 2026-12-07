# SmartLAN – WhatsApp-Style LAN Messenger & File Sharing

A beginner-friendly WhatsApp-inspired LAN desktop application built with Java Swing and TCP sockets. Users can register, log in, exchange one-to-one text messages, send files with captions, view Inbox/Sent records and download received files. It uses only the Java standard library and plain files (no database).

## Requirements
- JDK 11 or newer (uses `Files.writeString` and `Path`)
- Windows for the supplied `.bat` launchers; PowerShell commands below work on Windows.
- Port TCP 9090 available on the server computer.

## Compile
From the SmartLAN project folder:

```powershell
javac -encoding UTF-8 -d out src\*.java
```

## Run on one computer
1. Open PowerShell in the project folder.
2. Start the server: `java -cp out Server`
3. Open another PowerShell window and start the GUI: `java -cp out ClientGUI`
4. Keep Server IP / Host as `127.0.0.1`.
5. Register two accounts, log in as account A, send a file to account B, log out, then log in as B and refresh Inbox.

## Run on two computers over Wi-Fi/LAN
1. Copy the project folder to both computers (or at least the client files and compiled `out` folder to the client computer).
2. On Computer A, run `java -cp out Server`. The server listens on all network interfaces at TCP port 9090.
3. On Computer A, run `ipconfig` and find the active adapter's **IPv4 Address** (for example `192.168.1.20`). Do not use the public IP.
4. Allow inbound TCP 9090 in Windows Defender Firewall on Computer A. In an elevated PowerShell:
   `New-NetFirewallRule -DisplayName "SmartLAN TCP 9090" -Direction Inbound -Protocol TCP -LocalPort 9090 -Action Allow`
5. On Computer B, run `java -cp out ClientGUI`; enter Computer A's IPv4 address in Server IP / Host before registering or logging in.
6. Both computers must be on the same LAN and able to reach each other. Test with:
   `Test-NetConnection 192.168.1.20 -Port 9090`
   Replace the example address with Computer A's IPv4 address.
7. Keep Computer A's server running while clients send/download files. User accounts and received files are stored on Computer A.

## Launch scripts
- `run-server.bat`: compiles the source and starts the server.
- `run-client.bat`: compiles the source and starts the Swing client.

## Storage
- `storage/users.txt`: Base64-encoded name, email, PBKDF2 salt and password hash (not plaintext passwords).
- `storage/transfers.txt`: transfer metadata.\n- `storage/messages.txt`: persisted one-to-one chat messages.
- `storage/received_files/`: binary uploaded files.
- `downloads/`: files downloaded by this client.

Do not delete `storage/` if you want to retain accounts and transfer history. Back it up before moving the server to another computer.

## Java class guide
- `Server`: accepts concurrent TCP connections (one worker thread per client request) and handles protocol commands.
- `Client`: opens TCP connections and implements registration, login, recipient lookup, send, inbox/sent listing and download.
- `ClientGUI`: Swing login/register screens and Chat, Send File, Inbox, Sent tabs.\n- `ChatManager`: persists and retrieves private one-to-one chat history.
- `AuthManager`: validates registration and verifies salted PBKDF2 password hashes.
- `FileManager`: persists transfer metadata and binary files, filters inbox/sent records and authorizes downloads.
- `Transfer`: transfer metadata model.

## TCP diagram-to-code mapping
Java `ServerSocket` construction creates, binds and starts listening internally; Java does not expose separate `bind()` or `listen()` calls in this implementation.

| Diagram operation | Source location |
|---|---|
| SERVER socket() + bind() + listen() | `Server.start()` – `new ServerSocket(PORT, 50, InetAddress.getByName("0.0.0.0"))` |
| SERVER accept() | `Server.start()` – `serverSocket.accept()` |
| SERVER read() | `Server.handle()` – `in.readUTF()` and file receive via `FileManager.saveTransfer()` |
| SERVER write() | `Server.handle()` – `out.write...` and file download stream |
| CLIENT socket() + connect() | `Client.request()` – `new Socket()` and `socket.connect(...)` |
| CLIENT write() | `Client.register/login/sendFile/list/download()` – `out.write...` |
| CLIENT read() | Same methods – `in.read...` |

The source contains explicit `TCP DIAGRAM` comments and terminal log messages for these operations. Chat messages also travel through TCP commands (`SEND_MESSAGE` and `CHAT_HISTORY`); the server validates the logged-in session and stores messages on disk.

## Demo workflow
1. Start server and two client sessions (or log out/in sequentially on one GUI).\n2. Open the Chat tab, enter the other user's registered email, click Open / Refresh Chat, type a message and press Send. Open the same conversation from the other account to see the reply.\n3. Use Send File to share documents/photos/other files; the recipient sees them in Inbox and downloads them.
2. Register `alice@example.com` and `bob@example.com`.
3. Log in as Alice; verify Bob's email; choose a file; optionally add a caption; send.
4. Log out; log in as Bob; refresh Inbox; select the file; download.
5. Show Sent Files from Alice and Inbox from Bob.

## Viva questions and answers
1. **What is SmartLAN?** A WhatsApp-inspired LAN desktop messenger and file-sharing application using Java Swing and TCP sockets.
2. **Why TCP?** TCP provides a reliable, ordered byte stream, suitable for transferring files.
3. **What is a ServerSocket?** A Java socket endpoint that listens for incoming TCP connection requests.
4. **Does Java have explicit `listen()` and `bind()` methods here?** No. The `ServerSocket` constructor performs creation, binding and listening internally.
5. **What does `accept()` do?** It blocks until a client connects, then returns a connected `Socket`.
6. **What is a port?** A numeric endpoint used by TCP to direct traffic to an application; this project uses 9090.
7. **What is a client socket?** A `Socket` used by the client to connect to the server.
8. **Why use threads on the server?** To handle multiple client connections without making other clients wait for a transfer to finish.
9. **Where are users stored?** In `storage/users.txt`.
10. **Are passwords stored as plaintext?** No. A random salt and PBKDF2-HMAC-SHA256 hash are stored.
11. **What is a salt?** Random per-user data added to password hashing so identical passwords do not produce identical hashes.
12. **How is the inbox private?** The server filters inbox entries by recipient email and checks ownership again before downloading.
13. **How is a file transferred?** The client sends metadata followed by the binary bytes over a TCP connection.
14. **Why use `DataInputStream` and `DataOutputStream`?** They provide convenient methods for sending typed protocol values such as UTF strings and lengths.
15. **Why send the file size first?** The receiver knows exactly how many bytes belong to the file and can detect an interrupted transfer.
16. **How is path traversal prevented?** User-provided names are reduced to a filename, sanitized, and resolved under the storage directory.
17. **What happens after logout?** Stored account and transfer data remain on disk; logout only returns the GUI to the login screen.
18. **How do two computers connect?** The client uses the server computer's LAN IPv4 address and TCP port 9090.
19. **What is the role of FileManager?** It saves binary files and transfer records and performs recipient-based filtering and authorization.
20. **What is the role of Swing?** Swing provides the desktop GUI with forms, tabs, tables, dialogs and file chooser.
21. **What is the difference between Inbox and Sent?** Inbox filters by recipient; Sent filters by sender.
22. **What is an IP address?** A network address that identifies a host on an IP network.
23. **What does `flush()` do?** It pushes buffered output bytes to the socket stream.
24. **Why use a UUID for stored filenames?** It avoids collisions when different users upload files with the same original name.
25. **What should be running for LAN transfers?** The server process on the host computer must remain running and port 9090 must be reachable.

## Current scope\n- One-to-one text chat with persistent history; refresh retrieves messages from the server.\n- File attachments are sent using the existing TCP file-transfer workflow and appear in Inbox/Sent.\n- This is a desktop LAN project, not a cloud/mobile WhatsApp clone. It does not yet include voice/video calls, group chats, typing indicators, push notifications or end-to-end encryption.\n\n## Security note
The server issues a random login session token and checks it for inbox, sent, send, recipient lookup, download and logout requests. Download authorization is checked against the recipient recorded for each transfer. This is an educational LAN project, not an internet-facing production service: the simple TCP protocol does not use TLS, so run it only on a trusted network.

## Live terminal activity logs
Both the server terminal and each client terminal print timestamped activity logs. The server shows TCP requests, registration/login/logout, user lookups, chat messages stored, when a recipient opens/refreshes a conversation (message viewed/read), file uploads, Inbox/Sent refreshes, downloads and errors. The client terminal shows TCP sends/receives, message text sent/received, file uploads/downloads and refresh results. Passwords are never printed.

**Note:** In this request/response version, a recipient's terminal prints an incoming message when that recipient opens or refreshes the conversation. It does not yet push messages instantly to an idle client; that requires a persistent connection or polling/notification feature.
