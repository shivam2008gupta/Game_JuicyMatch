import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;
import java.util.prefs.Preferences;
import javax.sound.sampled.*;

public class JuicyMatch extends JPanel {

    static final int W = 500, H = 750;
    static final int ROWS = 8, COLS = 8, SIZE = 55;
    static final int TOTAL_LEVELS = 100;

    static final int HOME = 0, MAP = 1, GAME = 2, RESULT = 3;

    int screen = HOME;
    int currentLevel = 1;
    int unlockedLevel = 1;

    int score = 0;
    int moves = 30;
    int totalMoves = 30;
    int wrongMoves = 0;
    int earnedStars = 0;

    int boardX = 30, boardY = 170;
    int[][] board = new int[ROWS][COLS];

    int selectedR = -1, selectedC = -1;

    boolean busy = false;
    boolean dragging = false;
    boolean sound = true;
    boolean won = false;

    int phase = 0;
    double animation = 0;
    double time = 0;

    int r1, c1, r2, c2;

    int mapOffset = 0;
    int maxOffset = 2180;

    Random random = new Random();

    Preferences prefs =
            Preferences.userNodeForPackage(JuicyMatch.class);

    Clip musicClip;

    Color[] fruitColors = {
            new Color(255, 65, 75),
            new Color(255, 175, 35),
            new Color(155, 75, 230),
            new Color(255, 220, 40),
            new Color(65, 205, 80),
            new Color(245, 75, 170)
    };

    String[] emojis = {
            "🍎", "🍊", "🍇", "🍋", "🍐", "🍓"
    };

    Rectangle playButton = new Rectangle(105, 475, 290, 65);
    Rectangle soundButton = new Rectangle(420, 20, 60, 45);
    Rectangle backButton = new Rectangle(20, 20, 85, 42);
    Rectangle restartButton = new Rectangle(20, 70, 100, 40);
    Rectangle mapButton = new Rectangle(380, 70, 100, 40);
    Rectangle nextButton = new Rectangle(130, 420, 240, 55);
    Rectangle resultMapButton = new Rectangle(130, 495, 240, 50);

    List<Particle> particles = new ArrayList<>();

    javax.swing.Timer timer;

    class Particle {
        double x, y, vx, vy, life = 1;
        Color color;

        Particle(double x, double y, Color color) {
            this.x = x;
            this.y = y;
            this.color = color;

            double angle = random.nextDouble() * Math.PI * 2;
            double speed = 2 + random.nextDouble() * 5;

            vx = Math.cos(angle) * speed;
            vy = Math.sin(angle) * speed;
        }
    }

