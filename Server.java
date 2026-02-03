import java.net.*;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import javax.swing.border.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

/**
 * Server.java
 * Single-client GUI chat server with timestamps and disappearing-message option.
 *
 * Protocol:
 *  - Send message: "MSG|<id>|<content>"
 *  - Delete message: "DEL|<id>"
 *
 * Place chat.png (optional) in same folder for window icon.
 */
public class Server extends JFrame {
    // Networking
    private ServerSocket server;
    private Socket socket;
    private BufferedReader br;
    private PrintWriter out;

    // UI
    private final JLabel heading = new JLabel("Server Area", SwingConstants.CENTER);
    private final JTextArea smsArea = new JTextArea();
    private final JTextField smsinput = new JTextField();
    private final JButton emojiBtn = new JButton("\uD83D\uDE0A"); // 😊
    private final JButton clearBtn = new JButton("Clear Chat");
    private final JButton sendBtn = new JButton("Send");
    private final JCheckBox disappearingCheck = new JCheckBox("Disappearing");
    private final JComboBox<String> disappearOptions = new JComboBox<>(
            new String[]{"5s", "10s", "30s", "60s", "Custom..."});
    private final Font font = new Font("Roboto", Font.PLAIN, 18);

    // Messages storage
    private final List<Message> messages = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, javax.swing.Timer> timers = Collections.synchronizedMap(new HashMap<>());

    // Timestamp formatter
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("hh:mm a");

