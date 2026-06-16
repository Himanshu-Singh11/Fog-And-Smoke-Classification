import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedList;

public class MainGUI extends JFrame {

    static final Color BG          = new Color(10,  13,  20);
    static final Color SURFACE     = new Color(16,  20,  30);
    static final Color SURFACE2    = new Color(22,  27,  40);
    static final Color BORDER      = new Color(40,  55,  80);
    static final Color ACCENT      = new Color(55, 140, 255);
    static final Color SAFE_C      = new Color(50, 220, 120);
    static final Color FOG_C       = new Color(255, 195,  50);
    static final Color DANGER_C    = new Color(255,  60,  60);
    static final Color IDLE_C      = new Color(100, 110, 130);
    static final Color LOG_FG      = new Color(90, 210, 130);
    static final Color TEXT_DIM    = new Color(100, 110, 135);
    static final Color TEXT_BRIGHT = new Color(210, 215, 230);
    static final Font FONT_TITLE   = new Font("SansSerif", Font.BOLD, 22);
    static final Font FONT_LABEL   = new Font("SansSerif", Font.BOLD, 13);
    static final Font FONT_MONO    = new Font("Monospaced", Font.PLAIN, 11);

    private volatile boolean busy        = false;
    private ImagePanel  imagePanel;
    private StatusWidget statusWidget;
    private LogPanel    logPanel;
    private GlowButton  uploadBtn, cctvBtn, stopBtn;
    private JLabel      frameCounterLbl;