    public JuicyMatch() {

        setPreferredSize(new Dimension(W, H));
        setFocusable(true);

        unlockedLevel = Math.max(
                1,
                Math.min(TOTAL_LEVELS,
                        prefs.getInt("unlockedLevel", 1))
        );

        MouseAdapter mouse = new MouseAdapter() {

            public void mousePressed(MouseEvent e) {

                int x = e.getX();
                int y = e.getY();

                if (soundButton.contains(x, y)) {
                    toggleMusic();
                    repaint();
                    return;
                }

                if (screen == HOME) {

                    if (playButton.contains(x, y)) {
                        screen = MAP;
                        scrollToUnlocked();
                        playEffect();
                    }

                } else if (screen == MAP) {

                    if (backButton.contains(x, y)) {
                        screen = HOME;
                        return;
                    }

                    if (y < 85) {
                        mapOffset = Math.max(0, mapOffset - 300);
                        repaint();
                        return;
                    }

                    if (y > 675) {
                        mapOffset = Math.min(maxOffset, mapOffset + 300);
                        repaint();
                        return;
                    }

                    selectLevel(x, y);

                } else if (screen == GAME) {

                    if (restartButton.contains(x, y)) {
                        startLevel(currentLevel);
                        return;
                    }

                    if (mapButton.contains(x, y)) {
                        screen = MAP;
                        stopMusic();
                        return;
                    }

                    if (busy) return;

                    if (!insideBoard(x, y)) return;

                    int c = (x - boardX) / SIZE;
                    int r = (y - boardY) / SIZE;

                    if (selectedR == -1) {

                        selectedR = r;
                        selectedC = c;
                        dragging = true;

                    } else {

                        int distance =
                                Math.abs(selectedR - r)
                                        + Math.abs(selectedC - c);

                        if (distance == 1) {

                            beginSwap(selectedR, selectedC, r, c);

                            selectedR = -1;
                            selectedC = -1;

                        } else {

                            selectedR = r;
                            selectedC = c;
                        }
                    }

                } else if (screen == RESULT) {

                    if (nextButton.contains(x, y)) {

                        if (won) {

                            if (currentLevel < TOTAL_LEVELS) {
                                startLevel(currentLevel + 1);
                            } else {
                                screen = MAP;
                                scrollToUnlocked();
                            }

                        } else {
                            startLevel(currentLevel);
                        }

                    } else if (resultMapButton.contains(x, y)) {

                        screen = MAP;
                        scrollToUnlocked();
                    }
                }

                repaint();
            }

            public void mouseReleased(MouseEvent e) {

                if (!dragging || screen != GAME || busy) {
                    dragging = false;
                    return;
                }

                if (!insideBoard(e.getX(), e.getY())) {
                    dragging = false;
                    return;
                }

                int c = (e.getX() - boardX) / SIZE;
                int r = (e.getY() - boardY) / SIZE;

                if (selectedR >= 0 && selectedC >= 0) {

                    int distance =
                            Math.abs(selectedR - r)
                                    + Math.abs(selectedC - c);

                    if (distance == 1) {
                        beginSwap(selectedR, selectedC, r, c);
                        selectedR = -1;
                        selectedC = -1;
                    }
                }

                dragging = false;
            }

            public void mouseWheelMoved(MouseWheelEvent e) {

                if (screen == MAP) {

                    mapOffset += e.getWheelRotation() * 100;

                    mapOffset = Math.max(
                            0,
                            Math.min(maxOffset, mapOffset)
                    );

                    repaint();
                }
            }
        };

        addMouseListener(mouse);
        addMouseWheelListener(mouse);

        timer = new javax.swing.Timer(16, e -> updateGame());
        timer.start();
    }

    boolean insideBoard(int x, int y) {
        return x >= boardX && y >= boardY
                && x < boardX + COLS * SIZE
                && y < boardY + ROWS * SIZE;
    }

    int getTarget(int level) {
        return 2000 + level * 150;
    }

    int getMoves(int level) {
        return Math.max(20, 31 - level / 8);
    }

    int calculateStars() {

        if (moves >= totalMoves * 0.50) {
            return 3;
        } else if (moves >= totalMoves * 0.20) {
            return 2;
        } else {
            return 1;
        }
    }

    void startLevel(int level) {

        currentLevel = level;

        score = 0;
        moves = getMoves(level);
        totalMoves = moves;
        wrongMoves = 0;
        earnedStars = 0;

        selectedR = -1;
        selectedC = -1;

        busy = false;
        dragging = false;
        won = false;

        phase = 0;
        animation = 0;

        particles.clear();

        initBoard();

        screen = GAME;
        startMusic();
    }

    Point getLevelPosition(int level) {

        int index = level - 1;
        int row = index / 5;
        int column = index % 5;

        if (row % 2 == 1) {
            column = 4 - column;
        }

        int x = 30 + column * 88;
        int y = 155 + row * 130;

        return new Point(x, y);
    }

    void selectLevel(int mouseX, int mouseY) {

        for (int level = 1; level <= TOTAL_LEVELS; level++) {

            Point p = getLevelPosition(level);
            int y = p.y - mapOffset;

            Rectangle box = new Rectangle(p.x, y, 70, 65);

            if (box.contains(mouseX, mouseY)) {

                if (level <= unlockedLevel) {
                    startLevel(level);
                    playEffect();
                } else {
                    playEffect();
                }

                return;
            }
        }
    }

