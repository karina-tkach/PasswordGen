package org.uni;

import javax.swing.*;
import javax.swing.Timer;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.security.SecureRandom;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class VisualPasswordGenerator extends JFrame {

    private static final String VOWELS = "aeiou";
    private static final String CONSONANTS = "bcdfghjklmnpqrstvwxyz";
    private static final int QUEUE_CAPACITY = 20;

    private final BlockingQueue<Character> vowelQueue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final BlockingQueue<Character> consonantQueue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);

    private final DefaultListModel<String> vowelModel = new DefaultListModel<>();
    private final DefaultListModel<String> consonantModel = new DefaultListModel<>();
    private final JList<String> vowelList = new JList<>(vowelModel);
    private final JList<String> consonantList = new JList<>(consonantModel);
    private final JProgressBar vowelBar = new JProgressBar(0, QUEUE_CAPACITY);
    private final JProgressBar consonantBar = new JProgressBar(0, QUEUE_CAPACITY);
    private final JLabel vowelCountLabel = new JLabel("V produced: 0");
    private final JLabel consonantCountLabel = new JLabel("C produced: 0");
    private final JLabel threadsStatusLabel = new JLabel("Threads: stopped");
    private final JTextField passwordField = new JTextField();
    private final JButton generateBtn = new JButton("Generate");
    private final JButton copyBtn = new JButton("Copy");
    private final JButton clearBtn = new JButton("Clear");

    private final AnimationPanel animationPanel = new AnimationPanel();
    private ScheduledExecutorService producerExecutor;
    private volatile boolean producersRunning = false;
    private final AtomicInteger vowelProduced = new AtomicInteger();
    private final AtomicInteger consonantProduced = new AtomicInteger();
    private final SecureRandom rnd = new SecureRandom();

    private final JSlider speedSlider = new JSlider(10, 1000, 100);
    private volatile static int speedMultiplier = 100;

    public VisualPasswordGenerator() {
        super("Visual Password Generator — 1V : 2C");
        initUI();
        attachListeners();
        pack();
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
    }

    private void initUI() {
        setLayout(new BorderLayout(8, 8));
        JPanel topPanel = new JPanel(new BorderLayout(8, 8));
        topPanel.setBorder(BorderFactory.createEmptyBorder(10, 13, 10, 13));
        setPreferredSize(new Dimension(1250, 750));
        setResizable(false);
        topPanel.setBackground(new Color(99, 99, 99));

        passwordField.setEditable(false);
        passwordField.setFont(new Font("Consolas", Font.BOLD, 38));
        passwordField.setHorizontalAlignment(SwingConstants.CENTER);
        passwordField.setPreferredSize(new Dimension(400, 58));
        passwordField.setBackground(new Color(221, 221, 221));
        topPanel.add(passwordField, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(10, 10));
        center.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 15));

        JPanel queuesPanel = new JPanel(new GridLayout(2, 1, 8, 8));
        queuesPanel.setPreferredSize(new Dimension(260, 520));

        // Vowel panel
        JPanel vbox = createBoxes("Vowel", vowelList, vowelBar, vowelCountLabel);

        // Consonant panel
        JPanel cbox = createBoxes("Consonant", consonantList, consonantBar, consonantCountLabel);

        queuesPanel.add(vbox);
        queuesPanel.add(cbox);
        center.add(queuesPanel, BorderLayout.WEST);

        animationPanel.setPreferredSize(new Dimension(420, 520));
        TitledBorder border = BorderFactory.createTitledBorder("Thread Visualization");
        border.setTitleFont(new Font("Consolas", Font.BOLD, 16));
        animationPanel.setBorder(border);
        center.add(animationPanel, BorderLayout.CENTER);

        topPanel.add(center, BorderLayout.CENTER);
        add(topPanel, BorderLayout.NORTH);

        // Controls
        JPanel controls = new JPanel(new BorderLayout(8, 8));
        JPanel btns = new JPanel();

        Font bigFont = new Font("Consolas", Font.BOLD, 16);
        Dimension btnSize = new Dimension(140, 40);

        for (JButton b : new JButton[]{generateBtn, copyBtn, clearBtn}) {
            b.setFont(bigFont);
            b.setPreferredSize(btnSize);
            b.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY, 1, true));
        }

        btns.add(generateBtn);
        btns.add(copyBtn);
        btns.add(clearBtn);
        speedSlider.setPreferredSize(new Dimension(400, 50));
        speedSlider.setMajorTickSpacing(50);
        speedSlider.setMinorTickSpacing(10);
        speedSlider.setPaintLabels(true);
        speedSlider.setBorder(BorderFactory.createTitledBorder("Speed (%)"));

        speedSlider.addChangeListener(e -> {
            speedMultiplier = speedSlider.getValue();
        });
        btns.add(speedSlider);
        controls.add(btns, BorderLayout.CENTER);
        threadsStatusLabel.setHorizontalAlignment(SwingConstants.LEFT);
        controls.add(threadsStatusLabel, BorderLayout.SOUTH);
        controls.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));

        add(controls, BorderLayout.SOUTH);

        vowelBar.setValue(0);
        consonantBar.setValue(0);
        copyBtn.setEnabled(false);


        Timer repaintTimer = new Timer(25, e -> animationPanel.updateAndRepaint());
        repaintTimer.start();
    }

    private JPanel createBoxes(String typeName, JList<String> list, JProgressBar progressBar, JLabel progressLabel) {
        JPanel box = new JPanel(new BorderLayout(6, 6));
        TitledBorder border = BorderFactory.createTitledBorder(typeName + " Producer");
        border.setTitleFont(new Font("Consolas", Font.BOLD, 16));
        box.setBorder(border);
        list.setFont(new Font("Consolas", Font.PLAIN, 18));
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                label.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Color.LIGHT_GRAY)); // нижня лінія
                return label;
            }
        });
        list.setVisibleRowCount(6);
        box.add(new JScrollPane(list), BorderLayout.CENTER);
        JPanel info = new JPanel(new BorderLayout(4, 4));
        info.add(progressBar, BorderLayout.CENTER);
        info.add(progressLabel, BorderLayout.SOUTH);
        box.add(info, BorderLayout.SOUTH);

        return box;
    }

    private void attachListeners() {
        generateBtn.addActionListener(e -> startGenerateTask());

        copyBtn.addActionListener(e -> {
            String p = passwordField.getText();
            if (!p.isEmpty()) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(p), null);
                JOptionPane.showMessageDialog(this, "Password copied!");
            }
        });

        clearBtn.addActionListener(e -> {
            clearAll();
            speedMultiplier = 100;
            speedSlider.setValue(100);
        });


        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                exitClean();
            }
        });
    }

    private void clearAll() {
        passwordField.setText("");
        vowelCountLabel.setText("V produced: 0");
        consonantCountLabel.setText("C produced: 0");
        vowelBar.setValue(0);
        consonantBar.setValue(0);
        vowelQueue.clear();
        consonantQueue.clear();
        vowelModel.clear();
        consonantModel.clear();
        vowelProduced.set(0);
        consonantProduced.set(0);
        animationPanel.clearParticles();
    }

    private static long scale(long base) {
        return (long)(base * (100.0 / speedMultiplier));
    }

    private void startProducers() {
        producersRunning = true;
        vowelProduced.set(0);
        consonantProduced.set(0);
        threadsStatusLabel.setText("Threads: running");

        producerExecutor = Executors.newScheduledThreadPool(2);

        Runnable vowelProducer = () -> {
            try {
                char c = VOWELS.charAt(rnd.nextInt(VOWELS.length()));
                char v = rnd.nextBoolean() ? Character.toUpperCase(c) : c;
                vowelQueue.put(v);
                SwingUtilities.invokeLater(() -> {
                    vowelModel.add(0, String.valueOf(v));
                    if (vowelModel.size() > QUEUE_CAPACITY) vowelModel.remove(QUEUE_CAPACITY);
                    vowelList.ensureIndexIsVisible(0);
                    vowelBar.setValue(vowelQueue.size());
                    vowelCountLabel.setText("V produced: " + vowelProduced.incrementAndGet());
                    animationPanel.spawnProducerParticle(String.valueOf(v), Particle.Source.VOWEL);
                });
            } catch (InterruptedException ignored) {}
        };

        Runnable consonantProducer = () -> {
            try {
                char ch = CONSONANTS.charAt(rnd.nextInt(CONSONANTS.length()));
                char c = rnd.nextBoolean() ? Character.toUpperCase(ch) : ch;
                consonantQueue.put(c);
                SwingUtilities.invokeLater(() -> {
                    consonantModel.add(0, String.valueOf(c));
                    if (consonantModel.size() > QUEUE_CAPACITY) consonantModel.remove(QUEUE_CAPACITY);
                    consonantList.ensureIndexIsVisible(0);
                    consonantBar.setValue(consonantQueue.size());
                    consonantCountLabel.setText("C produced: " + consonantProduced.incrementAndGet());
                    animationPanel.spawnProducerParticle(String.valueOf(c), Particle.Source.CONSONANT);
                });
            } catch (InterruptedException ignored) {}
        };

        producerExecutor.scheduleAtFixedRate(vowelProducer, 0, scale(2000), TimeUnit.MILLISECONDS);
        producerExecutor.scheduleAtFixedRate(consonantProducer, 0, scale(1000), TimeUnit.MILLISECONDS);
    }

    private void stopProducers() {
        producersRunning = false;
        threadsStatusLabel.setText("Threads: stopping...");

        if (producerExecutor != null) {
            producerExecutor.shutdownNow();
            new Thread(() -> {
                try {
                    producerExecutor.awaitTermination(1, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {}
                SwingUtilities.invokeLater(() -> {
                    vowelModel.clear();
                    consonantModel.clear();
                    vowelQueue.clear();
                    consonantQueue.clear();
                    vowelBar.setValue(0);
                    consonantBar.setValue(0);
                    animationPanel.clearParticles();
                    threadsStatusLabel.setText("Threads: stopped");
                });
            }).start();
        }
    }

    private void startGenerateTask() {
        generateBtn.setEnabled(false);
        copyBtn.setEnabled(false);
        clearBtn.setEnabled(false);
        speedSlider.setEnabled(false);
        clearAll();

        if (!producersRunning) startProducers();
        else stopProducers();

        int length = 12 + rnd.nextInt(7);

        SwingWorker<Void, AnimatedStep> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() throws Exception {
                StringBuilder sb = new StringBuilder();

                while (sb.length() < length) {

                    Character v = vowelQueue.poll(1, TimeUnit.SECONDS);
                    if (v != null) {
                        sb.append(v);
                        publish(new AnimatedStep(String.valueOf(v), Particle.Source.VOWEL, sb.toString()));
                        Thread.sleep(scale(2000));
                    }

                    for (int i = 0; i < 2 && sb.length() < length; i++) {
                        Character c = consonantQueue.poll(1, TimeUnit.SECONDS);
                        if (c != null) {
                            sb.append(c);
                            publish(new AnimatedStep(String.valueOf(c), Particle.Source.CONSONANT, sb.toString()));
                            Thread.sleep(scale(2000));
                        }
                    }
                }
                return null;
            }

            @Override
            protected void process(List<AnimatedStep> chunks) {
                for (AnimatedStep step : chunks) {
                    animationPanel.spawnConsumerParticle(step.character, step.source);
                    passwordField.setText(step.partialPassword);

                    if (step.source == Particle.Source.VOWEL && !vowelModel.isEmpty())
                        vowelModel.remove(vowelModel.size() - 1);
                    if (step.source == Particle.Source.CONSONANT && !consonantModel.isEmpty())
                        consonantModel.remove(consonantModel.size() - 1);
                    vowelBar.setValue(vowelQueue.size());
                    consonantBar.setValue(consonantQueue.size());
                }
            }

            @Override
            protected void done() {
                stopProducers();
                generateBtn.setEnabled(true);
                copyBtn.setEnabled(true);
                clearBtn.setEnabled(true);
                speedSlider.setEnabled(true);
            }
        };

        worker.execute();
    }

    private void exitClean() {
        int ok = JOptionPane.showConfirmDialog(this, "Exit the program?", "Confirm", JOptionPane.YES_NO_OPTION);
        if (ok == JOptionPane.YES_OPTION) {
            stopProducers();
            try {
                Thread.sleep(200);
            } catch (InterruptedException ignored) {}
            dispose();
            System.exit(0);
        }
    }

    private static class AnimatedStep {
        final String character;
        final Particle.Source source;
        final String partialPassword;

        AnimatedStep(String ch, Particle.Source s, String partial) {
            character = ch;
            source = s;
            partialPassword = partial;
        }
    }

    private static class AnimationPanel extends JPanel {
        private final List<Particle> particles = Collections.synchronizedList(new ArrayList<>());

        AnimationPanel() { setBackground(Color.WHITE); }

        void clearParticles() {
            synchronized (particles) {
                particles.clear();
            }
            repaint();
        }

        void spawnProducerParticle(String ch, Particle.Source src) {
            Point start = src == Particle.Source.VOWEL ? new Point(70, 170) : new Point(70, 340);
            Point mid = new Point(195, src == Particle.Source.VOWEL ? 170 : 340);
            particles.add(new Particle(ch, start, mid, scale(1050), src, false));
        }

        void spawnConsumerParticle(String ch, Particle.Source src) {
            int sx = 345;
            int sy = src == Particle.Source.VOWEL ? 170 : 340;
            Point target = new Point(getWidth() - 160, getHeight() / 2);
            particles.add(new Particle(ch, new Point(sx, sy), target, scale(1250), src, true));
        }

        void updateAndRepaint() {
            synchronized (particles) {
                Iterator<Particle> it = particles.iterator();
                while (it.hasNext()) {
                    Particle p = it.next();
                    p.update();
                    if (p.isFinished()) it.remove();
                }
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g2.setColor(new Color(199, 199, 246));
            g2.fillRoundRect(25, 100, 300, 140, 10, 10);
            g2.fillRoundRect(25, 270, 300, 140, 10, 10);
            g2.setColor(Color.DARK_GRAY);
            g2.setFont(new Font("Consolas", Font.BOLD, 16));
            g2.drawString("Vowel queue", 31, 115);
            g2.drawString("Consonant queue", 31, 285);

            g2.setColor(new Color(194, 194, 211));
            g2.fillRoundRect(getWidth() - 320, getHeight() / 2 - 60, 300, 120, 14, 14);
            g2.setColor(Color.DARK_GRAY);
            g2.drawString("Password field", getWidth() - 150, getHeight() / 2 - 40);

            synchronized (particles) { for (Particle p : particles) p.paint(g2); }
            g2.dispose();
        }
    }

    private static class Particle {
        enum Source {VOWEL, CONSONANT}

        private final String ch;
        private final Point start, target;
        private final long durationMillis;
        private final long startTime;
        private final Source source;
        private final boolean emphasizeOnArrival;
        private volatile boolean finished = false;
        private Point current;

        Particle(String ch, Point s, Point t, long durationMillis, Source source, boolean emphasizeOnArrival) {
            this.ch = ch; this.start = s; this.target = t;
            this.durationMillis = durationMillis; this.startTime = System.currentTimeMillis();
            this.source = source; this.emphasizeOnArrival = emphasizeOnArrival;
            this.current = new Point(s);
        }

        void update() {
            long elapsed = System.currentTimeMillis() - startTime;
            double frac = Math.min(1.0, (double) elapsed / durationMillis);
            double smooth = 0.5 - 0.5 * Math.cos(Math.PI * frac);
            int nx = (int) (start.x + (target.x - start.x) * smooth);
            int ny = (int) (start.y + (target.y - start.y) * smooth);
            current.setLocation(nx, ny);
            if (frac >= 1.0) finished = true;
        }

        boolean isFinished() { return finished; }

        void paint(Graphics2D g2) {
            g2.setColor(source == Source.VOWEL ? new Color(10, 71, 168) : new Color(13, 129, 69));
            int size = emphasizeOnArrival ? 52 : 36;
            int x = current.x - size / 2, y = current.y - size / 2;
            g2.fillOval(x, y, size, size);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Consolas", Font.BOLD, emphasizeOnArrival ? 24 : 18));
            FontMetrics fm = g2.getFontMetrics();
            int tx = x + (size - fm.stringWidth(ch)) / 2;
            int ty = y + ((size - fm.getHeight()) / 2) + fm.getAscent() + 2;
            g2.drawString(ch, tx, ty);
        }
    }

    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new VisualPasswordGenerator().setVisible(true));
    }
}
