import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;

public class MainGUI extends JFrame {

    static final Color BG = new Color(10, 13, 20);
    static final Color SURFACE = new Color(16, 20, 30);
    static final Color SURFACE2 = new Color(22, 27, 40);
    static final Color BORDER = new Color(40, 55, 80);
    static final Color ACCENT = new Color(55, 140, 255);
    static final Color SAFE_C = new Color(50, 220, 120);
    static final Color FOG_C = new Color(255, 195, 50);
    static final Color DANGER_C = new Color(255, 60, 60);
    static final Color IDLE_C = new Color(100, 110, 130);
    static final Color LOG_FG = new Color(90, 210, 130);
    static final Color TEXT_DIM = new Color(100, 110, 135);
    static final Color TEXT_BRIGHT = new Color(210, 215, 230);

    static final Font FONT_TITLE = new Font("SansSerif", Font.BOLD, 22);
    static final Font FONT_LABEL = new Font("SansSerif", Font.BOLD, 13);
    static final Font FONT_MONO = new Font("Monospaced", Font.PLAIN, 11);

    private volatile boolean busy = false;
    private ImagePanel imagePanel;
    private StatusWidget statusWidget;
    private LogPanel logPanel;
    private GlowButton uploadBtn;
    private GlowButton cctvBtn;
    private GlowButton stopBtn;
    private JLabel frameCounterLbl;

    public MainGUI() {
        setTitle("Fog & Smoke Detection System");
        setSize(1150, 720);
        setMinimumSize(new Dimension(900, 580));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        getContentPane().setBackground(BG);
        setLayout(new BorderLayout(0, 0));

        add(buildHeader(), BorderLayout.NORTH);
        add(buildCenter(), BorderLayout.CENTER);
        add(buildRightPanel(), BorderLayout.EAST);

        log("info", "FogWatch AI initialized.");
        log("info", "Checking backend connection...");
        checkBackendAsync();
    }

