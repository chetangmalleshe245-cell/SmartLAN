import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.nio.file.*;
import java.util.List;

public class ClientGUI extends JFrame {
    private JTextField host = new JTextField("127.0.0.1", 14);
    private Client client;
    private String email, displayName;
    private JLabel status = new JLabel("Not connected");
    private DefaultTableModel inboxModel, sentModel;
    private JTable inboxTable, sentTable;
    private List<Transfer> inboxItems = java.util.Collections.emptyList();

    public ClientGUI() {
        super("SmartLAN - LAN Messenger & File Sharing");
        setDefaultCloseOperation(EXIT_ON_CLOSE); setSize(850,600); setLocationRelativeTo(null);
        showLogin();
    }
    private JPanel base(String title) {
        JPanel p=new JPanel(new BorderLayout(12,12)); p.setBorder(BorderFactory.createEmptyBorder(18,18,18,18));
        JLabel heading=new JLabel(title); heading.setFont(new Font("SansSerif",Font.BOLD,22)); p.add(heading,BorderLayout.NORTH); return p;
    }
    private void showLogin() {
        JPanel p=base("SmartLAN | Login");
        JPanel form=new JPanel(new GridLayout(0,2,8,8));
        JTextField e=new JTextField(), h=host;
        JPasswordField pw=new JPasswordField();
        form.add(new JLabel("Server IP / Host")); form.add(h);
        form.add(new JLabel("Email")); form.add(e);
        form.add(new JLabel("Password")); form.add(pw);
        JButton login=new JButton("Login"), register=new JButton("Register");
        JPanel actions=new JPanel(); actions.add(login); actions.add(register);
        p.add(form,BorderLayout.CENTER); p.add(actions,BorderLayout.SOUTH);
        login.addActionListener(ev->{
            try { client=new Client(host.getText()); email=e.getText().trim(); displayName=client.login(email,new String(pw.getPassword())); showDashboard(); }
            catch(Exception ex){ error(ex.getMessage()); }
        });
        register.addActionListener(ev->showRegister());
        setContentPane(p); revalidate(); repaint();
    }
    private void showRegister() {
        JPanel p=base("SmartLAN | Create account");
        JPanel form=new JPanel(new GridLayout(0,2,8,8));
        JTextField name=new JTextField(), e=new JTextField();
        JPasswordField pw=new JPasswordField(), confirm=new JPasswordField();
        form.add(new JLabel("Server IP / Host")); form.add(host);
        form.add(new JLabel("Full name")); form.add(name);
        form.add(new JLabel("Email")); form.add(e);
        form.add(new JLabel("Password (min 6 characters)")); form.add(pw);
        form.add(new JLabel("Confirm password")); form.add(confirm);
        JButton create=new JButton("Create account"), back=new JButton("Back");
        JPanel buttons=new JPanel(); buttons.add(create); buttons.add(back);
        p.add(form,BorderLayout.CENTER); p.add(buttons,BorderLayout.SOUTH);
        create.addActionListener(ev->{
            if(!java.util.Arrays.equals(pw.getPassword(),confirm.getPassword())) { error("Passwords do not match."); return; }
            try { new Client(host.getText()).register(name.getText(),e.getText(),new String(pw.getPassword())); JOptionPane.showMessageDialog(this,"Registration successful. Please log in."); showLogin(); }
            catch(Exception ex){ error(ex.getMessage()); }
        });
        back.addActionListener(ev->showLogin()); setContentPane(p); revalidate(); repaint();
    }
    private void showDashboard() {
        JPanel p=base("Welcome, "+displayName+" ("+email+")");
        JPanel top=new JPanel(new BorderLayout()); status.setText("Connected to "+host.getText()+":"+Server.PORT); top.add(status,BorderLayout.WEST);
        JButton refresh=new JButton("Refresh"), logout=new JButton("Logout");
        JPanel right=new JPanel(); right.add(refresh); right.add(logout); top.add(right,BorderLayout.EAST);
        p.add(top,BorderLayout.SOUTH);
        JTabbedPane tabs=new JTabbedPane();
        tabs.addTab("Chat",chatPanel());
        tabs.addTab("Send File",sendPanel());
        tabs.addTab("Inbox",inboxPanel());
        tabs.addTab("Sent Files",sentPanel());
        p.add(tabs,BorderLayout.CENTER);
        refresh.addActionListener(ev->{loadInbox();loadSent();});
        logout.addActionListener(ev->{try{client.logout();}catch(Exception ignored){} email=null;displayName=null;showLogin();});
        setContentPane(p); revalidate(); repaint(); loadInbox(); loadSent();
    }
    private JPanel chatPanel() {
        JPanel p=new JPanel(new BorderLayout(8,8));
        JPanel top=new JPanel(new BorderLayout(6,6));
        JTextField recipient=new JTextField();
        JButton open=new JButton("Open / Refresh Chat");
        top.add(new JLabel("Chat with (recipient email): "),BorderLayout.WEST);
        top.add(recipient,BorderLayout.CENTER); top.add(open,BorderLayout.EAST);
        JTextArea history=new JTextArea(); history.setEditable(false); history.setLineWrap(true); history.setWrapStyleWord(true);
        history.setFont(new Font("SansSerif",Font.PLAIN,14));
        JTextField message=new JTextField();
        JButton send=new JButton("Send");
        JPanel bottom=new JPanel(new BorderLayout(6,6)); bottom.add(message,BorderLayout.CENTER); bottom.add(send,BorderLayout.EAST);
        p.add(top,BorderLayout.NORTH); p.add(new JScrollPane(history),BorderLayout.CENTER); p.add(bottom,BorderLayout.SOUTH);
        Runnable reload=()->{
            String other=recipient.getText().trim();
            if(other.isEmpty()){error("Enter the recipient email.");return;}
            try {
                List<ChatMessage> items=client.chatHistory(other);
                StringBuilder text=new StringBuilder();
                for(ChatMessage m:items) {
                    String who=m.getSender().equalsIgnoreCase(email)?"You":"Them";
                    text.append("[").append(m.getTimestamp()).append("] ").append(who).append(": ")
                        .append(m.getMessage()).append("\\n\\n");
                }
                history.setText(text.toString()); history.setCaretPosition(history.getDocument().getLength());
            } catch(Exception ex){error(ex.getMessage());}
        };
        open.addActionListener(ev->reload.run());
        send.addActionListener(ev->{
            String other=recipient.getText().trim(), body=message.getText().trim();
            if(other.isEmpty()||body.isEmpty()){error("Enter a recipient and a message.");return;}
            try { client.sendMessage(other,body); message.setText(""); reload.run(); }
            catch(Exception ex){error(ex.getMessage());}
        });
        message.addActionListener(ev->send.doClick());
        return p;
    }
    private JPanel sendPanel() {
        JPanel p=new JPanel(new GridLayout(0,1,8,8)); JTextField recipient=new JTextField(), selected=new JTextField(); selected.setEditable(false);
        JTextField message=new JTextField(); JButton verify=new JButton("Verify recipient"), choose=new JButton("Choose file"), send=new JButton("Send File");
        final Path[] path={null};
        p.add(new JLabel("Recipient email")); p.add(recipient); p.add(verify);
        p.add(new JLabel("Selected file")); p.add(selected); p.add(choose);
        p.add(new JLabel("Optional message")); p.add(message); p.add(send);
        verify.addActionListener(ev->{try{JOptionPane.showMessageDialog(this,client.checkUser(recipient.getText())?"Recipient exists.":"User not found.");}catch(Exception ex){error(ex.getMessage());}});
        choose.addActionListener(ev->{JFileChooser fc=new JFileChooser(); if(fc.showOpenDialog(this)==JFileChooser.APPROVE_OPTION){File f=fc.getSelectedFile();path[0]=f.toPath();selected.setText(f.getName()+" ("+f.length()+" bytes)");}});
        send.addActionListener(ev->{if(path[0]==null){error("Choose a file first.");return;}try{String result=client.sendFile(email,recipient.getText().trim(),path[0],message.getText());JOptionPane.showMessageDialog(this,result);loadSent();}catch(Exception ex){error(ex.getMessage());}});
        return p;
    }
    private JPanel inboxPanel() {
        JPanel p=new JPanel(new BorderLayout(8,8));
        inboxModel=model(); inboxTable=new JTable(inboxModel); p.add(new JScrollPane(inboxTable),BorderLayout.CENTER);
        JButton download=new JButton("Download selected"), refresh=new JButton("Refresh");
        JPanel b=new JPanel();b.add(download);b.add(refresh);p.add(b,BorderLayout.SOUTH);
        download.addActionListener(ev->{int row=inboxTable.getSelectedRow();if(row<0){error("Select a file.");return;}try{Path saved=client.download(email,inboxItems.get(row));JOptionPane.showMessageDialog(this,"Downloaded to "+saved.toAbsolutePath());loadInbox();}catch(Exception ex){error(ex.getMessage());}});
        refresh.addActionListener(ev->loadInbox()); return p;
    }
    private JPanel sentPanel() {
        JPanel p=new JPanel(new BorderLayout());sentModel=model();sentTable=new JTable(sentModel);p.add(new JScrollPane(sentTable),BorderLayout.CENTER);
        JButton refresh=new JButton("Refresh");p.add(refresh,BorderLayout.SOUTH);refresh.addActionListener(ev->loadSent());return p;
    }
    private DefaultTableModel model() { return new DefaultTableModel(new Object[]{"From / To","Filename","Size (bytes)","Message","Date / Time","Status"},0){public boolean isCellEditable(int r,int c){return false;}}; }
    private void loadInbox() {
        try { inboxItems=client.list("INBOX",email); inboxModel.setRowCount(0); for(Transfer t:inboxItems) inboxModel.addRow(new Object[]{t.getSenderEmail(),t.getFileName(),t.getSize(),t.getMessage(),t.getTimestamp(),t.getStatus()}); }
        catch(Exception ex){status.setText("Connection issue: "+ex.getMessage());}
    }
    private void loadSent() {
        try { List<Transfer> items=client.list("SENT",email); sentModel.setRowCount(0); for(Transfer t:items) sentModel.addRow(new Object[]{t.getRecipientEmail(),t.getFileName(),t.getSize(),t.getMessage(),t.getTimestamp(),t.getStatus()}); }
        catch(Exception ex){status.setText("Connection issue: "+ex.getMessage());}
    }
    private void error(String message) { JOptionPane.showMessageDialog(this,message,"SmartLAN",JOptionPane.ERROR_MESSAGE); }
    public static void main(String[] args) { SwingUtilities.invokeLater(()->new ClientGUI().setVisible(true)); }
}