    void scrollToUnlocked() {

        Point p = getLevelPosition(unlockedLevel);

        mapOffset = Math.max(
                0,
                Math.min(maxOffset, p.y - 300)
        );
    }

    void drawMap(Graphics2D g) {

        g.setColor(new Color(55, 25, 110, 220));
        g.fillRoundRect(10, 75, 480, 665, 30, 30);

        Graphics2D mg = (Graphics2D) g.create();

        mg.clipRect(15, 85, 470, 580);

        // Train track
        for (int level = 1; level < TOTAL_LEVELS; level++) {

            Point a = getLevelPosition(level);
            Point b = getLevelPosition(level + 1);

            int ax = a.x + 35;
            int ay = a.y - mapOffset + 32;

            int bx = b.x + 35;
            int by = b.y - mapOffset + 32;

            mg.setStroke(new BasicStroke(
                    9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND
            ));

            mg.setColor(new Color(65, 40, 100));
            mg.drawLine(ax, ay, bx, by);

            mg.setStroke(new BasicStroke(2));
            mg.setColor(new Color(240, 220, 255));
            mg.drawLine(ax, ay - 4, bx, by - 4);
            mg.drawLine(ax, ay + 4, bx, by + 4);
        }

        // Level train boxes
        for (int level = 1; level <= TOTAL_LEVELS; level++) {

            Point p = getLevelPosition(level);

            int x = p.x;
            int y = p.y - mapOffset;

            if (y < 85 || y > 650) continue;

            boolean locked = level > unlockedLevel;
            boolean completed = level < unlockedLevel;

            Color color;

            if (locked) {
                color = new Color(105, 105, 130);
            } else if (completed) {
                color = new Color(50, 205, 100);
            } else {
                color = new Color(255, 165, 35);
            }

            mg.setColor(Color.DARK_GRAY);
            mg.fillOval(x + 8, y + 55, 16, 16);
            mg.fillOval(x + 48, y + 55, 16, 16);

            Rectangle wagon = new Rectangle(x, y, 70, 60);

            drawButton(mg, wagon, "" + level, color, 23);

            if (locked) {

                mg.setColor(Color.WHITE);
                mg.setStroke(new BasicStroke(3));

                mg.drawRoundRect(x + 29, y + 35, 13, 12, 6, 6);
                mg.fillRoundRect(x + 25, y + 41, 21, 13, 4, 4);

            } else if (completed) {

                drawStar(mg, x + 35, y + 50, 9, 4,
                        new Color(255, 230, 40));

            } else {

                mg.setColor(Color.WHITE);
                mg.setStroke(new BasicStroke(3));
                mg.drawRoundRect(x - 3, y - 3, 76, 66, 18, 18);
            }
        }

        mg.dispose();

        drawButton(g, backButton, "BACK",
                new Color(120, 75, 190), 15);

        centered(g, "LEVEL MAP", 52, 26, Color.WHITE);

        centered(g,
                "Unlocked: " + unlockedLevel + " / 100",
                115, 16, new Color(255, 235, 120));

        centered(g, "▲", 145, 25, Color.WHITE);
        centered(g, "▼", 720, 25, Color.WHITE);

        g.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        g.setColor(Color.WHITE);
        g.drawString("Scroll to explore levels", 155, 742);
    }

    void initBoard() {

        for (int r = 0; r < ROWS; r++) {

            for (int c = 0; c < COLS; c++) {

                int fruit;

                do {

                    fruit = random.nextInt(fruitColors.length);

                } while (
                        (c >= 2 &&
                                board[r][c - 1] == fruit &&
                                board[r][c - 2] == fruit)
                                ||
                                (r >= 2 &&
                                        board[r - 1][c] == fruit &&
                                        board[r - 2][c] == fruit)
                );

                board[r][c] = fruit;
            }
        }
    }

    void beginSwap(int a, int b, int c, int d) {

        r1 = a;
        c1 = b;
        r2 = c;
        c2 = d;

        animation = 0;
        phase = 1;
        busy = true;
    }