    private JPanel buildHeader() {
        JPanel headerPanel = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setPaint(new GradientPaint(
                    0, 0, new Color(14, 20, 35),
                    getWidth(), 0, new Color(10, 13, 20)
                ));
                g2.fillRect(0, 0, getWidth(), getHeight());
                
                g2.setColor(BORDER);
                g2.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        headerPanel.setOpaque(false);
        headerPanel.setPreferredSize(new Dimension(0, 56));
        headerPanel.setBorder(new EmptyBorder(0, 20, 0, 20));

        JPanel leftContainer = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftContainer.setOpaque(false);
        JLabel titleLabel = new JLabel("Fog & Smoke Detection System");
        titleLabel.setFont(FONT_TITLE);
        titleLabel.setForeground(TEXT_BRIGHT);
        leftContainer.add(titleLabel);
        headerPanel.add(leftContainer, BorderLayout.WEST);

        frameCounterLbl = new JLabel("OFFLINE");
        frameCounterLbl.setFont(FONT_MONO);
        frameCounterLbl.setForeground(DANGER_C);
        frameCounterLbl.setBorder(new EmptyBorder(0, 0, 0, 8));
        headerPanel.add(frameCounterLbl, BorderLayout.EAST);

        Timer clockTimer = new Timer(1000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                String timestampStr = new SimpleDateFormat("HH:mm:ss").format(new Date());
                frameCounterLbl.setText(timestampStr);
                frameCounterLbl.setForeground(TEXT_DIM);
            }
        });
        clockTimer.start();

        return headerPanel;
    }

    private JPanel buildCenter() {
        JPanel centerWrap = new JPanel(new BorderLayout(0, 0));
        centerWrap.setBackground(BG);
        centerWrap.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER));

        imagePanel = new ImagePanel();
        centerWrap.add(imagePanel, BorderLayout.CENTER);
        return centerWrap;
    }

    private JPanel buildRightPanel() {
        JPanel rightContainer = new JPanel(new BorderLayout(0, 12));
        rightContainer.setBackground(SURFACE);
        rightContainer.setPreferredSize(new Dimension(340, 0));
        rightContainer.setBorder(new EmptyBorder(14, 14, 14, 14));

        JPanel topGroup = new JPanel();
        topGroup.setLayout(new BoxLayout(topGroup, BoxLayout.Y_AXIS));
        topGroup.setOpaque(false);

        statusWidget = new StatusWidget();
        statusWidget.setAlignmentX(Component.CENTER_ALIGNMENT);
        topGroup.add(statusWidget);
        topGroup.add(vgap(14));

        topGroup.add(buildDivider("INPUT SOURCE"));
        topGroup.add(vgap(8));

        uploadBtn = new GlowButton("📂  Upload Media  (Image / Video)", ACCENT, new Color(30, 80, 180));
        cctvBtn = new GlowButton("📡  Connect to CCTV Stream", ACCENT, new Color(30, 80, 180));
        stopBtn = new GlowButton("⏹   Stop / Reset", DANGER_C, new Color(140, 20, 20));

        uploadBtn.addActionListener(e -> handleUploadMedia());
        cctvBtn.addActionListener(e -> handleCCTV());
        stopBtn.addActionListener(e -> handleStop());

        topGroup.add(uploadBtn);
        topGroup.add(vgap(8));
        topGroup.add(cctvBtn);
        topGroup.add(vgap(8));
        topGroup.add(vgap(4));
        topGroup.add(stopBtn);

        rightContainer.add(topGroup, BorderLayout.NORTH);

        logPanel = new LogPanel();
        rightContainer.add(logPanel, BorderLayout.CENTER);

        return rightContainer;
    }

    private JPanel buildDivider(String titleLabelText) {
        JPanel panel = new JPanel(new BorderLayout(6, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(BORDER);
                g.fillRect(0, getHeight() / 2, getWidth(), 1);
            }
        };
        panel.setOpaque(false);
        panel.setMaximumSize(new Dimension(320, 20));
        
        JLabel label = new JLabel("  " + titleLabelText + "  ");
        label.setFont(new Font("SansSerif", Font.BOLD, 10));
        label.setForeground(TEXT_DIM);
        label.setBackground(SURFACE);
        label.setOpaque(true);
        
        panel.add(label, BorderLayout.CENTER);
        return panel;
    }

    private Component vgap(int size) {
        return Box.createRigidArea(new Dimension(0, size));
    }

    private void handleUploadMedia() {
        if (busy) {
            return;
        }
        
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Select Image or Video");
        fileChooser.addChoosableFileFilter(new FileNameExtensionFilter(
            "Images", "jpg", "jpeg", "png", "bmp", "gif", "webp"
        ));
        fileChooser.addChoosableFileFilter(new FileNameExtensionFilter(
            "Videos", "mp4", "avi", "mov", "mkv", "wmv"
        ));
        fileChooser.setAcceptAllFileFilterUsed(true);
        
        if (fileChooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File selectedFile = fileChooser.getSelectedFile();
        String filenameLower = selectedFile.getName().toLowerCase();
        boolean isVideoFile = filenameLower.matches(".*\\.(mp4|avi|mov|mkv|wmv)");

        if (isVideoFile) {
            log("info", "Video loaded: " + selectedFile.getName());
            log("info", "Analyzing temporal frames...");
            setBusy(true);
            
            new SwingWorker<String, Void>() {
                @Override
                protected String doInBackground() throws Exception {
                    return APIClient.predictVideo(selectedFile);
                }
                
                @Override
                protected void done() {
                    try {
                        String jsonResponse = get();
                        playVideoSnapshots(jsonResponse);
                        applyResult(jsonResponse);
                    } catch (Exception ex) {
                        log("error", "Video analysis error: " + ex.getMessage());
                    } finally {
                        setBusy(false);
                    }
                }
            }.execute();
        } else {
            log("info", "Image loaded: " + selectedFile.getName());
            log("info", "Analyzing image frame...");
            setBusy(true);
            displayLocalFile(selectedFile);
            runWorker(() -> APIClient.predictImage(selectedFile), false);
        }
    }

    private void handleCCTV() {
        if (busy) {
            return;
        }
        
        JTextField urlField = new JTextField("rtsp://", 28);
        urlField.setBackground(SURFACE2);
        urlField.setForeground(TEXT_BRIGHT);
        urlField.setCaretColor(TEXT_BRIGHT);
        urlField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            new EmptyBorder(4, 6, 4, 6)
        ));
        
        JPanel popupPanel = new JPanel(new BorderLayout(0, 6));
        popupPanel.setBackground(SURFACE);
        popupPanel.add(new JLabel("Enter CCTV / RTSP stream URL:"), BorderLayout.NORTH);
        popupPanel.add(urlField, BorderLayout.CENTER);
        
        int result = JOptionPane.showConfirmDialog(
            this, popupPanel, "Connect to CCTV",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE
        );
        
        if (result != JOptionPane.OK_OPTION) {
            return;
        }
        
        String streamUrl = urlField.getText().trim();
        if (streamUrl.isEmpty()) {
            return;
        }
        
        log("info", "Connecting to CCTV feed: " + streamUrl);
        setBusy(true);
        runWorker(() -> APIClient.predictCCTV(streamUrl), false);
    }

    private void handleStop() {
        busy = false;
        setBusy(false);
        statusWidget.setIdle();
        imagePanel.clearImage();
        log("info", "Session reset.");
    }

    interface Supplier {
        String get() throws Exception;
    }

    private void runWorker(Supplier task, boolean isVideo) {
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return task.get();
            }
            
            @Override
            protected void done() {
                try {
                    applyResult(get());
                } catch (Exception ex) {
                    log("error", "Analysis error: " + ex.getMessage());
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    private void applyResult(String jsonPayload) {
        String label = APIClient.parseLabel(jsonPayload);
        double score = APIClient.parseScore(jsonPayload);
        
        if (label.equalsIgnoreCase("fire")) {
            label = "smoke";
        }
        
        final String finalLabel = label;
        SwingUtilities.invokeLater(() -> {
            statusWidget.setResult(finalLabel, score);
        });

        String confidencePct = String.format("%.1f%%", score * 100);
        log("result", finalLabel.toUpperCase() + " — " + confidencePct);
    }

    private void displayLocalFile(File file) {
        try {
            BufferedImage bufferedImage = ImageIO.read(file);
            if (bufferedImage != null) {
                imagePanel.setImage(bufferedImage, false);
            }
        } catch (Exception ignored) {
        }
    }

    private void displayBase64Image(String base64Str, boolean drawScanLines) {
        try {
            byte[] rawBytes = Base64.getDecoder().decode(base64Str);
            try (ByteArrayInputStream bais = new ByteArrayInputStream(rawBytes)) {
                BufferedImage image = ImageIO.read(bais);
                if (image != null) {
                    SwingUtilities.invokeLater(() -> imagePanel.setImage(image, drawScanLines));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void playVideoSnapshots(String jsonResponse) {
        List<String> thumbnailList = new ArrayList<>();
        List<String> labelList = new ArrayList<>();
        int searchIdx = 0;
        
        while (true) {
            int thumbTagIndex = jsonResponse.indexOf("\"thumbnail\":", searchIdx);
            if (thumbTagIndex == -1) {
                break;
            }
            
            int valueStartQuote = jsonResponse.indexOf("\"", thumbTagIndex + 12) + 1;
            int valueEndQuote = jsonResponse.indexOf("\"", valueStartQuote);
            if (valueStartQuote < 1 || valueEndQuote < 0) {
                break;
            }
            
            thumbnailList.add(jsonResponse.substring(valueStartQuote, valueEndQuote));
            
            int labelTagIndex = jsonResponse.lastIndexOf("\"label\":", thumbTagIndex);
            if (labelTagIndex != -1) {
                int labelStartQuote = jsonResponse.indexOf("\"", labelTagIndex + 8) + 1;
                int labelEndQuote = jsonResponse.indexOf("\"", labelStartQuote);
                if (labelStartQuote > 0 && labelEndQuote > 0) {
                    labelList.add(jsonResponse.substring(labelStartQuote, labelEndQuote));
                } else {
                    labelList.add("");
                }
            } else {
                labelList.add("");
            }
            searchIdx = valueEndQuote + 1;
        }
        
        if (thumbnailList.isEmpty()) {
            return;
        }

        double[] heatmapGrid = new double[9];
        String heatmapTargetLabel = "";
        
        try {
            int heatmapTagIndex = jsonResponse.indexOf("\"heatmap\":");
            if (heatmapTagIndex != -1) {
                int arrayStartIndex = jsonResponse.indexOf("[", heatmapTagIndex) + 1;
                int arrayEndIndex = jsonResponse.indexOf("]", arrayStartIndex);
                String[] segments = jsonResponse.substring(arrayStartIndex, arrayEndIndex).split(",");
                for (int idx = 0; idx < Math.min(segments.length, 9); idx++) {
                    heatmapGrid[idx] = Double.parseDouble(segments[idx].trim());
                }
            }
            int heatmapLabelIndex = jsonResponse.indexOf("\"heatmap_label\":");
            if (heatmapLabelIndex != -1) {
                int quoteStart = jsonResponse.indexOf("\"", heatmapLabelIndex + 16) + 1;
                int quoteEnd = jsonResponse.indexOf("\"", quoteStart);
                if (quoteStart > 0 && quoteEnd > 0) {
                    heatmapTargetLabel = jsonResponse.substring(quoteStart, quoteEnd);
                }
            }
        } catch (Exception ignored) {
        }
        
        final double[] finalHeatmap = heatmapGrid;
        final String finalHmLabel = heatmapTargetLabel;

        final int[] frameCounter = {0};
        Timer playbackTimer = new Timer(500, null);
        playbackTimer.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (frameCounter[0] >= thumbnailList.size()) {
                    ((Timer) e.getSource()).stop();
                    log("info", "Video playback completed. Highlighting hazard regions...");
                    SwingUtilities.invokeLater(() -> imagePanel.setHeatmap(finalHeatmap, finalHmLabel));
                    return;
                }
                
                String base64Image = thumbnailList.get(frameCounter[0]);
                String frameLabel = labelList.get(frameCounter[0]);
                
                displayBase64Image(base64Image, true);
                if (!frameLabel.isEmpty()) {
                    String cleanLabel = frameLabel.equalsIgnoreCase("fire") ? "smoke" : frameLabel;
                    log("live", "Frame " + (frameCounter[0] + 1) + " — " + cleanLabel.toUpperCase());
                }
                frameCounter[0]++;
            }
        });
        playbackTimer.setInitialDelay(0);
        playbackTimer.start();
    }

    private void setBusy(boolean isRunning) {
        busy = isRunning;
        SwingUtilities.invokeLater(() -> {
            uploadBtn.setEnabled(!isRunning);
            cctvBtn.setEnabled(!isRunning);
        });
    }

    private void log(String logType, String message) {
        String timeStr = new SimpleDateFormat("HH:mm:ss").format(new Date());
        SwingUtilities.invokeLater(() -> logPanel.append(logType, "[" + timeStr + "] " + message));
    }

    private void checkBackendAsync() {
        new Thread(() -> {
            boolean ready = APIClient.isBackendReady();
            if (ready) {
                SwingUtilities.invokeLater(() -> frameCounterLbl.setText("ONLINE"));
                log("info", "Backend ready ✓");
            } else {
                log("info", "Starting Python backend automatically...");
                try {
                    // Use absolute path — works from any directory
                    String home = System.getProperty("user.home");
                    File backendDir = new File(home + "/fog_smoke_detector/backend");
                    String python  = backendDir.getAbsolutePath() + "/venv/bin/python3";
                    String appPy   = backendDir.getAbsolutePath() + "/app.py";

                    ProcessBuilder pb = new ProcessBuilder(python, appPy);
                    pb.directory(backendDir);
                    pb.start();

                    for (int attempt = 0; attempt < 20; attempt++) {
                        Thread.sleep(1000);
                        if (APIClient.isBackendReady()) {
                            SwingUtilities.invokeLater(() -> frameCounterLbl.setText("ONLINE"));
                            log("info", "Backend started successfully! ✓");
                            return;
                        }
                    }
                    throw new Exception("Backend startup timeout.");
                } catch (Exception ex) {
                    log("error", "Could not auto-start backend: " + ex.getMessage());
                    SwingUtilities.invokeLater(() -> {
                        frameCounterLbl.setText("OFFLINE");
                        JOptionPane.showMessageDialog(MainGUI.this,
                            "Backend could not start automatically.\n\nRun manually in terminal:\n"
                            + "  cd ~/fog_smoke_detector/backend\n"
                            + "  source venv/bin/activate\n"
                            + "  python3 app.py",
                            "Backend Offline", JOptionPane.WARNING_MESSAGE);
                    });
                }
            }
        }, "BackendHandshakeCheck").start();
    }

    static class ImagePanel extends JPanel {
        private BufferedImage currentImage;
        private boolean isLiveStream = false;
        private float scanLinePos = 0f;
        private Timer scanTimer;
        private double[] heatmapGridData = null;
        private String heatmapGridLabel = null;

        ImagePanel() {
            setBackground(BG);
            setBorder(BorderFactory.createMatteBorder(1, 1, 1, 1, BORDER));
            
            scanTimer = new Timer(30, e -> {
                if (isLiveStream) {
                    scanLinePos = (scanLinePos + 0.008f) % 1.0f;
                    repaint();
                }
            });
            scanTimer.start();
        }

        void setImage(BufferedImage img, boolean isLive) {
            this.currentImage = img;
            this.isLiveStream = isLive;
            repaint();
        }

        void setHeatmap(double[] heatmap, String label) {
            this.heatmapGridData = heatmap;
            this.heatmapGridLabel = label;
            this.isLiveStream = false;
            repaint();
        }

        void clearImage() {
            currentImage = null;
            isLiveStream = false;
            heatmapGridData = null;
            heatmapGridLabel = null;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

            int width = getWidth();
            int height = getHeight();

            if (currentImage == null) {
                g2.setColor(new Color(30, 38, 55));
                g2.fillRect(0, 0, width, height);
                drawGridBackground(g2, width, height);
                drawCrosshairCenter(g2, width, height);
                
                g2.setColor(TEXT_DIM);
                g2.setFont(new Font("SansSerif", Font.ITALIC, 16));
                FontMetrics fm = g2.getFontMetrics();
                String defaultMsg = "No media — upload an image, start webcam, or connect CCTV";
                g2.drawString(defaultMsg, (width - fm.stringWidth(defaultMsg)) / 2, height / 2 + 40);
                return;
            }

            double scale = Math.min((double) width / currentImage.getWidth(), (double) height / currentImage.getHeight());
            int imgWidth = (int) (currentImage.getWidth() * scale);
            int imgHeight = (int) (currentImage.getHeight() * scale);
            int startX = (width - imgWidth) / 2;
            int startY = (height - imgHeight) / 2;
            g2.drawImage(currentImage, startX, startY, imgWidth, imgHeight, null);

            if (heatmapGridData != null && heatmapGridData.length == 9) {
                int gridSize = 3;
                int cellWidth = imgWidth / gridSize;
                int cellHeight = imgHeight / gridSize;
                
                Color heatmapColor = (heatmapGridLabel != null && heatmapGridLabel.toLowerCase().contains("fog"))
                    ? new Color(255, 220, 50)
                    : new Color(255, 80, 30);

                for (int row = 0; row < gridSize; row++) {
                    for (int col = 0; col < gridSize; col++) {
                        double confidence = heatmapGridData[row * gridSize + col];
                        if (confidence < 0.15) {
                            continue;
                        }
                        
                        int alpha = (int) Math.min(180, confidence * 220);
                        int cellX = startX + col * cellWidth;
                        int cellY = startY + row * cellHeight;
                        
                        g2.setColor(new Color(heatmapColor.getRed(), heatmapColor.getGreen(), heatmapColor.getBlue(), alpha));
                        g2.fillRect(cellX, cellY, cellWidth, cellHeight);
                        
                        g2.setColor(new Color(heatmapColor.getRed(), heatmapColor.getGreen(), heatmapColor.getBlue(), 220));
                        g2.setStroke(new BasicStroke(2.0f));
                        g2.drawRect(cellX, cellY, cellWidth, cellHeight);
                        
                        if (confidence > 0.25) {
                            String scorePercent = String.format("%.0f%%", confidence * 100);
                            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
                            g2.setColor(Color.WHITE);
                            FontMetrics cellFm = g2.getFontMetrics();
                            int textX = cellX + (cellWidth - cellFm.stringWidth(scorePercent)) / 2;
                            int textY = cellY + cellHeight / 2 + 5;
                            g2.drawString(scorePercent, textX, textY);
                        }
                    }
                }

                String badgeText = (heatmapGridLabel != null ? heatmapGridLabel.toUpperCase() : "DETECTED") + " REGION";
                if (badgeText.contains("FIRE")) {
                    badgeText = "SMOKE REGION";
                }
                
                g2.setColor(new Color(0, 0, 0, 160));
                g2.fillRoundRect(startX + 8, startY + imgHeight - 30, 140, 22, 8, 8);
                g2.setColor(heatmapColor);
                g2.setFont(new Font("SansSerif", Font.BOLD, 11));
                g2.drawString("⚠ " + badgeText, startX + 16, startY + imgHeight - 14);
            }

            if (isLiveStream) {
                int lineY = (int) (scanLinePos * height);
                GradientPaint sweepGlow = new GradientPaint(
                    0, lineY - 20, new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0),
                    0, lineY, new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 80)
                );
                
                g2.setPaint(sweepGlow);
                g2.fillRect(0, Math.max(0, lineY - 20), width, 22);
                g2.setColor(new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 180));
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawLine(0, lineY, width, lineY);

                g2.setColor(new Color(0, 0, 0, 140));
                g2.fillRoundRect(10, 10, 70, 24, 8, 8);
                g2.setColor(DANGER_C);
                g2.setFont(new Font("SansSerif", Font.BOLD, 12));
                g2.drawString("● LIVE", 18, 27);
            }

            drawHUDCornerBrackets(g2, startX, startY, imgWidth, imgHeight);
        }

        private void drawGridBackground(Graphics2D g2, int width, int height) {
            g2.setColor(new Color(30, 40, 55));
            int stepSize = 50;
            for (int x = 0; x < width; x += stepSize) {
                g2.drawLine(x, 0, x, height);
            }
            for (int y = 0; y < height; y += stepSize) {
                g2.drawLine(0, y, width, y);
            }
        }

        private void drawCrosshairCenter(Graphics2D g2, int width, int height) {
            g2.setColor(new Color(60, 80, 110));
            g2.setStroke(new BasicStroke(
                1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                1.0f, new float[]{6, 6}, 0.0f
            ));
            g2.drawLine(width / 2, 0, width / 2, height);
            g2.drawLine(0, height / 2, width, height / 2);
            
            g2.setStroke(new BasicStroke(1.0f));
            int radius = 30;
            g2.drawOval(width / 2 - radius, height / 2 - radius, radius * 2, radius * 2);
        }

        private void drawHUDCornerBrackets(Graphics2D g2, int x, int y, int w, int h) {
            g2.setColor(ACCENT);
            g2.setStroke(new BasicStroke(2.0f));
            int bracketLength = 16;
            int offsetPadding = 4;
            
            g2.drawLine(x - offsetPadding, y - offsetPadding, x - offsetPadding + bracketLength, y - offsetPadding);
            g2.drawLine(x - offsetPadding, y - offsetPadding, x - offsetPadding, y - offsetPadding + bracketLength);
            
            g2.drawLine(x + w + offsetPadding - bracketLength, y - offsetPadding, x + w + offsetPadding, y - offsetPadding);
            g2.drawLine(x + w + offsetPadding, y - offsetPadding, x + w + offsetPadding, y - offsetPadding + bracketLength);
            
            g2.drawLine(x - offsetPadding, y + h + offsetPadding - bracketLength, x - offsetPadding, y + h + offsetPadding);
            g2.drawLine(x - offsetPadding, y + h + offsetPadding, x - offsetPadding + bracketLength, y + h + offsetPadding);
            
            g2.drawLine(x + w + offsetPadding, y + h + offsetPadding - bracketLength, x + w + offsetPadding, y + h + offsetPadding);
            g2.drawLine(x + w + offsetPadding - bracketLength, y + h + offsetPadding, x + w + offsetPadding, y + h + offsetPadding);
            
            g2.setStroke(new BasicStroke(1.0f));
        }
    }

    static class StatusWidget extends JPanel {
        private String predictionLabel = "idle";
        private double confidenceScore = 0.0;
        private float pulseTheta = 0.0f;
        private boolean activePulse = true;  // always animate radar
        private Timer pulseTimer;

        StatusWidget() {
            setOpaque(false);
            setPreferredSize(new Dimension(312, 80));
            setMaximumSize(new Dimension(312, 80));
            
            pulseTimer = new Timer(40, e -> {
                if (activePulse) {
                    pulseTheta = (float) ((pulseTheta + 0.07) % (2 * Math.PI));
                    repaint();
                }
            });
            pulseTimer.start();
        }

        void setIdle() {
            predictionLabel = "idle";
            confidenceScore = 0.0;
            activePulse = true; 
            repaint();
        }

        void setResult(String label, double score) {
            this.predictionLabel = label;
            this.confidenceScore = score;
            this.activePulse = label.equals("smoke") || label.equals("fire") || label.equals("fog");
            repaint();
        }

        Color getThemeColor() {
            switch (predictionLabel) {
                case "fog":
                    return FOG_C;
                case "smoke":
                case "fire":
                    return DANGER_C;
                case "clear weather":
                    return SAFE_C;
                default:
                    return IDLE_C;
            }
        }

        String getIconGlyph() {
            switch (predictionLabel) {
                case "fog":           return "🌫";
                case "smoke":         return "💨";
                case "fire":          return "🔥";
                case "clear weather": return "✅";
                default:              return null;  // drawn as vector radar
            }
        }

        /** Draws an animated radar/scanner icon using pure Java2D */
        private void drawRadarIcon(Graphics2D g2, int cx, int cy, int r, Color col) {
            // Outer ring
            g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 80));
            g2.setStroke(new BasicStroke(1.6f));
            g2.drawOval(cx - r, cy - r, r * 2, r * 2);
            // Mid ring
            g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 130));
            g2.setStroke(new BasicStroke(1.4f));
            int r2 = r * 6 / 10;
            g2.drawOval(cx - r2, cy - r2, r2 * 2, r2 * 2);
            // Crosshairs
            g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 80));
            g2.setStroke(new BasicStroke(1.0f));
            g2.drawLine(cx - r - 3, cy, cx + r + 3, cy);
            g2.drawLine(cx, cy - r - 3, cx, cy + r + 3);
            // Rotating sweep arc
            int sweepDeg = (int) ((pulseTheta % (2 * Math.PI)) * (180.0 / Math.PI));
            g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 50));
            g2.fillArc(cx - r + 1, cy - r + 1, (r - 1) * 2, (r - 1) * 2, sweepDeg, 55);
            // Sweep line
            g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 200));
            g2.setStroke(new BasicStroke(1.8f));
            double rad = Math.toRadians(sweepDeg);
            g2.drawLine(cx, cy,
                        cx + (int) ((r - 2) * Math.cos(rad)),
                        cy - (int) ((r - 2) * Math.sin(rad)));
            // Center dot
            g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 230));
            g2.fillOval(cx - 3, cy - 3, 6, 6);
            g2.setStroke(new BasicStroke(1.0f));
        }

        String getStatusMessage() {
            switch (predictionLabel) {
                case "fog":
                    return "FOG DETECTED";
                case "smoke":
                    return "SMOKE DETECTED";
                case "fire":
                    return "FIRE DETECTED";
                case "clear weather":
                    return "SAFE — NORMAL";
                default:
                    return "AWAITING INPUT";
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            
            int width = getWidth();
            int height = getHeight();
            Color themeColor = getThemeColor();

            if (activePulse) {
                float opacity = (float) (0.18 + 0.12 * Math.sin(pulseTheta));
                g2.setColor(new Color(
                    themeColor.getRed(), themeColor.getGreen(), themeColor.getBlue(), (int) (opacity * 255)
                ));
                g2.fillRoundRect(0, 0, width, height, 16, 16);
            }

            g2.setColor(new Color(themeColor.getRed() / 5, themeColor.getGreen() / 5, themeColor.getBlue() / 5, 200));
            g2.fillRoundRect(1, 1, width - 2, height - 2, 14, 14);

            int borderAlpha = activePulse ? (int) (150 + 80 * Math.sin(pulseTheta)) : 120;
            g2.setColor(new Color(themeColor.getRed(), themeColor.getGreen(), themeColor.getBlue(), borderAlpha));
            g2.setStroke(new BasicStroke(1.8f));
            g2.drawRoundRect(1, 1, width - 2, height - 2, 14, 14);
            g2.setStroke(new BasicStroke(1.0f));

            // Draw icon: radar vector for idle, emoji otherwise
            String glyph = getIconGlyph();
            if (glyph == null) {
                drawRadarIcon(g2, 30, height / 2, 19, themeColor);
            } else {
                g2.setFont(new Font("SansSerif", Font.PLAIN, 28));
                g2.setColor(Color.WHITE);
                g2.drawString(glyph, 12, height / 2 + 10);
            }

            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            g2.setColor(themeColor);
            g2.drawString(getStatusMessage(), 58, height / 2 - 4);

            if (confidenceScore > 0.0) {
                g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
                g2.setColor(new Color(themeColor.getRed(), themeColor.getGreen(), themeColor.getBlue(), 180));
                g2.drawString(String.format("Confidence: %.1f%%", confidenceScore * 100), 59, height / 2 + 14);
            }
        }
    }

    static class LogPanel extends JPanel {
        private final LinkedList<String[]> logEntries = new LinkedList<>();
        private static final int MAX_LOG_SIZE = 200;

        LogPanel() {
            setOpaque(false);
        }

        void append(String type, String message) {
            if (logEntries.size() >= MAX_LOG_SIZE) {
                logEntries.removeFirst();
            }
            logEntries.add(new String[]{type, message});
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            
            int width = getWidth();
            int height = getHeight();
            
            g2.setColor(new Color(10, 13, 18));
            g2.fillRoundRect(0, 0, width, height, 8, 8);
            g2.setColor(BORDER);
            g2.drawRoundRect(0, 0, width - 1, height - 1, 8, 8);

            g2.setFont(FONT_MONO);
            FontMetrics fm = g2.getFontMetrics();
            int rowHeight = fm.getHeight() + 1;
            int visibleRows = (height - 10) / rowHeight;
            int startRow = Math.max(0, logEntries.size() - visibleRows);

            g2.setColor(BORDER);
            g2.fillRoundRect(0, 0, width, 18, 8, 8);
            g2.fillRect(0, 10, width, 8);
            g2.setColor(TEXT_DIM);
            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            g2.drawString("SYSTEM LOG", 8, 13);

            g2.setFont(FONT_MONO);
            int drawY = 20 + fm.getAscent();
            
            for (int idx = startRow; idx < logEntries.size(); idx++) {
                String[] entry = logEntries.get(idx);
                Color logColor;
                
                switch (entry[0]) {
                    case "error":
                        logColor = DANGER_C;
                        break;
                    case "live":
                        logColor = new Color(80, 200, 255);
                        break;
                    case "result":
                        logColor = SAFE_C;
                        break;
                    default:
                        logColor = LOG_FG;
                }
                g2.setColor(logColor);
                
                String text = entry[1];
                while (fm.stringWidth(text) > width - 16 && text.length() > 10) {
                    text = text.substring(0, text.length() - 4) + "...";
                }
                g2.drawString(text, 8, drawY);
                drawY += rowHeight;
            }
        }
    }

    static class GlowButton extends JPanel {
        private String labelText;
        private Color colorTop;
        private Color colorBottom;
        private boolean isHovered = false;
        private boolean isInteractionEnabled = true;
        private final List<ActionListener> clickListeners = new ArrayList<>();

        GlowButton(String text, Color top, Color bottom) {
            this.labelText = text;
            this.colorTop = top;
            this.colorBottom = bottom;
            
            setOpaque(false);
            setMaximumSize(new Dimension(312, 42));
            setPreferredSize(new Dimension(312, 42));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    isHovered = true;
                    repaint();
                }
                
                @Override
                public void mouseExited(MouseEvent e) {
                    isHovered = false;
                    repaint();
                }
                
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (isInteractionEnabled) {
                        ActionEvent event = new ActionEvent(GlowButton.this, ActionEvent.ACTION_PERFORMED, "");
                        for (ActionListener listener : clickListeners) {
                            listener.actionPerformed(event);
                        }
                    }
                }
            });
        }

        void addActionListener(ActionListener listener) {
            clickListeners.add(listener);
        }

        @Override
        public void setEnabled(boolean enabled) {
            isInteractionEnabled = enabled;
            repaint();
        }


        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            
            int width = getWidth();
            int height = getHeight();

            Color topPaint = isInteractionEnabled ? colorTop : colorTop.darker().darker();
            Color bottomPaint = isInteractionEnabled ? colorBottom : colorBottom.darker().darker();

            if (isHovered && isInteractionEnabled) {
                g2.setColor(new Color(topPaint.getRed(), topPaint.getGreen(), topPaint.getBlue(), 50));
                g2.fillRoundRect(-3, -3, width + 6, height + 6, 18, 18);
            }

            g2.setPaint(new GradientPaint(0, 0, topPaint, 0, height, bottomPaint));
            g2.fillRoundRect(0, 0, width, height, 12, 12);

            int reflectionAlpha = isHovered ? 70 : 40;
            g2.setPaint(new GradientPaint(
                0, 0, new Color(255, 255, 255, reflectionAlpha),
                0, height / 2, new Color(255, 255, 255, 0)
            ));
            g2.fillRoundRect(0, 0, width, height / 2, 12, 12);

            int borderAlpha = (isHovered && isInteractionEnabled) ? 60 : 30;
            g2.setColor(new Color(255, 255, 255, borderAlpha));
            g2.drawRoundRect(0, 0, width - 1, height - 1, 12, 12);

            g2.setFont(FONT_LABEL);
            g2.setColor(isInteractionEnabled ? Color.WHITE : new Color(180, 180, 180));
            FontMetrics fm = g2.getFontMetrics();
            int textX = (width - fm.stringWidth(labelText)) / 2;
            int textY = (height + fm.getAscent() - fm.getDescent()) / 2;
            g2.drawString(labelText, textX, textY);
        }
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                MainGUI guiFrame = new MainGUI();
                guiFrame.setLocationRelativeTo(null);
                guiFrame.setVisible(true);
            }
        });
    }
}