    public Server() {
        setTitle("Server Messenger");
        setSize(700, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        createGUI();
        handleEvents();

        // Start networking on a background thread so GUI remains responsive
        new Thread(() -> {
            try {
                server = new ServerSocket(7777);
                System.out.println("Server ready. Waiting for connection on port 7777...");
                socket = server.accept();
                System.out.println("Client connected from " + socket.getInetAddress());

                br = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                out = new PrintWriter(socket.getOutputStream(), true);

                startReading();
            } catch (IOException e) {
                e.printStackTrace();
                SwingUtilities.invokeLater(() ->
                    JOptionPane.showMessageDialog(Server.this, "Unable to start server: " + e.getMessage(),
                            "Network Error", JOptionPane.ERROR_MESSAGE)
                );
                System.exit(1);
            }
        }).start();
    }

    private void createGUI() {
        // Window icon (optional)
        try {
            ImageIcon icon = new ImageIcon("ChatApp.png");
            if (icon.getImageLoadStatus() == MediaTracker.COMPLETE) {
                setIconImage(icon.getImage());
            }
        } catch (Exception ex) {
            // ignore
        }

        heading.setFont(font.deriveFont(Font.BOLD, 22f));
        heading.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        heading.setForeground(Color.WHITE);

        smsArea.setFont(font);
        smsArea.setEditable(false);
        smsArea.setLineWrap(true);
        smsArea.setWrapStyleWord(true);
        smsArea.setMargin(new Insets(10, 10, 10, 10));
        smsArea.setBackground(new Color(255,255,255,230));
        smsArea.setForeground(Color.DARK_GRAY);

        JScrollPane scroll = new JScrollPane(smsArea);
        scroll.setBorder(new EmptyBorder(8,8,8,8));
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);

        smsinput.setFont(font);
        smsinput.setColumns(10);
        smsinput.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200,200,200), 1, true),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));
        smsinput.setPreferredSize(new Dimension(10, 42));        
        emojiBtn.setFocusPainted(false);
        clearBtn.setFocusPainted(false);
        sendBtn.setFocusPainted(false);
        disappearingCheck.setOpaque(false);
        disappearOptions.setOpaque(false);

        // Bottom controls: emoji + input + right controls
        JPanel bottomPanel = new JPanel(new BorderLayout(8, 8));
        bottomPanel.setOpaque(false);

        JPanel leftControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        leftControls.setOpaque(false);
        leftControls.add(emojiBtn);

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        rightControls.setOpaque(false);
        rightControls.add(disappearingCheck);
        rightControls.add(disappearOptions);
        rightControls.add(clearBtn);
        rightControls.add(sendBtn);

        bottomPanel.add(leftControls, BorderLayout.WEST);
        bottomPanel.add(smsinput, BorderLayout.CENTER);
        bottomPanel.add(rightControls, BorderLayout.EAST);
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));

        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.setOpaque(false);
        topPanel.add(heading, BorderLayout.CENTER);

        JPanel gradientPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g;
                Color c1 = new Color(46, 116, 181);
                Color c2 = new Color(18, 150, 136);
                GradientPaint gp = new GradientPaint(0, 0, c1, 0, getHeight(), c2);
                g2.setPaint(gp);
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        gradientPanel.setLayout(new BorderLayout(12,12));
        gradientPanel.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));

        JPanel chatCard = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(255,255,255,230));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                super.paintComponent(g);
            }
        };
        chatCard.setOpaque(false);
        chatCard.setBorder(new EmptyBorder(12,12,12,12));
        chatCard.add(scroll, BorderLayout.CENTER);

        gradientPanel.add(topPanel, BorderLayout.NORTH);
        gradientPanel.add(chatCard, BorderLayout.CENTER);
        gradientPanel.add(bottomPanel, BorderLayout.SOUTH);

        setContentPane(gradientPanel);
        setVisible(true);
    }

    private void handleEvents() {
        // Send on Enter
        smsinput.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    sendMessage();
                }
            }
        });

        sendBtn.addActionListener(e -> sendMessage());

        clearBtn.addActionListener(e -> {
            // cancel timers and clear storage
            synchronized (timers) {
                for (javax.swing.Timer t : timers.values()) {
                    t.stop();
                }
                timers.clear();
            }
            messages.clear();
            rebuildDisplay();
        });

        // Emoji picker (unicode)
        emojiBtn.addActionListener(e -> {
            String[] emojis = {
                    "\uD83D\uDE00", "\uD83D\uDE02", "\uD83D\uDE0D", "\uD83D\uDE0E",
                    "\uD83D\uDE22", "\uD83D\uDC4D", "\uD83D\uDE4F", "\uD83D\uDD25"
            };
            String emoji = (String) JOptionPane.showInputDialog(
                    Server.this,
                    "Select Emoji",
                    "Emoji Picker",
                    JOptionPane.PLAIN_MESSAGE,
                    null,
                    emojis,
                    emojis[0]
            );
            if (emoji != null) {
                smsinput.setText(smsinput.getText() + emoji);
                smsinput.requestFocus();
            }
        });

        // Disappear options: if Custom selected, prompt for seconds
        disappearOptions.addActionListener(e -> {
            if ("Custom...".equals(disappearOptions.getSelectedItem())) {
                String input = JOptionPane.showInputDialog(Server.this, "Enter duration in seconds:", "Custom duration", JOptionPane.PLAIN_MESSAGE);
                if (input != null) {
                    try {
                        int s = Integer.parseInt(input.trim());
                        if (s <= 0) throw new NumberFormatException();
                        // add custom label to combo box if not already
                        String label = s + "s";
                        boolean found = false;
                        for (int i=0;i<disappearOptions.getItemCount();i++){
                            if (label.equals(disappearOptions.getItemAt(i))) { found = true; break; }
                        }
                        if (!found) {
                            disappearOptions.insertItemAt(label, 0);
                        }
                        disappearOptions.setSelectedItem(label);
                    } catch (NumberFormatException ex) {
                        JOptionPane.showMessageDialog(Server.this, "Please enter a positive integer.", "Invalid", JOptionPane.ERROR_MESSAGE);
                        disappearOptions.setSelectedIndex(0);
                    }
                } else {
                    disappearOptions.setSelectedIndex(0);
                }
            }
        });
    }

    private void sendMessage() {
        if (out == null) {
            // not connected yet
            JOptionPane.showMessageDialog(this, "No client connected yet.", "Info", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String content = smsinput.getText().trim();
        if (content.isEmpty()) return;

        String id = generateId();
        // add locally
        Message msg = new Message(id, "Me", content, new Date());
        messages.add(msg);
        rebuildDisplay();

        // send to other side
        out.println("MSG|" + id + "|" + content);

        // if disappearing enabled, schedule deletion
        if (disappearingCheck.isSelected()) {
            int seconds = getSelectedSeconds();
            if (seconds > 0) {
                scheduleDeletion(id, seconds);
            }
        }

        smsinput.setText("");
        smsinput.requestFocus();

        if ("exit".equalsIgnoreCase(content)) {
            try { smsinput.setEnabled(false); socket.close(); } catch (IOException ex) { ex.printStackTrace(); }
        }
    }

    // schedule deletion both locally and inform remote
    private void scheduleDeletion(String id, int seconds) {
        javax.swing.Timer timer = new javax.swing.Timer(seconds * 1000, e -> {
            // remove local message
            removeMessageById(id);
            // inform remote to delete
            if (out != null) out.println("DEL|" + id);
            // stop and remove timer
            javax.swing.Timer t = timers.remove(id);
            if (t != null) t.stop();
        });
        timer.setRepeats(false);
        timers.put(id, timer);
        timer.start();
    }

    private void removeMessageById(String id) {
        synchronized (messages) {
            Iterator<Message> it = messages.iterator();
            boolean removed = false;
            while (it.hasNext()) {
                Message m = it.next();
                if (m.id.equals(id)) {
                    it.remove();
                    removed = true;
                    break;
                }
            }
            if (removed) rebuildDisplay();
        }
    }

    private int getSelectedSeconds() {
        String sel = (String) disappearOptions.getSelectedItem();
        if (sel == null) return 0;
        try {
            if (sel.endsWith("s")) sel = sel.substring(0, sel.length()-1);
            return Integer.parseInt(sel);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private String generateId() {
        return System.currentTimeMillis() + "-" + new Random().nextInt(1000);
    }

    // Rebuild smsArea content from messages list
    private void rebuildDisplay() {
        SwingUtilities.invokeLater(() -> {
            StringBuilder sb = new StringBuilder();
            synchronized (messages) {
                for (Message m : messages) {
                    String t = timeFmt.format(m.time);
                    sb.append(m.who).append(" (").append(t).append("): ").append(m.text).append("\n");
                }
            }
            smsArea.setText(sb.toString());
            smsArea.setCaretPosition(smsArea.getDocument().getLength());
        });
    }

    private void startReading() {
        Runnable r = () -> {
            try {
                String line;
                while ((line = br.readLine()) != null) {
                    final String in = line;
                    // parse protocol
                    if (in.startsWith("MSG|")) {
                        // MSG|id|content
                        String[] parts = in.split("\\|", 3);
                        if (parts.length >= 3) {
                            String id = parts[1];
                            String content = parts[2];
                            Message m = new Message(id, "Client", content, new Date());
                            messages.add(m);
                            rebuildDisplay();
                        }
                    } else if (in.startsWith("DEL|")) {
                        String[] parts = in.split("\\|", 2);
                        if (parts.length >= 2) {
                            String id = parts[1];
                            // stop any timer for this id (if exists)
                            javax.swing.Timer t = timers.remove(id);
                            if (t != null) t.stop();
                            removeMessageById(id);
                        }
                    } else {
                        // unknown, treat as plain text
                        Message m = new Message(generateId(), "Client", in, new Date());
                        messages.add(m);
                        rebuildDisplay();
                    }
                }
            } catch (IOException e) {
                System.out.println("Connection closed.");
            }
        };
        new Thread(r).start();
    }

    // simple message holder
    static class Message {
        final String id;
        final String who;
        final String text;
        final Date time;
        Message(String id, String who, String text, Date time) {
            this.id = id; this.who = who; this.text = text; this.time = time;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(Server::new);
    }
}