    public MainGUI() {
        setTitle("Fog & Smoke Detection System");
        setSize(1150, 720);
        setMinimumSize(new Dimension(900, 580));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        getContentPane().setBackground(BG);
        setLayout(new BorderLayout(0, 0));

        add(buildHeader(),     BorderLayout.NORTH);
        add(buildCenter(),     BorderLayout.CENTER);
        add(buildRightPanel(), BorderLayout.EAST);

        log("info",  "FogWatch AI initialized.");
        log("info",  "Checking backend connection...");
        checkBackendAsync();
    }
    private JPanel buildHeader() {
        JPanel h = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setPaint(new GradientPaint(0,0,new Color(14,20,35),getWidth(),0,new Color(10,13,20)));
                g2.fillRect(0,0,getWidth(),getHeight());
                g2.setColor(BORDER);
                g2.fillRect(0, getHeight()-1, getWidth(), 1);
            }
        };
        h.setOpaque(false);
        h.setPreferredSize(new Dimension(0, 56));
        h.setBorder(new EmptyBorder(0, 20, 0, 20));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        JLabel sub = new JLabel("Fog & Smoke Detection System");
        sub.setFont(FONT_TITLE);
        sub.setForeground(TEXT_BRIGHT);
        left.add(sub);
        h.add(left, BorderLayout.WEST);

        frameCounterLbl = new JLabel("OFFLINE");
        frameCounterLbl.setFont(FONT_MONO);
        frameCounterLbl.setForeground(DANGER_C);
        frameCounterLbl.setBorder(new EmptyBorder(0, 0, 0, 8));
        h.add(frameCounterLbl, BorderLayout.EAST);

        new Timer(1000, e -> {
            String ts = new SimpleDateFormat("HH:mm:ss").format(new Date());
            frameCounterLbl.setText(ts);
            frameCounterLbl.setForeground(TEXT_DIM);
        }).start();

        return h;
    }

    private JPanel buildCenter() {
        JPanel wrap = new JPanel(new BorderLayout(0, 0));
        wrap.setBackground(BG);
        wrap.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER));

        imagePanel = new ImagePanel();
        wrap.add(imagePanel, BorderLayout.CENTER);
        return wrap;
    }

    private JPanel buildRightPanel() {
        JPanel right = new JPanel(new BorderLayout(0, 12));
        right.setBackground(SURFACE);
        right.setPreferredSize(new Dimension(340, 0));
        right.setBorder(new EmptyBorder(14, 14, 14, 14));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);

        statusWidget = new StatusWidget();
        statusWidget.setAlignmentX(Component.CENTER_ALIGNMENT);
        top.add(statusWidget);
        top.add(vgap(14));

        top.add(buildDivider("INPUT SOURCE"));
        top.add(vgap(8));

        uploadBtn = new GlowButton("📂  Upload Media  (Image / Video)", ACCENT, new Color(30,80,180));
        cctvBtn   = new GlowButton("📡  Connect to CCTV Stream",          ACCENT, new Color(30,80,180));
        stopBtn   = new GlowButton("⏹   Stop / Reset",                    DANGER_C, new Color(140,20,20));

        uploadBtn.addActionListener(e -> handleUploadMedia());
        cctvBtn  .addActionListener(e -> handleCCTV());
        stopBtn  .addActionListener(e -> handleStop());

        for (GlowButton b : new GlowButton[]{uploadBtn, cctvBtn}) {
            top.add(b); top.add(vgap(8));
        }
        top.add(vgap(4));
        top.add(stopBtn);

        right.add(top, BorderLayout.NORTH);

        logPanel = new LogPanel();
        right.add(logPanel, BorderLayout.CENTER);

        return right;
    }

    private JPanel buildDivider(String label) {
        JPanel p = new JPanel(new BorderLayout(6, 0)) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                g.setColor(BORDER);
                g.fillRect(0, getHeight()/2, getWidth(), 1);
            }
        };
        p.setOpaque(false);
        p.setMaximumSize(new Dimension(320, 20));
        JLabel lbl = new JLabel("  " + label + "  ");
        lbl.setFont(new Font("SansSerif", Font.BOLD, 10));
        lbl.setForeground(TEXT_DIM);
        lbl.setBackground(SURFACE);
        lbl.setOpaque(true);
        p.add(lbl, BorderLayout.CENTER);
        return p;
    }

    private Component vgap(int h) { return Box.createRigidArea(new Dimension(0, h)); }

    private void handleUploadMedia() {
        if (busy) return;
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Select Image or Video");
        fc.addChoosableFileFilter(new FileNameExtensionFilter(
                "Images", "jpg","jpeg","png","bmp","gif","webp"));
        fc.addChoosableFileFilter(new FileNameExtensionFilter(
                "Videos", "mp4","avi","mov","mkv","wmv"));
        fc.setAcceptAllFileFilterUsed(true);
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File file = fc.getSelectedFile();
        String nm = file.getName().toLowerCase();
        boolean isVideo = nm.matches(".*\\.(mp4|avi|mov|mkv|wmv)");

        if (isVideo) {
            log("info", "Video: " + file.getName());
            log("info", "Analyzing & playing frames...");
            setBusy(true);
            new SwingWorker<String, Void>() {
                @Override protected String doInBackground() throws Exception {
                    return APIClient.predictVideo(file);
                }
                @Override protected void done() {
                    try {
                        String json = get();
                        // Play back all snapshot frames on screen
                        playVideoSnapshots(json);
                        applyResult(json);
                    } catch (Exception ex) {
                        log("error", "Video error: " + ex.getMessage());
                    } finally {
                        setBusy(false);
                    }
                }
            }.execute();
        } else {
            log("info", "Image: " + file.getName());
            log("info", "Analyzing...");
            setBusy(true);
            displayLocalFile(file);
            runWorker(() -> APIClient.predictImage(file), false);
        }
    }

    private void handleCCTV() {
        if (busy) return;
        JTextField urlField = new JTextField("rtsp://", 28);
        urlField.setBackground(SURFACE2);
        urlField.setForeground(TEXT_BRIGHT);
        urlField.setCaretColor(TEXT_BRIGHT);
        urlField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(4,6,4,6)));
        JPanel panel = new JPanel(new BorderLayout(0,6));
        panel.setBackground(SURFACE);
        panel.add(new JLabel("Enter CCTV / RTSP stream URL:"), BorderLayout.NORTH);
        panel.add(urlField, BorderLayout.CENTER);
        int r = JOptionPane.showConfirmDialog(this, panel, "Connect to CCTV",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (r != JOptionPane.OK_OPTION) return;
        String url = urlField.getText().trim();
        if (url.isEmpty()) return;
        log("info","Connecting to CCTV: " + url);
        setBusy(true);
        runWorker(() -> APIClient.predictCCTV(url), false);
    }

    private void handleStop() {
        busy = false;
        setBusy(false);
        statusWidget.setIdle();
        imagePanel.clearImage();
        log("info","Session reset.");
    }
    interface Supplier { String get() throws Exception; }

    private void runWorker(Supplier task, boolean isVideo) {
        new SwingWorker<String,Void>() {
            @Override protected String doInBackground() throws Exception { return task.get(); }
            @Override protected void done() {
                try { applyResult(get()); }
                catch (Exception ex) { log("error","Error: " + ex.getMessage()); }
                finally { setBusy(false); }
            }
        }.execute();
    }

    private void applyResult(String json) {
        String label = APIClient.parseLabel(json);
        double score = APIClient.parseScore(json);
        if (label.equalsIgnoreCase("fire")) {
            label = "smoke";
        }
        final String finalLabel = label;
        SwingUtilities.invokeLater(() -> {
            statusWidget.setResult(finalLabel, score);
        });

        String pct = String.format("%.1f%%", score * 100);
        log("result", finalLabel.toUpperCase() + " — " + pct);
    }
    private void displayLocalFile(File f) {
        try { BufferedImage bi = ImageIO.read(f); if (bi!=null) imagePanel.setImage(bi, false); }
        catch (Exception ignored) {}
    }

    /** Decode and show a base64 JPEG on the image panel */
    private void displayBase64Image(String b64, boolean scanLines) {
        try {
            byte[] bytes = java.util.Base64.getDecoder().decode(b64);
            BufferedImage bi = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            if (bi != null) SwingUtilities.invokeLater(() -> imagePanel.setImage(bi, scanLines));
        } catch (Exception ignored) {}
    }

    /** Parse snapshot frames from video JSON and play them on screen at ~2 fps */
    private void playVideoSnapshots(String json) {
        // Pull out all "thumbnail":"<base64>" entries
        java.util.List<String> thumbs = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();
        int idx = 0;
        while (true) {
            int ti = json.indexOf("\"thumbnail\":", idx);
            if (ti == -1) break;
            int start = json.indexOf("\"", ti + 12) + 1;
            int end   = json.indexOf("\"", start);
            if (start < 1 || end < 0) break;
            thumbs.add(json.substring(start, end));
            // also grab the label for this frame
            int li = json.lastIndexOf("\"label\":", ti);
            if (li != -1) {
                int ls = json.indexOf("\"", li + 8) + 1;
                int le = json.indexOf("\"", ls);
                if (ls > 0 && le > 0) labels.add(json.substring(ls, le));
                else labels.add("");
            } else labels.add("");
            idx = end + 1;
        }
        if (thumbs.isEmpty()) return;

        // Parse heatmap from JSON
        double[] heatmap = new double[9];
        String heatmapLabel = "";
        try {
            int hmi = json.indexOf("\"heatmap\":");
            if (hmi != -1) {
                int arrStart = json.indexOf("[", hmi) + 1;
                int arrEnd   = json.indexOf("]", arrStart);
                String[] parts = json.substring(arrStart, arrEnd).split(",");
                for (int i = 0; i < Math.min(parts.length, 9); i++)
                    heatmap[i] = Double.parseDouble(parts[i].trim());
            }
            int hli = json.indexOf("\"heatmap_label\":");
            if (hli != -1) {
                int ls = json.indexOf("\"", hli + 16) + 1;
                int le = json.indexOf("\"", ls);
                if (ls > 0 && le > 0) heatmapLabel = json.substring(ls, le);
            }
        } catch (Exception ignored) {}
        final double[] finalHeatmap = heatmap;
        final String   finalHmLabel = heatmapLabel;

        // Play frames on EDT via a Swing Timer
        final int[] fi = {0};
        final java.util.List<String> tList = thumbs;
        final java.util.List<String> lList = labels;
        Timer playTimer = new Timer(500, null); // 2 fps
        playTimer.addActionListener(e -> {
            if (fi[0] >= tList.size()) {
                ((Timer) e.getSource()).stop();
                log("info", "Video playback complete. Showing detection regions...");
                // Show heatmap on the last displayed frame
                SwingUtilities.invokeLater(() -> imagePanel.setHeatmap(finalHeatmap, finalHmLabel));
                return;
            }
            String thumb = tList.get(fi[0]);
            String lbl   = lList.get(fi[0]);
            displayBase64Image(thumb, true);
            if (!lbl.isEmpty()) {
                String display = lbl.equalsIgnoreCase("fire") ? "smoke" : lbl;
                log("live", "Frame " + (fi[0]+1) + " — " + display.toUpperCase());
            }
            fi[0]++;
        });
        playTimer.setInitialDelay(0);
        playTimer.start();
    }
    private void setBusy(boolean b) {
        busy = b;
        SwingUtilities.invokeLater(() -> {
            uploadBtn.setEnabled(!b);
            cctvBtn.setEnabled(!b);
        });
    }

    private void log(String type, String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss").format(new Date());
        SwingUtilities.invokeLater(() -> logPanel.append(type, "["+ts+"] "+msg));
    }

    private void checkBackendAsync() {
        new Thread(() -> {
            boolean ok = APIClient.isBackendReady();
            if (ok) {
                SwingUtilities.invokeLater(() -> frameCounterLbl.setText("ONLINE"));
                log("info","Backend ready ✓");
            } else {
                log("info", "Starting Python backend automatically...");
                try {
                    ProcessBuilder pb = new ProcessBuilder("bash", "-c", "source venv/bin/activate && python3 app.py");
                    pb.directory(new File("../backend"));
                    pb.start();
                    
                    // Wait for it to spin up
                    for (int i = 0; i < 15; i++) {
                        Thread.sleep(1000);
                        if (APIClient.isBackendReady()) {
                            SwingUtilities.invokeLater(() -> frameCounterLbl.setText("ONLINE"));
                            log("info", "Backend started successfully! ✓");
                            return;
                        }
                    }
                    throw new Exception("Timeout waiting for backend.");
                } catch (Exception e) {
                    log("error","Failed to start backend automatically.");
                    SwingUtilities.invokeLater(() -> {
                        frameCounterLbl.setText("OFFLINE");
                        JOptionPane.showMessageDialog(MainGUI.this,
                                "The Python backend could not be started automatically.\n\nRun manually:\n  cd backend && python3 app.py",
                                "Backend Offline", JOptionPane.WARNING_MESSAGE);
                    });
                }
            }
        }, "BackendCheck").start();
    }
    static class ImagePanel extends JPanel {
        private BufferedImage img;
        private boolean live = false;
        private float scanLine = 0f;
        private Timer scanTimer;
        private double[] heatmap = null;  // 3x3 grid scores
        private String heatmapLabel = null;

        ImagePanel() {
            setBackground(BG);
            setBorder(BorderFactory.createMatteBorder(1,1,1,1,BORDER));
            scanTimer = new Timer(30, e -> {
                if (live) { scanLine = (scanLine + 0.008f) % 1.0f; repaint(); }
            });
            scanTimer.start();
        }

        void setImage(BufferedImage bi, boolean isLive) {
            this.img  = bi;
            this.live = isLive;
            repaint();
        }

        void setHeatmap(double[] hm, String label) {
            this.heatmap = hm;
            this.heatmapLabel = label;
            this.live = false; // Turn off the scanning line when showing final results
            repaint();
        }

        void clearImage() {
            img = null; live = false; heatmap = null; heatmapLabel = null; repaint();
        }

        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

            int W = getWidth(), H = getHeight();

            if (img == null) {
                g2.setColor(new Color(30,38,55));
                g2.fillRect(0,0,W,H);
                drawGrid(g2, W, H);
                drawCrosshair(g2, W, H);
                g2.setColor(TEXT_DIM);
                g2.setFont(new Font("SansSerif", Font.ITALIC, 16));
                FontMetrics fm = g2.getFontMetrics();
                String msg = "No media — upload an image, start webcam, or connect CCTV";
                g2.drawString(msg, (W - fm.stringWidth(msg))/2, H/2 + 40);
                return;
            }

            // draw image scaled
            double r = Math.min((double)W/img.getWidth(), (double)H/img.getHeight());
            int iw = (int)(img.getWidth()*r), ih = (int)(img.getHeight()*r);
            int ix = (W-iw)/2, iy = (H-ih)/2;
            g2.drawImage(img, ix, iy, iw, ih, null);

            // ── Heatmap overlay (3×3 grid) ────────────────────────────────
            if (heatmap != null && heatmap.length == 9) {
                int GRID = 3;
                int cw = iw / GRID, ch = ih / GRID;
                // pick colour based on label
                Color baseColor = (heatmapLabel != null && heatmapLabel.toLowerCase().contains("fog"))
                        ? new Color(255, 220, 50)   // yellow for fog
                        : new Color(255, 80, 30);   // orange-red for smoke/fire

                for (int row = 0; row < GRID; row++) {
                    for (int col = 0; col < GRID; col++) {
                        double score = heatmap[row * GRID + col];
                        if (score < 0.15) continue; // skip low-confidence cells
                        int alpha = (int) Math.min(180, score * 220);
                        int cx = ix + col * cw;
                        int cy = iy + row * ch;
                        // fill
                        g2.setColor(new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), alpha));
                        g2.fillRect(cx, cy, cw, ch);
                        // border
                        g2.setColor(new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), 220));
                        g2.setStroke(new BasicStroke(2f));
                        g2.drawRect(cx, cy, cw, ch);
                        // label score in cell
                        if (score > 0.25) {
                            String pct = String.format("%.0f%%", score * 100);
                            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
                            g2.setColor(Color.WHITE);
                            FontMetrics fm2 = g2.getFontMetrics();
                            g2.drawString(pct, cx + (cw - fm2.stringWidth(pct)) / 2, cy + ch / 2 + 5);
                        }
                    }
                }

                // legend badge
                String badge = (heatmapLabel != null ? heatmapLabel.toUpperCase() : "DETECTED") + " REGION";
                if (badge.contains("FIRE")) badge = "SMOKE REGION";
                g2.setColor(new Color(0,0,0,160));
                g2.fillRoundRect(ix + 8, iy + ih - 30, 140, 22, 8, 8);
                g2.setColor(baseColor);
                g2.setFont(new Font("SansSerif", Font.BOLD, 11));
                g2.drawString("⚠ " + badge, ix + 16, iy + ih - 14);
            }
            // ──────────────────────────────────────────────────────────────

            if (live) {
                int sy = (int)(scanLine * H);
                GradientPaint gp = new GradientPaint(0, sy-20, new Color(ACCENT.getRed(),ACCENT.getGreen(),ACCENT.getBlue(),0),
                        0, sy, new Color(ACCENT.getRed(),ACCENT.getGreen(),ACCENT.getBlue(),80));
                g2.setPaint(gp);
                g2.fillRect(0, Math.max(0,sy-20), W, 22);
                g2.setColor(new Color(ACCENT.getRed(),ACCENT.getGreen(),ACCENT.getBlue(),180));
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawLine(0, sy, W, sy);

                // LIVE badge
                g2.setColor(new Color(0,0,0,140));
                g2.fillRoundRect(10, 10, 70, 24, 8, 8);
                g2.setColor(DANGER_C);
                g2.setFont(new Font("SansSerif", Font.BOLD, 12));
                g2.drawString("● LIVE", 18, 27);
            }

            // corner brackets
            drawCornerBrackets(g2, ix, iy, iw, ih);
        }

        private void drawGrid(Graphics2D g2, int W, int H) {
            g2.setColor(new Color(30,40,55));
            int step = 50;
            for (int x = 0; x < W; x += step) g2.drawLine(x,0,x,H);
            for (int y = 0; y < H; y += step) g2.drawLine(0,y,W,y);
        }

        private void drawCrosshair(Graphics2D g2, int W, int H) {
            g2.setColor(new Color(60,80,110));
            g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{6,6}, 0));
            g2.drawLine(W/2,0,W/2,H);
            g2.drawLine(0,H/2,W,H/2);
            g2.setStroke(new BasicStroke(1f));
            int r=30;
            g2.drawOval(W/2-r, H/2-r, r*2, r*2);
        }

        private void drawCornerBrackets(Graphics2D g2, int x, int y, int w, int h) {
            g2.setColor(ACCENT);
            g2.setStroke(new BasicStroke(2f));
            int L=16, p=4;
            // top-left
            g2.drawLine(x-p,y-p, x-p+L,y-p);
            g2.drawLine(x-p,y-p, x-p,y-p+L);
            // top-right
            g2.drawLine(x+w+p-L,y-p, x+w+p,y-p);
            g2.drawLine(x+w+p,y-p, x+w+p,y-p+L);
            // bottom-left
            g2.drawLine(x-p,y+h+p-L, x-p,y+h+p);
            g2.drawLine(x-p,y+h+p, x-p+L,y+h+p);
            // bottom-right
            g2.drawLine(x+w+p,y+h+p-L, x+w+p,y+h+p);
            g2.drawLine(x+w+p-L,y+h+p, x+w+p,y+h+p);
            g2.setStroke(new BasicStroke(1f));
        }
    }
    static class StatusWidget extends JPanel {
        private String label = "idle";
        private double score = 0;
        private float pulse = 0f;
        private boolean pulsing = false;

        StatusWidget() {
            setOpaque(false);
            setPreferredSize(new Dimension(312, 80));
            setMaximumSize(new Dimension(312, 80));
            Timer t = new Timer(40, e -> {
                if (pulsing) { pulse = (float)((pulse + 0.07) % (2*Math.PI)); repaint(); }
            });
            t.start();
        }

        void setIdle() { label="idle"; score=0; pulsing=false; repaint(); }

        void setResult(String lbl, double sc) {
            label=lbl; score=sc;
            pulsing = lbl.equals("smoke")||lbl.equals("fire")||lbl.equals("fog");
            repaint();
        }

        Color getColor() {
            switch(label) {
                case "fog":   return FOG_C;
                case "smoke": case "fire": return DANGER_C;
                case "clear weather": return SAFE_C;
                default: return IDLE_C;
            }
        }

        String getIcon() {
            switch(label) {
                case "fog":   return "🌫";
                case "smoke": return "💨";
                case "fire":  return "🔥";
                case "clear weather": return "✅";
                default: return "⬜";
            }
        }

        String getText() {
            switch(label) {
                case "fog":   return "FOG DETECTED";
                case "smoke": return "SMOKE DETECTED";
                case "fire":  return "FIRE DETECTED";
                case "clear weather": return "SAFE — NORMAL";
                default: return "AWAITING INPUT";
            }
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int W=getWidth(), H=getHeight();
            Color c = getColor();

            // pulse glow
            if (pulsing) {
                float alpha = (float)(0.18 + 0.12 * Math.sin(pulse));
                g2.setColor(new Color(c.getRed(),c.getGreen(),c.getBlue(),(int)(alpha*255)));
                g2.fillRoundRect(0,0,W,H,16,16);
            }

            // background
            g2.setColor(new Color(c.getRed()/5, c.getGreen()/5, c.getBlue()/5, 200));
            g2.fillRoundRect(1,1,W-2,H-2,14,14);

            // border
            g2.setColor(new Color(c.getRed(),c.getGreen(),c.getBlue(), pulsing ? (int)(150+80*Math.sin(pulse)) : 120));
            g2.setStroke(new BasicStroke(1.8f));
            g2.drawRoundRect(1,1,W-2,H-2,14,14);
            g2.setStroke(new BasicStroke(1f));

            // icon + text
            g2.setFont(new Font("SansSerif", Font.PLAIN, 28));
            g2.drawString(getIcon(), 16, H/2+10);

            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            g2.setColor(c);
            g2.drawString(getText(), 58, H/2-4);

            if (score > 0) {
                g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
                g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 180));
                g2.drawString(String.format("Confidence: %.1f%%", score*100), 59, H/2+14);
            }
        }
    }
    static class LogPanel extends JPanel {
        private final LinkedList<String[]> entries = new LinkedList<>();
        private static final int MAX = 200;

        LogPanel() {
            setOpaque(false);
        }

        void append(String type, String msg) {
            if (entries.size() >= MAX) entries.removeFirst();
            entries.add(new String[]{type, msg});
            repaint();
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int W=getWidth(), H=getHeight();
            // bg
            g2.setColor(new Color(10,13,18));
            g2.fillRoundRect(0,0,W,H,8,8);
            g2.setColor(BORDER);
            g2.drawRoundRect(0,0,W-1,H-1,8,8);

            g2.setFont(FONT_MONO);
            FontMetrics fm = g2.getFontMetrics();
            int lineH = fm.getHeight()+1;
            int visLines = (H-10)/lineH;
            int start = Math.max(0, entries.size()-visLines);

            // header
            g2.setColor(BORDER);
            g2.fillRoundRect(0,0,W,18,8,8);
            g2.fillRect(0,10,W,8);
            g2.setColor(TEXT_DIM);
            g2.setFont(new Font("SansSerif",Font.BOLD,10));
            g2.drawString("SYSTEM LOG", 8, 13);

            g2.setFont(FONT_MONO);
            int y = 20+fm.getAscent();
            for (int i=start; i<entries.size(); i++) {
                String[] e = entries.get(i);
                Color c;
                switch(e[0]) {
                    case "error": c = DANGER_C; break;
                    case "live":  c = new Color(80,200,255); break;
                    case "result":c = SAFE_C; break;
                    default:      c = LOG_FG;
                }
                g2.setColor(c);
                // clip text
                String txt = e[1];
                while (fm.stringWidth(txt) > W-16 && txt.length()>10)
                    txt = txt.substring(0,txt.length()-4)+"...";
                g2.drawString(txt, 8, y);
                y += lineH;
            }
        }
    }
    static class GlowButton extends JPanel {
        private String text;
        private Color topC, botC;
        private boolean hovered = false;
        private boolean enabled = true;
        private final java.util.List<ActionListener> listeners = new java.util.ArrayList<>();

        GlowButton(String text, Color top, Color bot) {
            this.text=text; this.topC=top; this.botC=bot;
            setOpaque(false);
            setMaximumSize(new Dimension(312, 42));
            setPreferredSize(new Dimension(312, 42));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered=true;  repaint(); }
                @Override public void mouseExited(MouseEvent e)  { hovered=false; repaint(); }
                @Override public void mouseClicked(MouseEvent e) {
                    if (enabled) listeners.forEach(l->l.actionPerformed(new ActionEvent(GlowButton.this,ActionEvent.ACTION_PERFORMED,"")));
                }
            });
        }

        void addActionListener(ActionListener l) { listeners.add(l); }

        @Override public void setEnabled(boolean b) { enabled=b; repaint(); }

        void setText(String t)                    { text=t; repaint(); }
        void setColors(Color top, Color bot)      { topC=top; botC=bot; repaint(); }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int W=getWidth(), H=getHeight();

            Color t = enabled ? topC : topC.darker().darker();
            Color b = enabled ? botC : botC.darker().darker();

            if (hovered && enabled) {
                // outer glow
                g2.setColor(new Color(t.getRed(),t.getGreen(),t.getBlue(),50));
                g2.fillRoundRect(-3,-3,W+6,H+6,18,18);
            }

            // body gradient
            g2.setPaint(new GradientPaint(0,0,t,0,H,b));
            g2.fillRoundRect(0,0,W,H,12,12);

            // highlight
            g2.setPaint(new GradientPaint(0,0,new Color(255,255,255,hovered?70:40),0,H/2,new Color(255,255,255,0)));
            g2.fillRoundRect(0,0,W,H/2,12,12);

            // border
            g2.setColor(new Color(255,255,255, hovered&&enabled ? 60:30));
            g2.drawRoundRect(0,0,W-1,H-1,12,12);

            // text
            g2.setFont(FONT_LABEL);
            g2.setColor(enabled ? Color.WHITE : new Color(180,180,180));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, (W-fm.stringWidth(text))/2, (H+fm.getAscent()-fm.getDescent())/2);
        }
    }
    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); }
        catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> {
            MainGUI gui = new MainGUI();
            gui.setLocationRelativeTo(null);
            gui.setVisible(true);
        });
    }
}