    void swap() {

        int temp = board[r1][c1];
        board[r1][c1] = board[r2][c2];
        board[r2][c2] = temp;
    }

    void updateGame() {

        time += 0.06;

        if (phase == 1) {

            animation += 0.08;

            if (animation >= 1) {

                swap();

                boolean[][] matches = findMatches();

                if (hasMatches(matches)) {

                    moves--;

                    removeMatches(matches);
                    resolveBoard();

                    phase = 0;
                    busy = false;

                    checkResult();

                } else {

                    phase = 2;
                    animation = 0;

                    wrongMoves++;
                    playEffect();
                }
            }

        } else if (phase == 2) {

            animation += 0.08;

            if (animation >= 1) {

                swap();

                phase = 0;
                busy = false;
            }
        }

        Iterator<Particle> iterator = particles.iterator();

        while (iterator.hasNext()) {

            Particle p = iterator.next();

            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.18;
            p.life -= 0.025;

            if (p.life <= 0) {
                iterator.remove();
            }
        }

        repaint();
    }

    boolean[][] findMatches() {

        boolean[][] matched = new boolean[ROWS][COLS];

        for (int r = 0; r < ROWS; r++) {

            int count = 1;

            for (int c = 1; c <= COLS; c++) {

                if (c < COLS && board[r][c] == board[r][c - 1]) {
                    count++;
                } else {

                    if (count >= 3) {

                        for (int k = 0; k < count; k++) {
                            matched[r][c - 1 - k] = true;
                        }
                    }

                    count = 1;
                }
            }
        }

        for (int c = 0; c < COLS; c++) {

            int count = 1;

            for (int r = 1; r <= ROWS; r++) {

                if (r < ROWS && board[r][c] == board[r - 1][c]) {
                    count++;
                } else {

                    if (count >= 3) {

                        for (int k = 0; k < count; k++) {
                            matched[r - 1 - k][c] = true;
                        }
                    }

                    count = 1;
                }
            }
        }

        return matched;
    }

    boolean hasMatches(boolean[][] matches) {

        for (boolean[] row : matches) {
            for (boolean value : row) {
                if (value) return true;
            }
        }

        return false;
    }

    void removeMatches(boolean[][] matches) {

        int count = 0;

        for (int r = 0; r < ROWS; r++) {

            for (int c = 0; c < COLS; c++) {

                if (matches[r][c]) {

                    int x = boardX + c * SIZE + SIZE / 2;
                    int y = boardY + r * SIZE + SIZE / 2;

                    for (int i = 0; i < 20; i++) {

                        particles.add(
                                new Particle(
                                        x, y,
                                        fruitColors[board[r][c]]
                                )
                        );
                    }

                    board[r][c] = -1;
                    count++;
                }
            }
        }

        score += count * 100;
        playEffect();
    }

    void resolveBoard() {

        for (int loop = 0; loop < 15; loop++) {

            for (int c = 0; c < COLS; c++) {

                int write = ROWS - 1;

                for (int r = ROWS - 1; r >= 0; r--) {

                    if (board[r][c] != -1) {
                        board[write][c] = board[r][c];
                        write--;
                    }
                }

                while (write >= 0) {

                    board[write][c] =
                            random.nextInt(fruitColors.length);

                    write--;
                }
            }

            boolean[][] matches = findMatches();

            if (!hasMatches(matches)) break;

            removeMatches(matches);
        }
    }

    void checkResult() {

        if (score >= getTarget(currentLevel)) {

            won = true;
            earnedStars = calculateStars();
            screen = RESULT;

            if (currentLevel == unlockedLevel &&
                    unlockedLevel < TOTAL_LEVELS) {

                unlockedLevel++;

                prefs.putInt("unlockedLevel", unlockedLevel);
            }

            stopMusic();
            playEffect();

        } else if (moves <= 0) {

            won = false;
            earnedStars = 0;
            screen = RESULT;

            stopMusic();
            playEffect();
        }
    }

    // Music
    void initMusic() {

        try {

            int sampleRate = 22050;

            int[] melody = {
                    72, 76, 79, 76,
                    74, 77, 81, 77,
                    76, 79, 84, 79,
                    74, 77, 79, 72
            };

            int samplesPerBeat = 6174;

            byte[] audio = new byte[
                    melody.length * samplesPerBeat * 2
                    ];

            int index = 0;

            for (int note : melody) {

                double frequency =
                        440 * Math.pow(2, (note - 69) / 12.0);

                for (int i = 0; i < samplesPerBeat; i++) {

                    double t = i / (double) sampleRate;

                    double envelope =
                            Math.min(1, i / 350.0) * Math.exp(-5 * t);

                    double wave =
                            Math.sin(2 * Math.PI * frequency * t)
                                    + 0.35 * Math.sin(
                                    4 * Math.PI * frequency * t
                            );

                    short value = (short) (wave * envelope * 3500);

                    audio[index++] = (byte) (value & 255);
                    audio[index++] = (byte) ((value >> 8) & 255);
                }
            }

            AudioFormat format =
                    new AudioFormat(sampleRate, 16, 1, true, false);

            musicClip = AudioSystem.getClip();
            musicClip.open(format, audio, 0, audio.length);

        } catch (Exception e) {

            System.out.println("Music error: " + e.getMessage());
        }
    }

    void startMusic() {

        if (!sound) return;

        if (musicClip == null) {
            initMusic();
        }

        if (musicClip != null) {
            musicClip.loop(Clip.LOOP_CONTINUOUSLY);
        }
    }

    void stopMusic() {

        if (musicClip != null) {
            musicClip.stop();
        }
    }

    void toggleMusic() {

        sound = !sound;

        if (sound && screen == GAME) {
            startMusic();
        } else {
            stopMusic();
        }
    }

    void playEffect() {

        if (sound) {
            Toolkit.getDefaultToolkit().beep();
        }
    }

    // Graphics
    protected void paintComponent(Graphics graphics) {

        super.paintComponent(graphics);

        Graphics2D g = (Graphics2D) graphics;

        g.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
        );

        g.setPaint(new GradientPaint(
                0, 0,
                new Color(45, 15, 105),
                500, 750,
                new Color(220, 65, 145)
        ));

        g.fillRect(0, 0, W, H);

        if (screen == HOME) {
            drawHome(g);
        } else if (screen == MAP) {
            drawMap(g);
        } else if (screen == GAME) {
            drawGame(g);
        } else {
            drawResult(g);
        }

        drawButton(
                g, soundButton,
                sound ? "SOUND" : "OFF",
                new Color(100, 70, 180), 13
        );
    }

    void drawHome(Graphics2D g) {

        g.setColor(new Color(30, 10, 75, 160));
        g.fillRoundRect(25, 85, 450, 585, 45, 45);

        centered(g, "JUICY", 205, 62, Color.WHITE);

        centered(g, "MATCH", 265, 48,
                new Color(255, 100, 180));

        g.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 48));

        for (int i = 0; i < emojis.length; i++) {

            int x = 42 + i * 69;
            int y = 340 + (int) (Math.sin(time + i) * 14);

            g.drawString(emojis[i], x, y);
        }

        centered(g, "MATCH 3 OR MORE FRUITS",
                410, 20, Color.WHITE);

        centered(g, "100 AMAZING LEVELS",
                445, 19, new Color(255, 230, 120));

        drawButton(g, playButton, "PLAY",
                new Color(70, 220, 100), 30);

        centered(g, "Java Swing Game",
                710, 15, Color.WHITE);
    }

    void drawGame(Graphics2D g) {

        drawButton(g, restartButton, "RESTART",
                new Color(110, 75, 190), 14);

        drawButton(g, mapButton, "MAP",
                new Color(110, 75, 190), 14);

        centered(g, "LEVEL " + currentLevel,
                50, 25, Color.WHITE);

        drawStat(g, "SCORE", "" + score, 30, 110);
        drawStat(g, "MOVES", "" + moves, 200, 110);
        drawStat(g, "WRONG", "" + wrongMoves, 370, 110);

        g.setColor(new Color(25, 10, 75, 190));
        g.fillRoundRect(boardX - 8, boardY - 8,
                456, 456, 25, 25);

        for (int r = 0; r < ROWS; r++) {

            for (int c = 0; c < COLS; c++) {

                int x = boardX + c * SIZE;
                int y = boardY + r * SIZE;

                g.setColor((r + c) % 2 == 0
                        ? new Color(255, 255, 255, 28)
                        : new Color(0, 0, 0, 28));

                g.fillRoundRect(x + 2, y + 2,
                        SIZE - 4, SIZE - 4, 14, 14);

                double offsetX = 0;
                double offsetY = 0;

                if (phase != 0) {

                    double progress = animation;

                    if (r == r1 && c == c1) {
                        offsetX = (c2 - c1) * SIZE * progress;
                        offsetY = (r2 - r1) * SIZE * progress;
                    }

                    if (r == r2 && c == c2) {
                        offsetX = (c1 - c2) * SIZE * progress;
                        offsetY = (r1 - r2) * SIZE * progress;
                    }
                }

                drawFruit(
                        g, board[r][c],
                        x + 4 + offsetX,
                        y + 4 + offsetY,
                        47
                );

                if (r == selectedR && c == selectedC) {

                    g.setColor(Color.WHITE);
                    g.setStroke(new BasicStroke(3));

                    g.drawRoundRect(
                            x + 2, y + 2,
                            SIZE - 4, SIZE - 4,
                            15, 15
                    );
                }
            }
        }

        for (Particle p : particles) {

            g.setComposite(AlphaComposite.getInstance(
                    AlphaComposite.SRC_OVER,
                    (float) Math.max(0, p.life)
            ));

            g.setColor(p.color);
            g.fillOval((int) p.x, (int) p.y, 8, 8);
        }

        g.setComposite(AlphaComposite.SrcOver);

        centered(g, "Target: " + getTarget(currentLevel),
                650, 20, Color.WHITE);

        double progress = Math.min(
                1, score / (double) getTarget(currentLevel)
        );

        g.setColor(new Color(0, 0, 0, 100));
        g.fillRoundRect(50, 670, 400, 15, 20, 20);

        g.setColor(new Color(100, 255, 100));
        g.fillRoundRect(50, 670,
                (int) (400 * progress), 15, 20, 20);

        centered(g, "Swipe or tap two fruits",
                720, 17, Color.WHITE);
    }

    void drawResult(Graphics2D g) {

        g.setColor(new Color(30, 10, 75, 180));
        g.fillRoundRect(30, 150, 440, 450, 40, 40);

        String title;
        String buttonText;

        if (won && currentLevel == TOTAL_LEVELS) {
            title = "ALL LEVELS COMPLETE!";
            buttonText = "LEVEL MAP";
        } else if (won) {
            title = "LEVEL COMPLETE!";
            buttonText = "NEXT LEVEL";
        } else {
            title = "GAME OVER";
            buttonText = "RETRY LEVEL";
        }

        centered(g, title, 250, 28,
                won ? new Color(100, 255, 130) : Color.WHITE);

        if (won) {

            for (int i = 0; i < 3; i++) {

                Color starColor = i < earnedStars
                        ? new Color(255, 215, 0)
                        : new Color(100, 100, 120);

                drawStar(g, 205 + i * 45, 305,
                        22, 10, starColor);
            }
        }

        centered(g, "Level " + currentLevel,
                355, 22, Color.WHITE);

        centered(g, "Score: " + score,
                390, 23, Color.WHITE);

        drawButton(g, nextButton, buttonText,
                new Color(70, 205, 100), 22);

        drawButton(g, resultMapButton, "BACK TO MAP",
                new Color(110, 75, 190), 20);
    }

    void drawStar(
            Graphics2D g,
            int centerX,
            int centerY,
            int outerRadius,
            int innerRadius,
            Color color
    ) {

        Path2D.Double star = new Path2D.Double();

        for (int i = 0; i < 10; i++) {

            double angle = -Math.PI / 2 + i * Math.PI / 5;

            int radius = (i % 2 == 0)
                    ? outerRadius : innerRadius;

            double x = centerX + Math.cos(angle) * radius;
            double y = centerY + Math.sin(angle) * radius;

            if (i == 0) {
                star.moveTo(x, y);
            } else {
                star.lineTo(x, y);
            }
        }

        star.closePath();

        g.setColor(color);
        g.fill(star);

        g.setColor(new Color(255, 245, 150));
        g.setStroke(new BasicStroke(2));
        g.draw(star);
    }

    void drawFruit(
            Graphics2D g,
            int type,
            double x,
            double y,
            int size
    ) {

        if (type < 0) return;

        Color color = fruitColors[type];

        g.setColor(new Color(0, 0, 0, 90));
        g.fillOval((int) x + 4, (int) y + 7, size, size);

        g.setPaint(new RadialGradientPaint(
                new Point2D.Double(
                        x + size * 0.3,
                        y + size * 0.25
                ),
                size * 0.85f,
                new float[]{0f, 0.55f, 1f},
                new Color[]{
                        color.brighter(),
                        color,
                        color.darker().darker()
                }
        ));

        g.fillOval((int) x, (int) y, size, size);

        g.setColor(new Color(255, 255, 255, 140));
        g.fillOval((int) x + 8, (int) y + 6, 16, 9);
    }

    void drawStat(
            Graphics2D g,
            String label,
            String value,
            int x,
            int y
    ) {

        g.setColor(new Color(35, 15, 90, 170));
        g.fillRoundRect(x, y, 100, 48, 15, 15);

        g.setFont(new Font("Arial", Font.BOLD, 13));
        g.setColor(new Color(255, 220, 100));
        g.drawString(label, x + 10, y + 17);

        g.setFont(new Font("Arial", Font.BOLD, 22));
        g.setColor(Color.WHITE);
        g.drawString(value, x + 10, y + 40);
    }

    void drawButton(
            Graphics2D g,
            Rectangle rect,
            String text,
            Color color,
            int fontSize
    ) {

        g.setColor(color.darker());

        g.fillRoundRect(
                rect.x, rect.y + 6,
                rect.width, rect.height,
                25, 25
        );

        g.setPaint(new GradientPaint(
                rect.x, rect.y,
                color.brighter(),
                rect.x, rect.y + rect.height,
                color
        ));

        g.fillRoundRect(
                rect.x, rect.y,
                rect.width, rect.height,
                25, 25
        );

        g.setColor(new Color(255, 255, 255, 120));
        g.setStroke(new BasicStroke(2));

        g.drawRoundRect(
                rect.x, rect.y,
                rect.width, rect.height,
                25, 25
        );

        g.setFont(new Font(
                "Segoe UI", Font.BOLD, fontSize
        ));

        g.setColor(Color.WHITE);

        FontMetrics fm = g.getFontMetrics();

        int tx = rect.x +
                (rect.width - fm.stringWidth(text)) / 2;

        int ty = rect.y +
                (rect.height - fm.getHeight()) / 2 +
                fm.getAscent();

        g.drawString(text, tx, ty);
    }

    void centered(
            Graphics2D g,
            String text,
            int y,
            int size,
            Color color
    ) {

        g.setFont(new Font(
                "Segoe UI", Font.BOLD, size
        ));

        g.setColor(color);

        int x = (W - g.getFontMetrics().stringWidth(text)) / 2;

        g.drawString(text, x, y);
    }

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame("Juicy Match");

            frame.setDefaultCloseOperation(
                    JFrame.EXIT_ON_CLOSE
            );

            frame.add(new JuicyMatch());

            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setResizable(false);
            frame.setVisible(true);
        });
    }
}
